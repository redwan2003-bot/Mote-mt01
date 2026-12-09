package com.lilbean.keychain.core.monitor

import com.lilbean.keychain.core.clock.Clock
import com.lilbean.keychain.core.model.ConnectionState
import com.lilbean.keychain.core.model.LinkAuthState
import com.lilbean.keychain.core.protocol.ProtocolConstants

enum class MonitorAction {
    NONE,
    SHOW_SEPARATION_ALERT,
    CLEAR_SEPARATION_ALERT,
}

data class SeparationMonitorState(
    val paired: Boolean = false,
    val isAuthenticatedConnected: Boolean = false,
    val disconnectedSinceElapsedMs: Long? = null,
    val outageAlertIssued: Boolean = false,
    val pauseUntilEpochMs: Long? = null,
    val expectedOtaRebootUntilElapsedMs: Long? = null,
) {
    fun isPaused(nowEpochMs: Long): Boolean =
        pauseUntilEpochMs != null && nowEpochMs < pauseUntilEpochMs

    fun isOtaRebootSuppressed(nowElapsedMs: Long): Boolean =
        expectedOtaRebootUntilElapsedMs != null && nowElapsedMs < expectedOtaRebootUntilElapsedMs
}

/**
 * Deterministic state machine for Lil Bean separation alerts, pause expiry,
 * bounded 60s OTA reboot alert suppression, and process recreation recovery.
 */
class SeparationMonitor(
    private val clock: Clock,
    initialState: SeparationMonitorState = SeparationMonitorState(),
) {
    var state: SeparationMonitorState = normalizeRecreatedState(initialState)
        private set

    private fun normalizeRecreatedState(initial: SeparationMonitorState): SeparationMonitorState {
        val nowElapsed = clock.elapsedRealtimeMillis()
        val nowEpoch = clock.currentTimeMillis()
        // If phone rebooted (monotonic elapsedRealtime reset below stored timestamps), clamp cleanly.
        val normalizedDisconnect = initial.disconnectedSinceElapsedMs?.let {
            if (it > nowElapsed) nowElapsed else it
        }
        val normalizedOta = initial.expectedOtaRebootUntilElapsedMs?.let {
            if (it - nowElapsed > ProtocolConstants.OTA_REBOOT_SUPPRESSION_WINDOW_MS) {
                nowElapsed + ProtocolConstants.OTA_REBOOT_SUPPRESSION_WINDOW_MS
            } else {
                it
            }
        }
        val normalizedPause = initial.pauseUntilEpochMs?.let {
            if (nowEpoch >= it) null else it
        }
        return initial.copy(
            disconnectedSinceElapsedMs = normalizedDisconnect,
            expectedOtaRebootUntilElapsedMs = normalizedOta,
            pauseUntilEpochMs = normalizedPause,
        )
    }

    fun setPaired(paired: Boolean): MonitorAction {
        if (!paired) {
            val hadAlert = state.outageAlertIssued
            state = SeparationMonitorState(paired = false, pauseUntilEpochMs = null)
            return if (hadAlert) MonitorAction.CLEAR_SEPARATION_ALERT else MonitorAction.NONE
        }
        if (!state.paired) {
            state = state.copy(
                paired = true,
                disconnectedSinceElapsedMs = if (state.isAuthenticatedConnected) null else clock.elapsedRealtimeMillis(),
            )
        }
        return MonitorAction.NONE
    }

    fun onLinkStateChanged(
        connectionState: ConnectionState,
        linkAuthState: LinkAuthState,
    ): MonitorAction {
        val nowElapsed = clock.elapsedRealtimeMillis()
        val authConnected = connectionState == ConnectionState.CONNECTED &&
            linkAuthState == LinkAuthState.BONDED_OWNER_AUTH

        if (!state.paired) {
            state = state.copy(isAuthenticatedConnected = false)
            return MonitorAction.NONE
        }

        if (authConnected) {
            val shouldClear = state.outageAlertIssued
            state = state.copy(
                isAuthenticatedConnected = true,
                disconnectedSinceElapsedMs = null,
                outageAlertIssued = false,
                expectedOtaRebootUntilElapsedMs = null,
            )
            return if (shouldClear) MonitorAction.CLEAR_SEPARATION_ALERT else MonitorAction.NONE
        }

        val since = state.disconnectedSinceElapsedMs ?: nowElapsed
        state = state.copy(
            isAuthenticatedConnected = false,
            disconnectedSinceElapsedMs = since,
        )
        return evaluateTick()
    }

    fun beginOtaRebootSuppression(): MonitorAction {
        val nowElapsed = clock.elapsedRealtimeMillis()
        state = state.copy(
            expectedOtaRebootUntilElapsedMs = nowElapsed + ProtocolConstants.OTA_REBOOT_SUPPRESSION_WINDOW_MS,
            outageAlertIssued = false,
        )
        return MonitorAction.NONE
    }

    fun pauseAlertsUntil(untilEpochMs: Long): MonitorAction {
        state = state.copy(pauseUntilEpochMs = untilEpochMs)
        return MonitorAction.NONE
    }

    fun pauseAlertsIndefinitely(): MonitorAction {
        state = state.copy(pauseUntilEpochMs = Long.MAX_VALUE)
        return MonitorAction.NONE
    }

    fun resumeAlerts(): MonitorAction {
        state = state.copy(pauseUntilEpochMs = null)
        return evaluateTick()
    }

    /**
     * Evaluates grace period, pause expiration, and OTA reboot suppression timeout.
     * Should be called periodically (e.g. every 1s while disconnected) and on state restoration.
     */
    fun evaluateTick(): MonitorAction {
        val nowElapsed = clock.elapsedRealtimeMillis()
        val nowEpoch = clock.currentTimeMillis()

        // Expire pause if chosen wall-clock timestamp has arrived
        val activePauseUntil = state.pauseUntilEpochMs
        if (activePauseUntil != null && nowEpoch >= activePauseUntil) {
            state = state.copy(pauseUntilEpochMs = null)
        }

        // Expire bounded 60s OTA reboot suppression window if timeout elapsed
        val otaUntil = state.expectedOtaRebootUntilElapsedMs
        if (otaUntil != null && nowElapsed >= otaUntil) {
            state = state.copy(expectedOtaRebootUntilElapsedMs = null)
        }

        if (!state.paired || state.isAuthenticatedConnected) {
            return MonitorAction.NONE
        }

        val since = state.disconnectedSinceElapsedMs ?: run {
            state = state.copy(disconnectedSinceElapsedMs = nowElapsed)
            nowElapsed
        }

        if (state.isOtaRebootSuppressed(nowElapsed)) {
            return MonitorAction.NONE
        }

        if (state.isPaused(nowEpoch)) {
            return MonitorAction.NONE
        }

        if (state.outageAlertIssued) {
            return MonitorAction.NONE
        }

        val elapsedDisconnected = nowElapsed - since
        if (elapsedDisconnected >= ProtocolConstants.SEPARATION_GRACE_PERIOD_MS) {
            state = state.copy(outageAlertIssued = true)
            return MonitorAction.SHOW_SEPARATION_ALERT
        }

        return MonitorAction.NONE
    }
}
