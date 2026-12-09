package com.lilbean.keychain

import com.lilbean.keychain.core.clock.Clock
import com.lilbean.keychain.core.model.ConnectionState
import com.lilbean.keychain.core.model.LinkAuthState
import com.lilbean.keychain.core.monitor.MonitorAction
import com.lilbean.keychain.core.monitor.SeparationMonitor
import com.lilbean.keychain.core.monitor.SeparationMonitorState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SeparationMonitorTest {

    private class FakeClock(
        var epochMs: Long = 1_760_000_000_000L,
        var elapsedMs: Long = 100_000L,
    ) : Clock {
        override fun currentTimeMillis(): Long = epochMs
        override fun elapsedRealtimeMillis(): Long = elapsedMs

        fun advance(ms: Long) {
            epochMs += ms
            elapsedMs += ms
        }
    }

    @Test
    fun gracePeriod_19sNoAlert_21sIssuesOneAlertClearedOnAuthReconnect() {
        val clock = FakeClock()
        val monitor = SeparationMonitor(clock)
        monitor.setPaired(true)
        assertEquals(
            MonitorAction.NONE,
            monitor.onLinkStateChanged(ConnectionState.CONNECTED, LinkAuthState.BONDED_OWNER_AUTH),
        )

        // Disconnect starts outage grace period
        assertEquals(
            MonitorAction.NONE,
            monitor.onLinkStateChanged(ConnectionState.RECONNECTING, LinkAuthState.UNAUTHENTICATED),
        )

        // 19s continuous disconnect -> still within 20s grace period
        clock.advance(19_000L)
        assertEquals(MonitorAction.NONE, monitor.evaluateTick())

        // 21s continuous disconnect -> issues ONE alert
        clock.advance(2_000L)
        assertEquals(MonitorAction.SHOW_SEPARATION_ALERT, monitor.evaluateTick())
        assertTrue(monitor.state.outageAlertIssued)

        // Further ticks during same outage do NOT re-issue alert
        clock.advance(30_000L)
        assertEquals(MonitorAction.NONE, monitor.evaluateTick())

        // Unauthenticated link must NOT clear alert
        assertEquals(
            MonitorAction.NONE,
            monitor.onLinkStateChanged(ConnectionState.CONNECTED, LinkAuthState.UNAUTHENTICATED),
        )
        assertTrue(monitor.state.outageAlertIssued)

        // Authenticated owner reconnect clears alert
        assertEquals(
            MonitorAction.CLEAR_SEPARATION_ALERT,
            monitor.onLinkStateChanged(ConnectionState.CONNECTED, LinkAuthState.BONDED_OWNER_AUTH),
        )
        assertFalse(monitor.state.outageAlertIssued)
    }

    @Test
    fun briefReconnectBefore20s_resetsGracePeriod() {
        val clock = FakeClock()
        val monitor = SeparationMonitor(clock)
        monitor.setPaired(true)
        monitor.onLinkStateChanged(ConnectionState.DISCONNECTED, LinkAuthState.UNAUTHENTICATED)
        clock.advance(18_000L)
        assertEquals(MonitorAction.NONE, monitor.evaluateTick())

        // Reconnects & authenticates before 20s
        assertEquals(
            MonitorAction.NONE,
            monitor.onLinkStateChanged(ConnectionState.CONNECTED, LinkAuthState.BONDED_OWNER_AUTH),
        )

        // Disconnects again; needs a full fresh 20s
        monitor.onLinkStateChanged(ConnectionState.DISCONNECTED, LinkAuthState.UNAUTHENTICATED)
        clock.advance(19_000L)
        assertEquals(MonitorAction.NONE, monitor.evaluateTick())
        clock.advance(1_000L)
        assertEquals(MonitorAction.SHOW_SEPARATION_ALERT, monitor.evaluateTick())
    }

    @Test
    fun pauseExpiry_suppressesUntilDeadlineThenRestoresMonitoring() {
        val clock = FakeClock()
        val monitor = SeparationMonitor(clock)
        monitor.setPaired(true)
        monitor.pauseAlertsUntil(clock.epochMs + 60_000L)

        monitor.onLinkStateChanged(ConnectionState.DISCONNECTED, LinkAuthState.UNAUTHENTICATED)
        clock.advance(30_000L)
        // Past 20s grace, but paused until +60s
        assertEquals(MonitorAction.NONE, monitor.evaluateTick())
        assertTrue(monitor.state.isPaused(clock.epochMs))

        // Advance past pause expiry (+30s more -> total 60s)
        clock.advance(30_000L)
        assertEquals(MonitorAction.SHOW_SEPARATION_ALERT, monitor.evaluateTick())
        assertFalse(monitor.state.isPaused(clock.epochMs))
    }

    @Test
    fun otaRebootSuppression_suppressesFor60sThenRestoresOrdinaryMonitoringOnTimeout() {
        val clock = FakeClock()
        val monitor = SeparationMonitor(clock)
        monitor.setPaired(true)
        monitor.onLinkStateChanged(ConnectionState.CONNECTED, LinkAuthState.BONDED_OWNER_AUTH)

        // OTA reboot starts 60s suppression window
        monitor.beginOtaRebootSuppression()
        monitor.onLinkStateChanged(ConnectionState.RECONNECTING, LinkAuthState.UNAUTHENTICATED)

        // At 59s, still suppressed even though disconnected > 20s
        clock.advance(59_000L)
        assertTrue(monitor.state.isOtaRebootSuppressed(clock.elapsedMs))
        assertEquals(MonitorAction.NONE, monitor.evaluateTick())

        // At 60s, bounded OTA suppression times out and restores ordinary monitoring
        clock.advance(1_000L)
        assertEquals(MonitorAction.SHOW_SEPARATION_ALERT, monitor.evaluateTick())
        assertFalse(monitor.state.isOtaRebootSuppressed(clock.elapsedMs))
    }

    @Test
    fun processRecreationRestore_preservesOutagePauseAndOtaState() {
        val clock = FakeClock(epochMs = 2_000_000_000L, elapsedMs = 500_000L)
        val savedState = SeparationMonitorState(
            paired = true,
            isAuthenticatedConnected = false,
            disconnectedSinceElapsedMs = 485_000L, // 15s ago
            outageAlertIssued = false,
            pauseUntilEpochMs = null,
            expectedOtaRebootUntilElapsedMs = null,
        )

        val recreated = SeparationMonitor(clock, savedState)
        assertEquals(MonitorAction.NONE, recreated.evaluateTick())

        // 5s later (15 + 5 = 20s) -> alert fires cleanly after recreation
        clock.advance(5_000L)
        assertEquals(MonitorAction.SHOW_SEPARATION_ALERT, recreated.evaluateTick())

        // If already issued before process death, recreated monitor does not duplicate
        val recreatedAfterAlert = SeparationMonitor(clock, recreated.state)
        assertEquals(MonitorAction.NONE, recreatedAfterAlert.evaluateTick())
    }
}
