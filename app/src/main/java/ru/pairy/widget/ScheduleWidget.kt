package ru.pairy.widget

import android.app.AlarmManager
import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews

class ScheduleWidget : AppWidgetProvider() {

    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action
        if (action == ACTION_REFRESH || action == AppWidgetManager.ACTION_APPWIDGET_UPDATE) {
            val force = intent.getBooleanExtra("force", false)
            val pending = goAsync()
            val app = context.applicationContext
            Thread {
                try {
                    refresh(app, force)
                } catch (e: Exception) {
                    // ignore
                } finally {
                    pending.finish()
                }
            }.start()
        } else {
            super.onReceive(context, intent)
        }
    }

    companion object {
        const val ACTION_REFRESH = "ru.pairy.widget.REFRESH"

        private fun pi(ctx: Context, force: Boolean): PendingIntent {
            val i = Intent(ctx, ScheduleWidget::class.java)
                .setAction(ACTION_REFRESH)
                .putExtra("force", force)
            return PendingIntent.getBroadcast(
                ctx, if (force) 1 else 0, i,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
        }

        fun refresh(ctx: Context, force: Boolean) {
            val mgr = AppWidgetManager.getInstance(ctx)
            val ids = mgr.getAppWidgetIds(ComponentName(ctx, ScheduleWidget::class.java))
            if (ids.isEmpty()) return

            val m = compute(ctx, force)
            val v = RemoteViews(ctx.packageName, R.layout.widget)
            if (m.error) {
                v.setTextViewText(R.id.nowTitle, "Нет данных")
                v.setTextViewText(R.id.nowTime, "Проверьте интернет, нажмите для обновления")
                v.setTextViewText(R.id.nextTitle, "—")
                v.setTextViewText(R.id.nextTime, "")
            } else {
                v.setTextViewText(R.id.nowTitle, m.now?.title ?: "Нет пары")
                v.setTextViewText(R.id.nowTime, m.now?.time ?: "")
                v.setTextViewText(R.id.nextTitle, m.next?.title ?: "Больше пар нет")
                v.setTextViewText(R.id.nextTime, m.next?.time ?: "")
            }
            v.setOnClickPendingIntent(R.id.root, pi(ctx, true))
            mgr.updateAppWidget(ids, v)

            val am = ctx.getSystemService(Context.ALARM_SERVICE) as AlarmManager
            am.setAndAllowWhileIdle(AlarmManager.RTC, m.triggerAt, pi(ctx, false))
        }
    }
}
