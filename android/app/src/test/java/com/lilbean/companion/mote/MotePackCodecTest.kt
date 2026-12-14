package com.lilbean.companion.mote

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MotePackCodecTest {
    @Test
    fun roundTripMsbFirstAllPitches() {
        for (pitch in 4..12) {
            val (cols, rows, rowBytes) = MotePackCodec.gridDimensions(pitch)
            val grid = BooleanArray(cols * rows) { idx -> (idx % 3 == 0) || (idx % 7 == 0) }
            val packed = MotePackCodec.packMsbFirst(grid, cols, rows)
            assertEquals(rows * rowBytes, packed.size)
            val unpacked = MotePackCodec.unpackMsbFirst(packed, cols, rows)
            assertArrayEquals("Mismatch at pitch=$pitch", grid, unpacked)
        }
    }

    @Test
    fun bleChunkingRespectsMaxSize() {
        val payload = ByteArray(1300) { (it and 0xFF).toByte() }
        val chunks = MotePackCodec.chunkForBle(payload, 512)
        assertEquals(3, chunks.size)
        assertEquals(512, chunks[0].size)
        assertEquals(512, chunks[1].size)
        assertEquals(276, chunks[2].size)
        assertTrue(MotePackCodec.crc32(payload) != 0L)
    }
}
