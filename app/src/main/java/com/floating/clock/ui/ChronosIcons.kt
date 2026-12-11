package com.floating.clock.ui

import android.graphics.BlurMaskFilter
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.unit.dp

/**
 * Exact vector icons matched from Google Stitch SVG designs
 * with authentic hardware laser glow rendering
 */
@Composable
fun PowerIcon(
    tint: Color,
    modifier: Modifier = Modifier,
    isGlowing: Boolean = false,
    glowAlpha: Float = 1f
) {
    Canvas(modifier = modifier.size(44.dp)) {
        val strokeWidth = size.width * 0.092f
        val padding = size.width * 0.16f
        val arcSize = Size(size.width - 2 * padding, size.height - 2 * padding)

        if (isGlowing) {
            drawIntoCanvas { canvas ->
                val native = canvas.nativeCanvas

                val arcRect = android.graphics.RectF(
                    padding,
                    padding,
                    size.width - padding,
                    size.height - padding
                )

                // 1. Layer 1: Outer Cyan Laser Dispersion (drop-shadow: 0 0 16px rgba(0, 242, 254, 0.55))
                val cyanPaint = android.graphics.Paint().apply {
                    isAntiAlias = true
                    style = android.graphics.Paint.Style.STROKE
                    this.strokeWidth = strokeWidth * 2.8f
                    strokeCap = android.graphics.Paint.Cap.ROUND
                    color = android.graphics.Color.argb(
                        (0.55f * glowAlpha * 255).toInt().coerceIn(0, 255),
                        0,
                        242,
                        254
                    )
                    maskFilter = BlurMaskFilter(16.dp.toPx(), BlurMaskFilter.Blur.NORMAL)
                }
                native.drawArc(arcRect, -60f, 300f, false, cyanPaint)
                native.drawLine(
                    size.width / 2f,
                    padding * 0.35f,
                    size.width / 2f,
                    size.height * 0.48f,
                    cyanPaint
                )

                // 2. Layer 2: Emerald High-Energy Neon Bloom (drop-shadow: 0 0 8px rgba(16, 185, 129, 0.95))
                val emeraldPaint = android.graphics.Paint().apply {
                    isAntiAlias = true
                    style = android.graphics.Paint.Style.STROKE
                    this.strokeWidth = strokeWidth * 1.8f
                    strokeCap = android.graphics.Paint.Cap.ROUND
                    color = android.graphics.Color.argb(
                        (0.95f * glowAlpha * 255).toInt().coerceIn(0, 255),
                        16,
                        185,
                        129
                    )
                    maskFilter = BlurMaskFilter(8.dp.toPx(), BlurMaskFilter.Blur.NORMAL)
                }
                native.drawArc(arcRect, -60f, 300f, false, emeraldPaint)
                native.drawLine(
                    size.width / 2f,
                    padding * 0.35f,
                    size.width / 2f,
                    size.height * 0.48f,
                    emeraldPaint
                )

                // 3. Layer 3: Blazing Ultra-Mint Laser Core
                val corePaint = android.graphics.Paint().apply {
                    isAntiAlias = true
                    style = android.graphics.Paint.Style.STROKE
                    this.strokeWidth = strokeWidth * 1.05f
                    strokeCap = android.graphics.Paint.Cap.ROUND
                    color = android.graphics.Color.argb(255, 230, 255, 245)
                }
                native.drawArc(arcRect, -60f, 300f, false, corePaint)
                native.drawLine(
                    size.width / 2f,
                    padding * 0.35f,
                    size.width / 2f,
                    size.height * 0.48f,
                    corePaint
                )
            }
        } else {
            // Normal Standby Crisp Vector Stroke
            drawArc(
                color = tint,
                startAngle = -60f,
                sweepAngle = 300f,
                useCenter = false,
                topLeft = Offset(padding, padding),
                size = arcSize,
                style = Stroke(width = strokeWidth, cap = StrokeCap.Round)
            )

            drawLine(
                color = tint,
                start = Offset(size.width / 2f, padding * 0.35f),
                end = Offset(size.width / 2f, size.height * 0.48f),
                strokeWidth = strokeWidth,
                cap = StrokeCap.Round
            )
        }
    }
}

