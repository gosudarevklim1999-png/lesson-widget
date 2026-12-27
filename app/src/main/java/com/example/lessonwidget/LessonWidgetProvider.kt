package com.example.lessonwidget

import android.app.AlarmManager
import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.util.TypedValue
import android.view.View
import android.widget.RemoteViews
import androidx.core.graphics.ColorUtils
import java.time.LocalDateTime

class LessonWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        ids.forEach { render(context, manager, it) }
        scheduleNext(context)
    }

    /** Виджет растянули или сжали: перерисовываем под новый размер. */
    override fun onAppWidgetOptionsChanged(
        context: Context, manager: AppWidgetManager, appWidgetId: Int, newOptions: Bundle
    ) {
        super.onAppWidgetOptionsChanged(context, manager, appWidgetId, newOptions)
        render(context, manager, appWidgetId)
    }

    /** Виджет убрали с рабочего стола: забываем его личные настройки. */
    override fun onDeleted(context: Context, appWidgetIds: IntArray) {
        super.onDeleted(context, appWidgetIds)
        val store = ScheduleStore(context)
        appWidgetIds.forEach { store.clearWidgetOverrides(it) }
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
            DayWidgetProvider.refreshAll(context)
            BagWidgetProvider.refreshAll(context)
            AvatarWidgetProvider.refreshAll(context)
            ExamWidgetProvider.refreshAll(context)
            HomeworkWidgetProvider.refreshAll(context)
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
            val lessons = ScheduleStore(context).loadLessonsEffective()
            val st = ScheduleLogic.compute(lessons, now.dayOfWeek.value, nowMin)
            val boundary = when {
                st.current != null -> st.current.endMin
                st.next != null && st.nextDayOffset == 0 -> st.next.startMin
                else -> null
            }
            // во время урока обновляемся чаще, чтобы двигалась полоска прогресса
            val step = if (st.current != null) 2 else 5
            val delayMin = if (boundary != null) minOf(boundary - nowMin, step).coerceAtLeast(1) else 60
            val triggerAt = System.currentTimeMillis() + delayMin * 60_000L - now.second * 1000L
            alarmManager(context).set(AlarmManager.RTC, triggerAt, refreshIntent(context))
        }

        private fun sizeOf(manager: AppWidgetManager, id: Int): Pair<Int, Int> {
            val opts = manager.getAppWidgetOptions(id)
            val minW = opts.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 0)
            val maxH = opts.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT, 0)
            return Pair(if (minW > 0) minW else 300, if (maxH > 0) maxH else 140)
        }

        /** Вид «Карточки»: крупный блок слева и отдельная панель «Сейчас / Дальше» справа. */
        private fun renderCards(
            context: Context, manager: AppWidgetManager, id: Int,
            store: ScheduleStore, all: List<Lesson>, now: LocalDateTime
        ) {
            val (wDp, hDp) = sizeOf(manager, id)
            val k = minOf(wDp / 300f, hDp / 140f).coerceIn(0.75f, 1.6f) * store.wTextScale / 100f
            val c = Cards.build(store, all, now)
            val big = c.big
            val color = if (store.perSubject && big != null)
                store.subjectColors()[big.subject] ?: store.widgetColor
            else ColorExtras.main(context, store.widgetColor)
            val st = WidgetBg.effectiveStyle(store)
            val textColor = WidgetBg.textColor(st, color)
            val labelColor = WidgetBg.labelColor(st, color, textColor)
            val dim = ColorUtils.setAlphaComponent(textColor, 179)
            val lightText = textColor == -1

            val v = RemoteViews(context.packageName, R.layout.widget_cards)
            v.setImageViewBitmap(R.id.bg, WidgetBg.render(context, store, color, wDp, hDp))

            fun text(viewId: Int, value: String, sizeSp: Float, col: Int) {
                v.setTextViewText(viewId, value)
                v.setTextColor(viewId, col)
                v.setTextViewTextSize(viewId, TypedValue.COMPLEX_UNIT_SP, sizeSp)
                v.setViewVisibility(viewId, if (value.isEmpty()) View.GONE else View.VISIBLE)
            }

            fun tint(viewId: Int, col: Int, alpha: Int) {
                v.setInt(viewId, "setColorFilter", col)
                v.setInt(viewId, "setImageAlpha", alpha)
            }

            val mascotOn = store.wShowMascot && MascotPrefs.enabled && wDp >= 200 && hDp >= 110
            val showPanel = wDp >= 240 && store.wNextPos != 2
            val showTile = store.wShowEmoji && hDp >= 100
            val showDate = hDp >= 115
            val items = if (showPanel)
                (((hDp - 20 - 75f * k) / (30f * k)).toInt() - (if (mascotOn) 1 else 0)).coerceIn(0, 4) else 0

            // левый блок
            text(R.id.tv_label, c.label, 11f * k, labelColor)
            text(R.id.tv_date, if (showDate) c.date else "", 10f * k, dim)
            v.setViewVisibility(R.id.tile, if (showTile) View.VISIBLE else View.GONE)
            text(R.id.tv_emoji, if (showTile) c.emoji else "", 20f * k, textColor)
            text(R.id.tv_subject, c.subject, 14f * k, textColor)
            text(R.id.tv_sub, c.sub, 10f * k, dim)
            text(R.id.tv_time, c.time, 22f * k, textColor)

            // полоска прогресса урока
            val prog = if (store.wShowProgress && hDp >= 100) currentProgress(all, now) else null
            if (prog != null) {
                v.setImageViewBitmap(
                    R.id.iv_progress,
                    progressBitmap(prog, ColorUtils.setAlphaComponent(textColor, 70), labelColor)
                )
                v.setViewVisibility(R.id.iv_progress, View.VISIBLE)
            } else {
                v.setViewVisibility(R.id.iv_progress, View.GONE)
            }

            // аватар-помощник в углу
            if (mascotOn) {
                v.setImageViewBitmap(R.id.iv_mascot, widgetMascotBitmap(context, all, now, 120))
                v.setViewVisibility(R.id.iv_mascot, View.VISIBLE)
            } else {
                v.setViewVisibility(R.id.iv_mascot, View.GONE)
            }
            v.setViewVisibility(R.id.pill, if (c.pill.isEmpty() || hDp < 100) View.GONE else View.VISIBLE)
            text(R.id.tv_pill, c.pill, 11f * k, labelColor)

            // правая панель
            v.setViewVisibility(R.id.c_right, if (showPanel) View.VISIBLE else View.GONE)
            text(R.id.tv_now_title, if (showPanel) "● СЕЙЧАС" else "", 9f * k, labelColor)
            text(R.id.tv_now_subject, if (showPanel) c.nowSubject else "", 13f * k, textColor)
            text(R.id.tv_now_sub, if (showPanel) c.nowSub else "", 9f * k, dim)
            val hasNext = items > 0 && c.following.isNotEmpty()
            v.setViewVisibility(R.id.iv_divider, if (hasNext) View.VISIBLE else View.GONE)
            text(R.id.tv_next_title, if (hasNext) "ДАЛЬШЕ" else "", 11f * k, labelColor)
            val names = listOf(R.id.tv_n1, R.id.tv_n2, R.id.tv_n3, R.id.tv_n4)
            val times = listOf(R.id.tv_n1t, R.id.tv_n2t, R.id.tv_n3t, R.id.tv_n4t)
            for (i in 0 until 4) {
                val item = if (i < items) c.following.getOrNull(i) else null
                text(names[i], item?.first ?: "", 12f * k, textColor)
                text(times[i], item?.second ?: "", 9f * k, dim)
            }

            // подложки панели, плитки и «таблетки»
            val soft = if (lightText) 46 else 30
            tint(R.id.iv_tile, textColor, soft + 10)
            tint(R.id.iv_panel, textColor, soft)
            tint(R.id.iv_divider, textColor, 70)
            tint(R.id.iv_pill, labelColor, 255)

            val flakes = if (store.wShowFlakes && showPanel) View.VISIBLE else View.GONE
            v.setViewVisibility(R.id.iv_flake1, flakes)
            v.setInt(R.id.iv_flake1, "setColorFilter", textColor)

            val open = PendingIntent.getActivity(
                context, 0, Intent(context, MainActivity::class.java),
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
            )
            v.setOnClickPendingIntent(R.id.root, open)
            manager.updateAppWidget(id, v)
        }

        private fun render(context: Context, manager: AppWidgetManager, id: Int) {
            MascotPrefs.load(context)
            val store = ScheduleStore(context).apply { widgetScope = id }
            val now = LocalDateTime.now()
            val nowMin = now.hour * 60 + now.minute
            val all = store.loadLessonsEffective()
            store.ensureSubjectColors(all)
            if (store.wLayout == 0) {
                renderCards(context, manager, id, store, all, now)
                return
            }
            val data = ScheduleLogic.widgetData(all, now.dayOfWeek.value, nowMin)
            val big = data.big
            val offset = data.nextDayOffset

            // размер виджета
            val opts = manager.getAppWidgetOptions(id)
            val minW = opts.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 0)
            val maxH = opts.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT, 0)
            val wDp = if (minW > 0) minW else 300
            val hDp = if (maxH > 0) maxH else 140
            val k = minOf(wDp / 300f, hDp / 140f).coerceIn(0.75f, 1.7f) * store.wTextScale / 100f

            // цвета
            val color = if (store.perSubject && big != null)
                store.subjectColors()[big.subject] ?: store.widgetColor
            else ColorExtras.main(context, store.widgetColor)
            val st = WidgetBg.effectiveStyle(store)
            val textColor = WidgetBg.textColor(st, color)
            val labelColor = WidgetBg.labelColor(st, color, textColor)

            // тексты
            fun emoji(l: Lesson) = if (store.wShowEmoji) store.emojiFor(l.subject) + " " else ""
            fun timeOf(l: Lesson) =
                if (store.wShowRoom) lessonTime(l) else "${fmt(l.startMin)} — ${fmt(l.endMin)}"

            val label: String
            val subject: String
            val time: String
            var left = ""
            if (data.cur != null && big != null) {
                label = "СЕЙЧАС"
                subject = emoji(big) + big.subject
                time = timeOf(big)
                if (store.wShowCountdown) left = "Закончится через ${duration(big.endMin - nowMin)}"
            } else if (big != null) {
                label = if (data.breakMin > 0) "ПЕРЕМЕНА · ${data.breakMin} МИН" else "СЛЕДУЮЩИЙ УРОК"
                subject = emoji(big) + big.subject
                time = timeOf(big)
                left = when (offset) {
                    0 -> if (store.wShowCountdown) "Начнётся через ${duration(big.startMin - nowMin)}" else ""
                    1 -> "Завтра"
                    else -> DAYS[big.day - 1]
                }
            } else {
                label = "РАСПИСАНИЕ"
                subject = "Пока пусто"
                time = "Добавьте уроки в приложении"
            }

            val prefix = if (data.cur != null && offset > 0)
                (if (offset == 1) "Завтра" else DAYS[(data.nextLine ?: big)!!.day - 1]) else "Дальше"
            val thenText = data.nextLine?.let {
                "$prefix: ${emoji(it)}${it.subject} · ${fmt(it.startMin)}"
            } ?: ""
            val listLines = data.list.map { "${fmt(it.startMin)}  ${emoji(it)}${it.subject}" }

            // что показывать при таком размере
            val pos = store.wNextPos
            val mascotOn = store.wShowMascot && MascotPrefs.enabled && wDp >= 200 && hDp >= 110
            val maxRight = (((hDp - 56) / (15f * k)).toInt() - (if (mascotOn) 2 else 0)).coerceIn(1, 4)
            val maxBottom = ((if (wDp >= 300) 3 else 2) - (if (mascotOn) 1 else 0)).coerceAtLeast(1)
            val showRight = pos == 0 && wDp >= 250 && listLines.isNotEmpty()
            val showBottom = pos == 1 && listLines.isNotEmpty() && hDp >= 110
            val showThen = store.wShowNext && thenText.isNotEmpty() && hDp >= 95

            val v = RemoteViews(context.packageName, R.layout.widget_lesson)
            v.setImageViewBitmap(R.id.bg, WidgetBg.render(context, store, color, wDp, hDp))

            fun text(viewId: Int, value: String, sizeSp: Float, col: Int) {
                v.setTextViewText(viewId, value)
                v.setTextColor(viewId, col)
                v.setTextViewTextSize(viewId, TypedValue.COMPLEX_UNIT_SP, sizeSp)
                v.setViewVisibility(viewId, if (value.isEmpty()) View.GONE else View.VISIBLE)
            }

            text(R.id.tv_label, label, 11f * k, labelColor)
            text(R.id.tv_subject, subject, (if (showRight) 20f else 24f) * k, textColor)
            text(R.id.tv_time, time, 15f * k, textColor)
            text(R.id.tv_left, left, 12f * k, textColor)

            // полоска прогресса урока
            val prog = if (store.wShowProgress && hDp >= 100) currentProgress(all, now) else null
            if (prog != null) {
                v.setImageViewBitmap(
                    R.id.iv_progress,
                    progressBitmap(prog, ColorUtils.setAlphaComponent(textColor, 70), labelColor)
                )
                v.setViewVisibility(R.id.iv_progress, View.VISIBLE)
            } else {
                v.setViewVisibility(R.id.iv_progress, View.GONE)
            }

            // аватар-помощник в углу
            if (mascotOn) {
                v.setImageViewBitmap(R.id.iv_mascot, widgetMascotBitmap(context, all, now, 120))
                v.setViewVisibility(R.id.iv_mascot, View.VISIBLE)
            } else {
                v.setViewVisibility(R.id.iv_mascot, View.GONE)
            }
            text(R.id.tv_then, if (showThen) thenText else "", 12f * k, textColor)

            v.setViewVisibility(R.id.col_right, if (showRight) View.VISIBLE else View.GONE)
            text(R.id.tv_list_title, if (showRight) "ДАЛЬШЕ" else "", 10f * k, labelColor)
            listOf(R.id.tv_r1, R.id.tv_r2, R.id.tv_r3, R.id.tv_r4).forEachIndexed { i, rid ->
                text(rid, if (showRight && i < maxRight) listLines.getOrNull(i) ?: "" else "", 12f * k, textColor)
            }

            v.setViewVisibility(R.id.row_bottom, if (showBottom) View.VISIBLE else View.GONE)
            listOf(R.id.tv_b1, R.id.tv_b2, R.id.tv_b3).forEachIndexed { i, bid ->
                text(bid, if (showBottom && i < maxBottom) listLines.getOrNull(i) ?: "" else "", 12f * k, textColor)
            }

            val flakes = if (store.wShowFlakes && wDp >= 160) View.VISIBLE else View.GONE
            v.setViewVisibility(R.id.iv_flake1, flakes)
            v.setViewVisibility(R.id.iv_flake2, flakes)
            v.setInt(R.id.iv_flake1, "setColorFilter", textColor)
            v.setInt(R.id.iv_flake2, "setColorFilter", textColor)

            val open = PendingIntent.getActivity(
                context, 0, Intent(context, MainActivity::class.java),
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
            )
            v.setOnClickPendingIntent(R.id.root, open)
            manager.updateAppWidget(id, v)
        }
    }
}
