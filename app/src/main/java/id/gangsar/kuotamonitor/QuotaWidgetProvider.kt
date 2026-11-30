package id.gangsar.kuotamonitor

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.widget.RemoteViews
import kotlin.math.max
import kotlin.math.min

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
                views.setTextViewText(R.id.w_month_mobile, DataUsageHelper.formatBytes(month.mobileBytes))

                views.setTextViewText(R.id.w_label_mobile, "Sel")
                views.setTextViewText(R.id.w_label_wifi, "WiFi")
                views.setTextViewText(R.id.w_label_month, "Bln")

                val todayMobileRatio = ratioOf(today.mobileBytes, today.totalBytes)
                val todayWifiRatio = ratioOf(today.wifiBytes, today.totalBytes)
                val monthMobileRatio = ratioOf(month.mobileBytes, month.totalBytes)

                views.setImageViewBitmap(
                    R.id.w_ring_gauge,
                    createRingGaugeBitmap(todayMobileRatio, todayWifiRatio, monthMobileRatio)
                )
            } else {
                views.setTextViewText(R.id.w_today_mobile, "Izin")
                views.setTextViewText(R.id.w_today_wifi, "Nonaktif")
                views.setTextViewText(R.id.w_month_mobile, "Ketuk")
                views.setTextViewText(R.id.w_label_mobile, "")
                views.setTextViewText(R.id.w_label_wifi, "")
                views.setTextViewText(R.id.w_label_month, "")
                views.setImageViewBitmap(
                    R.id.w_ring_gauge,
                    createRingGaugeBitmap(0.15f, 0.15f, 0.15f)
                )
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
            views.setOnClickPendingIntent(R.id.w_ring_gauge, refreshPending)

            appWidgetManager.updateAppWidget(appWidgetId, views)
        }

        private fun ratioOf(part: Long, total: Long): Float {
            if (total <= 0L || part <= 0L) return 0f
            return min(1f, max(0.08f, part.toFloat() / total.toFloat()))
        }

        private fun createRingGaugeBitmap(
            outerRatio: Float,
            middleRatio: Float,
            innerRatio: Float
        ): Bitmap {
            val size = 168
            val center = size / 2f
            val stroke = 13f
            val bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(bitmap)

            val trackPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeWidth = stroke
                strokeCap = Paint.Cap.ROUND
                color = 0x22FFFFFF
            }

            val arcPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeWidth = stroke
                strokeCap = Paint.Cap.ROUND
            }

            drawRing(canvas, center, 66f, outerRatio, 0xFFFF8A3D.toInt(), trackPaint, arcPaint)
            drawRing(canvas, center, 48f, middleRatio, 0xFF38BDF8.toInt(), trackPaint, arcPaint)
            drawRing(canvas, center, 30f, innerRatio, 0xFF34D399.toInt(), trackPaint, arcPaint)

            return bitmap
        }

        private fun drawRing(
            canvas: Canvas,
            center: Float,
            radius: Float,
            ratio: Float,
            color: Int,
            trackPaint: Paint,
            arcPaint: Paint
        ) {
            val rect = RectF(center - radius, center - radius, center + radius, center + radius)
            canvas.drawCircle(center, center, radius, trackPaint)
            if (ratio > 0f) {
                arcPaint.color = color
                val sweep = max(24f, ratio * 330f)
                canvas.drawArc(rect, -90f, sweep, false, arcPaint)
            }
        }
    }
}