@Composable
fun MoonIcon(
    tint: Color,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier.size(16.dp)) {
        val w = size.width
        val h = size.height
        val path = Path().apply {
            moveTo(w * 0.85f, h * 0.15f)
            cubicTo(
                w * 0.45f, h * 0.2f,
                w * 0.2f, h * 0.5f,
                w * 0.3f, h * 0.85f
            )
            cubicTo(
                w * 0.65f, h * 0.95f,
                w * 0.9f, h * 0.7f,
                w * 0.95f, h * 0.55f
            )
            cubicTo(
                w * 0.8f, h * 0.58f,
                w * 0.65f, h * 0.52f,
                w * 0.6f, h * 0.38f
            )
            cubicTo(
                w * 0.58f, h * 0.25f,
                w * 0.7f, h * 0.18f,
                w * 0.85f, h * 0.15f
            )
            close()
        }
        drawPath(path = path, color = tint)
    }
}

@Composable
fun SunIcon(
    tint: Color,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier.size(16.dp)) {
        val center = Offset(size.width / 2f, size.height / 2f)
        val r = size.width * 0.26f
        drawCircle(color = tint, radius = r, center = center)

        val strokeWidth = size.width * 0.1f
        val rayInner = size.width * 0.36f
        val rayOuter = size.width * 0.48f

        for (i in 0 until 8) {
            val angle = Math.toRadians((i * 45).toDouble())
            val cos = Math.cos(angle).toFloat()
            val sin = Math.sin(angle).toFloat()
            drawLine(
                color = tint,
                start = Offset(center.x + rayInner * cos, center.y + rayInner * sin),
                end = Offset(center.x + rayOuter * cos, center.y + rayOuter * sin),
                strokeWidth = strokeWidth,
                cap = StrokeCap.Round
            )
        }
    }
}

@Composable
fun ThemeIcon(
    tint: Color,
    modifier: Modifier = Modifier
) {
    MoonIcon(tint = tint, modifier = modifier.size(22.dp))
}

@Composable
fun LanguageIcon(
    tint: Color,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier.size(22.dp)) {
        val strokeWidth = size.width * 0.08f
        val center = Offset(size.width / 2f, size.height / 2f)
        val radius = size.width * 0.42f

        // Outer globe circle
        drawCircle(
            color = tint,
            radius = radius,
            center = center,
            style = Stroke(width = strokeWidth)
        )

        // Horizontal equator line
        drawLine(
            color = tint,
            start = Offset(center.x - radius, center.y),
            end = Offset(center.x + radius, center.y),
            strokeWidth = strokeWidth
        )

        // Vertical central meridian oval
        drawOval(
            color = tint,
            topLeft = Offset(center.x - radius * 0.45f, center.y - radius),
            size = Size(radius * 0.9f, radius * 2f),
            style = Stroke(width = strokeWidth)
        )
    }
}

@Composable
fun TimezoneIcon(
    tint: Color,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier.size(22.dp)) {
        val strokeWidth = size.width * 0.08f
        val center = Offset(size.width / 2f, size.height / 2f)
        val radius = size.width * 0.42f

        // Clock face
        drawCircle(
            color = tint,
            radius = radius,
            center = center,
            style = Stroke(width = strokeWidth)
        )

        // Clock hands: hour hand (pointing at 3) and minute hand (pointing at 12)
        drawLine(
            color = tint,
            start = center,
            end = Offset(center.x, center.y - radius * 0.65f),
            strokeWidth = strokeWidth,
            cap = StrokeCap.Round
        )
        drawLine(
            color = tint,
            start = center,
            end = Offset(center.x + radius * 0.5f, center.y),
            strokeWidth = strokeWidth,
            cap = StrokeCap.Round
        )
    }
}

