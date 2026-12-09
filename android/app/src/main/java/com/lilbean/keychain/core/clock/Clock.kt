package com.lilbean.keychain.core.clock

/**
 * Controllable time source so separation grace windows, pause expiry,
 * and OTA reboot suppression can be deterministically tested.
 */
interface Clock {
    fun currentTimeMillis(): Long
    fun elapsedRealtimeMillis(): Long
}

object SystemClockSource : Clock {
    override fun currentTimeMillis(): Long = System.currentTimeMillis()
    override fun elapsedRealtimeMillis(): Long = android.os.SystemClock.elapsedRealtime()
}
