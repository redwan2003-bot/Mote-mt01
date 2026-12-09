package com.lilbean.keychain.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.lilbean.keychain.ui.theme.LilBeanColors
import kotlinx.coroutines.delay
import kotlin.math.PI
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * 30x26 Mathematically Mirror-Symmetric Pixel Lil Bean Mascot Grid.
 * Visually verified via pixel_bean_loading_preview.png.
 */
private val PIXEL_LIL_BEAN_GRID = listOf(
    "......................RR.RR...",
    "............MMM......RRRRRRR..",
    "...........M...M.....RGRRRRR..",
    "............MWM.......RRRRR...",
    ".......................RRR....",
    ".......WWWWWWWWWWWWW....R.....",
    ".....WWBBBBBBBBBBBBBWW........",
    "...WWBBHHHHHBBBBBBBBBBWW......",
    "..WBBHHHBBBBBBBBBBBBBBBBW.....",
    ".WBBHHBBBBBBBBBBBBBBBBBBBW....",
    ".WBBHBBBBBBBBBBBBBBBBBBBBW....",
    "WBBBBBBBBBBBBBBBBBBBBBBBBBW...",
    "WBBBB.WWW.BBBBBBB.WWW.BBBBW...",
    "WBBB.WWGGW.BBBBB.WWGGW.BBBW...",
    "WBBB.WWWWW.BBBBB.WWWWW.BBBW...",
    "WBBB.WWWWW.BBBBB.WWWWW.BBBW...",
    "WBBBB.WWW.BBBBBBB.WWW.BBBBW...",
    "WBBBBBBBBBBBBBBBBBBBBBBBBBW...",
    "WBBBSRRBBBBWBBBWBBBBRRSBBBW...",
    "WBBBRRRRBBBBWWWBBBBRRRRBBBW...",
    ".WBBSRRBBBBBBBBBBBBBRRSBBW....",
    ".WBBBBBBBBBBBBBBBBBBBBBBBW....",
    "..WBBBBBBBBBBBBBBBBBBBBBW.....",
    "...WWBBBBBBBBBBBBBBBBBWW......",
    ".....WWBBBBBBBBBBBBBWW........",
    ".......WWWWWWWWWWWWW..........",
)

@Composable
fun PixelLilBeanBootIcon(
    bootProgress: Float,
    reducedMotion: Boolean,
    modifier: Modifier = Modifier,
    width: Dp = 196.dp,
    height: Dp = 170.dp,
) {
    Canvas(modifier = modifier.size(width = width, height = height)) {
        val cols = 30
        val rows = PIXEL_LIL_BEAN_GRID.size
        val cell = (size.width / cols.toFloat()).coerceAtMost(size.height / rows.toFloat())
        val block = cell * 0.83f
        val corner = CornerRadius(cell * 0.14f, cell * 0.14f)

        // Stage 1: Scanline row-by-row pixel materialization (0.0 -> 0.42)
        val revealedRows = if (reducedMotion) {
            rows
        } else {
            ((bootProgress / 0.42f).coerceIn(0f, 1f) * rows).roundToInt()
        }

        // Stage 2: Joyful pixel bounce + blink once Bean materializes (0.42 -> 1.0)
        val postReveal = ((bootProgress - 0.42f) / 0.58f).coerceIn(0f, 1f)
        val bodyBouncePx = if (reducedMotion || postReveal <= 0f) {
            0f
        } else {
            -sin(postReveal * PI.toFloat() * 2f) * (cell * 0.9f)
        }
        val isBlinking = !reducedMotion && bootProgress in 0.58f..0.67f
        val showHeart = reducedMotion || bootProgress >= 0.48f
        val heartBobPx = if (!reducedMotion && bootProgress >= 0.48f) {
            -sin(((bootProgress - 0.48f) / 0.52f) * PI.toFloat()) * (cell * 1.4f)
        } else {
            0f
        }

        // Center around bean body center (col 13.5)
        val originX = (size.width / 2f) - (13.5f * cell)
        val originY = (size.height - rows * cell) / 2f

        for (gy in 0 until revealedRows) {
            val line = PIXEL_LIL_BEAN_GRID[gy]
            for (gx in line.indices) {
                val isFloatingHeart = gx >= 20 && gy <= 5
                if (isFloatingHeart && !showHeart) continue

                var ch = line[gx]
                val inEyeBox = gy in 12..16 && (gx in 5..9 || gx in 17..21)
                if (inEyeBox && isBlinking) {
                    ch = if (gy == 14) 'W' else 'B'
                }
                if (ch == '.') continue

                val color = when (ch) {
                    'W' -> Color(0xFFF2ECE6)
                    'G' -> Color(0xFFFFFFFF)
                    'M' -> Color(0xFFA89D96)
                    'B' -> Color(0xFF2D2421)
                    'H' -> Color(0xFF4C3E39)
                    'R' -> LilBeanColors.WarmCoralRose
                    'S' -> Color(0xFFA63B48)
                    else -> Color.Transparent
                }
                val yOffset = if (isFloatingHeart) heartBobPx else bodyBouncePx
                drawRoundRect(
                    color = color,
                    topLeft = Offset(originX + gx * cell, originY + gy * cell + yOffset),
                    size = Size(block, block),
                    cornerRadius = corner,
                )
            }
        }
    }
}