@Composable
fun HapticIcon(
    tint: Color,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier.size(22.dp)) {
        val strokeWidth = size.width * 0.085f
        val w = size.width
        val h = size.height

        // Central tactile device body
        drawRoundRect(
            color = tint,
            topLeft = Offset(w * 0.30f, h * 0.16f),
            size = Size(w * 0.40f, h * 0.68f),
            cornerRadius = androidx.compose.ui.geometry.CornerRadius(w * 0.10f, w * 0.10f),
            style = Stroke(width = strokeWidth)
        )

        // Left & right vibration pulse arcs
        val innerArcTop = h * 0.30f
        val innerArcHeight = h * 0.40f
        drawArc(
            color = tint,
            startAngle = 140f,
            sweepAngle = 80f,
            useCenter = false,
            topLeft = Offset(w * 0.12f, innerArcTop),
            size = Size(w * 0.16f, innerArcHeight),
            style = Stroke(width = strokeWidth, cap = StrokeCap.Round)
        )
        drawArc(
            color = tint,
            startAngle = -40f,
            sweepAngle = 80f,
            useCenter = false,
            topLeft = Offset(w * 0.72f, innerArcTop),
            size = Size(w * 0.16f, innerArcHeight),
            style = Stroke(width = strokeWidth, cap = StrokeCap.Round)
        )

        val outerArcTop = h * 0.22f
        val outerArcHeight = h * 0.56f
        drawArc(
            color = tint,
            startAngle = 145f,
            sweepAngle = 70f,
            useCenter = false,
            topLeft = Offset(w * 0.02f, outerArcTop),
            size = Size(w * 0.14f, outerArcHeight),
            style = Stroke(width = strokeWidth, cap = StrokeCap.Round)
        )
        drawArc(
            color = tint,
            startAngle = -35f,
            sweepAngle = 70f,
            useCenter = false,
            topLeft = Offset(w * 0.84f, outerArcTop),
            size = Size(w * 0.14f, outerArcHeight),
            style = Stroke(width = strokeWidth, cap = StrokeCap.Round)
        )
    }
}

@Composable
fun DisplayTuneIcon(
    tint: Color,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier.size(22.dp)) {
        val strokeWidth = size.width * 0.085f
        val w = size.width
        val h = size.height

        // Three horizontal hardware slider rails + circular fader knobs
        val y1 = h * 0.25f
        val y2 = h * 0.50f
        val y3 = h * 0.75f
        val knobR = w * 0.10f

        // Row 1
        drawLine(tint, Offset(w * 0.12f, y1), Offset(w * 0.30f, y1), strokeWidth, StrokeCap.Round)
        drawLine(tint, Offset(w * 0.50f, y1), Offset(w * 0.88f, y1), strokeWidth, StrokeCap.Round)
        drawCircle(tint, knobR, Offset(w * 0.40f, y1), style = Stroke(width = strokeWidth))

        // Row 2
        drawLine(tint, Offset(w * 0.12f, y2), Offset(w * 0.58f, y2), strokeWidth, StrokeCap.Round)
        drawLine(tint, Offset(w * 0.78f, y2), Offset(w * 0.88f, y2), strokeWidth, StrokeCap.Round)
        drawCircle(tint, knobR, Offset(w * 0.68f, y2), style = Stroke(width = strokeWidth))

        // Row 3
        drawLine(tint, Offset(w * 0.12f, y3), Offset(w * 0.24f, y3), strokeWidth, StrokeCap.Round)
        drawLine(tint, Offset(w * 0.44f, y3), Offset(w * 0.88f, y3), strokeWidth, StrokeCap.Round)
        drawCircle(tint, knobR, Offset(w * 0.34f, y3), style = Stroke(width = strokeWidth))
    }
}

@Composable
fun LockIcon(
    tint: Color,
    isLocked: Boolean = true,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier.size(18.dp)) {
        val strokeWidth = size.width * 0.095f
        val w = size.width
        val h = size.height

        // Padlock body
        drawRoundRect(
            color = tint,
            topLeft = Offset(w * 0.20f, h * 0.44f),
            size = Size(w * 0.60f, h * 0.44f),
            cornerRadius = androidx.compose.ui.geometry.CornerRadius(w * 0.10f, w * 0.10f),
            style = Stroke(width = strokeWidth)
        )

        // Padlock shackle
        val shackleTop = h * 0.14f
        val shackleBottom = h * 0.44f
        val leftX = w * 0.33f
        val rightX = w * 0.67f
        drawArc(
            color = tint,
            startAngle = 180f,
            sweepAngle = 180f,
            useCenter = false,
            topLeft = Offset(leftX, shackleTop),
            size = Size(rightX - leftX, (shackleBottom - shackleTop) * 1.35f),
            style = Stroke(width = strokeWidth, cap = StrokeCap.Round)
        )
        drawLine(tint, Offset(leftX, shackleTop + (shackleBottom - shackleTop) * 0.65f), Offset(leftX, shackleBottom), strokeWidth, StrokeCap.Round)
        if (isLocked) {
            drawLine(tint, Offset(rightX, shackleTop + (shackleBottom - shackleTop) * 0.65f), Offset(rightX, shackleBottom), strokeWidth, StrokeCap.Round)
        }

        // Keyhole dot
        drawCircle(tint, radius = w * 0.06f, center = Offset(w * 0.50f, h * 0.66f))
    }
}

