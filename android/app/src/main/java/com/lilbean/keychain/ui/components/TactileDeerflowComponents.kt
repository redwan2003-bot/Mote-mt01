package com.lilbean.keychain.ui.components

import android.view.HapticFeedbackConstants
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.lilbean.keychain.core.model.BeanMood
import com.lilbean.keychain.core.model.ConnectionState
import com.lilbean.keychain.core.model.GotchaExpression
import com.lilbean.keychain.core.model.GotchaShader
import com.lilbean.keychain.ui.components.GotchaOledRenderer.drawGotcha128x64Viewport
import com.lilbean.keychain.ui.components.GotchaOledRenderer.drawXbm128x64Viewport
import com.lilbean.keychain.ui.theme.LilBeanColors
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

enum class ChassisTab(val label: String) {
    HOME("HOME"),
    PLAY("PLAY"),
    STUDIO("STUDIO"),
    SAFETY("SAFETY"),
}

/**
 * Top 40% Recessed Dot-Matrix OLED Window (fusing Pin #2's dark pixel screen + DeerFlow dot graphics +
 * Option 02 stippled particle morph transitions + Option 03 Day/Night skin switcher).
 */
@Composable
fun RecessedDotMatrixOledDisplay(
    activeTab: ChassisTab,
    connectionState: ConnectionState,
    mood: BeanMood,
    gotchaExpression: GotchaExpression = GotchaExpression.GOTCHA_ZERO,
    gotchaShader: GotchaShader = GotchaShader.NONE,
    rotaryMode: String = "SPINNER",
    comboPreviewActive: Boolean = false,
    activeVideoFrameXbm: ByteArray? = null,
    activeVideoTitle: String? = null,
    batteryPct: Int,
    batteryMv: Int,
    finderPhone: String,
    sosArmed: Boolean,
    nightlightActive: Boolean,
    heartbeatPulseTrigger: Int,
    rotaryAngleDeg: Float,
    activeSpinnerChoice: String,
    wifiStudioMode: Boolean,
    obsidianSkin: Boolean,
    reducedMotion: Boolean,
    onToggleSkin: () -> Unit,
    onMascotTap: () -> Unit = {},
    onMascotDoubleTap: () -> Unit = {},
    onMascotLongPress: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val view = LocalView.current
    val oledBg = if (obsidianSkin) LilBeanColors.OledObsidian else LilBeanColors.OledEspresso
    val transition = rememberInfiniteTransition(label = "oled_loop")
    val phase by transition.animateFloat(
        initialValue = 0f,
        targetValue = (2.0 * PI).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 3600, easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "oled_phase",
    )

    // Option 02: Stippled particle morph burst on tab switch
    val stippleBurst = remember { Animatable(0f) }
    LaunchedEffect(activeTab) {
        if (!reducedMotion) {
            stippleBurst.snapTo(1f)
            stippleBurst.animateTo(0f, animationSpec = tween(420, easing = FastOutSlowInEasing))
        }
    }

    // Heartbeat ECG surge animation
    val hbSurge = remember { Animatable(0f) }
    LaunchedEffect(heartbeatPulseTrigger) {
        if (heartbeatPulseTrigger > 0) {
            hbSurge.snapTo(1f)
            hbSurge.animateTo(0f, animationSpec = tween(1100, easing = FastOutSlowInEasing))
        }
    }

    val connText = when (connectionState) {
        ConnectionState.CONNECTED -> "CONNECTED"
        ConnectionState.RECONNECTING -> "RECONNECTING"
        ConnectionState.DISCONNECTED -> "STANDBY"
    }
    val batText = when {
        batteryPct >= 0 && batteryMv > 0 -> "BAT $batteryPct% • ${batteryMv}mV"
        batteryMv > 0 -> "BAT ${batteryMv}mV"
        else -> "BAT --%"
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(242.dp)
            .background(oledBg)
            .padding(horizontal = 18.dp, vertical = 14.dp),
    ) {
        // Subtle 4dp pixel matrix grid + vignette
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

        Column(
            modifier = Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            // Top Status Row + Option 03 Skin Switcher
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(7.dp)
                            .clip(CircleShape)
                            .background(
                                when (connectionState) {
                                    ConnectionState.CONNECTED -> LilBeanColors.WarmCoralRose
                                    ConnectionState.RECONNECTING -> LilBeanColors.ChampagneGold
                                    ConnectionState.DISCONNECTED -> LilBeanColors.OledPhosphorMuted
                                },
                            ),
                    )
                    Text(
                        text = "$connText • $batText",
                        fontFamily = FontFamily.Monospace,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        color = LilBeanColors.OledPhosphorMuted,
                    )
                }

                // Option 03: 1-tap Ceramic Stone / Matte Obsidian Skin Toggle
                Surface(
                    shape = RoundedCornerShape(50),
                    color = Color.White.copy(alpha = 0.08f),
                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.16f)),
                    modifier = Modifier.clickable {
                        view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                        onToggleSkin()
                    },
                ) {
                    Text(
                        text = if (obsidianSkin) "☾ OBSIDIAN" else "☀ STONE",
                        fontFamily = FontFamily.Monospace,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        color = if (obsidianSkin) LilBeanColors.ChampagneGold else LilBeanColors.OledPhosphorWhite,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                    )
                }
            }

            // Center Dot-Matrix Artwork Canvas (with Direct-Touch Mascot Gestures on HOME)
            Canvas(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(142.dp)
                    .pointerInput(activeTab) {
                        if (activeTab == ChassisTab.HOME) {
                            detectTapGestures(
                                onTap = {
                                    view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                                    onMascotTap()
                                },
                                onDoubleTap = {
                                    view.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
                                    onMascotDoubleTap()
                                },
                                onLongPress = {
                                    view.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
                                    onMascotLongPress()
                                },
                            )
                        }
                    },
            ) {
                val w = size.width
                val h = size.height
                val scatter = stippleBurst.value

                if (nightlightActive && activeTab == ChassisTab.HOME) {
                    drawRoundRect(
                        color = LilBeanColors.OledPhosphorWhite,
                        topLeft = Offset(w * 0.06f, h * 0.1f),
                        size = Size(w * 0.88f, h * 0.8f),
                        cornerRadius = CornerRadius(18.dp.toPx(), 18.dp.toPx()),
                    )
                    return@Canvas
                }

                when (activeTab) {
                    ChassisTab.HOME -> {
                        // Left-half: Exact Original Green Lil Bean Mascot (#BCD6B0 Sage + #38271F Cocoa + #F6B397 Peach)
                        val beanSize = h * 0.88f
                        val bx = w * 0.04f
                        val by = (h - beanSize) / 2f + (if (reducedMotion) 0f else sin(phase) * 3.5.dp.toPx())

                        // Subtle shadow
                        drawOval(
                            color = Color.Black.copy(alpha = 0.35f),
                            topLeft = Offset(bx + beanSize * 0.24f, by + beanSize * 0.85f),
                            size = Size(beanSize * 0.52f, beanSize * 0.08f),
                        )

                        val beanPath = androidx.compose.ui.graphics.Path().apply {
                            moveTo(bx + beanSize * 0.52f, by + beanSize * 0.14f)
                            cubicTo(
                                bx + beanSize * 0.76f, by + beanSize * 0.14f,
                                bx + beanSize * 0.86f, by + beanSize * 0.32f,
                                bx + beanSize * 0.83f, by + beanSize * 0.55f,
                            )
                            cubicTo(
                                bx + beanSize * 0.80f, by + beanSize * 0.78f,
                                bx + beanSize * 0.65f, by + beanSize * 0.86f,
                                bx + beanSize * 0.48f, by + beanSize * 0.85f,
                            )
                            cubicTo(
                                bx + beanSize * 0.30f, by + beanSize * 0.84f,
                                bx + beanSize * 0.18f, by + beanSize * 0.72f,
                                bx + beanSize * 0.19f, by + beanSize * 0.54f,
                            )
                            cubicTo(
                                bx + beanSize * 0.20f, by + beanSize * 0.38f,
                                bx + beanSize * 0.31f, by + beanSize * 0.14f,
                                bx + beanSize * 0.52f, by + beanSize * 0.14f,
                            )
                            close()
                        }
                        drawPath(path = beanPath, color = Color(0xFFBCD6B0))
                        drawPath(
                            path = beanPath,
                            color = Color(0xFF38271F),
                            style = Stroke(width = beanSize * 0.032f, cap = StrokeCap.Round),
                        )

                        // Peach Blush Mark
                        drawOval(
                            color = Color(0xFFF6B397),
                            topLeft = Offset(bx + beanSize * 0.63f, by + beanSize * 0.555f),
                            size = Size(beanSize * 0.105f, beanSize * 0.062f),
                        )

                        // Expressive Eyes
                        val blinking = !reducedMotion && sin(phase * 2f) > 0.94f
                        val eyeRX = beanSize * 0.040f
                        val eyeRY = beanSize * 0.052f
                        val leftEye = Offset(bx + beanSize * 0.40f, by + beanSize * 0.48f)
                        val rightEye = Offset(bx + beanSize * 0.61f, by + beanSize * 0.48f)
                        listOf(leftEye, rightEye).forEach { c ->
                            if (mood == BeanMood.SLEEPY || blinking) {
                                drawLine(
                                    color = Color(0xFF38271F),
                                    start = Offset(c.x - eyeRX * 1.1f, c.y),
                                    end = Offset(c.x + eyeRX * 1.1f, c.y),
                                    strokeWidth = beanSize * 0.028f,
                                    cap = StrokeCap.Round,
                                )
                            } else {
                                drawRoundRect(
                                    color = Color(0xFF38271F),
                                    topLeft = Offset(c.x - eyeRX, c.y - eyeRY),
                                    size = Size(eyeRX * 2f, eyeRY * 2f),
                                    cornerRadius = CornerRadius(eyeRX, eyeRX),
                                )
                                drawCircle(
                                    color = Color(0xFFFFF7ED),
                                    radius = eyeRX * 0.34f,
                                    center = Offset(c.x - eyeRX * 0.28f, c.y - eyeRY * 0.35f),
                                )
                            }
                        }

                        // Right Half: DeerFlow Glowing Coral-Rose ECG Waveform
                        val ecgStartX = w * 0.56f
                        val ecgEndX = w * 0.96f
                        val points = 28
                        val stepX = (ecgEndX - ecgStartX) / points
                        val sweepIdx = ((phase / (2.0 * PI).toFloat()) * points).toInt()
                        val surgeAmp = 1f + hbSurge.value * 0.75f
                        var prevPt: Offset? = null
                        for (i in 0..points) {
                            val px = ecgStartX + i * stepX
                            val rel = i - 14
                            val waveY = when (rel) {
                                -3 -> -8f
                                -1 -> 12f
                                0 -> -34f * surgeAmp
                                1 -> 26f * surgeAmp
                                2 -> -14f * surgeAmp
                                4 -> -6f
                                else -> sin(phase * 3f + i * 0.6f) * 2.5f
                            }
                            val pt = Offset(px, h * 0.52f + waveY.dp.toPx() * 0.65f)
                            val isHot = abs(i - sweepIdx) <= 4 || abs(rel) <= 2 || hbSurge.value > 0.1f
                            val col = if (isHot) LilBeanColors.WarmCoralRose else LilBeanColors.OledPhosphorMuted.copy(alpha = 0.65f)
                            prevPt?.let { p0 ->
                                drawLine(col.copy(alpha = 0.55f), p0, pt, strokeWidth = 1.8.dp.toPx(), cap = StrokeCap.Round)
                            }
                            drawCircle(col, radius = if (rel == 0) 3.dp.toPx() else 1.8.dp.toPx(), center = pt)
                            prevPt = pt
                        }
                    }

                    ChassisTab.PLAY -> {
                        if (rotaryMode == "MOOD") {
                            drawGotcha128x64Viewport(
                                expression = gotchaExpression,
                                shader = gotchaShader,
                                batteryPct = batteryPct,
                                bgColor = oledBg,
                                fgColor = LilBeanColors.OledPhosphorWhite,
                                accentColor = LilBeanColors.WarmCoralRose,
                                phaseRad = if (reducedMotion) 0f else phase,
                                nowMs = System.currentTimeMillis(),
                                comboActive = comboPreviewActive,
                            )
                        } else {
                            // Pin #2 Stippled Particle Vortex Ring driven by Rotary Dial Angle
                            val cx = w * 0.5f
                            val cy = h * 0.5f
                            val baseRad = h * 0.35f
                            val rotRad = (rotaryAngleDeg * PI / 180.0).toFloat()
                            for (i in 0 until 150) {
                                val ang = i * 0.21f + rotRad + (if (reducedMotion) 0f else phase * 0.45f)
                                val radialWave = sin(i * 1.9f + rotRad * 2f) * (11.dp.toPx() + scatter * 25.dp.toPx())
                                val r = baseRad + radialWave
                                val isAccent = i % 8 == 0
                                drawCircle(
                                    color = if (isAccent) LilBeanColors.WarmCoralRose else LilBeanColors.OledPhosphorWhite.copy(alpha = 0.85f),
                                    radius = if (isAccent) 2.3.dp.toPx() else 1.4.dp.toPx(),
                                    center = Offset(cx + cos(ang) * r, cy + sin(ang) * r),
                                )
                            }
                        }
                    }

                    ChassisTab.STUDIO -> {
                        if (activeVideoFrameXbm != null) {
                            drawXbm128x64Viewport(
                                xbm1024 = activeVideoFrameXbm,
                                shader = gotchaShader,
                                batteryPct = batteryPct,
                                bgColor = oledBg,
                                fgColor = LilBeanColors.OledPhosphorWhite,
                                accentColor = LilBeanColors.WarmCoralRose,
                            )
                        } else if (!wifiStudioMode) {
                            drawGotcha128x64Viewport(
                                expression = gotchaExpression,
                                shader = gotchaShader,
                                batteryPct = batteryPct,
                                bgColor = oledBg,
                                fgColor = LilBeanColors.OledPhosphorWhite,
                                accentColor = LilBeanColors.WarmCoralRose,
                                phaseRad = if (reducedMotion) 0f else phase,
                                nowMs = System.currentTimeMillis(),
                                comboActive = comboPreviewActive,
                            )
                        } else {
                            // Left: DeerFlow Dot-Matrix Spectrum Equalizer; Right: Rotating 3D Wireframe Cube
                            val cols = 12
                            val colSpacing = (w * 0.46f) / cols
                            for (c in 0 until cols) {
                                val barHeight = (3 + abs(sin(phase * 2f + c * 0.65f)) * 9).toInt()
                                for (r in 0 until barHeight) {
                                    val dotColor = if (r >= barHeight - 2) LilBeanColors.WarmCoralRose else LilBeanColors.OledPhosphorWhite
                                    drawCircle(
                                        color = dotColor,
                                        radius = 2.2.dp.toPx(),
                                        center = Offset(w * 0.05f + c * colSpacing, h * 0.86f - r * 9.dp.toPx()),
                                    )
                                }
                            }

                            // Right: 3D Rotating Wireframe Glass Box + Bouncing Coral Marble
                            val cubeCx = w * 0.76f
                            val cubeCy = h * 0.50f
                            val scale = h * 0.24f
                            val ay = if (reducedMotion) 0.6f else phase
                            val ax = 0.42f
                            val rawVerts = listOf(
                                Triple(-1f, -1f, -1f), Triple(1f, -1f, -1f), Triple(1f, 1f, -1f), Triple(-1f, 1f, -1f),
                                Triple(-1f, -1f, 1f), Triple(1f, -1f, 1f), Triple(1f, 1f, 1f), Triple(-1f, 1f, 1f),
                            )
                            val proj = rawVerts.map { (vx, vy, vz) ->
                                val rx1 = vx * cos(ay) - vz * sin(ay)
                                val rz1 = vx * sin(ay) + vz * cos(ay)
                                val ry1 = vy * cos(ax) - rz1 * sin(ax)
                                Offset(cubeCx + rx1 * scale, cubeCy + ry1 * scale)
                            }
                            val edges = listOf(
                                0 to 1, 1 to 2, 2 to 3, 3 to 0,
                                4 to 5, 5 to 6, 6 to 7, 7 to 4,
                                0 to 4, 1 to 5, 2 to 6, 3 to 7,
                            )
                            for ((e0, e1) in edges) {
                                for (s in 0..5) {
                                    val t = s / 5f
                                    drawCircle(
                                        color = LilBeanColors.OledPhosphorMuted,
                                        radius = 1.3.dp.toPx(),
                                        center = Offset(
                                            proj[e0].x + (proj[e1].x - proj[e0].x) * t,
                                            proj[e0].y + (proj[e1].y - proj[e0].y) * t,
                                        ),
                                    )
                                }
                            }
                            // Bouncing Coral-Rose 3D Marble inside Cube
                            drawCircle(
                                color = LilBeanColors.WarmCoralRose,
                                radius = 4.2.dp.toPx(),
                                center = Offset(
                                    cubeCx + sin(phase * 2f) * (scale * 0.42f),
                                    cubeCy + cos(phase * 1.5f) * (scale * 0.38f),
                                ),
                            )
                        }
                    }

                    ChassisTab.SAFETY -> {
                        // Concentric Dot-Matrix Lifeguard Radar Rings
                        val cx = w * 0.5f
                        val cy = h * 0.5f
                        val radii = listOf(h * 0.16f, h * 0.29f, h * 0.42f)
                        radii.forEachIndexed { idx, r ->
                            var a = 0f
                            while (a < (2.0 * PI).toFloat()) {
                                val col = if (idx == 0 && sosArmed) {
                                    LilBeanColors.SignalCoral
                                } else {
                                    LilBeanColors.OledPhosphorMuted.copy(alpha = 0.55f)
                                }
                                drawCircle(
                                    color = col,
                                    radius = 1.6.dp.toPx(),
                                    center = Offset(cx + cos(a) * r, cy + sin(a) * r),
                                )
                                a += 0.24f
                            }
                        }
                        drawCircle(
                            color = if (sosArmed) LilBeanColors.SignalCoral else LilBeanColors.OledPhosphorMuted,
                            radius = 6.dp.toPx(),
                            center = Offset(cx, cy),
                        )
                    }
                }
            }

            // Bottom OLED Readout Bar
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Bottom,
            ) {
                val bottomLeft = when (activeTab) {
                    ChassisTab.HOME -> if (nightlightActive) "100% WHITE OLED FLOODLIGHT" else "POOKIE • AFFECTION 92% ♥♥♥"
                    ChassisTab.PLAY -> when (rotaryMode) {
                        "MOOD" -> "GOTCHA // #%02d ${gotchaExpression.fullName.uppercase()}".format(gotchaExpression.id)
                        else -> "DATE SPINNER // ${activeSpinnerChoice.uppercase()}"
                    }
                    ChassisTab.STUDIO -> when {
                        activeVideoFrameXbm != null -> "▶ OLED VIDEO // ${(activeVideoTitle ?: "1-BIT STREAM").uppercase()}"
                        comboPreviewActive -> "▶ COMBO PREVIEW // ${gotchaExpression.shortLabel}"
                        wifiStudioMode -> "WIFI WS: PORT 81 • 0ms"
                        else -> "GOTCHA // ${gotchaExpression.fullName.uppercase()}"
                    }
                    ChassisTab.SAFETY -> "SOS ${if (sosArmed) "● ARMED" else "○ OFF"} • $finderPhone"
                }
                val bottomRight = when (activeTab) {
                    ChassisTab.HOME -> gotchaExpression.shortLabel
                    ChassisTab.PLAY -> if (rotaryMode == "MOOD") gotchaShader.label else "15° CLICK"
                    ChassisTab.STUDIO -> if (wifiStudioMode) "128×64" else gotchaShader.label
                    ChassisTab.SAFETY -> "SMS•WA"
                }
                Text(
                    text = bottomLeft,
                    fontFamily = FontFamily.Monospace,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    color = LilBeanColors.OledPhosphorWhite,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = bottomRight,
                    fontFamily = FontFamily.Monospace,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    color = LilBeanColors.WarmCoralRose,
                )
            }
        }
    }
}

