package com.example.lessonwidget

import android.app.AlarmManager
import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.view.View
import android.widget.RemoteViews
import androidx.core.graphics.ColorUtils
import java.time.LocalDateTime

class LessonWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        ids.forEach { render(context, manager, it) }
        scheduleNext(context)
    }

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        when (intent.action) {
            ACTION_REFRESH,
            Intent.ACTION_TIME_CHANGED,
            Intent.ACTION_TIMEZONE_CHANGED,
            Intent.ACTION_BOOT_COMPLETED -> refreshAll(context)
        }
    }

    companion object {
        const val ACTION_REFRESH = "com.example.lessonwidget.REFRESH"

        fun refreshAll(context: Context) {
            val manager = AppWidgetManager.getInstance(context)
            val ids = manager.getAppWidgetIds(ComponentName(context, LessonWidgetProvider::class.java))
            if (ids.isEmpty()) {
                alarmManager(context).cancel(refreshIntent(context))
                return
            }
            ids.forEach { render(context, manager, it) }
            scheduleNext(context)
        }

        private fun alarmManager(context: Context) =
            context.getSystemService(Context.ALARM_SERVICE) as AlarmManager

        private fun refreshIntent(context: Context): PendingIntent = PendingIntent.getBroadcast(
            context, 1,
            Intent(context, LessonWidgetProvider::class.java).setAction(ACTION_REFRESH),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        private fun duration(min: Int): String {
            val m = maxOf(min, 1)
            return if (m >= 60) "${m / 60} ч ${m % 60} мин" else "$m мин"
        }

        /** Следующее обновление: к границе урока или не реже чем раз в 5 минут. */
        private fun scheduleNext(context: Context) {
            val now = LocalDateTime.now()
            val nowMin = now.hour * 60 + now.minute
            val lessons = ScheduleStore(context).loadLessons()
            val st = ScheduleLogic.compute(lessons, now.dayOfWeek.value, nowMin)
            val boundary = when {
                st.current != null -> st.current.endMin
                st.next != null && st.nextDayOffset == 0 -> st.next.startMin
                else -> null
            }
            val delayMin = if (boundary != null) minOf(boundary - nowMin, 5).coerceAtLeast(1) else 60
            val triggerAt = System.currentTimeMillis() + delayMin * 60_000L - now.second * 1000L
            alarmManager(context).set(AlarmManager.RTC, triggerAt, refreshIntent(context))
        }

        private fun render(context: Context, manager: AppWidgetManager, id: Int) {
            val store = ScheduleStore(context)
            val now = LocalDateTime.now()
            val nowMin = now.hour * 60 + now.minute
            val all = store.loadLessons()
            store.ensureSubjectColors(all)
            val st = ScheduleLogic.compute(all, now.dayOfWeek.value, nowMin)
            val prev = all.filter { it.day == now.dayOfWeek.value && it.endMin <= nowMin }
                .maxByOrNull { it.endMin }
            val cur = st.current
            val nxt = st.next

            val label: String
            val subject: String
            val time: String
            var left = ""
            var then = ""

            if (cur != null) {
                label = "СЕЙЧАС"
                subject = cur.subject
                time = lessonTime(cur)
                left = "Закончится через ${duration(cur.endMin - nowMin)}"
                then = if (nxt != null && st.nextDayOffset == 0)
                    "Дальше: ${nxt.subject}, ${fmt(nxt.startMin)}" else "Больше уроков сегодня нет"
            } else if (nxt != null) {
                val onBreak = st.nextDayOffset == 0 && prev != null &&
                    nxt.startMin - prev.endMin in 1..45
                label = if (onBreak) "ПЕРЕМЕНА" else "СЛЕДУЮЩИЙ УРОК"
                if (onBreak && prev != null) then = "Перемена ${fmt(prev.endMin)}–${fmt(nxt.startMin)}"
                subject = nxt.subject
                time = lessonTime(nxt)
                left = when (st.nextDayOffset) {
                    0 -> "Начнётся через ${duration(nxt.startMin - nowMin)}"
                    1 -> "Завтра"
                    else -> DAYS[nxt.day - 1]
                }
            } else {
                label = "РАСПИСАНИЕ"
                subject = "Пока пусто"
                time = "Добавьте уроки в приложении"
            }

            val shown = cur ?: nxt
            val color = if (store.perSubject && shown != null)
                store.subjectColors()[shown.subject] ?: store.widgetColor
            else store.widgetColor
            val textColor = if (ColorUtils.calculateLuminance(color) > 0.5) 0xFF1B1B1B.toInt() else 0xFFFFFFFF.toInt()

            val v = RemoteViews(context.packageName, R.layout.widget_lesson)
            v.setInt(R.id.bg, "setColorFilter", color or 0xFF000000.toInt())
            v.setInt(R.id.bg, "setImageAlpha", store.glass * 255 / 100)
            v.setViewVisibility(R.id.iv_glass, if (store.liquid) View.VISIBLE else View.GONE)
            v.setInt(R.id.iv_flake1, "setColorFilter", textColor)
            v.setInt(R.id.iv_flake2, "setColorFilter", textColor)

            fun text(viewId: Int, value: String) {
                v.setTextViewText(viewId, value)
                v.setTextColor(viewId, textColor)
                v.setViewVisibility(viewId, if (value.isEmpty()) View.GONE else View.VISIBLE)
            }
            text(R.id.tv_label, label)
            text(R.id.tv_subject, subject)
            text(R.id.tv_time, time)
            text(R.id.tv_left, left)
            text(R.id.tv_then, then)

            val open = PendingIntent.getActivity(
                context, 0, Intent(context, MainActivity::class.java),
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
            )
            v.setOnClickPendingIntent(R.id.root, open)
            manager.updateAppWidget(id, v)
        }
    }
}
