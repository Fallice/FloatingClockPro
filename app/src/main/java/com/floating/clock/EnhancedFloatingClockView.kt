package com.floating.clock

import android.animation.ValueAnimator
import android.content.ComponentCallbacks
import android.content.Context
import android.content.res.Configuration
import android.view.animation.DecelerateInterpolator
import android.graphics.Bitmap
import android.graphics.BlurMaskFilter
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PixelFormat
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.util.Log
import android.util.TypedValue
import android.view.Choreographer
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.content.res.ResourcesCompat
import com.floating.clock.data.ClockConfig
import com.floating.clock.data.ClockSkin
import com.floating.clock.ui.HapticCue
import com.floating.clock.ui.performChronosHaptic
import com.floating.clock.ui.theme.getAppStrings
import com.floating.clock.ui.theme.hasEffectiveProAccess
import com.floating.clock.ui.theme.isSystemDarkMode
import com.floating.clock.ui.theme.resolveEffectiveClockSkin
import java.util.*
import kotlin.math.abs

/**
 * Root container that pre-renders the multi-layer skeuomorphic drop shadow
 * and ambient top-left rim light into a cached Bitmap so 40Hz clock ticks
 * and 120Hz window drags have zero per-frame blur overhead.
 */
class FloatingShadowRootLayout(
    context: Context,
    private var isDark: Boolean = true,
    scaleFactor: Float = 1.0f
) : FrameLayout(context) {
    private val density = context.resources.displayMetrics.density * scaleFactor
    private var shadowBitmap: Bitmap? = null
    private var lastChildLeft = -1
    private var lastChildTop = -1
    private var lastChildRight = -1
    private var lastChildBottom = -1

    private val bitmapPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)

    init {
        setWillNotDraw(false)
        clipChildren = false
        clipToPadding = false
    }

    fun setDarkTheme(dark: Boolean) {
        if (isDark != dark) {
            isDark = dark
            if (childCount > 0 && width > 0 && height > 0) {
                rebuildShadowBitmap(width, height, getChildAt(0))
                invalidate()
            }
        }
    }

    override fun onLayout(changed: Boolean, left: Int, top: Int, right: Int, bottom: Int) {
        super.onLayout(changed, left, top, right, bottom)
        if (childCount > 0 && width > 0 && height > 0) {
            val child = getChildAt(0)
            if (changed ||
                child.left != lastChildLeft ||
                child.top != lastChildTop ||
                child.right != lastChildRight ||
                child.bottom != lastChildBottom ||
                shadowBitmap == null
            ) {
                lastChildLeft = child.left
                lastChildTop = child.top
                lastChildRight = child.right
                lastChildBottom = child.bottom
                rebuildShadowBitmap(width, height, child)
            }
        }
    }

    private fun rebuildShadowBitmap(w: Int, h: Int, child: View) {
        try {
            shadowBitmap?.recycle()
            val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
            val offscreen = Canvas(bmp)
            val l = child.left.toFloat()
            val t = child.top.toFloat()
            val r = child.right.toFloat()
            val b = child.bottom.toFloat()
            val cr = density * 19f
            val offY = density * 8.5f

            val diffusePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = if (isDark) Color.argb(220, 0, 0, 0) else Color.argb(85, 15, 23, 42)
                maskFilter = BlurMaskFilter(density * 15f, BlurMaskFilter.Blur.NORMAL)
            }
            val contactPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = if (isDark) Color.argb(238, 0, 0, 0) else Color.argb(95, 15, 23, 42)
                maskFilter = BlurMaskFilter(density * 6f, BlurMaskFilter.Blur.NORMAL)
            }
            val highlightPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = if (isDark) Color.argb(22, 255, 255, 255) else Color.argb(190, 255, 255, 255)
                maskFilter = BlurMaskFilter(density * 5f, BlurMaskFilter.Blur.NORMAL)
            }

            // Top-left subtle rim lift
            offscreen.drawRoundRect(
                l - density * 1.5f,
                t - density * 1.5f,
                r - density * 1.5f,
                b - density * 1.5f,
                cr,
                cr,
                highlightPaint
            )
            // Wide diffuse shadow
            offscreen.drawRoundRect(l, t + offY, r, b + offY, cr, cr, diffusePaint)
            // Tight contact shadow
            offscreen.drawRoundRect(l, t + (offY * 0.42f), r, b + (offY * 0.42f), cr, cr, contactPaint)
            shadowBitmap = bmp
        } catch (e: Exception) {
            Log.e("FloatingShadowRoot", "Failed to build cached shadow bitmap", e)
        }
    }

    override fun onDraw(canvas: Canvas) {
        shadowBitmap?.let { bmp ->
            if (!bmp.isRecycled) {
                canvas.drawBitmap(bmp, 0f, 0f, bitmapPaint)
            }
        }
        super.onDraw(canvas)
    }

    override fun onDetachedFromWindow() {
        super.onDetachedFromWindow()
        shadowBitmap?.recycle()
        shadowBitmap = null
    }
}

/**
 * Skeuomorphic 3D outer chassis container supporting both Dark Titanium Mode (Screen 15)
 * and Light Matte Ceramic Mode (Screen 8).
 */