/**
 * Center Seam: 4 Flush Physical Mechanical Piano Keys + Knurled Ribbed Metallic Divider.
 */
@Composable
fun PianoKeyTabStrip(
    activeTab: ChassisTab,
    obsidianSkin: Boolean,
    onSelectTab: (ChassisTab) -> Unit,
) {
    val view = LocalView.current
    val seamColor = if (obsidianSkin) Color(0xFF0A0A0D) else Color(0xFF8C837B)

    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(seamColor)
                .padding(vertical = 1.dp),
            horizontalArrangement = Arrangement.spacedBy(1.dp),
        ) {
            ChassisTab.entries.forEach { tab ->
                val isSelected = tab == activeTab
                val keyBrush = when {
                    obsidianSkin && isSelected -> Brush.verticalGradient(listOf(Color(0xFF1A1C22), Color(0xFF262932)))
                    obsidianSkin -> Brush.verticalGradient(listOf(Color(0xFF2D303B), Color(0xFF1F2129)))
                    isSelected -> Brush.verticalGradient(listOf(Color(0xFFCEC8C0), Color(0xFFDED9D2)))
                    else -> Brush.verticalGradient(listOf(Color(0xFFF1EEE9), Color(0xFFDCD6CE)))
                }
                val labelColor = if (obsidianSkin) {
                    if (isSelected) LilBeanColors.OledPhosphorWhite else LilBeanColors.OledPhosphorMuted
                } else {
                    LilBeanColors.StoneInk
                }

                Column(
                    modifier = Modifier
                        .weight(1f)
                        .background(keyBrush)
                        .clickable {
                            view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                            onSelectTab(tab)
                        }
                        .padding(top = if (isSelected) 13.dp else 11.dp, bottom = if (isSelected) 9.dp else 11.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text(
                        text = tab.label,
                        fontFamily = FontFamily.Monospace,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 0.8.sp,
                        color = labelColor,
                    )
                    // Glowing Warm Coral-Rose LED Slit
                    Box(
                        modifier = Modifier
                            .width(24.dp)
                            .height(3.5.dp)
                            .clip(RoundedCornerShape(50))
                            .background(
                                if (isSelected) {
                                    LilBeanColors.WarmCoralRose
                                } else if (obsidianSkin) {
                                    Color(0xFF14151A)
                                } else {
                                    Color(0xFFB7AFA7)
                                },
                            ),
                    )
                }
            }
        }

        // Ribbed Metallic Knurled Seam
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(10.dp)
                .background(if (obsidianSkin) Color(0xFF141519) else Color(0xFFBDB5AC)),
        ) {
            val stripeW = 3.dp.toPx()
            var x = 0f
            var toggle = false
            while (x < size.width) {
                val c = if (obsidianSkin) {
                    if (toggle) Color(0xFF23252C) else Color(0xFF101115)
                } else {
                    if (toggle) Color(0xFFD5CEC6) else Color(0xFF9E958D)
                }
                drawRect(c, topLeft = Offset(x, 0f), size = Size(stripeW, size.height))
                x += stripeW
                toggle = !toggle
            }
        }
    }
}

