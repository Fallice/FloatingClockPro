package com.floating.clock.ui

import android.graphics.BlurMaskFilter
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * True Skeuomorphic / Neumorphic Dual-Directional Shadow & Specular Lighting
 */
fun Modifier.neumorphicCircularShadow(
    elevation: Dp = 12.dp,
    shadowColor: Color = Color.Black.copy(alpha = 0.90f),
    highlightColor: Color = Color.White.copy(alpha = 0.08f),
    contactShadowColor: Color = Color.Black.copy(alpha = 0.95f),
    offsetX: Dp = 6.dp,
    offsetY: Dp = 8.dp,
    blurRadius: Dp = 16.dp,
    highlightBlur: Dp = 12.dp
): Modifier = this.drawBehind {
    val radius = size.minDimension / 2f
    val center = Offset(size.width / 2f, size.height / 2f)

    drawIntoCanvas { canvas ->
        val native = canvas.nativeCanvas

        // 1. Bottom-Right Heavy Drop Shadow (Cast Shadow)
        val shadowPaint = android.graphics.Paint().apply {
            isAntiAlias = true
            color = shadowColor.toArgb()
            maskFilter = BlurMaskFilter(blurRadius.toPx(), BlurMaskFilter.Blur.NORMAL)
        }
        native.drawCircle(
            center.x + offsetX.toPx(),
            center.y + offsetY.toPx(),
            radius,
            shadowPaint
        )

        // 2. Bottom-Right Sharp Contact Shadow
        val contactPaint = android.graphics.Paint().apply {
            isAntiAlias = true
            color = contactShadowColor.toArgb()
            maskFilter = BlurMaskFilter(4.dp.toPx(), BlurMaskFilter.Blur.NORMAL)
        }
        native.drawCircle(
            center.x + (offsetX.toPx() * 0.4f),
            center.y + (offsetY.toPx() * 0.4f),
            radius,
            contactPaint
        )

        // 3. Top-Left Specular Ambient Glow (Light Source Highlight)
        val highlightPaint = android.graphics.Paint().apply {
            isAntiAlias = true
            color = highlightColor.toArgb()
            maskFilter = BlurMaskFilter(highlightBlur.toPx(), BlurMaskFilter.Blur.NORMAL)
        }
        native.drawCircle(
            center.x - (offsetX.toPx() * 0.8f),
            center.y - (offsetY.toPx() * 0.8f),
            radius,
            highlightPaint
        )
    }
}

/**
 * True Skeuomorphic Rounded Rect Shadow for Cards & Panels
 */
fun Modifier.neumorphicRectShadow(
    cornerRadius: Dp = 20.dp,
    shadowColor: Color = Color.Black.copy(alpha = 0.92f),
    highlightColor: Color = Color.White.copy(alpha = 0.06f),
    contactShadowColor: Color = Color.Black.copy(alpha = 0.85f),
    offsetY: Dp = 14.dp,
    blurRadius: Dp = 24.dp
): Modifier = this.drawBehind {
    val crPx = cornerRadius.toPx()

    drawIntoCanvas { canvas ->
        val native = canvas.nativeCanvas

        // 1. Diffuse Ambient Floor Shadow
        val diffusePaint = android.graphics.Paint().apply {
            isAntiAlias = true
            color = shadowColor.toArgb()
            maskFilter = BlurMaskFilter(blurRadius.toPx(), BlurMaskFilter.Blur.NORMAL)
        }
        native.drawRoundRect(
            0f,
            offsetY.toPx(),
            size.width,
            size.height + offsetY.toPx(),
            crPx,
            crPx,
            diffusePaint
        )

        // 2. Tighter Soft Shadow
        val softPaint = android.graphics.Paint().apply {
            isAntiAlias = true
            color = contactShadowColor.toArgb()
            maskFilter = BlurMaskFilter(10.dp.toPx(), BlurMaskFilter.Blur.NORMAL)
        }
        native.drawRoundRect(
            0f,
            (offsetY.toPx() * 0.4f),
            size.width,
            size.height + (offsetY.toPx() * 0.4f),
            crPx,
            crPx,
            softPaint
        )

        // 3. Top Specular Ambient Wash
        val highlightPaint = android.graphics.Paint().apply {
            isAntiAlias = true
            color = highlightColor.toArgb()
            maskFilter = BlurMaskFilter(8.dp.toPx(), BlurMaskFilter.Blur.NORMAL)
        }
        native.drawRoundRect(
            0f,
            -2.dp.toPx(),
            size.width,
            size.height - 2.dp.toPx(),
            crPx,
            crPx,
            highlightPaint
        )
    }
}