@Composable
fun NotificationBellIcon(
    tint: Color,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier.size(22.dp)) {
        val strokeWidth = size.width * 0.085f
        val w = size.width
        val h = size.height

        // Bell dome + flared rim
        val bellPath = Path().apply {
            moveTo(w * 0.24f, h * 0.64f)
            lineTo(w * 0.24f, h * 0.44f)
            cubicTo(
                w * 0.24f, h * 0.22f,
                w * 0.36f, h * 0.14f,
                w * 0.50f, h * 0.14f
            )
            cubicTo(
                w * 0.64f, h * 0.14f,
                w * 0.76f, h * 0.22f,
                w * 0.76f, h * 0.44f
            )
            lineTo(w * 0.76f, h * 0.64f)
            lineTo(w * 0.84f, h * 0.72f)
            lineTo(w * 0.16f, h * 0.72f)
            close()
        }
        drawPath(
            path = bellPath,
            color = tint,
            style = Stroke(width = strokeWidth, cap = StrokeCap.Round, join = androidx.compose.ui.graphics.StrokeJoin.Round)
        )

        // Clapper arc at bottom
        drawArc(
            color = tint,
            startAngle = 0f,
            sweepAngle = 180f,
            useCenter = false,
            topLeft = Offset(w * 0.40f, h * 0.74f),
            size = Size(w * 0.20f, h * 0.14f),
            style = Stroke(width = strokeWidth, cap = StrokeCap.Round)
        )
    }
}

@Composable
fun SettingsGearIcon(
    tint: Color,
    modifier: Modifier = Modifier
) {
    val gearOuterPath = androidx.compose.runtime.remember {
        androidx.core.graphics.PathParser.createPathFromPathData(
            "M19.4 15a1.65 1.65 0 0 0 .33 1.82l.06.06a2 2 0 0 1 0 2.83 2 2 0 0 1-2.83 0l-.06-.06a1.65 1.65 0 0 0-1.82-.33 1.65 1.65 0 0 0-1 1.51V21a2 2 0 0 1-2 2 2 2 0 0 1-2-2v-.09A1.65 1.65 0 0 0 9 19.4a1.65 1.65 0 0 0-1.82.33l-.06.06a2 2 0 0 1-2.83 0 2 2 0 0 1 0-2.83l.06-.06a1.65 1.65 0 0 0 .33-1.82 1.65 1.65 0 0 0-1.51-1H3a2 2 0 0 1-2-2 2 2 0 0 1 2-2h.09A1.65 1.65 0 0 0 4.6 9a1.65 1.65 0 0 0-.33-1.82l-.06-.06a2 2 0 0 1 0-2.83 2 2 0 0 1 2.83 0l.06.06a1.65 1.65 0 0 0 1.82.33H9a1.65 1.65 0 0 0 1-1.51V3a2 2 0 0 1 2-2 2 2 0 0 1 2 2v.09a1.65 1.65 0 0 0 1 1.51 1.65 1.65 0 0 0 1.82-.33l.06-.06a2 2 0 0 1 2.83 0 2 2 0 0 1 0 2.83l-.06.06a1.65 1.65 0 0 0-.33 1.82V9a1.65 1.65 0 0 0 1.51 1H21a2 2 0 0 1 2 2 2 2 0 0 1-2 2h-.09a1.65 1.65 0 0 0-1.51 1z"
        )
    }
    Canvas(modifier = modifier.size(16.dp)) {
        val scaleX = size.width / 24f
        val scaleY = size.height / 24f
        drawIntoCanvas { canvas ->
            val native = canvas.nativeCanvas
            native.save()
            native.scale(scaleX, scaleY)
            val paint = android.graphics.Paint().apply {
                isAntiAlias = true
                style = android.graphics.Paint.Style.STROKE
                strokeWidth = 2f
                strokeCap = android.graphics.Paint.Cap.ROUND
                strokeJoin = android.graphics.Paint.Join.ROUND
                color = android.graphics.Color.argb(
                    (tint.alpha * 255).toInt(),
                    (tint.red * 255).toInt(),
                    (tint.green * 255).toInt(),
                    (tint.blue * 255).toInt()
                )
            }
            native.drawCircle(12f, 12f, 3f, paint)
            native.drawPath(gearOuterPath, paint)
            native.restore()
        }
    }
}

