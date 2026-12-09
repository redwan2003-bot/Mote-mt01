package com.lilbean.keychain.ble

import android.content.Context

object DebugTransportProvider {
    fun create(@Suppress("UNUSED_PARAMETER") context: Context): LilBeanTransport {
        return FakeLilBeanTransport()
    }

    fun simulatedForegroundLabel(): String = "SIMULATED (DEBUG) — simulated link"
    fun simulatedBannerMessage(): String = "SIMULATED (DEBUG) mode active"
}
