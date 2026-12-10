package com.lilbean.keychain.ui.components

import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import com.lilbean.keychain.core.model.GotchaExpression
import com.lilbean.keychain.core.model.GotchaShader
import com.lilbean.keychain.core.video.OledVideoCodec
import kotlin.math.min
import kotlin.math.sin

/**
 * 1:1 Vector & Cutout Mirror of Firmware `gotcha_faces.cpp` (128x64 logical OLED grid)
 * with real-time post-processing shaders (SOLID, SCANLINE, DOT-MATRIX, AUTO-ECO).
 */
object GotchaOledRenderer {

    fun DrawScope.drawGotcha128x64Viewport(
        expression: GotchaExpression,
        shader: GotchaShader,
        batteryPct: Int,
        bgColor: Color,
        fgColor: Color,
        accentColor: Color,
        phaseRad: Float,
        nowMs: Long,
        comboActive: Boolean = false,
    ) {
        val scale = min(size.width / 128f, size.height / 64f)
        val vpW = 128f * scale
        val vpH = 64f * scale
        val ox = (size.width - vpW) / 2f
        val oy = (size.height - vpH) / 2f

        fun sx(x: Float) = ox + x * scale
        fun sy(y: Float) = oy + y * scale
        fun sw(v: Float) = v * scale

        // Framed 128x64 OLED bezel inside the recessed window
        drawRoundRect(
            color = bgColor,
            topLeft = Offset(ox, oy),
            size = Size(vpW, vpH),
            cornerRadius = CornerRadius(sw(4f), sw(4f)),
        )
        drawRoundRect(
            color = (if (comboActive) accentColor else fgColor).copy(alpha = 0.22f),
            topLeft = Offset(ox, oy),
            size = Size(vpW, vpH),
            cornerRadius = CornerRadius(sw(4f), sw(4f)),
            style = Stroke(width = sw(0.9f)),
        )

        // Natural 4200ms blink (150ms duration), skipped on HYPNOTIC_RINGS / BLINK / SLEEPY / active combo
        val renderExpr = if (!comboActive &&
            expression != GotchaExpression.HYPNOTIC_RINGS &&
            expression != GotchaExpression.BLINK &&
            expression != GotchaExpression.SLEEPY &&
            (nowMs % 4200L) >= 4050L
        ) {
            GotchaExpression.BLINK
        } else {
            expression
        }

        val idleCycle = (nowMs % 7500L)
        val idleGx = when {
            idleCycle in 3200L..4099L -> 2.5f
            idleCycle in 4100L..4899L -> -2.5f
            else -> 0f
        }
        val yOffset = sin(phaseRad) * 1.5f
        val lx = 36f + idleGx
        val rx = 92f + idleGx
        val cy = 34f + yOffset

        val effectiveFg = when (expression) {
            GotchaExpression.HAPPY, GotchaExpression.WINK, GotchaExpression.AWAKE -> accentColor
            GotchaExpression.STAR_EYES, GotchaExpression.SPARKLE_PUPIL -> Color(0xFFFBBF24)
            GotchaExpression.GOTCHA_ZERO, GotchaExpression.WINGED_MECHA,
            GotchaExpression.CYBER_SHADES, GotchaExpression.ROBO_SLITS -> Color(0xFF5EEAD4)
            GotchaExpression.FLAME_CROWN, GotchaExpression.MECHA_TRIANGLES -> Color(0xFFFB7185)
            else -> fgColor
        }

        fun fillRBox(x: Float, y: Float, w: Float, h: Float, r: Float, col: Color = effectiveFg) {
            drawRoundRect(
                color = col,
                topLeft = Offset(sx(x), sy(y)),
                size = Size(sw(w), sw(h)),
                cornerRadius = CornerRadius(sw(r), sw(r)),
            )
        }

        fun fillDisc(cx: Float, cy0: Float, r: Float, col: Color = fgColor) {
            drawCircle(color = col, radius = sw(r), center = Offset(sx(cx), sy(cy0)))
        }

        fun strokeDisc(cx: Float, cy0: Float, r: Float, strokeW: Float = 1.3f, col: Color = fgColor) {
            drawCircle(
                color = col,
                radius = sw(r),
                center = Offset(sx(cx), sy(cy0)),
                style = Stroke(width = sw(strokeW)),
            )
        }

        fun fillEllipse(cx: Float, cy0: Float, rx0: Float, ry0: Float, col: Color = fgColor) {
            drawOval(
                color = col,
                topLeft = Offset(sx(cx - rx0), sy(cy0 - ry0)),
                size = Size(sw(rx0 * 2f), sw(ry0 * 2f)),
            )
        }

        fun thickLine(x0: Float, y0: Float, x1: Float, y1: Float, thickness: Float, col: Color = fgColor) {
            drawLine(
                color = col,
                start = Offset(sx(x0), sy(y0)),
                end = Offset(sx(x1), sy(y1)),
                strokeWidth = sw(thickness),
                cap = StrokeCap.Round,
            )
        }

        fun fillTri(x0: Float, y0: Float, x1: Float, y1: Float, x2: Float, y2: Float, col: Color = fgColor) {
            val p = Path().apply {
                moveTo(sx(x0), sy(y0))
                lineTo(sx(x1), sy(y1))
                lineTo(sx(x2), sy(y2))
                close()
            }
            drawPath(p, color = col)
        }

        fun star4Pt(cx: Float, cy0: Float, rx0: Float, ry0: Float, waist: Float, col: Color = fgColor) {
            fillTri(cx, cy0 - ry0, cx - waist, cy0, cx + waist, cy0, col)
            fillTri(cx, cy0 + ry0, cx - waist, cy0, cx + waist, cy0, col)
            fillTri(cx - rx0, cy0, cx, cy0 - waist, cx, cy0 + waist, col)
            fillTri(cx + rx0, cy0, cx, cy0 - waist, cx, cy0 + waist, col)
        }

        when (renderExpr) {
            GotchaExpression.SLEEPY -> {
                fillEllipse(lx, cy + 2f, 13f, 7f)
                fillEllipse(rx, cy + 2f, 13f, 7f)
                fillEllipse(lx, cy - 1f, 14f, 7f, bgColor)
                fillEllipse(rx, cy - 1f, 14f, 7f, bgColor)
                fillRBox(60f, cy + 15f, 8f, 2f, 0.5f)
            }

            GotchaExpression.AWAKE -> {
                fillDisc(lx + 2f, cy, 14f)
                fillDisc(rx - 2f, cy, 14f)
                fillDisc(lx - 2f, cy - 4f, 4f, bgColor)
                fillDisc(lx + 6f, cy + 4f, 2f, bgColor)
                fillDisc(rx - 6f, cy - 4f, 4f, bgColor)
                fillDisc(rx + 2f, cy + 4f, 2f, bgColor)
                fillRBox(lx - 18f, cy + 13f, 7f, 2f, 0.5f, accentColor)
                fillRBox(rx + 11f, cy + 13f, 7f, 2f, 0.5f, accentColor)
            }

            GotchaExpression.BLINK -> {
                fillRBox(lx - 15f, cy - 2f, 30f, 5f, 2f)
                fillRBox(rx - 15f, cy - 2f, 30f, 5f, 2f)
            }

            GotchaExpression.HAPPY -> {
                thickLine(lx - 13f, cy + 5f, lx, cy - 8f, 4f)
                thickLine(lx, cy - 8f, lx + 13f, cy + 5f, 4f)
                thickLine(rx - 13f, cy + 5f, rx, cy - 8f, 4f)
                thickLine(rx, cy - 8f, rx + 13f, cy + 5f, 4f)
                fillRBox(lx - 19f, cy + 11f, 8f, 3f, 1f, accentColor)
                fillRBox(rx + 11f, cy + 11f, 8f, 3f, 1f, accentColor)
            }

            GotchaExpression.WINK -> {
                fillDisc(lx + 2f, cy, 14f)
                fillDisc(lx - 3f, cy - 4f, 4f, bgColor)
                fillDisc(lx + 5f, cy + 4f, 2f, bgColor)
                thickLine(rx - 13f, cy + 4f, rx, cy - 7f, 4f)
                thickLine(rx, cy - 7f, rx + 13f, cy + 4f, 4f)
                fillRBox(60f, cy + 14f, 8f, 2f, 0.5f, accentColor)
            }

            GotchaExpression.GOTCHA_ZERO -> {
                fillRBox(lx - 12f, cy - 16f, 24f, 32f, 9f)
                fillRBox(rx - 12f, cy - 16f, 24f, 32f, 9f)
                fillRBox(58f, cy - 2f, 12f, 4f, 1f, accentColor)
                fillRBox(lx - 5f, cy - 9f, 10f, 18f, 4f, bgColor)
                fillRBox(rx - 5f, cy - 9f, 10f, 18f, 4f, bgColor)
                thickLine(lx - 10f, cy + 8f, lx + 10f, cy - 8f, 2.2f, bgColor)
                thickLine(rx - 10f, cy + 8f, rx + 10f, cy - 8f, 2.2f, bgColor)
            }

            GotchaExpression.WINGED_MECHA -> {
                fillRBox(lx - 13f, cy - 9f, 26f, 18f, 6f)
                fillRBox(rx - 13f, cy - 9f, 26f, 18f, 6f)
                fillTri(lx - 13f, cy - 2f, lx - 23f, cy - 15f, lx - 4f, cy - 9f)
                fillTri(rx + 13f, cy - 2f, rx + 23f, cy - 15f, rx + 4f, cy - 9f)
                thickLine(lx - 8f, cy + 2f, lx + 7f, cy - 3f, 2.2f, bgColor)
                thickLine(rx - 7f, cy - 3f, rx + 8f, cy + 2f, 2.2f, bgColor)
            }

            GotchaExpression.STAR_EYES -> {
                val pulse = ((nowMs / 180L) % 2L).toFloat() * 2f
                star4Pt(lx, cy, 16f + pulse, 16f + pulse, 5f)
                star4Pt(rx, cy, 16f + pulse, 16f + pulse, 5f)
                fillDisc(lx, cy, 2f, bgColor)
                fillDisc(rx, cy, 2f, bgColor)
            }

            GotchaExpression.SPARKLE_PUPIL -> {
                fillDisc(lx + 1f, cy, 15f)
                fillDisc(rx - 1f, cy, 15f)
                star4Pt(lx + 1f, cy, 10f, 10f, 3f, bgColor)
                star4Pt(rx - 1f, cy, 10f, 10f, 3f, bgColor)
                fillDisc(lx - 9f, cy - 9f, 2f, accentColor)
                fillDisc(rx + 9f, cy - 9f, 2f, accentColor)
            }

            GotchaExpression.HYPNOTIC_RINGS -> {
                val pr = ((nowMs / 110L) % 4L).toInt()
                for (r in listOf(16f, 12f, 8f, 4f)) {
                    strokeDisc(lx, cy, r, 1.3f)
                    strokeDisc(rx, cy, r, 1.3f)
                }
                fillDisc(lx, cy, if (pr % 2 == 0) 2.2f else 1.2f, accentColor)
                fillDisc(rx, cy, if (pr % 2 == 0) 1.2f else 2.2f, accentColor)
            }

            GotchaExpression.BORED_LIDS -> {
                fillDisc(lx, cy, 14f)
                fillDisc(rx, cy, 14f)
                fillRBox(lx - 16f, cy - 16f, 32f, 15f, 0f, bgColor)
                fillRBox(rx - 16f, cy - 16f, 32f, 15f, 0f, bgColor)
                fillDisc(lx, cy + 3f, 4f, bgColor)
                fillDisc(rx, cy + 3f, 4f, bgColor)
                thickLine(lx - 15f, cy - 1f, lx + 15f, cy - 1f, 1.4f)
                thickLine(rx - 15f, cy - 1f, rx + 15f, cy - 1f, 1.4f)
                thickLine(58f, cy + 16f, 70f, cy + 16f, 1.4f)
            }

            GotchaExpression.CYBER_SHADES -> {
                fillRBox(lx - 20f, cy - 11f, 36f, 20f, 3f)
                fillRBox(rx - 16f, cy - 11f, 36f, 20f, 3f)
                fillRBox(lx + 16f, cy - 8f, rx - lx - 32f, 5f, 0f)
                thickLine(lx - 14f, cy + 4f, lx - 2f, cy - 7f, 2.2f, bgColor)
                thickLine(lx - 6f, cy + 5f, lx + 4f, cy - 5f, 1.3f, bgColor)
                thickLine(rx - 10f, cy + 4f, rx + 2f, cy - 7f, 2.2f, bgColor)
                thickLine(rx - 2f, cy + 5f, rx + 8f, cy - 5f, 1.3f, bgColor)
            }

            GotchaExpression.SMUG_SMIRK -> {
                fillRBox(lx - 14f, cy - 6f, 28f, 13f, 4f)
                fillRBox(rx - 14f, cy - 10f, 28f, 17f, 5f)
                fillRBox(lx - 15f, cy - 9f, 30f, 6f, 0f, bgColor)
                fillTri(rx - 15f, cy - 11f, rx + 15f, cy - 11f, rx - 15f, cy - 2f, bgColor)
                fillDisc(lx + 3f, cy + 1f, 3f, bgColor)
                fillDisc(rx + 3f, cy, 3f, bgColor)
                thickLine(57f, cy + 15f, 67f, cy + 14f, 2f, accentColor)
                thickLine(67f, cy + 14f, 72f, cy + 10f, 2f, accentColor)
            }

            GotchaExpression.MECHA_TRIANGLES -> {
                fillTri(lx - 18f, cy - 10f, lx + 15f, cy + 2f, lx - 10f, cy + 11f)
                fillTri(rx + 18f, cy - 10f, rx - 15f, cy + 2f, rx + 10f, cy + 11f)
                fillDisc(lx - 3f, cy + 2f, 3f, bgColor)
                fillDisc(rx + 3f, cy + 2f, 3f, bgColor)
            }

            GotchaExpression.CAPSULE_SLANT -> {
                thickLine(lx - 13f, cy - 9f, lx + 11f, cy + 7f, 9f)
                thickLine(rx + 13f, cy - 9f, rx - 11f, cy + 7f, 9f)
                thickLine(lx - 9f, cy - 6f, lx + 7f, cy + 4f, 3.2f, bgColor)
                thickLine(rx + 9f, cy - 6f, rx - 7f, cy + 4f, 3.2f, bgColor)
            }

            GotchaExpression.FLAME_CROWN -> {
                val flicker = ((nowMs / 120L) % 3L).toFloat()
                fillDisc(lx, cy + 2f, 13f)
                fillDisc(rx, cy + 2f, 13f)
                fillTri(lx - 10f, cy - 6f, lx - 4f, cy - 19f - flicker, lx + 3f, cy - 8f, accentColor)
                fillTri(lx, cy - 7f, lx + 7f, cy - 16f + flicker, lx + 12f, cy - 5f, fgColor)
                fillTri(rx - 12f, cy - 5f, rx - 7f, cy - 16f + flicker, rx, cy - 7f, fgColor)
                fillTri(rx - 3f, cy - 8f, rx + 4f, cy - 19f - flicker, rx + 10f, cy - 6f, accentColor)
                fillDisc(lx, cy + 8f, 9f, bgColor)
                fillDisc(rx, cy + 8f, 9f, bgColor)
            }

            GotchaExpression.CRYING_MELT -> {
                fillEllipse(lx, cy - 1f, 14f, 9f)
                fillEllipse(rx, cy - 1f, 14f, 9f)
                fillEllipse(lx, cy + 5f, 13f, 8f, bgColor)
                fillEllipse(rx, cy + 5f, 13f, 8f, bgColor)
                val tear = ((nowMs / 95L) % 14L).toFloat()
                fillRBox(lx - 10f, cy + 4f + tear, 4f, 7f, 1f, accentColor)
                fillRBox(rx + 6f, cy + 4f + ((tear + 7f) % 14f), 4f, 7f, 1f, accentColor)
                val arcPath = Path().apply {
                    arcTo(
                        rect = Rect(sx(59f), sy(cy + 14f), sx(69f), sy(cy + 24f)),
                        startAngleDegrees = 180f,
                        sweepAngleDegrees = 180f,
                        forceMoveTo = true,
                    )
                }
                drawPath(arcPath, color = fgColor, style = Stroke(width = sw(1.5f)))
            }

            GotchaExpression.SKEPTICAL_BROW -> {
                fillRBox(lx - 14f, cy - 8f, 28f, 4f, 1f)
                thickLine(rx - 13f, cy - 10f, rx, cy - 16f, 3f)
                thickLine(rx, cy - 16f, rx + 13f, cy - 9f, 3f)
                fillDisc(lx, cy + 4f, 6f)
                fillDisc(rx, cy + 2f, 8f)
                fillDisc(rx - 2f, cy, 2f, bgColor)
                thickLine(59f, cy + 16f, 69f, cy + 16f, 1.5f)
            }

            GotchaExpression.ROBO_SLITS -> {
                fillRBox(lx - 16f, cy - 8f, 32f, 16f, 3f)
                fillRBox(rx - 16f, cy - 8f, 32f, 16f, 3f)
                fillRBox(lx - 11f, cy - 2f, 22f, 4f, 0f, bgColor)
                fillRBox(rx - 11f, cy - 2f, 22f, 4f, 0f, bgColor)
                fillRBox(lx - 3f, cy - 2f, 6f, 4f, 0f, accentColor)
                fillRBox(rx - 3f, cy - 2f, 6f, 4f, 0f, accentColor)
            }

            GotchaExpression.MINIMAL_DOTS -> {
                fillRBox(lx - 4f, cy - 5f, 8f, 10f, 3f)
                fillRBox(rx - 4f, cy - 5f, 8f, 10f, 3f)
                thickLine(60f, cy + 13f, 68f, cy + 13f, 1.5f)
            }
        }

        // Post-processing shader pass matching `gotcha_apply_shader()` in firmware
        val effectiveShader = when (shader) {
            GotchaShader.AUTO_ECO -> if (batteryPct in 0..29) GotchaShader.DOT_MATRIX else GotchaShader.SCANLINE
            else -> shader
        }

        if (effectiveShader == GotchaShader.SCANLINE || effectiveShader == GotchaShader.DOT_MATRIX) {
            var y = 2f
            while (y < 64f) {
                drawLine(
                    color = bgColor,
                    start = Offset(ox, sy(y)),
                    end = Offset(ox + vpW, sy(y)),
                    strokeWidth = sw(1.05f),
                )
                y += 3f
            }
        }
        if (effectiveShader == GotchaShader.DOT_MATRIX) {
            var x = 2f
            while (x < 128f) {
                drawLine(
                    color = bgColor,
                    start = Offset(sx(x), oy),
                    end = Offset(sx(x), oy + vpH),
                    strokeWidth = sw(1.05f),
                )
                x += 3f
            }
        }
    }