/**
 * Hollow outline warning triangle with amber neon glow from Stitch Screen 3 (line 287)
 */
@Composable
fun WarningTriangleIcon(
    tint: Color,
    modifier: Modifier = Modifier
) {
    val trianglePath = androidx.compose.runtime.remember {
        androidx.core.graphics.PathParser.createPathFromPathData(
            "M10.29 3.86L1.82 18a2 2 0 0 0 1.71 3h16.94a2 2 0 0 0 1.71-3L13.71 3.86a2 2 0 0 0-3.42 0z"
        )
    }
    Canvas(modifier = modifier.size(20.dp)) {
        val scaleX = size.width / 24f
        val scaleY = size.height / 24f
        drawIntoCanvas { canvas ->
            val native = canvas.nativeCanvas
            native.save()
            native.scale(scaleX, scaleY)

            // Soft amber glow (drop-shadow-[0_0_6px_rgba(245,158,11,0.6)])
            val glowPaint = android.graphics.Paint().apply {
                isAntiAlias = true
                style = android.graphics.Paint.Style.STROKE
                strokeWidth = 2.6f
                strokeCap = android.graphics.Paint.Cap.ROUND
                strokeJoin = android.graphics.Paint.Join.ROUND
                color = android.graphics.Color.argb(150, 245, 158, 11)
                maskFilter = BlurMaskFilter(5f, BlurMaskFilter.Blur.NORMAL)
            }
            native.drawPath(trianglePath, glowPaint)
            native.drawLine(12f, 9f, 12f, 13f, glowPaint)
            native.drawPoint(12f, 17f, glowPaint)

            // Crisp foreground stroke
            val strokePaint = android.graphics.Paint().apply {
                isAntiAlias = true
                style = android.graphics.Paint.Style.STROKE
                strokeWidth = 2f
                strokeCap = android.graphics.Paint.Cap.ROUND
                strokeJoin = android.graphics.Paint.Join.ROUND
                color = android.graphics.Color.argb(
                    (tint.alpha * 255).toInt(),
                    (tint.red * 255).toInt(),
                    (tint.green * 255).toInt(),
                    (tint.blue * 255).toInt()
                )
            }
            native.drawPath(trianglePath, strokePaint)
            native.drawLine(12f, 9f, 12f, 13f, strokePaint)
            native.drawLine(12f, 17f, 12.02f, 17f, strokePaint)
            native.restore()
        }
    }
}

/**
 * Glowing Amber Shield Alert Icon for BottomSheet Modal from Stitch Screen 3 (line 369)
 */
@Composable
fun ShieldAlertIcon(
    tint: Color,
    modifier: Modifier = Modifier
) {
    val shieldPath = androidx.compose.runtime.remember {
        androidx.core.graphics.PathParser.createPathFromPathData(
            "M12 22s8-4 8-10V5l-8-3-8 3v7c0 6 8 10 8 10z"
        )
    }
    Canvas(modifier = modifier.size(32.dp)) {
        val scaleX = size.width / 24f
        val scaleY = size.height / 24f
        drawIntoCanvas { canvas ->
            val native = canvas.nativeCanvas
            native.save()
            native.scale(scaleX, scaleY)

            // Amber drop-shadow-[0_0_8px_rgba(245,158,11,0.5)]
            val glowPaint = android.graphics.Paint().apply {
                isAntiAlias = true
                style = android.graphics.Paint.Style.STROKE
                strokeWidth = 2.6f
                strokeCap = android.graphics.Paint.Cap.ROUND
                strokeJoin = android.graphics.Paint.Join.ROUND
                color = android.graphics.Color.argb(140, 245, 158, 11)
                maskFilter = BlurMaskFilter(6f, BlurMaskFilter.Blur.NORMAL)
            }
            native.drawPath(shieldPath, glowPaint)
            native.drawLine(12f, 8f, 12f, 12f, glowPaint)
            native.drawLine(12f, 16f, 12.02f, 16f, glowPaint)

            val strokePaint = android.graphics.Paint().apply {
                isAntiAlias = true
                style = android.graphics.Paint.Style.STROKE
                strokeWidth = 2f
                strokeCap = android.graphics.Paint.Cap.ROUND
                strokeJoin = android.graphics.Paint.Join.ROUND
                color = android.graphics.Color.argb(
                    (tint.alpha * 255).toInt(),
                    (tint.red * 255).toInt(),
                    (tint.green * 255).toInt(),
                    (tint.blue * 255).toInt()
                )
            }
            native.drawPath(shieldPath, strokePaint)
            native.drawLine(12f, 8f, 12f, 12f, strokePaint)
            native.drawLine(12f, 16f, 12.02f, 16f, strokePaint)
            native.restore()
        }
    }
}