/**
 * Bottom Speckled Ceramic Stone (Day) or Matte Obsidian (Night) Hardware Chassis Surface
 * with engraved [LB-01 • SUMU] badge and recessed corner screws.
 */
@Composable
fun SpeckledChassisContainer(
    obsidianSkin: Boolean,
    badgeText: String = "LB-01 • TATAI",
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    val chassisBg = if (obsidianSkin) LilBeanColors.MatteObsidian else LilBeanColors.CeramicStone
    val screwColor = if (obsidianSkin) Color(0xFF0D0E11) else Color(0xFFABA39B)
    val badgeBg = if (obsidianSkin) Color(0xFF101115) else Color(0xFFDCD7D0)
    val badgeBorder = if (obsidianSkin) LilBeanColors.ChampagneGold.copy(alpha = 0.45f) else LilBeanColors.CeramicStoneBorder
    val badgeTextCol = if (obsidianSkin) LilBeanColors.ChampagneGold else Color(0xFF4A413D)

    Box(
        modifier = modifier
            .fillMaxWidth()
            .background(chassisBg),
    ) {
        // Subtle terrazzo/anodized speckling
        Canvas(modifier = Modifier.matchParentSize()) {
            val cols = 14
            val rows = 12
            val dx = size.width / cols
            val dy = size.height / rows
            val speckCol = if (obsidianSkin) Color.White.copy(alpha = 0.025f) else Color(0xFF3C322D).copy(alpha = 0.065f)
            for (ix in 0 until cols) {
                for (iy in 0 until rows) {
                    val ox = ((ix * 37 + iy * 13) % 10) / 10f * dx
                    val oy = ((ix * 19 + iy * 29) % 10) / 10f * dy
                    drawCircle(speckCol, radius = 1.2.dp.toPx(), center = Offset(ix * dx + ox, iy * dy + oy))
                }
            }
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            // Top Chassis Header Row: Left Screw + Engraved [LB-01 • SUMU] Pill + Right Screw
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                ChassisScrew(screwColor)
                Surface(
                    shape = RoundedCornerShape(50),
                    color = badgeBg,
                    border = BorderStroke(1.dp, badgeBorder),
                ) {
                    Text(
                        text = badgeText,
                        fontFamily = FontFamily.Monospace,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 1.2.sp,
                        color = badgeTextCol,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 3.dp),
                    )
                }
                ChassisScrew(screwColor)
            }

            content()

            // Bottom Chassis Screws
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 2.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                ChassisScrew(screwColor)
                Box(
                    modifier = Modifier
                        .width(34.dp)
                        .height(3.dp)
                        .clip(RoundedCornerShape(50))
                        .background(screwColor.copy(alpha = 0.65f)),
                )
                ChassisScrew(screwColor)
            }
        }
    }
}

