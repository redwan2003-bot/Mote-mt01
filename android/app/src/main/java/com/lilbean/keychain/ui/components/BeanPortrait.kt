package com.lilbean.keychain.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.lilbean.keychain.core.model.BeanMood
import com.lilbean.keychain.core.model.ConnectionState
import com.lilbean.keychain.ui.theme.LilBeanColors
import kotlin.math.sin

/**
 * Original Canvas Bean portrait:
 * - Cute bean silhouette
 * - Two expressive eyes (animated blink / mood / sleepy / reconnecting)
 * - ONE small blush mark (#F6B397)
 */
@Composable
fun BeanPortrait(
    connectionState: ConnectionState,
    mood: BeanMood,
    reducedMotion: Boolean,
    modifier: Modifier = Modifier,
    size: Dp = 156.dp,
    isBouncing: Boolean = false,
) {
    val transition = rememberInfiniteTransition(label = "bean_anim")
    val animPhase by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 3600, easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "bean_phase",
    )

    val bounceOffsetY = if (!reducedMotion && (isBouncing || connectionState == ConnectionState.CONNECTED)) {
        val amp = if (isBouncing) 7f else 3f
        (sin(animPhase * Math.PI * 2.0) * amp).toFloat()
    } else {
        0f
    }

    val isBlinking = !reducedMotion &&
        connectionState != ConnectionState.DISCONNECTED &&
        animPhase in 0.86f..0.92f

    val eyeLookShiftX = if (!reducedMotion && connectionState == ConnectionState.RECONNECTING) {
        (sin(animPhase * Math.PI * 4.0) * 4f).toFloat()
    } else {
        0f
    }

    val accessibilityLabel = when (connectionState) {
        ConnectionState.CONNECTED -> "Lil Bean portrait, connected, ${mood.label} expression"
        ConnectionState.RECONNECTING -> "Lil Bean portrait, reconnecting, looking around"
        ConnectionState.DISCONNECTED -> "Lil Bean portrait, disconnected, sleepy expression"
    }

    Canvas(
        modifier = modifier
            .size(size)
            .semantics { contentDescription = accessibilityLabel },
    ) {
        val w = this.size.width
        val h = this.size.height

        // Subtle shadow at base
        drawOval(
            color = LilBeanColors.OutlineSoft.copy(alpha = 0.45f),
            topLeft = Offset(w * 0.24f, h * 0.85f),
            size = Size(w * 0.52f, h * 0.08f),
        )

        translate(top = bounceOffsetY) {
            val beanFill = when (connectionState) {
                ConnectionState.CONNECTED -> LilBeanColors.Sage
                ConnectionState.RECONNECTING -> LilBeanColors.SageSoft
                ConnectionState.DISCONNECTED -> LilBeanColors.PeachSoft
            }

            // Cute organic bean silhouette path
            val beanPath = Path().apply {
                moveTo(w * 0.52f, h * 0.14f)
                cubicTo(
                    w * 0.76f, h * 0.14f,
                    w * 0.86f, h * 0.32f,
                    w * 0.83f, h * 0.55f,
                )
                cubicTo(
                    w * 0.80f, h * 0.78f,
                    w * 0.65f, h * 0.86f,
                    w * 0.48f, h * 0.85f,
                )
                cubicTo(
                    w * 0.30f, h * 0.84f,
                    w * 0.18f, h * 0.72f,
                    w * 0.19f, h * 0.54f,
                )
                cubicTo(
                    w * 0.20f, h * 0.38f,
                    w * 0.31f, h * 0.14f,
                    w * 0.52f, h * 0.14f,
                )
                close()
            }

            drawPath(path = beanPath, color = beanFill)
            drawPath(
                path = beanPath,
                color = LilBeanColors.Cocoa,
                style = Stroke(width = w * 0.032f, cap = StrokeCap.Round),
            )

            val leftEyeCenter = Offset(w * 0.40f + eyeLookShiftX, h * 0.48f)
            val rightEyeCenter = Offset(w * 0.61f + eyeLookShiftX, h * 0.48f)
            val eyeRadiusX = w * 0.040f
            val eyeRadiusY = h * 0.052f

            // ONE small blush mark (#F6B397)
            drawOval(
                color = LilBeanColors.Peach,
                topLeft = Offset(w * 0.63f, h * 0.555f),
                size = Size(w * 0.105f, h * 0.062f),
            )

            // Two expressive eyes
            when {
                connectionState == ConnectionState.DISCONNECTED || mood == BeanMood.SLEEPY -> {
                    // Sleepy closed-lid curved eyes
                    listOf(leftEyeCenter, rightEyeCenter).forEach { c ->
                        val lid = Path().apply {
                            moveTo(c.x - eyeRadiusX * 1.1f, c.y)
                            quadraticBezierTo(c.x, c.y + eyeRadiusY * 0.7f, c.x + eyeRadiusX * 1.1f, c.y)
                        }
                        drawPath(
                            path = lid,
                            color = LilBeanColors.Cocoa,
                            style = Stroke(width = w * 0.028f, cap = StrokeCap.Round),
                        )
                    }
                }
                isBlinking -> {
                    listOf(leftEyeCenter, rightEyeCenter).forEach { c ->
                        drawLine(
                            color = LilBeanColors.Cocoa,
                            start = Offset(c.x - eyeRadiusX * 1.1f, c.y),
                            end = Offset(c.x + eyeRadiusX * 1.1f, c.y),
                            strokeWidth = w * 0.028f,
                            cap = StrokeCap.Round,
                        )
                    }
                }
                mood == BeanMood.HAPPY || mood == BeanMood.EXCITED || mood == BeanMood.LOVE -> {
                    // Happy upturned arcs
                    listOf(leftEyeCenter, rightEyeCenter).forEach { c ->
                        val arc = Path().apply {
                            moveTo(c.x - eyeRadiusX * 1.1f, c.y + eyeRadiusY * 0.2f)
                            quadraticBezierTo(c.x, c.y - eyeRadiusY * 1.1f, c.x + eyeRadiusX * 1.1f, c.y + eyeRadiusY * 0.2f)
                        }
                        drawPath(
                            path = arc,
                            color = LilBeanColors.Cocoa,
                            style = Stroke(width = w * 0.028f, cap = StrokeCap.Round),
                        )
                    }
                }
                else -> {
                    // Bright expressive bean eyes with tiny catchlights
                    listOf(leftEyeCenter, rightEyeCenter).forEach { c ->
                        drawRoundRect(
                            color = LilBeanColors.Cocoa,
                            topLeft = Offset(c.x - eyeRadiusX, c.y - eyeRadiusY),
                            size = Size(eyeRadiusX * 2f, eyeRadiusY * 2f),
                            cornerRadius = CornerRadius(eyeRadiusX, eyeRadiusX),
                        )
                        drawCircle(
                            color = LilBeanColors.Cream,
                            radius = eyeRadiusX * 0.34f,
                            center = Offset(c.x - eyeRadiusX * 0.28f, c.y - eyeRadiusY * 0.35f),
                        )
                    }
                }
            }
        }
    }
}