class FloatingChassisContainer(
    context: Context,
    private var isDark: Boolean = true,
    scaleFactor: Float = 1.0f
) : LinearLayout(context) {
    private val density = context.resources.displayMetrics.density * scaleFactor
    private var chassisBitmap: Bitmap? = null
    private val bitmapPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)

    init {
        orientation = VERTICAL
        setWillNotDraw(false)
    }

    fun setDarkTheme(dark: Boolean) {
        if (isDark != dark) {
            isDark = dark
            if (width > 0 && height > 0) {
                rebuildChassisBitmap(width, height)
                invalidate()
            }
        }
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        if (w > 0 && h > 0) {
            rebuildChassisBitmap(w, h)
        }
    }

    private fun rebuildChassisBitmap(w: Int, h: Int) {
        try {
            chassisBitmap?.recycle()
            val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(bmp)
            val wf = w.toFloat()
            val hf = h.toFloat()
            val cr = density * 19f
            val outerRect = RectF(0f, 0f, wf, hf)
            val clipPath = Path().apply {
                addRoundRect(outerRect, cr, cr, Path.Direction.CW)
            }

            canvas.save()
            canvas.clipPath(clipPath)

            // 1. Base 135° Body Gradient (Dark Titanium vs Light Matte Ceramic)
            val bodyPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                shader = LinearGradient(
                    0f, 0f, wf, hf,
                    if (isDark) {
                        intArrayOf(
                            Color.parseColor("#2B303C"),
                            Color.parseColor("#1D2028"),
                            Color.parseColor("#121318")
                        )
                    } else {
                        intArrayOf(
                            Color.parseColor("#FFFFFF"),
                            Color.parseColor("#F7F9FC"),
                            Color.parseColor("#EEF2F7")
                        )
                    },
                    floatArrayOf(0f, 0.52f, 1f),
                    Shader.TileMode.CLAMP
                )
            }
            canvas.drawRoundRect(outerRect, cr, cr, bodyPaint)

            // 2. Plump Dome Radial Illumination at upper-center (饱满圆润感)
            val domePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                shader = RadialGradient(
                    wf * 0.45f,
                    hf * 0.14f,
                    wf * 0.75f,
                    if (isDark) {
                        intArrayOf(
                            Color.argb(26, 255, 255, 255),
                            Color.argb(8, 200, 215, 240),
                            Color.TRANSPARENT
                        )
                    } else {
                        intArrayOf(
                            Color.argb(180, 255, 255, 255),
                            Color.argb(60, 255, 255, 255),
                            Color.TRANSPARENT
                        )
                    },
                    floatArrayOf(0f, 0.5f, 1f),
                    Shader.TileMode.CLAMP
                )
            }
            canvas.drawRect(outerRect, domePaint)

            // 3. Upper 44% Curved Glass Reflection (.widget-glass-reflection in Stitch)
            val glassHeight = hf * 0.44f
            val glassRect = RectF(density * 1f, density * 1f, wf - density * 1f, glassHeight)
            val glassPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                shader = LinearGradient(
                    0f, 0f, 0f, glassHeight,
                    if (isDark) {
                        intArrayOf(
                            Color.argb(24, 255, 255, 255),
                            Color.argb(6, 255, 255, 255),
                            Color.argb(1, 255, 255, 255)
                        )
                    } else {
                        intArrayOf(
                            Color.argb(190, 255, 255, 255),
                            Color.argb(70, 255, 255, 255),
                            Color.argb(5, 255, 255, 255)
                        )
                    },
                    floatArrayOf(0f, 0.55f, 1f),
                    Shader.TileMode.CLAMP
                )
            }
            canvas.drawRoundRect(glassRect, cr, cr, glassPaint)

            // 4. Bottom Inward 3D Volume Shadow
            val bottomVolumePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                shader = LinearGradient(
                    0f, hf * 0.78f, 0f, hf,
                    intArrayOf(
                        Color.TRANSPARENT,
                        if (isDark) Color.argb(135, 0, 0, 0) else Color.argb(35, 100, 116, 139)
                    ),
                    null,
                    Shader.TileMode.CLAMP
                )
            }
            canvas.drawRect(0f, hf * 0.78f, wf, hf, bottomVolumePaint)

            // 5. Inner Top Specular Lip
            val innerHighlightRect = RectF(
                density * 1.2f,
                density * 1.2f,
                wf - density * 1.2f,
                hf - density * 1.2f
            )
            val innerHighlightPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeWidth = density * 1.1f
                shader = LinearGradient(
                    0f, 0f, 0f, hf * 0.35f,
                    intArrayOf(
                        if (isDark) Color.argb(58, 255, 255, 255) else Color.argb(230, 255, 255, 255),
                        Color.TRANSPARENT
                    ),
                    null,
                    Shader.TileMode.CLAMP
                )
            }
            canvas.drawRoundRect(innerHighlightRect, cr - density, cr - density, innerHighlightPaint)

            canvas.restore()

            // 6. Outer Directional 3D Beveled Rim Border
            val strokeW = density * 1.15f
            val borderRect = RectF(strokeW / 2f, strokeW / 2f, wf - strokeW / 2f, hf - strokeW / 2f)
            val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeWidth = strokeW
                shader = LinearGradient(
                    0f, 0f, wf, hf,
                    if (isDark) {
                        intArrayOf(
                            Color.argb(72, 255, 255, 255),
                            Color.argb(24, 255, 255, 255),
                            Color.argb(180, 5, 6, 8)
                        )
                    } else {
                        intArrayOf(
                            Color.argb(255, 255, 255, 255),
                            Color.parseColor("#E2E8F0"),
                            Color.parseColor("#CBD5E1")
                        )
                    },
                    floatArrayOf(0f, 0.48f, 1f),
                    Shader.TileMode.CLAMP
                )
            }
            canvas.drawRoundRect(borderRect, cr, cr, borderPaint)

            chassisBitmap = bmp
        } catch (e: Exception) {
            Log.e("FloatingChassis", "Failed to build chassis bitmap", e)
        }
    }

    override fun onDraw(canvas: Canvas) {
        chassisBitmap?.let { bmp ->
            if (!bmp.isRecycled) {
                canvas.drawBitmap(bmp, 0f, 0f, bitmapPaint)
            }
        }
        super.onDraw(canvas)
    }

    override fun onDetachedFromWindow() {
        super.onDetachedFromWindow()
        chassisBitmap?.recycle()
        chassisBitmap = null
    }
}

/**
 * Glowing status indicator dot (emerald when interactive, warm amber when locked)
 */
class GlowingEmeraldDotView(
    context: Context,
    scaleFactor: Float = 1.0f,
    private var isLocked: Boolean = false,
    private var isRacing: Boolean = false
) : View(context) {
    private val density = context.resources.displayMetrics.density * scaleFactor
    private val boxSize = (density * 14f).toInt()
    private val haloPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        maskFilter = BlurMaskFilter(density * 3.8f, BlurMaskFilter.Blur.NORMAL)
    }
    private val corePaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val specularPaint = Paint(Paint.ANTI_ALIAS_FLAG)

    init {
        applyStateColors()
    }

    fun setLocked(locked: Boolean) {
        if (isLocked != locked) {
            isLocked = locked
            applyStateColors()
            invalidate()
        }
    }

    fun setRacingTheme(racing: Boolean) {
        if (isRacing != racing) {
            isRacing = racing
            applyStateColors()
            invalidate()
        }
    }

    private fun applyStateColors() {
        if (isLocked) {
            haloPaint.color = Color.argb(175, 245, 158, 11)
            corePaint.color = Color.parseColor("#F59E0B")
            specularPaint.color = Color.parseColor("#FEF3C7")
        } else if (isRacing) {
            haloPaint.color = Color.argb(175, 239, 68, 68)
            corePaint.color = Color.parseColor("#EF4444")
            specularPaint.color = Color.parseColor("#FECACA")
        } else {
            haloPaint.color = Color.argb(175, 16, 185, 129)
            corePaint.color = Color.parseColor("#10B981")
            specularPaint.color = Color.parseColor("#D1FAE5")
        }
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        setMeasuredDimension(boxSize, boxSize)
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val cx = width / 2f
        val cy = height / 2f
        val r = density * 3.1f
        canvas.drawCircle(cx, cy, r * 1.25f, haloPaint)
        canvas.drawCircle(cx, cy, r, corePaint)
        canvas.drawCircle(cx - r * 0.25f, cy - r * 0.25f, r * 0.35f, specularPaint)
    }
}

/**
 * Tactile 3D circular close button matching Stitch (#widget-close-btn)
 */
