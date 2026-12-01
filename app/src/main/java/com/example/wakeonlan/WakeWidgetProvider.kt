package com.example.wakeonlan

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews

/**
 * Home screen widget that triggers either the Wake-on-LAN magic packet
 * or the Instagram DM dispatch when tapped — matching the active mode in Settings.
 */
class WakeWidgetProvider : AppWidgetProvider() {

    companion object {
        internal const val ACTION_WAKE = "com.example.wakeonlan.ACTION_WIDGET_WAKE"

        internal fun triggerWidgetAction(context: Context) {
            val prefs = context.getSharedPreferences(
                MainActivity.PREFS_NAME, Context.MODE_PRIVATE
            )

            val igMode = prefs.getBoolean(MainActivity.KEY_IG_MODE, false)
            if (igMode) {
                val username = prefs.getString(MainActivity.KEY_IG_USERNAME, "") ?: ""
                val message = prefs.getString(MainActivity.KEY_IG_MESSAGE, "") ?: ""
                if (InstagramAutoSender.trigger(context, username, message)) {
                    prefs.edit()
                        .putLong(MainActivity.KEY_LAST_WAKE, System.currentTimeMillis())
                        .apply()
                }
                return
            }

            val mac = prefs.getString(MainActivity.KEY_MAC, "") ?: ""
            val ip = prefs.getString(MainActivity.KEY_IP, "") ?: ""
            val port = prefs.getInt(MainActivity.KEY_PORT, 9)

            if (mac.isBlank() || ip.isBlank()) return

            Thread {
                val success = WakeOnLan.send(mac, ip, port)
                if (success) {
                    prefs.edit()
                        .putLong(MainActivity.KEY_LAST_WAKE, System.currentTimeMillis())
                        .apply()
                }
            }.start()
        }
    }

    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray
    ) {
        for (widgetId in appWidgetIds) {
            updateWidget(context, appWidgetManager, widgetId)
        }
    }

    private fun updateWidget(
        context: Context,
        appWidgetManager: AppWidgetManager,
        widgetId: Int
    ) {
        val views = RemoteViews(context.packageName, R.layout.widget_wake)

        val wakeIntent = Intent(context, WakeWidgetActionReceiver::class.java).apply {
            action = ACTION_WAKE
        }
        val pendingIntent = PendingIntent.getBroadcast(
            context,
            0,
            wakeIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        views.setOnClickPendingIntent(R.id.widget_button, pendingIntent)

        appWidgetManager.updateAppWidget(widgetId, views)
    }
}

/**
 * Non-exported receiver for widget click actions so external apps cannot forge wake/DM broadcasts.
 */
class WakeWidgetActionReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == WakeWidgetProvider.ACTION_WAKE) {
            WakeWidgetProvider.triggerWidgetAction(context)
        }
    }
}
