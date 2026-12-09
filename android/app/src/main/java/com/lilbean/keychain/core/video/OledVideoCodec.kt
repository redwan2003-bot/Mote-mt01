package com.lilbean.keychain.core.video

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin

/**
 * Pure-JVM 128x64 1-bit Atkinson ditherer & procedural clip generator
 * producing U8g2-compatible LSB-first 1024-byte XBM frames.
 */
object OledVideoCodec {
    const val WIDTH = 128
    const val HEIGHT = 64
    const val FRAME_BYTES = 1024

    fun ditherLumaToXbm(
        luma128x64: IntArray,
        threshold: Int = 124,
        invert: Boolean = false,
    ): ByteArray {
        require(luma128x64.size == WIDTH * HEIGHT) {
            "Expected ${WIDTH * HEIGHT} luma samples, got ${luma128x64.size}"
        }
        val work = IntArray(WIDTH * HEIGHT) { i ->
            val v = luma128x64[i].coerceIn(0, 255)
            if (invert) 255 - v else v
        }
        val xbm = ByteArray(FRAME_BYTES)

        fun addErr(x: Int, y: Int, delta: Int) {
            if (x in 0 until WIDTH && y in 0 until HEIGHT) {
                val idx = y * WIDTH + x
                work[idx] = (work[idx] + delta).coerceIn(0, 255)
            }
        }

        for (y in 0 until HEIGHT) {
            for (x in 0 until WIDTH) {
                val idx = y * WIDTH + x
                val oldVal = work[idx]
                val bitOn = oldVal >= threshold
                val newVal = if (bitOn) 255 else 0
                if (bitOn) {
                    val byteIdx = y * 16 + (x ushr 3)
                    xbm[byteIdx] = (xbm[byteIdx].toInt() or (1 shl (x and 7))).toByte()
                }
                // Atkinson dithering: diffuse 6/8 of quantization error for crisp high-contrast edges
                val err8 = (oldVal - newVal) / 8
                if (err8 != 0) {
                    addErr(x + 1, y, err8)
                    addErr(x + 2, y, err8)
                    addErr(x - 1, y + 1, err8)
                    addErr(x, y + 1, err8)
                    addErr(x + 1, y + 1, err8)
                    addErr(x, y + 2, err8)
                }
            }
        }
        return xbm
    }

    fun getPixel(xbm1024: ByteArray, x: Int, y: Int): Boolean {
        if (x !in 0 until WIDTH || y !in 0 until HEIGHT || xbm1024.size < FRAME_BYTES) return false
        val byteIdx = y * 16 + (x ushr 3)
        return ((xbm1024[byteIdx].toInt() ushr (x and 7)) and 1) != 0
    }