class TactileCloseButtonView(
    context: Context,
    private var isDark: Boolean = true,
    scaleFactor: Float = 1.0f
) : View(context) {
    private val density = context.resources.displayMetrics.density * scaleFactor
    private val btnSize = (density * 21f).toInt()

    private val shadowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        maskFilter = BlurMaskFilter(density * 2f, BlurMaskFilter.Blur.NORMAL)
    }
    private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = density * 1f
    }
    private val crossPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = density * 1.6f
        strokeCap = Paint.Cap.ROUND
    }

    init {
        updateThemePaints(btnSize.toFloat(), btnSize.toFloat())
    }

    fun setDarkTheme(dark: Boolean) {
        if (isDark != dark) {
            isDark = dark
            updateThemePaints(width.toFloat().coerceAtLeast(1f), height.toFloat().coerceAtLeast(1f))
            invalidate()
        }
    }

    private fun updateThemePaints(wf: Float, hf: Float) {
        shadowPaint.color = if (isDark) Color.argb(180, 0, 0, 0) else Color.argb(55, 15, 23, 42)
        crossPaint.color = if (isDark) Color.parseColor("#A0A5B0") else Color.parseColor("#64748B")
        fillPaint.shader = LinearGradient(
            0f, 0f, wf, hf,
            if (isDark) {
                intArrayOf(Color.parseColor("#2A2E38"), Color.parseColor("#181A20"))
            } else {
                intArrayOf(Color.parseColor("#FFFFFF"), Color.parseColor("#E2E8F0"))
            },
            null,
            Shader.TileMode.CLAMP
        )
        borderPaint.shader = LinearGradient(
            0f, 0f, wf, hf,
            if (isDark) {
                intArrayOf(
                    Color.argb(65, 255, 255, 255),
                    Color.argb(15, 255, 255, 255),
                    Color.argb(160, 0, 0, 0)
                )
            } else {
                intArrayOf(
                    Color.WHITE,
                    Color.parseColor("#CBD5E1"),
                    Color.parseColor("#94A3B8")
                )
            },
            null,
            Shader.TileMode.CLAMP
        )
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        setMeasuredDimension(btnSize, btnSize)
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        updateThemePaints(w.toFloat(), h.toFloat())
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val cx = width / 2f
        val cy = height / 2f
        val r = (width / 2f) - density * 1.5f
        canvas.drawCircle(cx, cy + density * 0.8f, r, shadowPaint)
        canvas.drawCircle(cx, cy, r, fillPaint)
        canvas.drawCircle(cx, cy, r, borderPaint)

        val d = density * 3.2f
        canvas.drawLine(cx - d, cy - d, cx + d, cy + d, crossPaint)
        canvas.drawLine(cx + d, cy - d, cx - d, cy + d, crossPaint)
    }
}

/**
 * 4-way directional drag arrows icon matching Stitch SVG
 */
class MoveArrowsIconView(
    context: Context,
    isDark: Boolean = true,
    scaleFactor: Float = 1.0f
) : View(context) {
    private val density = context.resources.displayMetrics.density * scaleFactor
    private val iconSize = (density * 10.5f).toInt()
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = density * 1.2f
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
        color = if (isDark) Color.parseColor("#6E7380") else Color.parseColor("#64748B")
    }

    fun setDarkTheme(dark: Boolean) {
        paint.color = if (dark) Color.parseColor("#6E7380") else Color.parseColor("#64748B")
        invalidate()
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        setMeasuredDimension(iconSize, iconSize)
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val w = width.toFloat()
        val h = height.toFloat()
        val cx = w / 2f
        val cy = h / 2f
        val arm = w * 0.36f
        val head = w * 0.14f

        // Crosshair axes
        canvas.drawLine(cx - arm, cy, cx + arm, cy, paint)
        canvas.drawLine(cx, cy - arm, cx, cy + arm, paint)

        // Arrowheads
        canvas.drawLine(cx - arm + head, cy - head, cx - arm, cy, paint)
        canvas.drawLine(cx - arm + head, cy + head, cx - arm, cy, paint)

        canvas.drawLine(cx + arm - head, cy - head, cx + arm, cy, paint)
        canvas.drawLine(cx + arm - head, cy + head, cx + arm, cy, paint)

        canvas.drawLine(cx - head, cy - arm + head, cx, cy - arm, paint)
        canvas.drawLine(cx + head, cy - arm + head, cx, cy - arm, paint)

        canvas.drawLine(cx - head, cy + arm - head, cx, cy + arm, paint)
        canvas.drawLine(cx + head, cy + arm - head, cx, cy + arm, paint)
    }
}

/**
 * Sunken recessed digital LCD screen (.widget-inner-display) combined with
 * fixed-size direct Canvas time rendering.
 * Supports both Dark Obsidian Mode (Screen 15) and Light Matte Ceramic Mode (Screen 8).
 */
