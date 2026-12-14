package ru.schoolwidget

import android.app.AlarmManager
import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.widget.RemoteViews
import java.time.DayOfWeek
import java.time.LocalDateTime
import kotlin.math.sqrt

class ScheduleWidget : AppWidgetProvider() {

    override fun onUpdate(context: Context, mgr: AppWidgetManager, ids: IntArray) {
        updateAll(context)
    }

    override fun onAppWidgetOptionsChanged(context: Context, mgr: AppWidgetManager, id: Int, newOptions: android.os.Bundle) {
        updateAll(context)
    }

    override fun onDisabled(context: Context) {
        context.getSystemService(AlarmManager::class.java).cancel(tickIntent(context))
    }

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        when (intent.action) {
            TICK, Intent.ACTION_BOOT_COMPLETED, Intent.ACTION_TIME_CHANGED,
            Intent.ACTION_TIMEZONE_CHANGED, Intent.ACTION_MY_PACKAGE_REPLACED -> updateAll(context)
        }
    }

    companion object {
        const val TICK = "ru.schoolwidget.TICK"

        private fun tickIntent(ctx: Context): PendingIntent {
            val i = Intent(ctx, ScheduleWidget::class.java).setAction(TICK)
            return PendingIntent.getBroadcast(ctx, 0, i, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        }

        fun updateAll(ctx: Context) {
            val mgr = AppWidgetManager.getInstance(ctx)
            val ids = mgr.getAppWidgetIds(ComponentName(ctx, ScheduleWidget::class.java))
            if (ids.isEmpty()) return

            val week = ScheduleParser.parse(Prefs.week(ctx))
            val bells = ScheduleParser.parseBells(Prefs.bells(ctx))
            val now = LocalDateTime.now()
            val info = ScheduleParser.compute(now, week, bells)
            val day = week[now.dayOfWeek].orEmpty()
            val weekend = now.dayOfWeek == DayOfWeek.SATURDAY || now.dayOfWeek == DayOfWeek.SUNDAY
            val open = PendingIntent.getActivity(
                ctx, 1, Intent(ctx, MainActivity::class.java),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )

            for (id in ids) {
                val (wPx, hPx) = sizePx(ctx, mgr, id)
                val bmp = WidgetRenderer.render(
                    wPx, hPx, info, day, bells.size, Prefs.accent(ctx), Prefs.winter(ctx), weekend
                )
                val rv = RemoteViews(ctx.packageName, R.layout.widget_root)
                rv.setImageViewBitmap(R.id.img, bmp)
                rv.setOnClickPendingIntent(R.id.img, open)
                mgr.updateAppWidget(id, rv)
            }

            val at = ScheduleParser.nextUpdateMillis(now, info)
            val am = ctx.getSystemService(AlarmManager::class.java)
            val pi = tickIntent(ctx)
            try {
                if (android.os.Build.VERSION.SDK_INT < 31 || am.canScheduleExactAlarms()) {
                    am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi)
                } else {
                    am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi)
                }
            } catch (e: SecurityException) {
                am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi)
            }
        }

        private fun sizePx(ctx: Context, mgr: AppWidgetManager, id: Int): Pair<Int, Int> {
            val o = mgr.getAppWidgetOptions(id)
            val land = ctx.resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
            var wDp = o.getInt(if (land) AppWidgetManager.OPTION_APPWIDGET_MAX_WIDTH else AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH)
            var hDp = o.getInt(if (land) AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT else AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT)
            if (wDp <= 0) wDp = 160
            if (hDp <= 0) hDp = 160
            val d = ctx.resources.displayMetrics.density
            var w = wDp * d
            var h = hDp * d
            val limit = 700_000f // ограничение размера битмапа для RemoteViews
            if (w * h > limit) {
                val k = sqrt(limit / (w * h))
                w *= k; h *= k
            }
            return w.toInt().coerceAtLeast(120) to h.toInt().coerceAtLeast(120)
        }
    }
}
