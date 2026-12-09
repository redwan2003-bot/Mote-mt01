package com.lilbean.keychain

import android.app.Application
import android.content.Intent
import android.util.Log
import com.lilbean.keychain.ble.LilBeanCoordinator
import com.lilbean.keychain.ble.NotificationHelper
import java.io.PrintWriter
import java.io.StringWriter
import kotlin.system.exitProcess

class LilBeanApp : Application() {
    val coordinator: LilBeanCoordinator by lazy {
        LilBeanCoordinator(this)
    }

    override fun onCreate() {
        super.onCreate()
        val defaultHandler = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, throwable ->
            try {
                val sw = StringWriter()
                throwable.printStackTrace(PrintWriter(sw))
                val trace = "Thread: ${thread.name}\n\n$sw"
                Log.e("LilBeanCrash", trace)
                val intent = Intent(this, CrashActivity::class.java).apply {
                    putExtra(CrashActivity.EXTRA_TRACE, trace)
                    addFlags(
                        Intent.FLAG_ACTIVITY_NEW_TASK or
                            Intent.FLAG_ACTIVITY_CLEAR_TASK,
                    )
                }
                startActivity(intent)
                exitProcess(1)
            } catch (_: Throwable) {
                defaultHandler?.uncaughtException(thread, throwable)
            }
        }
        try {
            NotificationHelper.ensureChannels(this)
        } catch (e: Exception) {
            Log.e("LilBeanApp", "ensureChannels failed", e)
        }
    }
}
