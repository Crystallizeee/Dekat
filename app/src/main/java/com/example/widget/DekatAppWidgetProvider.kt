package com.example.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import com.example.MainActivity
import com.example.R

data class DekatWidgetSnapshot(
    val distanceText: String,
    val statusBadge: String,
    val partnerSummary: String
)

class DekatAppWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray
    ) {
        for (widgetId in appWidgetIds) {
            updateSingleWidget(context, appWidgetManager, widgetId)
        }
    }

    companion object {
        private const val PREFS_NAME = "dekat_widget_prefs"
        private const val KEY_DISTANCE = "distance_text"
        private const val KEY_STATUS = "status_badge"
        private const val KEY_PARTNER = "partner_summary"

        fun saveAndRefresh(context: Context, snapshot: DekatWidgetSnapshot) {
            val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            prefs.edit()
                .putString(KEY_DISTANCE, snapshot.distanceText)
                .putString(KEY_STATUS, snapshot.statusBadge)
                .putString(KEY_PARTNER, snapshot.partnerSummary)
                .apply()

            val manager = AppWidgetManager.getInstance(context.applicationContext)
            val component = ComponentName(context.applicationContext, DekatAppWidgetProvider::class.java)
            val ids = manager.getAppWidgetIds(component)
            if (ids.isNotEmpty()) {
                for (id in ids) {
                    updateSingleWidget(context.applicationContext, manager, id)
                }
            }
        }

        private fun updateSingleWidget(
            context: Context,
            manager: AppWidgetManager,
            widgetId: Int
        ) {
            val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            val dist = prefs.getString(KEY_DISTANCE, "Buka Dekat") ?: "Buka Dekat"
            val status = prefs.getString(KEY_STATUS, "Siap") ?: "Siap"
            val partner = prefs.getString(KEY_PARTNER, "Ketuk untuk melihat peta & baterai pasangan")
                ?: "Ketuk untuk melihat peta & baterai pasangan"

            val views = RemoteViews(context.packageName, R.layout.widget_dekat).apply {
                setTextViewText(R.id.widget_distance, dist)
                setTextViewText(R.id.widget_status_badge, status)
                setTextViewText(R.id.widget_partner_info, partner)
                val openIntent = Intent(context, MainActivity::class.java).apply {
                    flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
                }
                val pendingIntent = PendingIntent.getActivity(
                    context,
                    0,
                    openIntent,
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                )
                setOnClickPendingIntent(R.id.widget_root, pendingIntent)
            }
            manager.updateAppWidget(widgetId, views)
        }
    }
}
