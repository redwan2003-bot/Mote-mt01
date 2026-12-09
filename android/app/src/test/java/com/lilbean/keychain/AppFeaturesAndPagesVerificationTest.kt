package com.lilbean.keychain

import com.lilbean.keychain.core.clock.Clock
import com.lilbean.keychain.core.model.BatteryState
import com.lilbean.keychain.core.model.BeanMood
import com.lilbean.keychain.core.model.ConnectionState
import com.lilbean.keychain.core.model.DeviceInfo
import com.lilbean.keychain.core.model.DeviceMode
import com.lilbean.keychain.core.model.DeviceStatus
import com.lilbean.keychain.core.model.FeatureToggles
import com.lilbean.keychain.core.model.LinkAuthState
import com.lilbean.keychain.core.model.PersistedAppState
import com.lilbean.keychain.core.monitor.MonitorAction
import com.lilbean.keychain.core.monitor.SeparationMonitor
import com.lilbean.keychain.core.protocol.ProtocolCodec
import com.lilbean.keychain.core.protocol.ProtocolConstants
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AppFeaturesAndPagesVerificationTest {

    private class FakeClock(
        var epochMs: Long = 1_760_000_000_000L,
        var elapsedMs: Long = 50_000L,
    ) : Clock {
        override fun currentTimeMillis(): Long = epochMs
        override fun elapsedRealtimeMillis(): Long = elapsedMs

        fun advance(ms: Long) {
            epochMs += ms
            elapsedMs += ms
        }
    }

    @Test
    fun testHomeScreenControls_wireProtocolCorrectness() {
        // 1. Ping Find
        val pingPkt = ProtocolCodec.encodePingFind()
        assertEquals(1, pingPkt.size)
        assertEquals(ProtocolConstants.OWNER_OP_PING_FIND.toByte(), pingPkt[0])

        // 2. Couple Heartbeat Sync Send
        val hbPkt = ProtocolCodec.encodeHeartbeatSend()
        assertEquals(1, hbPkt.size)
        assertEquals(ProtocolConstants.OWNER_OP_HEARTBEAT_SEND.toByte(), hbPkt[0])

        // 3. Mood Selection
        for (mood in listOf(BeanMood.NORMAL, BeanMood.HAPPY, BeanMood.SLEEPY, BeanMood.EXCITED, BeanMood.LOVE)) {
            val moodPkt = ProtocolCodec.encodeSetMood(mood)
            assertEquals(2, moodPkt.size)
            assertEquals(ProtocolConstants.OWNER_OP_SET_MOOD.toByte(), moodPkt[0])
            assertEquals(mood.id.toByte(), moodPkt[1])
        }

        // 4. Nightlight Mode (OLED white floodlight)
        val nightOn = ProtocolCodec.encodeNightlight(true)
        assertEquals(2, nightOn.size)
        assertEquals(ProtocolConstants.OWNER_OP_TRIGGER_NIGHTLIGHT.toByte(), nightOn[0])
        assertEquals(1.toByte(), nightOn[1])

        val nightOff = ProtocolCodec.encodeNightlight(false)
        assertEquals(2, nightOff.size)
        assertEquals(ProtocolConstants.OWNER_OP_TRIGGER_NIGHTLIGHT.toByte(), nightOff[0])
        assertEquals(0.toByte(), nightOff[1])

        // 5. Daily Love Note Slot Encoding (0..19)
        val notePkt = ProtocolCodec.encodeSetLoveNote(0, "You're my favorite human in the universe! <3")
        assertEquals(ProtocolConstants.OWNER_SET_LOVE_NOTE_SIZE, notePkt.size)
        assertEquals(ProtocolConstants.OWNER_OP_SET_LOVE_NOTE.toByte(), notePkt[0])
        assertEquals(0.toByte(), notePkt[1])
        val noteStr = String(notePkt, 2, 47, Charsets.UTF_8).trimEnd('\u0000')
        assertEquals("You're my favorite human in the universe! <3", noteStr)

        // 6. Decision Maker Choices (2..8 options)
        val choices = listOf("Pizza", "Coffee", "Boba", "Cuddles", "Movie Night")
        val decisionPkt = ProtocolCodec.encodeSetDecision(choices)
        assertEquals(ProtocolConstants.OWNER_SET_DECISION_SIZE, decisionPkt.size)
        assertEquals(ProtocolConstants.OWNER_OP_SET_DECISION_ITEMS.toByte(), decisionPkt[0])
        assertEquals(5.toByte(), decisionPkt[1])
        for (i in choices.indices) {
            val choiceStr = String(decisionPkt, 2 + i * 16, 15, Charsets.UTF_8).trimEnd('\u0000')
            assertEquals(choices[i], choiceStr)
        }
    }

    @Test
    fun testDeviceSettingsScreen_featureToggles_andPersistedState() {
        var toggles = FeatureToggles()
        // Default: all 9 features active
        assertEquals(0xFF, toggles.toBitmask())

        // 1. Toggle Personal Security SOS
        toggles = toggles.copy(emergencySos = false)
        assertEquals(0x7F, toggles.toBitmask())
        toggles = toggles.copy(emergencySos = true)

        // 2. Toggle Couple Heartbeat Sync
        toggles = toggles.copy(heartbeatSync = false)
        assertEquals(0xFE, toggles.toBitmask())
        toggles = toggles.copy(heartbeatSync = true)

        // 3. Toggle Tamagotchi Care
        toggles = toggles.copy(tamagotchiCare = false)
        assertEquals(0xFD, toggles.toBitmask())
        toggles = toggles.copy(tamagotchiCare = true)

        // 4. Toggle Mic Blow Pet
        toggles = toggles.copy(micBlowPet = false)
        assertEquals(0xFB, toggles.toBitmask())
        toggles = toggles.copy(micBlowPet = true)

        // 5. Toggle Love Notes
        toggles = toggles.copy(loveNotes = false)
        assertEquals(0xF7, toggles.toBitmask())
        toggles = toggles.copy(loveNotes = true)

        // 6. Toggle Decision Maker
        toggles = toggles.copy(decisionMaker = false)
        assertEquals(0xEF, toggles.toBitmask())
        toggles = toggles.copy(decisionMaker = true)

        // 7. Toggle Nightlight
        toggles = toggles.copy(nightlight = false)
        assertEquals(0xDF, toggles.toBitmask())
        toggles = toggles.copy(nightlight = true)

        // 8. Toggle Ambient Sleep
        toggles = toggles.copy(ambientSleep = false)
        assertEquals(0xBF, toggles.toBitmask())
        toggles = toggles.copy(ambientSleep = true)

        // 9. Toggle Separation Alert (phone-only, bitmask unaffected)
        toggles = toggles.copy(separationAlert = false)
        assertEquals(0xFF, toggles.toBitmask())
        assertFalse(toggles.separationAlert)

        // 10. Dual Hardware Skin (Ceramic Stone vs Matte Obsidian) & Love Note preview state
        val defaultState = PersistedAppState()
        assertFalse(defaultState.obsidianNightSkin)
        assertEquals("FAVORITE HUMAN <3", defaultState.lastLoveNotePreview)
        val nightState = defaultState.copy(obsidianNightSkin = true, lastLoveNotePreview = "POOKIE <3", lastLoveNoteSlot = 2)
        assertTrue(nightState.obsidianNightSkin)
        assertEquals("POOKIE <3", nightState.lastLoveNotePreview)
        assertEquals(2, nightState.lastLoveNoteSlot)
    }

    @Test
    fun testSeparationMonitoring_pauseAndResumeLogic() {
        val clock = FakeClock()
        val monitor = SeparationMonitor(clock)
        monitor.setPaired(true)

        // Link loss
        monitor.onLinkStateChanged(ConnectionState.RECONNECTING, LinkAuthState.UNAUTHENTICATED)

        // Pause for 30 minutes
        val pauseUntil = clock.epochMs + 30 * 60_000L
        monitor.pauseAlertsUntil(pauseUntil)

        // Advance 21 seconds (normally would alert)
        clock.advance(21_000L)
        assertEquals(MonitorAction.NONE, monitor.evaluateTick())

        // Resume alerts -> triggers separation alert because >20s has passed
        val resumeAction = monitor.resumeAlerts()
        assertEquals(MonitorAction.SHOW_SEPARATION_ALERT, resumeAction)

        // Reconnect clears alert
        assertEquals(MonitorAction.CLEAR_SEPARATION_ALERT, monitor.onLinkStateChanged(ConnectionState.CONNECTED, LinkAuthState.BONDED_OWNER_AUTH))
    }

    @Test
    fun testEmergencyFinderContact_validationAndEncoding() {
        val phone = "+8801849630774"
        val regex = Regex("[+]?[0-9][0-9 ()-]{2,17}")
        assertTrue(phone.matches(regex))

        val pkt = ProtocolCodec.encodeSetFinderPhone(phone)
        assertEquals(ProtocolConstants.OWNER_SET_FINDER_PHONE_SIZE, pkt.size)
        assertEquals(ProtocolConstants.OWNER_OP_SET_FINDER_PHONE.toByte(), pkt[0])
        val parsedPhone = String(pkt, 1, phone.length, Charsets.UTF_8)
        assertEquals(phone, parsedPhone)
        assertEquals(0.toByte(), pkt[1 + phone.length])
    }
}