@Composable
private fun ChassisScrew(color: Color) {
    Box(
        modifier = Modifier
            .size(9.dp)
            .clip(CircleShape)
            .background(color)
            .border(1.dp, Color.Black.copy(alpha = 0.20f), CircleShape),
    )
}

/**
 * Inset Matte-Black DeerFlow Bento Tile (#131417).
 */
@Composable
fun DeerflowBentoTile(
    modifier: Modifier = Modifier,
    accentBorder: Boolean = false,
    onClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val borderCol = if (accentBorder) LilBeanColors.WarmCoralRose.copy(alpha = 0.7f) else LilBeanColors.DeerflowTileBorder
    val baseMod = modifier
        .shadow(elevation = 6.dp, shape = RoundedCornerShape(18.dp))
        .clip(RoundedCornerShape(18.dp))
        .background(LilBeanColors.DeerflowTile)
        .border(1.dp, borderCol, RoundedCornerShape(18.dp))
    val clickMod = if (onClick != null) baseMod.clickable(onClick = onClick) else baseMod

    Column(
        modifier = clickMod.padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
        content = content,
    )
}

/**
 * Tactile Raised Physical Push-Button (Ceramic Stone or Brushed Obsidian).
 */
@Composable
fun TactileHardwareButton(
    text: String,
    iconText: String? = null,
    obsidianSkin: Boolean,
    enabled: Boolean = true,
    accentIconColor: Color = LilBeanColors.WarmCoralRose,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val view = LocalView.current
    val bgBrush = if (obsidianSkin) {
        Brush.verticalGradient(listOf(Color(0xFF2A2D37), Color(0xFF1A1C22)))
    } else {
        Brush.verticalGradient(listOf(Color(0xFFF3F0EB), Color(0xFFCEC8BF)))
    }
    val borderCol = if (obsidianSkin) Color(0xFF3C404E) else Color.White.copy(alpha = 0.85f)
    val labelCol = if (obsidianSkin) {
        if (enabled) LilBeanColors.OledPhosphorWhite else LilBeanColors.OledPhosphorMuted.copy(alpha = 0.5f)
    } else {
        if (enabled) LilBeanColors.StoneInk else LilBeanColors.StoneMuted.copy(alpha = 0.5f)
    }

    Box(
        modifier = modifier
            .shadow(elevation = if (enabled) 5.dp else 1.dp, shape = RoundedCornerShape(50))
            .clip(RoundedCornerShape(50))
            .background(bgBrush)
            .border(1.2.dp, borderCol, RoundedCornerShape(50))
            .clickable(enabled = enabled) {
                view.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
                onClick()
            }
            .padding(horizontal = 20.dp, vertical = 13.dp),
        contentAlignment = Alignment.Center,
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                text = text,
                fontFamily = FontFamily.Monospace,
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 0.8.sp,
                color = labelCol,
            )
            if (iconText != null) {
                Text(
                    text = iconText,
                    fontSize = 15.sp,
                    color = if (enabled) accentIconColor else labelCol,
                )
            }
        }
    }
}

