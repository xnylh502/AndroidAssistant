package com.linbo.androidassistant.ui.theme

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate

/**
 * 动态极光背景 — 液态玻璃美学
 * 缓慢流动的光晕 blob，深邃暗色底 + 低饱和蓝紫/靛蓝/青色光晕
 */
@Composable
fun AuroraBackground(
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit = {},
) {
    val transition = rememberInfiniteTransition(label = "aurora")

    /* Blob 1 — 靛蓝紫，左上区域缓慢漂移 */
    val blob1X by transition.animateFloat(
        initialValue = 0.15f, targetValue = 0.45f,
        animationSpec = infiniteRepeatable(
            animation = tween(18_000, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse,
        ), label = "b1x",
    )
    val blob1Y by transition.animateFloat(
        initialValue = 0.10f, targetValue = 0.35f,
        animationSpec = infiniteRepeatable(
            animation = tween(22_000, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse,
        ), label = "b1y",
    )
    val blob1Scale by transition.animateFloat(
        initialValue = 0.85f, targetValue = 1.25f,
        animationSpec = infiniteRepeatable(
            animation = tween(12_000, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse,
        ), label = "b1s",
    )
    val blob1Alpha by transition.animateFloat(
        initialValue = 0.35f, targetValue = 0.55f,
        animationSpec = infiniteRepeatable(
            animation = tween(8_000, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse,
        ), label = "b1a",
    )

    /* Blob 2 — 霓虹青，右下区域漂移 */
    val blob2X by transition.animateFloat(
        initialValue = 0.65f, targetValue = 0.35f,
        animationSpec = infiniteRepeatable(
            animation = tween(20_000, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse,
        ), label = "b2x",
    )
    val blob2Y by transition.animateFloat(
        initialValue = 0.60f, targetValue = 0.85f,
        animationSpec = infiniteRepeatable(
            animation = tween(16_000, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse,
        ), label = "b2y",
    )
    val blob2Scale by transition.animateFloat(
        initialValue = 0.90f, targetValue = 1.30f,
        animationSpec = infiniteRepeatable(
            animation = tween(14_000, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse,
        ), label = "b2s",
    )
    val blob2Alpha by transition.animateFloat(
        initialValue = 0.25f, targetValue = 0.45f,
        animationSpec = infiniteRepeatable(
            animation = tween(10_000, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse,
        ), label = "b2a",
    )

    /* Blob 3 — 柔紫粉，中心偏右缓慢脉动 */
    val blob3X by transition.animateFloat(
        initialValue = 0.75f, targetValue = 0.55f,
        animationSpec = infiniteRepeatable(
            animation = tween(24_000, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse,
        ), label = "b3x",
    )
    val blob3Y by transition.animateFloat(
        initialValue = 0.25f, targetValue = 0.45f,
        animationSpec = infiniteRepeatable(
            animation = tween(19_000, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse,
        ), label = "b3y",
    )
    val blob3Scale by transition.animateFloat(
        initialValue = 0.70f, targetValue = 1.15f,
        animationSpec = infiniteRepeatable(
            animation = tween(15_000, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse,
        ), label = "b3s",
    )
    val blob3Alpha by transition.animateFloat(
        initialValue = 0.20f, targetValue = 0.40f,
        animationSpec = infiniteRepeatable(
            animation = tween(11_000, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse,
        ), label = "b3a",
    )

    /* Blob 4 — 边缘幽蓝光带 */
    val blob4X by transition.animateFloat(
        initialValue = 0.50f, targetValue = 0.70f,
        animationSpec = infiniteRepeatable(
            animation = tween(26_000, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse,
        ), label = "b4x",
    )
    val blob4Y by transition.animateFloat(
        initialValue = 0.90f, targetValue = 0.70f,
        animationSpec = infiniteRepeatable(
            animation = tween(21_000, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse,
        ), label = "b4y",
    )
    val blob4Scale by transition.animateFloat(
        initialValue = 1.0f, targetValue = 1.4f,
        animationSpec = infiniteRepeatable(
            animation = tween(17_000, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse,
        ), label = "b4s",
    )
    val blob4Alpha by transition.animateFloat(
        initialValue = 0.15f, targetValue = 0.30f,
        animationSpec = infiniteRepeatable(
            animation = tween(13_000, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse,
        ), label = "b4a",
    )

    Box(modifier = modifier.fillMaxSize()) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            /* 深邃底色 */
            drawRect(color = AppDarkBackground)

            /* Blob 1 — 靛蓝紫 */
            drawAuroraBlob(
                center = Offset(size.width * blob1X, size.height * blob1Y),
                radius = size.minDimension * 0.55f * blob1Scale,
                alpha = blob1Alpha,
                colorInner = Color(0xFF4F46E5),
                colorOuter = Color(0xFF6366F1),
            )

            /* Blob 2 — 霓虹青 */
            drawAuroraBlob(
                center = Offset(size.width * blob2X, size.height * blob2Y),
                radius = size.minDimension * 0.50f * blob2Scale,
                alpha = blob2Alpha,
                colorInner = Color(0xFF06B6D4),
                colorOuter = Color(0xFF22D3EE),
            )

            /* Blob 3 — 柔紫粉 */
            drawAuroraBlob(
                center = Offset(size.width * blob3X, size.height * blob3Y),
                radius = size.minDimension * 0.45f * blob3Scale,
                alpha = blob3Alpha,
                colorInner = Color(0xFF7C3AED),
                colorOuter = Color(0xFFA78BFA),
            )

            /* Blob 4 — 边缘幽蓝 */
            drawAuroraBlob(
                center = Offset(size.width * blob4X, size.height * blob4Y),
                radius = size.minDimension * 0.60f * blob4Scale,
                alpha = blob4Alpha,
                colorInner = Color(0xFF1E3A8A),
                colorOuter = Color(0xFF3B82F6),
            )
        }
        content()
    }
}

private fun DrawScope.drawAuroraBlob(
    center: Offset,
    radius: Float,
    alpha: Float,
    colorInner: Color,
    colorOuter: Color,
) {
    val brush = Brush.radialGradient(
        colors = listOf(
            colorInner.copy(alpha = alpha),
            colorInner.copy(alpha = alpha * 0.5f),
            colorOuter.copy(alpha = alpha * 0.2f),
            Color.Transparent,
        ),
        center = center,
        radius = radius,
    )
    drawCircle(
        brush = brush,
        radius = radius,
        center = center,
    )
}