    /**
     * Renders any universal 1024-byte 128x64 LSB-first 1-bit XBM video frame inside the recessed OLED window.
     */
    fun DrawScope.drawXbm128x64Viewport(
        xbm1024: ByteArray,
        shader: GotchaShader,
        batteryPct: Int,
        bgColor: Color,
        fgColor: Color,
        accentColor: Color,
    ) {
        val scale = min(size.width / 128f, size.height / 64f)
        val vpW = 128f * scale
        val vpH = 64f * scale
        val ox = (size.width - vpW) / 2f
        val oy = (size.height - vpH) / 2f

        drawRoundRect(
            color = bgColor,
            topLeft = Offset(ox, oy),
            size = Size(vpW, vpH),
            cornerRadius = CornerRadius(4f * scale, 4f * scale),
        )
        drawRoundRect(
            color = accentColor.copy(alpha = 0.35f),
            topLeft = Offset(ox, oy),
            size = Size(vpW, vpH),
            cornerRadius = CornerRadius(4f * scale, 4f * scale),
            style = Stroke(width = 0.9f * scale),
        )

        val pxSize = Size(scale * 0.96f, scale * 0.96f)
        for (y in 0 until OledVideoCodec.HEIGHT) {
            val rowOffset = y * 16
            val py = oy + y * scale
            for (bx in 0 until 16) {
                val byteVal = xbm1024.getOrElse(rowOffset + bx) { 0 }.toInt() and 0xFF
                if (byteVal != 0) {
                    val baseX = bx shl 3
                    for (bit in 0 until 8) {
                        if (((byteVal ushr bit) and 1) != 0) {
                            drawRect(
                                color = fgColor,
                                topLeft = Offset(ox + (baseX + bit) * scale, py),
                                size = pxSize,
                            )
                        }
                    }
                }
            }
        }

        val effectiveShader = when (shader) {
            GotchaShader.AUTO_ECO -> if (batteryPct in 0..29) GotchaShader.DOT_MATRIX else GotchaShader.SCANLINE
            else -> shader
        }
        if (effectiveShader == GotchaShader.SCANLINE || effectiveShader == GotchaShader.DOT_MATRIX) {
            var y = 2f
            while (y < 64f) {
                drawLine(
                    color = bgColor,
                    start = Offset(ox, oy + y * scale),
                    end = Offset(ox + vpW, oy + y * scale),
                    strokeWidth = 1.05f * scale,
                )
                y += 3f
            }
        }
        if (effectiveShader == GotchaShader.DOT_MATRIX) {
            var x = 2f
            while (x < 128f) {
                drawLine(
                    color = bgColor,
                    start = Offset(ox + x * scale, oy),
                    end = Offset(ox + x * scale, oy + vpH),
                    strokeWidth = 1.05f * scale,
                )
                x += 3f
            }
        }
    }
}
