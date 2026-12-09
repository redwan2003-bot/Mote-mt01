package com.lilbean.keychain.ui.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import com.lilbean.keychain.MainActivity
import com.lilbean.keychain.R
import com.lilbean.keychain.ble.LilBeanForegroundService
import com.lilbean.keychain.ble.NotificationHelper
import com.lilbean.keychain.core.model.BatteryState
import com.lilbean.keychain.core.model.PersistedAppState
import com.lilbean.keychain.core.storage.AppStateStore

/**
 * Option 04 — 4x2 Split-Chassis Tactile Home Screen Widget for Lil Bean.
 * Pairs a recessed dot-matrix OLED readout (status + battery + active Love Note)
 * with two physical flush piano-key buttons (HEART ♥ & PING 🔔).
 */
class LilBeanAppWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        val state = AppStateStore(context).load()
        for (appWidgetId in appWidgetIds) {
            updateSplitChassisWidget(context, appWidgetManager, appWidgetId, state)
        }
    }

    companion object {
        fun updateSplitChassisWidget(
            context: Context,
            appWidgetManager: AppWidgetManager,
            appWidgetId: Int,
            state: PersistedAppState,
        ) {
            val views = RemoteViews(context.packageName, R.layout.widget_lil_bean)

            val openIntent = Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            }
            val openPending = PendingIntent.getActivity(
                context,
                0,
                openIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
            views.setOnClickPendingIntent(R.id.widget_container, openPending)

            val heartbeatIntent = Intent(context, LilBeanForegroundService::class.java).apply {
                action = NotificationHelper.ACTION_SEND_HEARTBEAT
            }
            val heartbeatPending = PendingIntent.getService(
                context,
                105,
                heartbeatIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
            views.setOnClickPendingIntent(R.id.widget_btn_heartbeat, heartbeatPending)

            val pingIntent = Intent(context, LilBeanForegroundService::class.java).apply {
                action = NotificationHelper.ACTION_PING_BEAN
            }
            val pingPending = PendingIntent.getService(
                context,
                106,
                pingIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
            views.setOnClickPendingIntent(R.id.widget_btn_ping, pingPending)

            val name = (state.pairedDeviceName ?: "LB-01 // TATAI").uppercase()
            views.setTextViewText(R.id.widget_title, name)

            val pct = state.lastKnownBatteryPercentage
            val pctLabel = if (pct >= 0) "$pct%" else when (state.lastKnownBatteryState) {
                BatteryState.OK -> "OK"
                BatteryState.LOW -> "LOW"
                BatteryState.UNKNOWN -> "--%"
            }
            val statusLine = if (state.isPaired) {
                "PROTECTED • $pctLabel"
            } else {
                "TAP TO PAIR"
            }
            views.setTextViewText(R.id.widget_status, statusLine)
            views.setTextViewText(R.id.widget_battery, state.lastLoveNotePreview)

            appWidgetManager.updateAppWidget(appWidgetId, views)
        }

        fun updateRingWidget(
            context: Context,
            appWidgetManager: AppWidgetManager,
            appWidgetId: Int,
            state: PersistedAppState,
        ) {
            val views = RemoteViews(context.packageName, R.layout.widget_lil_bean_ring)

            val openIntent = Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            }
            val openPending = PendingIntent.getActivity(
                context,
                201,
                openIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
            views.setOnClickPendingIntent(R.id.ring_widget_container, openPending)

            val heartbeatIntent = Intent(context, LilBeanForegroundService::class.java).apply {
                action = NotificationHelper.ACTION_SEND_HEARTBEAT
            }
            val heartbeatPending = PendingIntent.getService(
                context,
                202,
                heartbeatIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
            views.setOnClickPendingIntent(R.id.ring_widget_heart, heartbeatPending)

            val pct = state.lastKnownBatteryPercentage
            val ringText = if (!state.isPaired) {
                "UNPAIRED"
            } else if (pct >= 0) {
                "$pct% • IN POCKET"
            } else {
                "IN POCKET ♥"
            }
            views.setTextViewText(R.id.ring_widget_status, ringText)

            appWidgetManager.updateAppWidget(appWidgetId, views)
        }

        fun updateAllWidgets(context: Context) {
            try {
                val appWidgetManager = AppWidgetManager.getInstance(context) ?: return
                val state = AppStateStore(context).load()

                val splitIds = appWidgetManager.getAppWidgetIds(
                    ComponentName(context, LilBeanAppWidgetProvider::class.java),
                )
                if (splitIds != null) {
                    for (id in splitIds) {
                        updateSplitChassisWidget(context, appWidgetManager, id, state)
                    }
                }

                val ringIds = appWidgetManager.getAppWidgetIds(
                    ComponentName(context, LilBeanRingWidgetProvider::class.java),
                )
                if (ringIds != null) {
                    for (id in ringIds) {
                        updateRingWidget(context, appWidgetManager, id, state)
                    }
                }
            } catch (_: Exception) {
                // Ignore widget update errors if host launcher is unavailable
            }
        }
    }
}

/**
 * Option 04 — 2x2 DeerFlow Dot-Matrix Ring Home Screen Widget.
 */
class LilBeanRingWidgetProvider : AppWidgetProvider() {
    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        val state = AppStateStore(context).load()
        for (appWidgetId in appWidgetIds) {
            LilBeanAppWidgetProvider.updateRingWidget(context, appWidgetManager, appWidgetId, state)
        }
    }
}