/**
 * Option 02: Full-Size Haptic 15° Detent Physical Rotary Knob Dial for Date Night Spinner & Choices.
 */
@Composable
fun HapticRotaryDial(
    choices: List<String>,
    selectedIndex: Int,
    angleDeg: Float,
    obsidianSkin: Boolean,
    onAngleChanged: (newAngle: Float, newSelectedIndex: Int) -> Unit,
    onTapSpin: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val view = LocalView.current
    var currentAngle by remember(angleDeg) { mutableFloatStateOf(angleDeg) }
    var lastDetentBucket by remember { mutableIntStateOf((angleDeg / 15f).roundToInt()) }
    val safeChoices = if (choices.isEmpty()) listOf("PIZZA", "BOBA", "COFFEE", "MOVIE") else choices

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(216.dp),
        contentAlignment = Alignment.Center,
    ) {
        // Outer Detent Tick Ring + Choice Labels
        Canvas(modifier = Modifier.size(204.dp)) {
            val cx = size.width / 2f
            val cy = size.height / 2f
            val tickInner = size.minDimension * 0.37f
            val tickOuter = size.minDimension * 0.43f
            val activeTick = (((currentAngle % 360f) + 360f) % 360f / 15f).roundToInt() % 24

            for (i in 0 until 24) {
                val rad = ((i * 15f - 90f) * PI / 180.0).toFloat()
                val isLit = abs(i - activeTick) <= 1 || (activeTick == 0 && i == 23)
                val col = if (isLit) {
                    LilBeanColors.WarmCoralRose
                } else if (obsidianSkin) {
                    Color.White.copy(alpha = 0.22f)
                } else {
                    LilBeanColors.StoneInk.copy(alpha = 0.25f)
                }
                drawLine(
                    color = col,
                    start = Offset(cx + cos(rad) * tickInner, cy + sin(rad) * tickInner),
                    end = Offset(cx + cos(rad) * tickOuter, cy + sin(rad) * tickOuter),
                    strokeWidth = if (isLit) 2.6.dp.toPx() else 1.5.dp.toPx(),
                    cap = StrokeCap.Round,
                )
            }
        }

        // Choice Labels Positioned on Exact Polar Orbit Around the Knob (supports <=6 or 20-item window)
        val orbitSlots: List<Pair<String, Boolean>> = if (safeChoices.size <= 6) {
            safeChoices.mapIndexed { idx, item -> item to (idx == (selectedIndex % safeChoices.size)) }
        } else {
            val activeSlot = (((currentAngle % 360f) + 360f) % 360f / 60f).roundToInt() % 6
            (0 until 6).map { slot ->
                if (slot == activeSlot) {
                    safeChoices[selectedIndex.coerceIn(0, safeChoices.lastIndex)] to true
                } else {
                    val sampleIdx = ((slot * safeChoices.size) / 6) % safeChoices.size
                    safeChoices[sampleIdx] to false
                }
            }
        }
        orbitSlots.forEachIndexed { idx, (item, isWinner) ->
            val frac = idx.toFloat() / orbitSlots.size.toFloat()
            val rad = ((frac * 360f - 90f) * PI / 180.0).toFloat()
            val orbitX = (cos(rad) * 98f).dp
            val orbitY = (sin(rad) * 86f).dp
            Text(
                text = item.uppercase().take(8),
                fontFamily = FontFamily.Monospace,
                fontSize = 10.sp,
                fontWeight = if (isWinner) FontWeight.ExtraBold else FontWeight.SemiBold,
                textAlign = TextAlign.Center,
                color = if (isWinner) {
                    LilBeanColors.WarmCoralRose
                } else if (obsidianSkin) {
                    LilBeanColors.OledPhosphorMuted
                } else {
                    LilBeanColors.StoneInk
                },
                modifier = Modifier.offset(x = orbitX, y = orbitY),
            )
        }

        // Physical Tactile Rotary Knob
        val knobBrush = if (obsidianSkin) {
            Brush.radialGradient(listOf(Color(0xFF323542), Color(0xFF1B1D24)))
        } else {
            Brush.radialGradient(listOf(Color(0xFFEFEDE8), Color(0xFFC8C1B8)))
        }

        Box(
            modifier = Modifier
                .size(126.dp)
                .shadow(10.dp, CircleShape)
                .clip(CircleShape)
                .background(knobBrush)
                .border(
                    width = 1.5.dp,
                    color = if (obsidianSkin) Color(0xFF454959) else Color.White.copy(alpha = 0.85f),
                    shape = CircleShape,
                )
                .clickable {
                    view.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
                    onTapSpin()
                }
                .pointerInput(safeChoices.size) {
                    detectDragGestures { change, _ ->
                        change.consume()
                        val cx = size.width / 2f
                        val cy = size.height / 2f
                        val deg = (atan2(change.position.y - cy, change.position.x - cx) * 180.0 / PI).toFloat() + 90f
                        val normalized = ((deg % 360f) + 360f) % 360f
                        currentAngle = normalized
                        val bucket = (normalized / 15f).roundToInt()
                        if (bucket != lastDetentBucket) {
                            lastDetentBucket = bucket
                            view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                            val choiceIdx = ((normalized / 360f) * safeChoices.size).toInt().coerceIn(0, safeChoices.size - 1)
                            onAngleChanged(normalized, choiceIdx)
                        }
                    }
                },
            contentAlignment = Alignment.Center,
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val cx = size.width / 2f
                val cy = size.height / 2f
                val rad = ((currentAngle - 90f) * PI / 180.0).toFloat()
                // Center raised ridge + Coral-Rose indicator dot
                drawLine(
                    color = if (obsidianSkin) Color(0xFF4A4F60) else Color(0xFFAFA79E),
                    start = Offset(cx - cos(rad) * (size.minDimension * 0.36f), cy - sin(rad) * (size.minDimension * 0.36f)),
                    end = Offset(cx + cos(rad) * (size.minDimension * 0.36f), cy + sin(rad) * (size.minDimension * 0.36f)),
                    strokeWidth = 8.dp.toPx(),
                    cap = StrokeCap.Round,
                )
                drawCircle(
                    color = LilBeanColors.WarmCoralRose,
                    radius = 4.5.dp.toPx(),
                    center = Offset(cx + cos(rad) * (size.minDimension * 0.34f), cy + sin(rad) * (size.minDimension * 0.34f)),
                )
            }
        }
    }
}

