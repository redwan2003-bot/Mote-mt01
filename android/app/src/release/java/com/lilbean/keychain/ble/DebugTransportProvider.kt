package com.lilbean.keychain.ble

import android.content.Context

/**
 * Release variant: zero fake transport or simulated data included in release APK.
 */
object DebugTransportProvider {
    fun create(@Suppress("UNUSED_PARAMETER") context: Context): LilBeanTransport? = null
    fun simulatedForegroundLabel(): String? = null
    fun simulatedBannerMessage(): String? = null
}