@Composable
fun LaunchRevealOverlay(
    visible: Boolean,
    reducedMotion: Boolean,
    onRevealFinished: () -> Unit,
) {
    val progress = remember { Animatable(0f) }

    LaunchedEffect(visible, reducedMotion) {
        if (visible) {
            progress.snapTo(0f)
            if (reducedMotion) {
                progress.snapTo(1f)
                delay(240L)
            } else {
                progress.animateTo(
                    targetValue = 1f,
                    animationSpec = tween(durationMillis = 1750, easing = LinearEasing),
                )
                delay(180L)
            }
            onRevealFinished()
        }
    }

    AnimatedVisibility(
        visible = visible,
        exit = if (reducedMotion) fadeOut(tween(0)) else fadeOut(tween(280)),
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(LilBeanColors.OledEspresso),
            contentAlignment = Alignment.Center,
        ) {
            // Recessed 5dp OLED Pixel Matrix Grid
            Canvas(modifier = Modifier.fillMaxSize()) {
                val step = 5.dp.toPx()
                val gridColor = Color.White.copy(alpha = 0.032f)
                var x = 0f
                while (x < size.width) {
                    drawLine(gridColor, Offset(x, 0f), Offset(x, size.height), strokeWidth = 1f)
                    x += step
                }
                var y = 0f
                while (y < size.height) {
                    drawLine(gridColor, Offset(0f, y), Offset(size.width, y), strokeWidth = 1f)
                    y += step
                }
            }

            val p = progress.value
            val fullLine1 = "LIL BEAN // LB-01"
            val visibleChars = if (reducedMotion) {
                fullLine1.length
            } else {
                (((p - 0.12f) / 0.45f).coerceIn(0f, 1f) * fullLine1.length).roundToInt().coerceAtLeast(1)
            }
            val typedLine1 = fullLine1.take(visibleChars) +
                if (!reducedMotion && visibleChars < fullLine1.length) "_" else ""

            val line2Alpha = if (reducedMotion) 1f else ((p - 0.50f) / 0.22f).coerceIn(0f, 1f)
            val line2SlideDp = if (reducedMotion) 0.dp else ((1f - line2Alpha) * 10f).dp

            Column(
                modifier = Modifier.padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                PixelLilBeanBootIcon(
                    bootProgress = p,
                    reducedMotion = reducedMotion,
                )

                Spacer(modifier = Modifier.height(24.dp))

                // 10-Segment Pixel Boot Progress Bar
                val litSegments = (p * 10f).roundToInt().coerceIn(1, 10)
                Canvas(modifier = Modifier.size(width = 186.dp, height = 16.dp)) {
                    val stroke = 1.5.dp.toPx()
                    drawRect(
                        color = Color(0xFF4A403C),
                        topLeft = Offset.Zero,
                        size = size,
                    )
                    drawRect(
                        color = LilBeanColors.OledEspresso,
                        topLeft = Offset(stroke, stroke),
                        size = Size(size.width - stroke * 2, size.height - stroke * 2),
                    )
                    val pad = 3.5.dp.toPx()
                    val innerW = size.width - pad * 2
                    val segStep = innerW / 10f
                    val segW = segStep * 0.78f
                    for (s in 0 until 10) {
                        drawRect(
                            color = if (s < litSegments) LilBeanColors.WarmCoralRose else Color(0xFF352D2A),
                            topLeft = Offset(pad + s * segStep, pad),
                            size = Size(segW, size.height - pad * 2),
                        )
                    }
                }

                Spacer(modifier = Modifier.height(16.dp))

                Text(
                    text = typedLine1,
                    style = MaterialTheme.typography.titleLarge,
                    color = LilBeanColors.OledPhosphorWhite,
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "● FOR TATAI WITH LOVE ♥",
                    fontFamily = FontFamily.Monospace,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    color = LilBeanColors.WarmCoralRose,
                    modifier = Modifier
                        .offset(y = line2SlideDp)
                        .alpha(line2Alpha),
                )
            }
        }
    }
}