class FloatingRecessedScreenView(
    context: Context,
    fontBold: Typeface,
    private var isDark: Boolean = true,
    scaleFactor: Float = 1.0f
) : View(context) {
    private val density = context.resources.displayMetrics.density * scaleFactor
    private val fixedWidth = (density * 234f).toInt()
    private val fixedHeight = (density * 52f).toInt()

    private var bezelBitmap: Bitmap? = null
    private val bitmapPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)

    private var hmsText: String = "00:00:00"
    private var msText: String = "00"
    private var amPmText: String = ""
    private var showCentiseconds: Boolean = true

    private val ghostPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        typeface = fontBold
        textSize = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, 22f * scaleFactor, context.resources.displayMetrics)
        letterSpacing = -0.03f
    }

    private val hmsPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        typeface = fontBold
        textSize = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, 23f * scaleFactor, context.resources.displayMetrics)
        letterSpacing = -0.03f
    }

    private val dotPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        typeface = fontBold
        textSize = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, 16f * scaleFactor, context.resources.displayMetrics)
    }

    private val msPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        typeface = fontBold
        textSize = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, 16f * scaleFactor, context.resources.displayMetrics)
    }

    private val amPmPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        typeface = fontBold
        textSize = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, 11f * scaleFactor, context.resources.displayMetrics)
        letterSpacing = 0.04f
    }

    init {
        applyTextThemePaints()
    }

    private var isRacing: Boolean = false

    fun setDarkTheme(dark: Boolean) {
        if (isDark != dark) {
            isDark = dark
            applyTextThemePaints()
            if (width > 0 && height > 0) {
                rebuildBezelBitmap(width, height)
            }
            invalidate()
        }
    }

    fun setRacingTheme(racing: Boolean) {
        if (isRacing != racing) {
            isRacing = racing
            applyTextThemePaints()
            if (width > 0 && height > 0) {
                rebuildBezelBitmap(width, height)
            }
            invalidate()
        }
    }

    private fun applyTextThemePaints() {
        if (isDark) {
            ghostPaint.color = Color.argb(10, 255, 255, 255)
            hmsPaint.color = Color.WHITE
            hmsPaint.setShadowLayer(density * 3.5f, 0f, density * 2f, Color.argb(215, 0, 0, 0))
            dotPaint.color = Color.parseColor("#717682")
            if (isRacing) {
                msPaint.color = Color.parseColor("#EF4444")
                msPaint.setShadowLayer(density * 6f, 0f, 0f, Color.argb(190, 239, 68, 68))
                amPmPaint.color = Color.parseColor("#EF4444")
            } else {
                msPaint.color = Color.parseColor("#34D399")
                msPaint.setShadowLayer(density * 6f, 0f, 0f, Color.argb(190, 16, 185, 129))
                amPmPaint.color = Color.parseColor("#34D399")
            }
        } else {
            ghostPaint.color = Color.argb(14, 15, 23, 42)
            hmsPaint.color = Color.parseColor("#0F172A")
            hmsPaint.setShadowLayer(density * 1.5f, 0f, density * 1f, Color.argb(230, 255, 255, 255))
            dotPaint.color = Color.parseColor("#94A3B8")
            msPaint.color = Color.parseColor("#059669")
            msPaint.setShadowLayer(density * 4f, 0f, 0f, Color.argb(65, 16, 185, 129))
            amPmPaint.color = Color.parseColor("#059669")
        }
    }

    fun setTime(hms: String, ms: String, amPm: String, showCentiseconds: Boolean) {
        if (hms != hmsText || ms != msText || amPm != amPmText || this.showCentiseconds != showCentiseconds) {
            hmsText = hms
            msText = ms
            amPmText = amPm
            this.showCentiseconds = showCentiseconds
            invalidate()
        }
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        setMeasuredDimension(fixedWidth, fixedHeight)
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        if (w > 0 && h > 0) {
            rebuildBezelBitmap(w, h)
        }
    }

    private fun rebuildBezelBitmap(w: Int, h: Int) {
        try {
            bezelBitmap?.recycle()
            val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(bmp)
            val wf = w.toFloat()
            val hf = h.toFloat()
            val cr = density * 13f
            val rect = RectF(0f, 0f, wf, hf)
            val clipPath = Path().apply {
                addRoundRect(rect, cr, cr, Path.Direction.CW)
            }

            canvas.save()
            canvas.clipPath(clipPath)

            // 1. Deep 145° Recessed Screen Fill
            val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                shader = LinearGradient(
                    0f, 0f, wf, hf,
                    if (isDark) {
                        intArrayOf(
                            Color.parseColor("#07080B"),
                            Color.parseColor("#0E1014"),
                            Color.parseColor("#15171E")
                        )
                    } else {
                        intArrayOf(
                            Color.parseColor("#E2E7F0"),
                            Color.parseColor("#EBF0F7"),
                            Color.parseColor("#F3F6FB")
                        )
                    },
                    floatArrayOf(0f, 0.55f, 1f),
                    Shader.TileMode.CLAMP
                )
            }
            canvas.drawRoundRect(rect, cr, cr, bgPaint)

            // 1b. Subtle 12dp micro-grid inside recessed screen for Racing Crimson (9fcd6b06)
            if (isRacing && isDark) {
                val gridPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.argb(9, 255, 255, 255)
                    strokeWidth = density * 0.6f
                }
                val step = density * 12f
                var gx = step
                while (gx < wf) {
                    canvas.drawLine(gx, 0f, gx, hf, gridPaint)
                    gx += step
                }
                var gy = step
                while (gy < hf) {
                    canvas.drawLine(0f, gy, wf, gy, gridPaint)
                    gy += step
                }
            }

            // 2. Upper 46% Subtle Optical Glass Reflection inside Recessed Cavity
            val glassH = hf * 0.46f
            val glassPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                shader = LinearGradient(
                    0f, 0f, 0f, glassH,
                    if (isDark) {
                        intArrayOf(
                            Color.argb(14, 255, 255, 255),
                            Color.argb(1, 255, 255, 255)
                        )
                    } else {
                        intArrayOf(
                            Color.argb(150, 255, 255, 255),
                            Color.argb(15, 255, 255, 255)
                        )
                    },
                    null,
                    Shader.TileMode.CLAMP
                )
            }
            canvas.drawRect(0f, 0f, wf, glassH, glassPaint)

            // 3. Sunken Top & Left Milled Inner Shadow
            val topInnerShadowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                shader = LinearGradient(
                    0f, 0f, 0f, density * 9f,
                    if (isDark) {
                        intArrayOf(
                            Color.argb(215, 0, 0, 0),
                            Color.argb(75, 0, 0, 0),
                            Color.TRANSPARENT
                        )
                    } else {
                        intArrayOf(
                            Color.argb(85, 100, 116, 139),
                            Color.argb(28, 100, 116, 139),
                            Color.TRANSPARENT
                        )
                    },
                    floatArrayOf(0f, 0.45f, 1f),
                    Shader.TileMode.CLAMP
                )
            }
            canvas.drawRect(0f, 0f, wf, density * 9f, topInnerShadowPaint)

            val leftInnerShadowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                shader = LinearGradient(
                    0f, 0f, density * 8f, 0f,
                    if (isDark) {
                        intArrayOf(
                            Color.argb(180, 0, 0, 0),
                            Color.argb(50, 0, 0, 0),
                            Color.TRANSPARENT
                        )
                    } else {
                        intArrayOf(
                            Color.argb(65, 100, 116, 139),
                            Color.argb(20, 100, 116, 139),
                            Color.TRANSPARENT
                        )
                    },
                    floatArrayOf(0f, 0.45f, 1f),
                    Shader.TileMode.CLAMP
                )
            }
            canvas.drawRect(0f, 0f, density * 8f, hf, leftInnerShadowPaint)

            canvas.restore()

            // 4. Recessed Cutout Rim Lip
            val strokeW = density * 1f
            val borderRect = RectF(strokeW / 2f, strokeW / 2f, wf - strokeW / 2f, hf - strokeW / 2f)
            val rimPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeWidth = strokeW
                shader = LinearGradient(
                    0f, 0f, wf, hf,
                    if (isDark) {
                        intArrayOf(
                            Color.argb(210, 0, 0, 0),
                            Color.argb(20, 255, 255, 255),
                            Color.argb(38, 255, 255, 255)
                        )
                    } else {
                        intArrayOf(
                            Color.parseColor("#CBD5E1"),
                            Color.parseColor("#E2E8F0"),
                            Color.WHITE
                        )
                    },
                    floatArrayOf(0f, 0.5f, 1f),
                    Shader.TileMode.CLAMP
                )
            }
            canvas.drawRoundRect(borderRect, cr, cr, rimPaint)

            bezelBitmap = bmp
        } catch (e: Exception) {
            Log.e("FloatingRecessedScreen", "Failed to build bezel bitmap", e)
        }
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        bezelBitmap?.let { bmp ->
            if (!bmp.isRecycled) {
                canvas.drawBitmap(bmp, 0f, 0f, bitmapPaint)
            }
        }

        val dotGap = density * 2.5f
        val amPmGap = density * 5f
        val hmsWidth = hmsPaint.measureText(hmsText)
        val dotWidth = if (showCentiseconds) dotPaint.measureText(".") else 0f
        val msWidth = if (showCentiseconds) msPaint.measureText(msText) else 0f
        val amPmWidth = if (amPmText.isNotEmpty()) amPmPaint.measureText(amPmText) else 0f

        var totalWidth = hmsWidth
        if (showCentiseconds) {
            totalWidth += dotGap + dotWidth + dotGap + msWidth
        }
        if (amPmText.isNotEmpty()) {
            totalWidth += amPmGap + amPmWidth
        }

        val startX = (width - totalWidth) / 2f
        val fontMetrics = hmsPaint.fontMetrics
        val baselineY = (height - fontMetrics.bottom - fontMetrics.top) / 2f - (density * 1f)

        // Subtle LED ghost segments shifted slightly down (overlapping bottom half of active digits)
        val ghostText = if (showCentiseconds) "88:88:88.88" else "88:88:88"
        val ghostWidth = ghostPaint.measureText(ghostText)
        canvas.drawText(
            ghostText,
            (width - ghostWidth) / 2f,
            baselineY + (density * 6f),
            ghostPaint
        )

        // Active HH:MM:SS
        canvas.drawText(hmsText, startX, baselineY, hmsPaint)

        var nextX = startX + hmsWidth
        if (showCentiseconds) {
            val dotX = nextX + dotGap
            canvas.drawText(".", dotX, baselineY, dotPaint)

            val msX = dotX + dotWidth + dotGap
            canvas.drawText(msText, msX, baselineY, msPaint)
            nextX = msX + msWidth
        }

        if (amPmText.isNotEmpty()) {
            canvas.drawText(amPmText, nextX + amPmGap, baselineY, amPmPaint)
        }
    }

    override fun onDetachedFromWindow() {
        super.onDetachedFromWindow()
        bezelBitmap?.recycle()
        bezelBitmap = null
    }
}