/**
 * Option 02: Translucent Red Hinged Flip-Up Safety Guard over sensitive actions (SOS Test & Unpair).
 */
@Composable
fun FlipUpSafetyGuardPanel(
    guardOpen: Boolean,
    obsidianSkin: Boolean,
    onToggleGuard: () -> Unit,
    onTestAlert: () -> Unit,
    onUnpairDevice: () -> Unit,
    isPaired: Boolean,
) {
    val view = LocalView.current
    DeerflowBentoTile(accentBorder = guardOpen) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = if (guardOpen) "⚠ SAFETY GUARD OPEN" else "🔒 SAFETY GUARD COVER",
                    fontFamily = FontFamily.Monospace,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    color = if (guardOpen) LilBeanColors.SignalCoral else LilBeanColors.OledPhosphorWhite,
                )
                Text(
                    text = if (guardOpen) {
                        "Protected switches exposed — tap cover to lock"
                    } else {
                        "Flip up red guard to access Test Alert & Unpair"
                    },
                    fontSize = 11.sp,
                    color = LilBeanColors.OledPhosphorMuted,
                )
            }

            // Translucent Red Hinged Flip-Cover Button
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = if (guardOpen) {
                    LilBeanColors.SignalCoral.copy(alpha = 0.25f)
                } else {
                    Color(0xFFB92B27).copy(alpha = 0.78f)
                },
                border = BorderStroke(1.5.dp, LilBeanColors.SignalCoral),
                modifier = Modifier.clickable {
                    view.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
                    onToggleGuard()
                },
            ) {
                Text(
                    text = if (guardOpen) "CLOSE GUARD ▲" else "FLIP GUARD ▼",
                    fontFamily = FontFamily.Monospace,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color.White,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                )
            }
        }

        if (guardOpen) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                TactileHardwareButton(
                    text = "TEST ALERT",
                    obsidianSkin = obsidianSkin,
                    onClick = onTestAlert,
                    modifier = Modifier.weight(1f),
                )
                TactileHardwareButton(
                    text = "UNPAIR",
                    iconText = "✕",
                    obsidianSkin = obsidianSkin,
                    enabled = isPaired,
                    accentIconColor = LilBeanColors.SignalCoral,
                    onClick = onUnpairDevice,
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}