    /**
     * Built-in 24-frame procedural 1-bit clips ("BATMAN", "STARFIELD", "HEARTWAVE")
     * so users can test universal video streaming instantly even without a local MP4/GIF file.
     */
    fun generatePresetClip(presetId: String, frameCount: Int = 24): List<ByteArray> {
        return (0 until frameCount).map { f ->
            val t = f.toDouble() / frameCount.toDouble() * 2.0 * PI
            val xbm = ByteArray(FRAME_BYTES)
            fun setPx(x: Int, y: Int) {
                if (x in 0 until WIDTH && y in 0 until HEIGHT) {
                    val b = y * 16 + (x ushr 3)
                    xbm[b] = (xbm[b].toInt() or (1 shl (x and 7))).toByte()
                }
            }

            when (presetId) {
                "BATMAN" -> {
                    // Animated Night Gotham Searchlight + Iconic Bat Emblem Silhouette
                    val cx = 64.0 + sin(t) * 10.0
                    val cy = 32.0 + cos(t * 2.0) * 4.0
                    val rx = 44.0
                    val ry = 21.0
                    for (y in 0 until HEIGHT) {
                        for (x in 0 until WIDTH) {
                            val nx = (x - cx) / rx
                            val ny = (y - cy) / ry
                            val dOval = nx * nx + ny * ny
                            if (dOval <= 1.0) {
                                // Spotlight oval lit; carve black bat silhouette inside
                                val bx = abs(nx)
                                val wing = ny > -0.45 && ny < 0.45 && bx < 0.82
                                val upperScallop = (bx > 0.22 && ny < -0.25 + (bx - 0.22) * 0.55)
                                val lowerScallop1 = (bx in 0.12..0.42 && ny > 0.38 - abs(bx - 0.27) * 1.4)
                                val lowerScallop2 = (bx in 0.42..0.78 && ny > 0.30 - abs(bx - 0.60) * 1.1)
                                val headEars = (bx < 0.14 && ny in -0.58..0.25 && !(bx < 0.06 && ny < -0.38))
                                val inBat = (wing && !upperScallop && !lowerScallop1 && !lowerScallop2) || headEars
                                if (!inBat) {
                                    setPx(x, y)
                                }
                            } else if (dOval <= 1.12) {
                                // Outer searchlight rim
                                if ((x + y) % 2 == 0) setPx(x, y)
                            }
                        }
                    }
                }

                "LOVE_ME_NOT" -> {
                    // Animated Petal-Plucking Romantic Frame + Floating Hearts ("Love Me Not" Mode)
                    for (x in 3 until 125) { setPx(x, 3); setPx(x, 60) }
                    for (y in 3 until 61) { setPx(3, y); setPx(124, y) }
                    val petalsLeft = 6 - ((f * 6) / frameCount).coerceIn(0, 5)
                    val cx = 34.0
                    val cy = 32.0
                    for (y in 12..52) {
                        for (x in 14..54) {
                            val dx = x - cx
                            val dy = y - cy
                            val r = hypot(dx, dy)
                            if (r <= 5.5) {
                                setPx(x, y)
                            } else if (r in 6.5..17.5) {
                                val ang = ((kotlin.math.atan2(dy, dx) + PI) / (2.0 * PI) * 6.0).toInt() % 6
                                if (ang < petalsLeft) {
                                    val petalCenter = (ang + 0.5) * (2.0 * PI / 6.0) - PI
                                    val px = cx + cos(petalCenter) * 11.5
                                    val py = cy + sin(petalCenter) * 11.5
                                    if (hypot(x - px, y - py) <= 5.2) setPx(x, y)
                                }
                            }
                        }
                    }
                    // Pulsing twin hearts on the right side
                    for (hc in listOf(84.0 to (26.0 + sin(t) * 3.0), 106.0 to (37.0 - sin(t) * 3.0))) {
                        for (y in 10..54) {
                            for (x in 66..120) {
                                val nx = (x - hc.first) / 9.5
                                val ny = -(y - hc.second) / 9.0
                                val eq = nx * nx + ny * ny - 1.0
                                if (eq * eq * eq - nx * nx * ny * ny * ny <= 0.0) setPx(x, y)
                            }
                        }
                    }
                }

                "STARFIELD" -> {
                    // 3D Warp-Speed Hyperspace Starfield
                    for (s in 0 until 42) {
                        val angle = s * 2.39996
                        val speed = 0.4 + (s % 5) * 0.18
                        val prog = ((f.toDouble() / frameCount.toDouble()) * speed + (s * 0.07)) % 1.0
                        val r = 2.0 + prog * prog * 68.0
                        val sx = (64.0 + cos(angle) * r).toInt()
                        val sy = (32.0 + sin(angle) * r * 0.55).toInt()
                        setPx(sx, sy)
                        if (r > 24.0) {
                            setPx((64.0 + cos(angle) * (r - 3.0)).toInt(), (32.0 + sin(angle) * (r - 3.0) * 0.55).toInt())
                        }
                    }
                }

                else -> {
                    // "HEARTWAVE": Expanding Romantic Pulse Heart Wave for Tatai
                    val scale = 0.85 + sin(t) * 0.18
                    for (y in 0 until HEIGHT) {
                        for (x in 0 until WIDTH) {
                            val nx = ((x - 64.0) / (22.0 * scale))
                            val ny = -((y - 35.0) / (20.0 * scale))
                            val eq = (nx * nx + ny * ny - 1.0)
                            val heart = eq * eq * eq - nx * nx * ny * ny * ny
                            if (heart <= 0.0) {
                                setPx(x, y)
                            } else {
                                val dist = hypot(x - 64.0, (y - 34.0) * 1.3)
                                val ring = ((dist - f * 2.5) % 18.0 + 18.0) % 18.0
                                if (ring < 1.6) setPx(x, y)
                            }
                        }
                    }
                }
            }
            xbm
        }
    }
}
