package com.lilbean.keychain.ble

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.lilbean.keychain.core.storage.AppStateStore

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        if (intent?.action != Intent.ACTION_BOOT_COMPLETED) return
        val persisted = AppStateStore(context).load()
        if (persisted.isPaired && !persisted.isSimulatedDebug) {
            LilBeanForegroundService.startIfPaired(context, isPaired = true)
        }
    }
}