/**
 * DeerFlow Glowing Coral Pill Switch for the 9/9 Feature Matrix.
 */
@Composable
fun DeerflowMatrixSwitchRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    val view = LocalView.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable {
                view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                onCheckedChange(!checked)
            }
            .padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 10.dp)) {
            Text(
                text = title,
                fontFamily = FontFamily.Monospace,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                color = LilBeanColors.OledPhosphorWhite,
            )
            Text(
                text = subtitle,
                fontSize = 11.sp,
                color = LilBeanColors.OledPhosphorMuted,
            )
        }

        Surface(
            shape = RoundedCornerShape(50),
            color = if (checked) LilBeanColors.SignalCoral else Color(0xFF262830),
            border = BorderStroke(
                width = 1.dp,
                color = if (checked) LilBeanColors.WarmCoralRose else Color(0xFF3A3D48),
            ),
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp),
            ) {
                Text(
                    text = if (checked) "ON" else "OFF",
                    fontFamily = FontFamily.Monospace,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = if (checked) Color.White else LilBeanColors.OledPhosphorMuted,
                )
                Box(
                    modifier = Modifier
                        .size(8.dp)
                        .clip(CircleShape)
                        .background(if (checked) Color.White else Color(0xFF5A5E6B)),
                )
            }
        }
    }
}
