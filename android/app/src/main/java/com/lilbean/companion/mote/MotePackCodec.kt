package com.lilbean.companion.mote

import java.util.zip.CRC32
import kotlin.math.ceil
import kotlin.math.floor

object MotePackCodec {
    const val DISPLAY_W = 240
    const val DISPLAY_H = 280
    const val CORNER_RADIUS_PX = 39
    const val MAX_BLE_CHUNK_BYTES = 512

    fun gridDimensions(pitchPx: Int): Triple<Int, Int, Int> {
        val cols = floor(DISPLAY_W.toDouble() / pitchPx).toInt()
        val rows = floor(DISPLAY_H.toDouble() / pitchPx).toInt()
        val rowBytes = ceil(cols / 8.0).toInt()
        return Triple(cols, rows, rowBytes)
    }

    /** Canonical MSB-first bitmask packer: byte_idx = gy * row_bytes + (gx >> 3), mask = 0x80 >> (gx & 7) */
    fun packMsbFirst(grid: BooleanArray, cols: Int, rows: Int): ByteArray {
        val rowBytes = ceil(cols / 8.0).toInt()
        val out = ByteArray(rows * rowBytes)
        for (gy in 0 until rows) {
            for (gx in 0 until cols) {
                if (grid[gy * cols + gx]) {
                    val idx = gy * rowBytes + (gx shr 3)
                    out[idx] = (out[idx].toInt() or (0x80 shr (gx and 7))).toByte()
                }
            }
        }
        return out
    }

    fun unpackMsbFirst(data: ByteArray, cols: Int, rows: Int): BooleanArray {
        val rowBytes = ceil(cols / 8.0).toInt()
        val out = BooleanArray(cols * rows)
        for (gy in 0 until rows) {
            for (gx in 0 until cols) {
                val idx = gy * rowBytes + (gx shr 3)
                if (idx < data.size) {
                    out[gy * cols + gx] = (data[idx].toInt() and (0x80 shr (gx and 7))) != 0
                }
            }
        }
        return out
    }

    fun crc32(bytes: ByteArray): Long {
        val crc = CRC32()
        crc.update(bytes)
        return crc.value
    }

    fun chunkForBle(payload: ByteArray, mtuPayload: Int = MAX_BLE_CHUNK_BYTES): List<ByteArray> {
        val step = mtuPayload.coerceIn(20, MAX_BLE_CHUNK_BYTES)
        val chunks = mutableListOf<ByteArray>()
        var offset = 0
        while (offset < payload.size) {
            val end = (offset + step).coerceAtMost(payload.size)
            chunks.add(payload.copyOfRange(offset, end))
            offset = end
        }
        return chunks
    }
}
