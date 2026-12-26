package com.example.lessonwidget

import android.app.AlarmManager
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
import android.graphics.Typeface
import android.os.Bundle
import android.text.SpannableStringBuilder
import android.text.Spanned
import android.text.style.ForegroundColorSpan
import android.text.style.StyleSpan
import android.util.TypedValue
import android.view.View
import android.widget.RemoteViews
import java.time.LocalDateTime

/**
 * Виджет «День» в стиле айфона: чёрный фон, текущий урок крупно, кольцо с минутами
 * и список всех уроков дня справа. Текущий урок красный, прошедшие серые.
 */
class DayWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        refreshAll(context)
    }

    override fun onAppWidgetOptionsChanged(
        context: Context, appWidgetManager: AppWidgetManager, appWidgetId: Int, newOptions: Bundle
    ) {
        super.onAppWidgetOptionsChanged(context, appWidgetManager, appWidgetId, newOptions)
        render(context, appWidgetManager, appWidgetId)
    }

    override fun onDisabled(context: Context) {
        super.onDisabled(context)
        alarmManager(context).cancel(refreshIntent(context))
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
        const val ACTION_REFRESH = "com.example.lessonwidget.DAY_REFRESH"

        private var RED = 0xFFFF4D5E.toInt()
        private var RED_DIM = 0x99FF4D5E.toInt()
        private val GRAY = 0xFF8E8E93.toInt()
        private val GRAY_DIM = 0xFF5F5F64.toInt()
        private val WHITE = 0xFFFFFFFF.toInt()

        private val ROWS = intArrayOf(
            R.id.r1, R.id.r2, R.id.r3, R.id.r4, R.id.r5, R.id.r6, R.id.r7, R.id.r8
        )

        fun refreshAll(context: Context) {
            val manager = AppWidgetManager.getInstance(context)
            val ids = manager.getAppWidgetIds(ComponentName(context, DayWidgetProvider::class.java))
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
            context, 3,
            Intent(context, DayWidgetProvider::class.java).setAction(ACTION_REFRESH),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        /** Во время урока обновляется каждую минуту (идёт кольцо), иначе к границе урока или раз в 5 минут. */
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
            val step = if (st.current != null) 1 else 5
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

        /** Короткие названия предметов, чтобы список помещался. */
        fun shortSubject(subject: String): String {
            val l = subject.lowercase().replace('ё', 'е')
            val map = listOf(
                "русск" to "Рус.яз", "родн" to "Родной", "алгебр" to "Алгебра", "геометр" to "Геом.",
                "матем" to "Матем.", "иностр" to "Ин.яз", "англ" to "Англ.яз", "немец" to "Нем.яз",
                "литератур" to "Лит-ра", "истор" to "Истор.", "физическ" to "Физ-ра", "физкульт" to "Физ-ра",
                "физик" to "Физика", "изобраз" to "ИЗО", "изо" to "ИЗО", "окружающ" to "Окр.мир",
                "горизонт" to "Гориз.", "технолог" to "Технол.", "труд" to "Труд", "музык" to "Музыка",
                "биолог" to "Биолог.", "географ" to "Геогр.", "хими" to "Химия", "информат" to "Информ.",
                "обществ" to "Общест.", "безопасн" to "ОБЗР", "обж" to "ОБЖ"
            )
            for ((key, short) in map) if (l.startsWith(key) || l.contains(key)) return short
            return if (subject.length <= 8) subject else subject.take(7) + "."
        }

        private fun SpannableStringBuilder.add(text: String, color: Int, bold: Boolean = false) {
            val start = length
            append(text)
            setSpan(ForegroundColorSpan(color), start, length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            if (bold) setSpan(StyleSpan(Typeface.BOLD), start, length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        }

        private fun RemoteViews.textSize(id: Int, sp: Float) =
            setTextViewTextSize(id, TypedValue.COMPLEX_UNIT_SP, sp)

        private fun rowText(index: Int, l: Lesson, nowMin: Int, current: Boolean): CharSequence {
            val past = l.endMin <= nowMin
            val main = "$index. ${shortSubject(l.subject)}"
            val room = if (l.room.isNotBlank()) " (${l.room})" else ""
            val sb = SpannableStringBuilder()
            sb.add(main, if (current) RED else if (past) GRAY_DIM else WHITE, current)
            if (room.isNotEmpty()) sb.add(room, if (current) RED_DIM else GRAY)
            return sb
        }

        private fun ringBitmap(fraction: Float, center: String): Bitmap {
            val s = 144
            val bmp = Bitmap.createBitmap(s, s, Bitmap.Config.ARGB_8888)
            val c = Canvas(bmp)
            val p = Paint(Paint.ANTI_ALIAS_FLAG)
            p.style = Paint.Style.STROKE
            p.strokeWidth = 14f
            p.strokeCap = Paint.Cap.ROUND
            val r = RectF(12f, 12f, s - 12f, s - 12f)
            p.color = 0x40FFFFFF
            c.drawArc(r, 0f, 360f, false, p)
            if (fraction > 0.01f) {
                p.color = RED
                c.drawArc(r, -90f, 360f * fraction.coerceIn(0f, 1f), false, p)
            }
            val tp = Paint(Paint.ANTI_ALIAS_FLAG)
            tp.color = WHITE
            tp.typeface = Typeface.DEFAULT_BOLD
            tp.textAlign = Paint.Align.CENTER
            tp.textSize = if (center.length <= 2) 64f else 48f
            c.drawText(center, s / 2f, s / 2f - (tp.descent() + tp.ascent()) / 2f, tp)
            return bmp
        }

        /** Первый урок ближайшего дня после сегодняшнего: пара «урок, через сколько дней». */
        private fun nextDayFirst(all: List<Lesson>, dow: Int): Pair<Lesson, Int>? {
            for (off in 1..7) {
                val d = (dow - 1 + off) % 7 + 1
                val l = all.filter { it.day == d }.minByOrNull { it.startMin }
                if (l != null) return Pair(l, off)
            }
            return null
        }

        private fun minutesText(m: Int): String = if (m >= 100) "${m / 60}ч" else m.toString()

        private fun render(context: Context, manager: AppWidgetManager, id: Int) {
            RED = ColorExtras.accent(context, 0xFFFF4D5E.toInt())
            RED_DIM = (RED and 0x00FFFFFF) or (0x99 shl 24)
            val store = ScheduleStore(context)
            val now = LocalDateTime.now()
            val nowMin = now.hour * 60 + now.minute
            val exact = nowMin + now.second / 60f
            val all = store.loadLessonsEffective()
            val dow = now.dayOfWeek.value
            val today = all.filter { it.day == dow }.sortedBy { it.startMin }
            val st = ScheduleLogic.compute(all, dow, nowMin)
            val vacation = store.isVacation(java.time.LocalDate.now())
            val (wDp, hDp) = sizeOf(manager, id)
            val k = minOf(wDp / 300f, hDp / 130f).coerceIn(0.6f, 1.6f)

            val cur = st.current
            // что показываем крупно
            val focus: Lesson?
            val mode: Int // 0 урок идёт, 1 перемена или ещё не начались, 2 уроки закончились, 3 сегодня нет уроков
            val after: Lesson?
            when {
                cur != null -> {
                    mode = 0
                    focus = cur
                    after = today.firstOrNull { it.startMin >= cur.endMin && it.id != cur.id }
                }
                today.isEmpty() -> {
                    mode = 3
                    focus = null
                    after = null
                }
                nowMin >= today.last().endMin -> {
                    mode = 2
                    focus = null
                    after = null
                }
                else -> {
                    mode = 1
                    val f = today.first { it.startMin > nowMin }
                    focus = f
                    after = today.firstOrNull { it.startMin >= f.endMin && it.id != f.id }
                }
            }

            val v = RemoteViews(context.packageName, R.layout.widget_day)

            // верхняя строка: кабинет и номер урока
            val top = SpannableStringBuilder()
            when {
                focus != null -> {
                    val n = today.indexOfFirst { it.id == focus.id } + 1
                    if (mode == 1) top.add("Скоро · ", GRAY)
                    if (focus.room.isNotBlank()) top.add("каб. ${focus.room}  ", GRAY)
                    top.add("УРОК $n", RED, true)
                }
                mode == 2 -> top.add("Уроки закончились", GRAY)
                else -> top.add(if (vacation) "Каникулы" else "Выходной день", GRAY)
            }
            v.setTextViewText(R.id.tv_top, top)
            v.textSize(R.id.tv_top, 11f * k)

            // крупно: предмет
            val bigText = when {
                focus != null -> {
                    val full = focus.subject
                    val name = if (full.length <= 12) full else shortSubject(full)
                    store.emojiFor(full) + " " + name
                }
                mode == 2 -> "На сегодня всё"
                else -> if (vacation) "Каникулы 🌴" else "Сегодня нет уроков"
            }
            val bigSp = when {
                bigText.length > 16 -> 17f
                bigText.length > 12 -> 21f
                else -> 27f
            }
            v.setTextViewText(R.id.tv_subject, bigText)
            v.textSize(R.id.tv_subject, bigSp * k)

            // кольцо и минуты
            val ring = when (mode) {
                0 -> {
                    val c = focus!!
                    val frac = ((exact - c.startMin) / (c.endMin - c.startMin).coerceAtLeast(1)).coerceIn(0f, 1f)
                    ringBitmap(frac, minutesText((c.endMin - nowMin).coerceAtLeast(0)))
                }
                1 -> {
                    val f = focus!!
                    val prevEnd = today.lastOrNull { it.endMin <= nowMin }?.endMin
                    val frac = if (prevEnd != null) {
                        ((exact - prevEnd) / (f.startMin - prevEnd).coerceAtLeast(1)).coerceIn(0f, 1f)
                    } else 0f
                    ringBitmap(frac, minutesText((f.startMin - nowMin).coerceAtLeast(0)))
                }
                else -> ringBitmap(0f, "✓")
            }
            v.setImageViewBitmap(R.id.iv_ring, ring)

            // «Далее»
            val fallback = if (after == null) nextDayFirst(all, dow) else null
            val nx: Lesson? = after ?: fallback?.first
            val label = when {
                nx == null || after != null -> "Далее:"
                fallback?.second == 1 -> "Завтра:"
                else -> DAYS[nx.day - 1] + ":"
            }
            val nextText = if (nx != null) {
                val room = if (nx.room.isNotBlank()) " (${nx.room})" else ""
                store.emojiFor(nx.subject) + " " + shortSubject(nx.subject) + room
            } else "уроков больше нет"
            v.setTextViewText(R.id.tv_next_label, label)
            v.textSize(R.id.tv_next_label, 10f * k)
            v.setTextViewText(R.id.tv_next, nextText)
            v.textSize(R.id.tv_next, 14f * k)

            // список уроков дня
            val maxRows = (((hDp - 24) / (20f * k)).toInt()).coerceIn(1, ROWS.size)
            val focusIdx = if (focus != null) today.indexOfFirst { it.id == focus.id } else today.size - 1
            val first = if (today.size <= maxRows) 0
            else (focusIdx - 2).coerceIn(0, today.size - maxRows)
            val shown = today.drop(first).take(maxRows)
            ROWS.forEachIndexed { i, rowId ->
                val l = shown.getOrNull(i)
                if (l == null) {
                    v.setViewVisibility(rowId, View.GONE)
                } else {
                    val number = first + i + 1
                    v.setTextViewText(rowId, rowText(number, l, nowMin, mode == 0 && focus?.id == l.id))
                    v.textSize(rowId, 14f * k)
                    v.setViewVisibility(rowId, View.VISIBLE)
                }
            }

            val open = PendingIntent.getActivity(
                context, 0, Intent(context, MainActivity::class.java),
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
            )
            v.setOnClickPendingIntent(R.id.root, open)
            v.setInt(R.id.day_bg, "setColorFilter", ColorExtras.panel(context))
            manager.updateAppWidget(id, v)
        }
    }
}
