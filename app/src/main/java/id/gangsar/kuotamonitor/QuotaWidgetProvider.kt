package id.gangsar.kuotamonitor

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class QuotaWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray
    ) {
        for (appWidgetId in appWidgetIds) {
            updateWidget(context, appWidgetManager, appWidgetId)
        }
    }

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        if (intent.action == ACTION_REFRESH) {
            refreshAllWidgets(context)
        }
    }

    companion object {
        const val ACTION_REFRESH = "id.gangsar.kuotamonitor.ACTION_REFRESH_WIDGET"

        fun refreshAllWidgets(context: Context) {
            val manager = AppWidgetManager.getInstance(context)
            val ids = manager.getAppWidgetIds(ComponentName(context, QuotaWidgetProvider::class.java))
            for (id in ids) {
                updateWidget(context, manager, id)
            }
        }

        fun updateWidget(
            context: Context,
            appWidgetManager: AppWidgetManager,
            appWidgetId: Int
        ) {
            val views = RemoteViews(context.packageName, R.layout.widget_quota)
            val now = System.currentTimeMillis()
            val hasAccess = DataUsageHelper.hasUsageAccess(context)

            if (hasAccess) {
                val startToday = DataUsageHelper.getStartOfTodayMillis()
                val startMonth = DataUsageHelper.getStartOfMonthMillis()
                val today = DataUsageHelper.getDeviceTotals(context, startToday, now)
                val month = DataUsageHelper.getDeviceTotals(context, startMonth, now)

                views.setTextViewText(R.id.w_today_mobile, DataUsageHelper.formatBytes(today.mobileBytes))
                views.setTextViewText(R.id.w_today_wifi, DataUsageHelper.formatBytes(today.wifiBytes))
                views.setTextViewText(R.id.w_today_total, "Total ${DataUsageHelper.formatBytes(today.totalBytes)}")

                views.setTextViewText(R.id.w_month_mobile, DataUsageHelper.formatBytes(month.mobileBytes))
                views.setTextViewText(R.id.w_month_wifi, DataUsageHelper.formatBytes(month.wifiBytes))
                views.setTextViewText(R.id.w_month_total, "Total ${DataUsageHelper.formatBytes(month.totalBytes)}")

                val topApp = DataUsageHelper.getPerAppUsage(context, startToday, now).firstOrNull()
                if (topApp != null) {
                    views.setTextViewText(
                        R.id.w_top_app,
                        "${topApp.appName} (${DataUsageHelper.formatBytes(topApp.totalBytes)})"
                    )
                } else {
                    views.setTextViewText(R.id.w_top_app, "Belum ada pemakaian")
                }

                val timeStr = SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(now))
                views.setTextViewText(R.id.w_updated, "$timeStr ↻")
            } else {
                views.setTextViewText(R.id.w_today_mobile, "Izin")
                views.setTextViewText(R.id.w_today_wifi, "Nonaktif")
                views.setTextViewText(R.id.w_today_total, "Ketuk")
                views.setTextViewText(R.id.w_month_mobile, "Aktifkan")
                views.setTextViewText(R.id.w_month_wifi, "Usage Access")
                views.setTextViewText(R.id.w_month_total, "")
                views.setTextViewText(R.id.w_top_app, "Ketuk widget untuk beri izin")
                views.setTextViewText(R.id.w_updated, "Perlu Izin")
            }

            val openAppIntent = Intent(context, MainActivity::class.java)
            val openPending = PendingIntent.getActivity(
                context,
                0,
                openAppIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            views.setOnClickPendingIntent(R.id.widget_root, openPending)

            val refreshIntent = Intent(context, QuotaWidgetProvider::class.java).apply {
                action = ACTION_REFRESH
            }
            val refreshPending = PendingIntent.getBroadcast(
                context,
                1,
                refreshIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            views.setOnClickPendingIntent(R.id.w_updated, refreshPending)

            appWidgetManager.updateAppWidget(appWidgetId, views)
        }
    }
}
