package com.lilbean.keychain.ble

import android.content.Context

object TransportFactory {
    fun createRealTransport(context: Context): LilBeanTransport {
        return AndroidBleTransport(context.applicationContext)
    }

    fun createDebugSimulatedTransportOrNull(context: Context): LilBeanTransport? {
        return DebugTransportProvider.create(context.applicationContext)
    }
}