/**
 * Display Monitor Icon for BottomSheet Toggle Preview Box from Stitch Screen 3 (line 386)
 */
@Composable
fun DisplayMonitorIcon(
    tint: Color,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier.size(16.dp)) {
        val scaleX = size.width / 24f
        val scaleY = size.height / 24f
        drawIntoCanvas { canvas ->
            val native = canvas.nativeCanvas
            native.save()
            native.scale(scaleX, scaleY)
            val paint = android.graphics.Paint().apply {
                isAntiAlias = true
                style = android.graphics.Paint.Style.STROKE
                strokeWidth = 2f
                strokeCap = android.graphics.Paint.Cap.ROUND
                strokeJoin = android.graphics.Paint.Join.ROUND
                color = android.graphics.Color.argb(
                    (tint.alpha * 255).toInt(),
                    (tint.red * 255).toInt(),
                    (tint.green * 255).toInt(),
                    (tint.blue * 255).toInt()
                )
            }
            val rect = android.graphics.RectF(2f, 3f, 22f, 17f)
            native.drawRoundRect(rect, 2f, 2f, paint)
            native.drawLine(8f, 21f, 16f, 21f, paint)
            native.drawLine(12f, 17f, 12f, 21f, paint)
            native.restore()
        }
    }
}

@Composable
fun WidgetGridIcon(
    tint: Color,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier.size(22.dp)) {
        val strokeWidth = size.width * 0.085f
        val w = size.width
        val h = size.height

        val gap = w * 0.12f
        val boxW = (w - gap - strokeWidth * 2) / 2f
        val boxH = (h - gap - strokeWidth * 2) / 2f

        // Top-Left
        drawRoundRect(
            color = tint,
            topLeft = Offset(strokeWidth / 2f, strokeWidth / 2f),
            size = Size(boxW, boxH),
            cornerRadius = androidx.compose.ui.geometry.CornerRadius(boxW * 0.25f, boxW * 0.25f),
            style = Stroke(width = strokeWidth)
        )

        // Top-Right
        drawRoundRect(
            color = tint,
            topLeft = Offset(strokeWidth / 2f + boxW + gap, strokeWidth / 2f),
            size = Size(boxW, boxH),
            cornerRadius = androidx.compose.ui.geometry.CornerRadius(boxW * 0.25f, boxW * 0.25f),
            style = Stroke(width = strokeWidth)
        )

        // Bottom-Left
        drawRoundRect(
            color = tint,
            topLeft = Offset(strokeWidth / 2f, strokeWidth / 2f + boxH + gap),
            size = Size(boxW, boxH),
            cornerRadius = androidx.compose.ui.geometry.CornerRadius(boxW * 0.25f, boxW * 0.25f),
            style = Stroke(width = strokeWidth)
        )

        // Bottom-Right
        drawRoundRect(
            color = tint,
            topLeft = Offset(strokeWidth / 2f + boxW + gap, strokeWidth / 2f + boxH + gap),
            size = Size(boxW, boxH),
            cornerRadius = androidx.compose.ui.geometry.CornerRadius(boxW * 0.25f, boxW * 0.25f),
            style = Stroke(width = strokeWidth)
        )
    }
}


