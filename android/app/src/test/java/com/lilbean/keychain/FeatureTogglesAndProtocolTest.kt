package com.lilbean.keychain

import com.lilbean.keychain.core.model.FeatureToggles
import com.lilbean.keychain.core.protocol.ProtocolCodec
import com.lilbean.keychain.core.protocol.ProtocolConstants
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FeatureTogglesAndProtocolTest {

    @Test
    fun featureToggles_defaultAllTrue_andBitmaskCorrect() {
        val toggles = FeatureToggles()
        assertTrue(toggles.heartbeatSync)
        assertTrue(toggles.tamagotchiCare)
        assertTrue(toggles.micBlowPet)
        assertTrue(toggles.loveNotes)
        assertTrue(toggles.decisionMaker)
        assertTrue(toggles.nightlight)
        assertTrue(toggles.ambientSleep)
        assertTrue(toggles.emergencySos)
        assertTrue(toggles.separationAlert)

        val bitmask = toggles.toBitmask()
        assertEquals(0xFF, bitmask)
    }

    @Test
    fun featureToggles_selectiveBits_matchBitmask() {
        val toggles = FeatureToggles(
            heartbeatSync = true,     // bit 0 (1)
            tamagotchiCare = false,   // bit 1 (0)
            micBlowPet = true,        // bit 2 (4)
            loveNotes = false,        // bit 3 (0)
            decisionMaker = true,     // bit 4 (16)
            nightlight = false,       // bit 5 (0)
            ambientSleep = true,      // bit 6 (64)
            emergencySos = false,     // bit 7 (0)
            separationAlert = true,   // phone only
        )
        val bitmask = toggles.toBitmask()
        // 1 + 4 + 16 + 64 = 85 (0x55)
        assertEquals(85, bitmask)
    }

    @Test
    fun encodeFeatureFlags_matchesOpcodeAndLEFormat() {
        val raw = ProtocolCodec.encodeFeatureFlags(0x0155)
        assertEquals(3, raw.size)
        assertEquals(ProtocolConstants.OWNER_OP_SET_FEATURE_FLAGS.toByte(), raw[0])
        assertEquals(0x55.toByte(), raw[1])
        assertEquals(0x01.toByte(), raw[2])
    }

    @Test
    fun encodeHeartbeatSend_matchesOpcode() {
        val raw = ProtocolCodec.encodeHeartbeatSend()
        assertEquals(1, raw.size)
        assertEquals(ProtocolConstants.OWNER_OP_HEARTBEAT_SEND.toByte(), raw[0])
    }

    @Test
    fun encodeNightlight_matchesOpcodeAndBoolean() {
        val on = ProtocolCodec.encodeNightlight(true)
        assertEquals(2, on.size)
        assertEquals(ProtocolConstants.OWNER_OP_TRIGGER_NIGHTLIGHT.toByte(), on[0])
        assertEquals(1.toByte(), on[1])

        val off = ProtocolCodec.encodeNightlight(false)
        assertEquals(2, off.size)
        assertEquals(ProtocolConstants.OWNER_OP_TRIGGER_NIGHTLIGHT.toByte(), off[0])
        assertEquals(0.toByte(), off[1])
    }
}