class EnhancedFloatingClockView(
    private val context: Context,
    private var config: ClockConfig,
    private val ntpSyncManager: NtpTimeSyncManager = NtpTimeSyncManager.getInstance(context),
    private val onPositionChanged: ((Int, Int, Boolean) -> Unit)? = null,
    private val onCloseCallback: (() -> Unit)? = null
) {
    private var windowManager: WindowManager? = null
    private var floatingView: FloatingShadowRootLayout? = null
    private var chassisContainer: FloatingChassisContainer? = null
    private var recessedScreenView: FloatingRecessedScreenView? = null
    private var dotViewRef: GlowingEmeraldDotView? = null
    private var closeBtn: TactileCloseButtonView? = null
    private var moveIconView: MoveArrowsIconView? = null
    private var headerTitleView: TextView? = null
    private var dragLabelView: TextView? = null
    private var syncLabelView: TextView? = null

    private var handler: Handler? = null
    private var timeRunnable: Runnable? = null
    private var isShowing = false

    private var initialTouchX = 0f
    private var initialTouchY = 0f
    private var initialX = 0
    private var initialY = 0
    private var isDragging = false
    private var touchDownTime = 0L
    private var lastUpdateTime = 0L
    private var snapAnimator: ValueAnimator? = null
    private val reusableCalendar: Calendar by lazy { Calendar.getInstance() }
    private var lastFormattedSecondEpoch = Long.MIN_VALUE
    private var lastFormattedTzId: String = ""
    private var lastFormatted24h: Boolean = true
    private var cachedHms: String = "00:00:00"
    private var cachedAmPm: String = ""
    private var lastCentisecond: Int = -1

    // VSync-coalesced drag layout updater to prevent SurfaceFlinger buffer starvation
    private var pendingPositionUpdate = false
    private var targetX = 0
    private var targetY = 0
    private var activeLayoutParams: WindowManager.LayoutParams? = null

    private val frameCallback = Choreographer.FrameCallback {
        pendingPositionUpdate = false
        val view = floatingView
        val params = activeLayoutParams
        val wm = windowManager
        if (isShowing && view != null && params != null && wm != null && view.isAttachedToWindow) {
            if (params.x != targetX || params.y != targetY) {
                params.x = targetX
                params.y = targetY
                try {
                    wm.updateViewLayout(view, params)
                } catch (e: Exception) {
                    Log.e(TAG, "Error updating view layout during drag", e)
                }
            }
        }
    }

    companion object {
        private const val TAG = "EnhancedFloatingClockView"
        private const val HIGH_PRECISION_INTERVAL_MS = 25L // 40Hz when showing centiseconds
        private const val STANDARD_INTERVAL_MS = 100L      // 10Hz when centiseconds hidden
    }

    private var componentCallbacks: ComponentCallbacks? = null

    private fun currentUpdateIntervalMs(): Long {
        return if (config.showCentiseconds) HIGH_PRECISION_INTERVAL_MS else STANDARD_INTERVAL_MS
    }

    private fun currentScaleFactor(): Float {
        return config.overlayScale.coerceIn(0.75f, 1.30f)
    }

    fun updateConfig(newConfig: ClockConfig) {
        val prev = config
        config = newConfig
        if (!isShowing) return

        if (abs(prev.overlayScale - newConfig.overlayScale) > 0.001f) {
            recreateFloatingViewForScale()
            return
        }

        if (abs(prev.transparency - newConfig.transparency) > 0.001f) {
            floatingView?.alpha = newConfig.transparency.coerceIn(0.35f, 1.0f)
        }

        if (prev.isLocked != newConfig.isLocked) {
            applyWindowFlagsForLockState()
            applyLabelThemeAndStrings(isCurrentThemeDark())
            if (newConfig.isLocked) {
                pulseLockFeedback()
            }
        }

        val needsDisplayRefresh = prev.themeMode != newConfig.themeMode ||
            prev.darkSkinId != newConfig.darkSkinId ||
            prev.lightSkinId != newConfig.lightSkinId ||
            prev.manualSkinId != newConfig.manualSkinId ||
            prev.languageCode != newConfig.languageCode ||
            prev.timezoneMode != newConfig.timezoneMode ||
            prev.timeZoneId != newConfig.timeZoneId ||
            prev.isNtpSyncEnabled != newConfig.isNtpSyncEnabled

        if (needsDisplayRefresh) {
            updateDisplay()
        } else if (prev.showCentiseconds != newConfig.showCentiseconds || prev.is24HourFormat != newConfig.is24HourFormat) {
            if (prev.showCentiseconds != newConfig.showCentiseconds) {
                startTimeUpdate()
            }
            lastUpdateTime = 0L
            updateTime()
        }
    }

    fun updateNtpState(@Suppress("UNUSED_PARAMETER") state: NtpSyncState) {
        if (!isShowing) return
        applySyncBadgeState(isCurrentThemeDark())
        lastUpdateTime = 0L
        updateTime()
    }

    private fun recreateFloatingViewForScale() {
        val wm = windowManager ?: return
        val oldView = floatingView
        if (pendingPositionUpdate) {
            Choreographer.getInstance().removeFrameCallback(frameCallback)
            pendingPositionUpdate = false
        }
        runCatching {
            oldView?.let { v ->
                if (v.isAttachedToWindow) wm.removeViewImmediate(v) else wm.removeView(v)
            }
        }
        createFloatingView()
        addViewToWindow()
        lastUpdateTime = 0L
        updateTime()
    }

    fun show() {
        if (isShowing) {
            Log.w(TAG, "FloatingClockView ${config.name} is already showing")
            return
        }

        Log.d(TAG, "Starting to show floating view: ${config.name}")

        try {
            if (!PermissionHelper.hasOverlayPermission(context)) {
                Log.e(TAG, "No overlay permission granted")
                return
            }

            windowManager = context.getSystemService(Context.WINDOW_SERVICE) as? WindowManager
            if (windowManager == null) {
                Log.e(TAG, "Failed to get WindowManager")
                return
            }

            createFloatingView()
            addViewToWindow()
            registerConfigCallbacks()

            isShowing = true
            startTimeUpdate()
            Log.d(TAG, "FloatingClockView ${config.name} shown successfully")

        } catch (e: Exception) {
            Log.e(TAG, "Error showing floating view ${config.name}", e)
            cleanup()
        }
    }

    private fun dpToPx(dp: Float, applyScale: Boolean = true): Int {
        val scale = if (applyScale) currentScaleFactor() else 1.0f
        val density = context.resources.displayMetrics.density * scale
        return (dp * density).toInt()
    }

    private fun currentEffectiveSkin(): ClockSkin {
        return resolveEffectiveClockSkin(config, isSystemDarkMode(context), hasEffectiveProAccess(context))
    }

    private fun isCurrentThemeDark(): Boolean {
        return currentEffectiveSkin().isDark
    }

    private fun isCurrentThemeRacing(): Boolean {
        return currentEffectiveSkin() == ClockSkin.RACING_CRIMSON
    }

    private fun createFloatingView() {
        Log.d(TAG, "Creating floating clock view: ${config.name}")

        val isDark = isCurrentThemeDark()
        val isRacing = isCurrentThemeRacing()
        val housingDark = isDark && !isRacing
        val scale = currentScaleFactor()
        val strings = getAppStrings(config.languageCode)

        // Load JetBrains Mono (with dotted zero)
        val fontBold = try {
            ResourcesCompat.getFont(context, R.font.jetbrains_mono_bold) ?: Typeface.MONOSPACE
        } catch (e: Exception) {
            Typeface.MONOSPACE
        }
        val fontMedium = try {
            ResourcesCompat.getFont(context, R.font.jetbrains_mono_medium) ?: Typeface.MONOSPACE
        } catch (e: Exception) {
            Typeface.MONOSPACE
        }

        // 1. Plump 3D Skeuomorphic Outer Chassis Container (Ceramic White when Racing Crimson)
        val container = FloatingChassisContainer(context, housingDark, scale).apply {
            minimumWidth = dpToPx(258f)
            setPadding(dpToPx(12f), dpToPx(10f), dpToPx(12f), dpToPx(10f))
        }
        chassisContainer = container

        // 2. Top Header Row: Glowing Status Dot + "PRECISION FLOAT" + Tactile 3D Close Button
        val headerRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                bottomMargin = dpToPx(7f)
                leftMargin = dpToPx(2f)
                rightMargin = dpToPx(2f)
            }
        }

        val dotView = GlowingEmeraldDotView(context, scale, config.isLocked, isRacing).apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                marginEnd = dpToPx(4f)
            }
        }
        dotViewRef = dotView
        headerRow.addView(dotView)

        val headerTitle = TextView(context).apply {
            text = strings.floatingHeaderTitle
            textSize = 9.5f * scale
            letterSpacing = 0.08f
            typeface = fontBold
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        headerTitleView = headerTitle
        headerRow.addView(headerTitle)

        // Tactile 3D Mini Close Button (Hidden by default, toggled on widget tap)
        val closeButton = TactileCloseButtonView(context, housingDark, scale).apply {
            visibility = View.INVISIBLE
            setOnClickListener { view ->
                view.performChronosHaptic(HapticCue.SWITCH_OFF, config.isHapticEnabled)
                hide()
                onCloseCallback?.invoke()
            }
        }
        closeBtn = closeButton
        headerRow.addView(closeButton)

        container.addView(headerRow)

        // 3. Deep Sunken Recessed Digital LCD Screen + Fixed-Dimension Time Readout
        val screenView = FloatingRecessedScreenView(context, fontBold, isDark, scale).apply {
            setRacingTheme(isRacing)
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                gravity = Gravity.CENTER_HORIZONTAL
            }
        }
        recessedScreenView = screenView
        container.addView(screenView)

        // 4. Bottom Subline: 4-Way Move Arrows + "DRAG TO MOVE" (or LOCKED hint) and glowing "±1ms"
        val sublineRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                topMargin = dpToPx(7f)
                leftMargin = dpToPx(3f)
                rightMargin = dpToPx(3f)
            }
        }

        val moveIcon = MoveArrowsIconView(context, housingDark, scale).apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                marginEnd = dpToPx(5f)
            }
        }
        moveIconView = moveIcon
        sublineRow.addView(moveIcon)

        val dragLabel = TextView(context).apply {
            text = if (config.isLocked) strings.floatingLockedHint else strings.floatingDragToMove
            textSize = 8.5f * scale
            letterSpacing = 0.08f
            typeface = fontMedium
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        dragLabelView = dragLabel
        sublineRow.addView(dragLabel)

        val syncLabel = TextView(context).apply {
            text = "±1ms"
            textSize = 8.5f * scale
            typeface = fontBold
        }
        syncLabelView = syncLabel
        sublineRow.addView(syncLabel)

        container.addView(sublineRow)

        // Wrap inside FloatingShadowRootLayout with ample margin for cached diffuse drop shadow
        val rootLayout = FloatingShadowRootLayout(context, isDark, scale).apply {
            setPadding(dpToPx(18f), dpToPx(12f), dpToPx(18f), dpToPx(22f))
            alpha = config.transparency.coerceIn(0.35f, 1.0f)
            addView(container)
        }

        floatingView = rootLayout
        applyLabelThemeAndStrings(isDark)
        updateTime()
        Log.d(TAG, "Floating view created: ${config.name}")
    }

    private fun applyLabelThemeAndStrings(isDark: Boolean) {
        val strings = getAppStrings(config.languageCode)
        val isRacing = isCurrentThemeRacing()
        val housingDark = isDark && !isRacing
        dotViewRef?.setLocked(config.isLocked)
        dotViewRef?.setRacingTheme(isRacing)
        if (config.isLocked) {
            closeBtn?.visibility = View.INVISIBLE
            moveIconView?.visibility = View.GONE
        } else {
            moveIconView?.visibility = View.VISIBLE
        }

        headerTitleView?.apply {
            text = strings.floatingHeaderTitle
            if (housingDark) {
                setTextColor(Color.parseColor("#B0B6C2"))
                setShadowLayer(dpToPx(1.5f).toFloat(), 0f, dpToPx(1f).toFloat(), Color.argb(200, 0, 0, 0))
            } else {
                setTextColor(Color.parseColor("#334155"))
                setShadowLayer(0f, 0f, 0f, Color.TRANSPARENT)
            }
        }
        dragLabelView?.apply {
            text = if (config.isLocked) strings.floatingLockedHint else strings.floatingDragToMove
            if (config.isLocked) {
                setTextColor(if (housingDark) Color.parseColor("#FBBF24") else Color.parseColor("#D97706"))
                setShadowLayer(0f, 0f, 0f, Color.TRANSPARENT)
            } else if (housingDark) {
                setTextColor(Color.parseColor("#737986"))
                setShadowLayer(dpToPx(1f).toFloat(), 0f, dpToPx(1f).toFloat(), Color.argb(180, 0, 0, 0))
            } else {
                setTextColor(Color.parseColor("#334155"))
                setShadowLayer(0f, 0f, 0f, Color.TRANSPARENT)
            }
        }
        applySyncBadgeState(isDark)
    }

    private fun applySyncBadgeState(isDark: Boolean) {
        val strings = getAppStrings(config.languageCode)
        val ntpState = ntpSyncManager.syncState.value
        syncLabelView?.apply {
            when {
                !config.isNtpSyncEnabled -> {
                    text = strings.ntpStatusLocal
                    setTextColor(if (isDark) Color.parseColor("#737986") else Color.parseColor("#64748B"))
                    setShadowLayer(0f, 0f, 0f, Color.TRANSPARENT)
                }
                ntpState.status == NtpSyncStatus.SYNCING -> {
                    text = strings.ntpStatusSyncing
                    setTextColor(if (isDark) Color.parseColor("#FBBF24") else Color.parseColor("#D97706"))
                    setShadowLayer(0f, 0f, 0f, Color.TRANSPARENT)
                }
                ntpState.status == NtpSyncStatus.SYNCED || ntpState.hasCachedOffset -> {
                    text = "±${ntpState.accuracyMs}ms"
                    if (isCurrentThemeRacing()) {
                        setTextColor(Color.parseColor("#EF4444"))
                        setShadowLayer(0f, 0f, 0f, Color.TRANSPARENT)
                    } else if (isDark) {
                        setTextColor(Color.parseColor("#34D399"))
                        setShadowLayer(dpToPx(3f).toFloat(), 0f, 0f, Color.argb(120, 16, 185, 129))
                    } else {
                        setTextColor(Color.parseColor("#059669"))
                        setShadowLayer(0f, 0f, 0f, Color.TRANSPARENT)
                    }
                }
                else -> {
                    text = strings.ntpStatusLocal
                    setTextColor(if (isDark) Color.parseColor("#9CA3AF") else Color.parseColor("#64748B"))
                    setShadowLayer(0f, 0f, 0f, Color.TRANSPARENT)
                }
            }
        }
    }

    private fun getScreenBounds(): Pair<Int, Int> {
        val wm = windowManager
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && wm != null) {
            val bounds = wm.currentWindowMetrics.bounds
            bounds.width() to bounds.height()
        } else {
            val dm = context.resources.displayMetrics
            dm.widthPixels to dm.heightPixels
        }
    }

    private fun getViewDimensions(): Pair<Int, Int> {
        val view = floatingView ?: return dpToPx(294f) to dpToPx(136f)
        if (view.width > 0 && view.height > 0) {
            return view.width to view.height
        }
        view.measure(
            View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED),
            View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED)
        )
        val w = view.measuredWidth.takeIf { it > 0 } ?: dpToPx(294f)
        val h = view.measuredHeight.takeIf { it > 0 } ?: dpToPx(136f)
        return w to h
    }

    private fun getPositionBounds(): IntArray {
        val (screenW, screenH) = getScreenBounds()
        val (viewW, viewH) = getViewDimensions()
        val minX = -dpToPx(10f)
        val maxX = (screenW - viewW + dpToPx(10f)).coerceAtLeast(minX)
        val minY = -dpToPx(4f)
        val maxY = (screenH - viewH + dpToPx(10f)).coerceAtLeast(minY)
        return intArrayOf(minX, maxX, minY, maxY)
    }

    private fun clampPosition(x: Int, y: Int): Pair<Int, Int> {
        val bounds = getPositionBounds()
        return x.coerceIn(bounds[0], bounds[1]) to y.coerceIn(bounds[2], bounds[3])
    }

    private fun isLandscapeOrientation(): Boolean {
        return context.resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
    }

    private fun pulseLockFeedback() {
        val view = floatingView ?: return
        view.performChronosHaptic(HapticCue.SWITCH_ON, config.isHapticEnabled)
        chassisContainer?.let { container ->
            container.animate().cancel()
            container.animate()
                .scaleX(1.035f)
                .scaleY(1.035f)
                .alpha(0.78f)
                .setDuration(110L)
                .withEndAction {
                    container.animate()
                        .scaleX(1.0f)
                        .scaleY(1.0f)
                        .alpha(1.0f)
                        .setDuration(130L)
                        .start()
                }
                .start()
        }
    }

    private fun registerConfigCallbacks() {
        unregisterConfigCallbacks()
        val callbacks = object : ComponentCallbacks {
            override fun onConfigurationChanged(newConfig: Configuration) {
                if (!isShowing) return
                val view = floatingView ?: return
                val params = activeLayoutParams ?: return
                val wm = windowManager ?: return
                snapAnimator?.cancel()
                updateDisplay()
                val isLandscape = newConfig.orientation == Configuration.ORIENTATION_LANDSCAPE
                val desiredX = if (isLandscape && config.hasLandscapePosition) config.landscapeX else config.x
                val desiredY = if (isLandscape && config.hasLandscapePosition) config.landscapeY else config.y
                val (clampedX, clampedY) = clampPosition(desiredX, desiredY)
                if (clampedX != params.x || clampedY != params.y) {
                    params.x = clampedX
                    params.y = clampedY
                    targetX = clampedX
                    targetY = clampedY
                    config = if (isLandscape) {
                        config.copy(landscapeX = clampedX, landscapeY = clampedY, hasLandscapePosition = true)
                    } else {
                        config.copy(x = clampedX, y = clampedY)
                    }
                    if (view.isAttachedToWindow) {
                        runCatching { wm.updateViewLayout(view, params) }
                    }
                    onPositionChanged?.invoke(clampedX, clampedY, isLandscape)
                }
            }

            override fun onLowMemory() = Unit
        }
        componentCallbacks = callbacks
        context.applicationContext.registerComponentCallbacks(callbacks)
    }

    private fun unregisterConfigCallbacks() {
        componentCallbacks?.let { callbacks ->
            runCatching { context.applicationContext.unregisterComponentCallbacks(callbacks) }
        }
        componentCallbacks = null
    }

    private fun buildWindowFlags(): Int {
        var flags = WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
            WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED
        if (config.isLocked) {
            flags = flags or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
        }
        return flags
    }

    private fun applyWindowFlagsForLockState() {
        val view = floatingView ?: return
        val params = activeLayoutParams ?: return
        val wm = windowManager ?: return
        val newFlags = buildWindowFlags()
        if (params.flags != newFlags) {
            params.flags = newFlags
            if (view.isAttachedToWindow) {
                runCatching { wm.updateViewLayout(view, params) }
            }
        }
    }

    private fun addViewToWindow() {
        val layoutFlag = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        } else {
            @Suppress("DEPRECATION")
            WindowManager.LayoutParams.TYPE_PHONE
        }

        val isLandscape = isLandscapeOrientation()
        val rawX = if (isLandscape && config.hasLandscapePosition) config.landscapeX else config.x
        val rawY = if (isLandscape && config.hasLandscapePosition) config.landscapeY else config.y
        val (initialClampedX, initialClampedY) = clampPosition(rawX, rawY)
        if (initialClampedX != rawX || initialClampedY != rawY) {
            config = if (isLandscape) {
                config.copy(landscapeX = initialClampedX, landscapeY = initialClampedY, hasLandscapePosition = true)
            } else {
                config.copy(x = initialClampedX, y = initialClampedY)
            }
            onPositionChanged?.invoke(initialClampedX, initialClampedY, isLandscape)
        }

        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            layoutFlag,
            buildWindowFlags(),
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = initialClampedX
            y = initialClampedY
        }

        activeLayoutParams = params
        targetX = initialClampedX
        targetY = initialClampedY
        setupTouchListener(params)

        try {
            windowManager?.addView(floatingView, params)
            Log.d(TAG, "Clock view ${config.name} added to window at ($initialClampedX, $initialClampedY)")
        } catch (e: Exception) {
            Log.e(TAG, "Failed to add clock view ${config.name} to window", e)
            throw e
        }
    }

    private fun setupTouchListener(params: WindowManager.LayoutParams) {
        val touchSlop = ViewConfiguration.get(context).scaledTouchSlop.coerceAtLeast(6)
        val snapThreshold = dpToPx(14f, applyScale = false)

        floatingView?.setOnTouchListener { view, event ->
            try {
                when (event.actionMasked) {
                    MotionEvent.ACTION_DOWN -> {
                        snapAnimator?.cancel()
                        initialX = params.x
                        initialY = params.y
                        targetX = params.x
                        targetY = params.y
                        initialTouchX = event.rawX
                        initialTouchY = event.rawY
                        isDragging = false
                        touchDownTime = System.currentTimeMillis()
                        true
                    }
                    MotionEvent.ACTION_MOVE -> {
                        val dx = event.rawX - initialTouchX
                        val dy = event.rawY - initialTouchY

                        if (!isDragging && (abs(dx) > touchSlop || abs(dy) > touchSlop)) {
                            isDragging = true
                            view.performChronosHaptic(HapticCue.DRAG_START, config.isHapticEnabled)
                        }

                        if (isDragging) {
                            val (newX, newY) = clampPosition(initialX + dx.toInt(), initialY + dy.toInt())
                            if (newX != targetX || newY != targetY) {
                                targetX = newX
                                targetY = newY
                                if (!pendingPositionUpdate) {
                                    pendingPositionUpdate = true
                                    Choreographer.getInstance().postFrameCallback(frameCallback)
                                }
                            }
                        }
                        true
                    }
                    MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                        val duration = System.currentTimeMillis() - touchDownTime
                        val deltaX = abs(event.rawX - initialTouchX)
                        val deltaY = abs(event.rawY - initialTouchY)

                        if (isDragging) {
                            val bounds = getPositionBounds()
                            val minX = bounds[0]
                            val maxX = bounds[1]
                            val clampedY = targetY.coerceIn(bounds[2], bounds[3])
                            var finalX = targetX.coerceIn(minX, maxX)
                            val isLandscape = isLandscapeOrientation()
                            var snapped = false
                            if (config.isSnapToEdgeEnabled) {
                                finalX = if (abs(finalX - minX) <= abs(maxX - finalX)) minX else maxX
                                snapped = true
                            } else if (abs(finalX - minX) <= snapThreshold) {
                                finalX = minX
                                snapped = true
                            } else if (abs(finalX - maxX) <= snapThreshold) {
                                finalX = maxX
                                snapped = true
                            }
                            if (snapped) {
                                view.performChronosHaptic(HapticCue.SNAP_EDGE, config.isHapticEnabled)
                            }
                            val startX = params.x
                            targetX = finalX
                            targetY = clampedY
                            params.y = clampedY
                            if (config.isSnapToEdgeEnabled && startX != finalX && view.isAttachedToWindow) {
                                snapAnimator?.cancel()
                                snapAnimator = ValueAnimator.ofInt(startX, finalX).apply {
                                    setDuration(180L)
                                    interpolator = DecelerateInterpolator()
                                    addUpdateListener { anim ->
                                        if (isShowing && view.isAttachedToWindow) {
                                            params.x = anim.animatedValue as Int
                                            runCatching { windowManager?.updateViewLayout(view, params) }
                                        }
                                    }
                                    start()
                                }
                            } else if (params.x != finalX || params.y != clampedY) {
                                params.x = finalX
                                if (view.isAttachedToWindow) {
                                    runCatching { windowManager?.updateViewLayout(view, params) }
                                }
                            }
                            config = if (isLandscape) {
                                config.copy(landscapeX = finalX, landscapeY = clampedY, hasLandscapePosition = true)
                            } else {
                                config.copy(x = finalX, y = clampedY)
                            }
                            onPositionChanged?.invoke(finalX, clampedY, isLandscape)
                        } else if (event.actionMasked == MotionEvent.ACTION_UP &&
                            deltaX <= touchSlop && deltaY <= touchSlop && duration < 400
                        ) {
                            // Tap without dragging -> toggle close button visibility
                            view.performChronosHaptic(HapticCue.SUBTLE_TAP, config.isHapticEnabled)
                            closeBtn?.let { btn ->
                                btn.visibility = if (btn.visibility == View.VISIBLE) View.INVISIBLE else View.VISIBLE
                            }
                        }
                        isDragging = false
                        true
                    }
                    else -> false
                }
            } catch (e: Exception) {
                Log.e(TAG, "Error in touch listener for ${config.name}", e)
                false
            }
        }
    }

    fun hide() {
        if (!isShowing) return

        try {
            cleanup()
            Log.d(TAG, "FloatingClockView ${config.name} hidden successfully")
        } catch (e: Exception) {
            Log.e(TAG, "Error hiding floating view ${config.name}", e)
        }
    }

    private fun cleanup() {
        snapAnimator?.cancel()
        snapAnimator = null
        unregisterConfigCallbacks()
        stopTimeUpdate()
        if (pendingPositionUpdate) {
            Choreographer.getInstance().removeFrameCallback(frameCallback)
            pendingPositionUpdate = false
        }
        try {
            floatingView?.let { view ->
                if (view.isAttachedToWindow) {
                    windowManager?.removeViewImmediate(view)
                } else {
                    windowManager?.removeView(view)
                }
            }
        } catch (e: Exception) {
            Log.e(TAG, "Error removing view ${config.name}", e)
        }
        isShowing = false
        floatingView = null
        chassisContainer = null
        recessedScreenView = null
        dotViewRef = null
        closeBtn = null
        moveIconView = null
        headerTitleView = null
        dragLabelView = null
        syncLabelView = null
        activeLayoutParams = null
        windowManager = null
    }

    private fun startTimeUpdate() {
        stopTimeUpdate()

        handler = Handler(Looper.getMainLooper())
        timeRunnable = object : Runnable {
            override fun run() {
                try {
                    if (isShowing && recessedScreenView != null) {
                        val nextDelayMs = updateTime()
                        handler?.postDelayed(this, nextDelayMs)
                    }
                } catch (e: Exception) {
                    Log.e(TAG, "Error updating time for ${config.name}", e)
                }
            }
        }
        handler?.post(timeRunnable!!)
    }

    private fun stopTimeUpdate() {
        timeRunnable?.let { runnable ->
            handler?.removeCallbacks(runnable)
        }
        handler = null
        timeRunnable = null
    }

    private fun updateTime(): Long {
        val nowMs = ntpSyncManager.currentTimeMillis(config.isNtpSyncEnabled)
        val effectiveTzId = if (config.timezoneMode == "system") {
            TimeZone.getDefault().id
        } else {
            config.timeZoneId
        }
        val currentSecondEpoch = nowMs / 1000L

        if (currentSecondEpoch != lastFormattedSecondEpoch ||
            effectiveTzId != lastFormattedTzId ||
            config.is24HourFormat != lastFormatted24h
        ) {
            lastFormattedSecondEpoch = currentSecondEpoch
            lastFormattedTzId = effectiveTzId
            lastFormatted24h = config.is24HourFormat
            reusableCalendar.timeZone = TimeZone.getTimeZone(effectiveTzId)
            reusableCalendar.timeInMillis = nowMs

            val hour = if (config.is24HourFormat) {
                reusableCalendar.get(Calendar.HOUR_OF_DAY)
            } else {
                reusableCalendar.get(Calendar.HOUR).let { if (it == 0) 12 else it }
            }
            val minute = reusableCalendar.get(Calendar.MINUTE)
            val second = reusableCalendar.get(Calendar.SECOND)
            val hStr = if (hour < 10) "0$hour" else "$hour"
            val mStr = if (minute < 10) "0$minute" else "$minute"
            val sStr = if (second < 10) "0$second" else "$second"
            cachedHms = "$hStr:$mStr:$sStr"
            cachedAmPm = if (config.is24HourFormat) {
                ""
            } else if (reusableCalendar.get(Calendar.AM_PM) == Calendar.AM) {
                "AM"
            } else {
                "PM"
            }
        }

        val msIntoSec = (nowMs % 1000L).let { if (it < 0L) it + 1000L else it }
        return if (config.showCentiseconds) {
            val cs = (msIntoSec / 10L).toInt()
            if (cs != lastCentisecond || lastUpdateTime == 0L) {
                lastCentisecond = cs
                val msStr = if (cs < 10) "0$cs" else "$cs"
                recessedScreenView?.setTime(cachedHms, msStr, cachedAmPm, true)
            }
            lastUpdateTime = SystemClock.elapsedRealtime()
            HIGH_PRECISION_INTERVAL_MS
        } else {
            recessedScreenView?.setTime(cachedHms, "00", cachedAmPm, false)
            lastUpdateTime = SystemClock.elapsedRealtime()
            (1000L - msIntoSec).coerceIn(16L, 1000L)
        }
    }

    private fun updateDisplay() {
        val isDark = isCurrentThemeDark()
        val isRacing = isCurrentThemeRacing()
        val housingDark = isDark && !isRacing
        floatingView?.setDarkTheme(isDark)
        chassisContainer?.setDarkTheme(housingDark)
        recessedScreenView?.setDarkTheme(isDark)
        recessedScreenView?.setRacingTheme(isRacing)
        closeBtn?.setDarkTheme(housingDark)
        moveIconView?.setDarkTheme(housingDark)
        applyLabelThemeAndStrings(isDark)
        lastUpdateTime = 0L
        updateTime()
    }

    fun isCurrentlyShowing(): Boolean = isShowing
    fun getConfig(): ClockConfig = config
}
