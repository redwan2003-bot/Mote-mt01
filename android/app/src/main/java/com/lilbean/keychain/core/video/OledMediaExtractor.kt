package com.lilbean.keychain.core.video

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Movie
import android.graphics.Paint
import android.graphics.Rect
import android.media.MediaMetadataRetriever
import android.net.Uri
import kotlin.math.min

data class ExtractedOledClip(
    val title: String,
    val framesXbm: List<ByteArray>,
    val frameDelayMs: Long,
)

/**
 * Converts any user-picked Android MP4/WebM video, Animated GIF, or Image URI
 * into 128x64 1-bit Atkinson-dithered XBM frames ready for OLED playback & BLE streaming.
 */
object OledMediaExtractor {

    fun loadFromUri(
        context: Context,
        uri: Uri,
        displayName: String?,
        invert: Boolean = false,
        maxFrames: Int = 72,
    ): Result<ExtractedOledClip> {
        return runCatching {
            val mime = context.contentResolver.getType(uri)?.lowercase().orEmpty()
            val label = displayName?.takeIf { it.isNotBlank() } ?: "CUSTOM CLIP"

            when {
                mime.startsWith("video/") || label.endsWith(".mp4", true) || label.endsWith(".webm", true) -> {
                    extractVideoFrames(context, uri, label, invert, maxFrames)
                }
                mime == "image/gif" || label.endsWith(".gif", true) -> {
                    extractGifFrames(context, uri, label, invert, maxFrames)
                }
                else -> {
                    extractSingleImage(context, uri, label, invert)
                }
            }
        }
    }

    private fun extractVideoFrames(
        context: Context,
        uri: Uri,
        title: String,
        invert: Boolean,
        maxFrames: Int,
    ): ExtractedOledClip {
        val retriever = MediaMetadataRetriever()
        try {
            retriever.setDataSource(context, uri)
            val durMs = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
                ?.toLongOrNull()
                ?.coerceAtLeast(200L) ?: 3_000L
            val stepMs = 100L // 10 FPS smooth BLE stream
            val totalFrames = ((durMs / stepMs).toInt()).coerceIn(1, maxFrames)
            val frames = ArrayList<ByteArray>(totalFrames)
            for (i in 0 until totalFrames) {
                val timeUs = i * stepMs * 1_000L
                val bmp = retriever.getFrameAtTime(timeUs, MediaMetadataRetriever.OPTION_CLOSEST)
                    ?: retriever.getFrameAtTime(timeUs, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                if (bmp != null) {
                    frames.add(bitmapToXbm(bmp, invert))
                    bmp.recycle()
                }
            }
            require(frames.isNotEmpty()) { "Could not decode frames from selected video." }
            return ExtractedOledClip(title = title, framesXbm = frames, frameDelayMs = stepMs)
        } finally {
            try {
                retriever.release()
            } catch (_: Exception) {
            }
        }
    }

    @Suppress("DEPRECATION")
    private fun extractGifFrames(
        context: Context,
        uri: Uri,
        title: String,
        invert: Boolean,
        maxFrames: Int,
    ): ExtractedOledClip {
        val bytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
            ?: error("Unable to read GIF file")
        val movie = Movie.decodeByteArray(bytes, 0, bytes.size)
        if (movie == null || movie.width() <= 0 || movie.height() <= 0) {
            return extractSingleImage(context, uri, title, invert)
        }
        val dur = movie.duration().takeIf { it > 0 } ?: 1_200
        val stepMs = 90L
        val count = (dur / stepMs.toInt()).coerceIn(1, maxFrames)
        val canvasBmp = Bitmap.createBitmap(movie.width(), movie.height(), Bitmap.Config.ARGB_8888)
        val canvas = Canvas(canvasBmp)
        val frames = ArrayList<ByteArray>(count)
        for (i in 0 until count) {
            canvas.drawColor(Color.BLACK)
            movie.setTime(((i * stepMs) % dur).toInt())
            movie.draw(canvas, 0f, 0f)
            frames.add(bitmapToXbm(canvasBmp, invert))
        }
        canvasBmp.recycle()
        return ExtractedOledClip(title = title, framesXbm = frames, frameDelayMs = stepMs)
    }

    private fun extractSingleImage(
        context: Context,
        uri: Uri,
        title: String,
        invert: Boolean,
    ): ExtractedOledClip {
        val bmp = context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it) }
            ?: error("Could not decode selected image")
        val xbm = bitmapToXbm(bmp, invert)
        bmp.recycle()
        return ExtractedOledClip(title = title, framesXbm = listOf(xbm), frameDelayMs = 250L)
    }

    fun bitmapToXbm(src: Bitmap, invert: Boolean = false): ByteArray {
        val target = Bitmap.createBitmap(OledVideoCodec.WIDTH, OledVideoCodec.HEIGHT, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(target)
        canvas.drawColor(Color.BLACK)

        // Letterbox / center-fit preserving aspect ratio on 128x64 OLED
        val scale = min(
            OledVideoCodec.WIDTH.toFloat() / src.width.coerceAtLeast(1).toFloat(),
            OledVideoCodec.HEIGHT.toFloat() / src.height.coerceAtLeast(1).toFloat(),
        )
        val dw = (src.width * scale).toInt().coerceAtLeast(1)
        val dh = (src.height * scale).toInt().coerceAtLeast(1)
        val dx = (OledVideoCodec.WIDTH - dw) / 2
        val dy = (OledVideoCodec.HEIGHT - dh) / 2
        val paint = Paint(Paint.FILTER_BITMAP_FLAG)
        canvas.drawBitmap(src, null, Rect(dx, dy, dx + dw, dy + dh), paint)

        val pixels = IntArray(OledVideoCodec.WIDTH * OledVideoCodec.HEIGHT)
        target.getPixels(pixels, 0, OledVideoCodec.WIDTH, 0, 0, OledVideoCodec.WIDTH, OledVideoCodec.HEIGHT)
        target.recycle()

        val luma = IntArray(pixels.size) { i ->
            val c = pixels[i]
            val r = (c ushr 16) and 0xFF
            val g = (c ushr 8) and 0xFF
            val b = c and 0xFF
            (r * 77 + g * 150 + b * 29) ushr 8
        }
        return OledVideoCodec.ditherLumaToXbm(luma, threshold = 120, invert = invert)
    }
}
