package com.example.lessonwidget

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

val DAYS = listOf("Пн", "Вт", "Ср", "Чт", "Пт", "Сб", "Вс")

data class Lesson(
    val id: Long,
    val day: Int,       // 1 = понедельник ... 7 = воскресенье
    val subject: String,
    val startMin: Int,  // минут от полуночи
    val endMin: Int,
    val room: String = ""
)

fun fmt(min: Int): String = "%02d:%02d".format(min / 60, min % 60)

fun parseTime(s: String): Int? {
    val m = Regex("^(\\d{1,2}):(\\d{2})$").matchEntire(s.trim()) ?: return null
    val h = m.groupValues[1].toInt()
    val mm = m.groupValues[2].toInt()
    return if (h in 0..23 && mm in 0..59) h * 60 + mm else null
}

/** «08:00 — 08:40 · каб. 307» */
fun lessonTime(l: Lesson): String =
    "${fmt(l.startMin)} — ${fmt(l.endMin)}" + if (l.room.isNotBlank()) " · каб. ${l.room}" else ""

/** Хранилище: расписание и настройки в SharedPreferences. */
class ScheduleStore(context: Context) {
    private val prefs = context.getSharedPreferences("lesson_widget", Context.MODE_PRIVATE)

    init {
        // При первом запуске заполняем готовым расписанием 6М
        if (!prefs.getBoolean("seeded", false)) {
            if (loadLessons().isEmpty()) saveLessons(DefaultSchedule.lessons())
            prefs.edit().putBoolean("seeded", true).apply()
        }
    }

    var widgetColor: Int
        get() = prefs.getInt("color", 0xFFD49A35.toInt())
        set(v) = prefs.edit().putInt("color", v).apply()

    /** Непрозрачность фона виджета, 30..100 (%). */
    var glass: Int
        get() = prefs.getInt("glass", 85)
        set(v) = prefs.edit().putInt("glass", v.coerceIn(30, 100)).apply()

    /** Номер темы фона приложения. */
    var bgTheme: Int
        get() = prefs.getInt("bg", 0)
        set(v) = prefs.edit().putInt("bg", v).apply()

    var snow: Boolean
        get() = prefs.getBoolean("snow", true)
        set(v) = prefs.edit().putBoolean("snow", v).apply()

    fun loadLessons(): List<Lesson> {
        val raw = prefs.getString("lessons", null) ?: return emptyList()
        return try {
            val arr = JSONArray(raw)
            (0 until arr.length()).map {
                val o = arr.getJSONObject(it)
                Lesson(o.getLong("id"), o.getInt("day"), o.getString("subject"),
                    o.getInt("start"), o.getInt("end"), o.optString("room", ""))
            }
        } catch (e: Exception) {
            emptyList()
        }
    }

    fun saveLessons(list: List<Lesson>) {
        val arr = JSONArray()
        list.forEach {
            arr.put(JSONObject()
                .put("id", it.id).put("day", it.day).put("subject", it.subject)
                .put("start", it.startMin).put("end", it.endMin).put("room", it.room))
        }
        prefs.edit().putString("lessons", arr.toString()).apply()
    }

    /** Резервная копия: расписание + оформление виджета. */
    fun exportJson(): String {
        val arr = JSONArray()
        loadLessons().forEach {
            arr.put(JSONObject()
                .put("id", it.id).put("day", it.day).put("subject", it.subject)
                .put("start", fmt(it.startMin)).put("end", fmt(it.endMin)).put("room", it.room))
        }
        return JSONObject()
            .put("version", 2)
            .put("widgetColor", widgetColor)
            .put("glass", glass)
            .put("lessons", arr)
            .toString(2)
    }

    fun importJson(text: String): Boolean = try {
        val o = JSONObject(text)
        val arr = o.getJSONArray("lessons")
        val list = (0 until arr.length()).mapNotNull { i ->
            val j = arr.getJSONObject(i)
            val st = parseTime(j.getString("start"))
            val en = parseTime(j.getString("end"))
            val d = j.getInt("day")
            if (st == null || en == null || d !in 1..7 || en <= st) null
            else Lesson(j.optLong("id", System.nanoTime() + i), d, j.getString("subject"),
                st, en, j.optString("room", ""))
        }
        saveLessons(list)
        if (o.has("widgetColor")) widgetColor = o.getInt("widgetColor")
        if (o.has("glass")) glass = o.getInt("glass")
        true
    } catch (e: Exception) {
        false
    }
}

/** Расписание 6М (по скриншотам из школьного приложения). */
object DefaultSchedule {
    private val slots = listOf(
        480 to 520,   // 08:00–08:40
        530 to 570,   // 08:50–09:30
        580 to 620,   // 09:40–10:20
        635 to 675,   // 10:35–11:15
        690 to 730,   // 11:30–12:10
        740 to 780,   // 12:20–13:00
        790 to 830    // 13:10–13:50
    )

    fun lessons(): List<Lesson> {
        val out = mutableListOf<Lesson>()
        var id = 1000L
        fun add(day: Int, slot: Int, subject: String, room: String) {
            val (s, e) = slots[slot]
            out += Lesson(id++, day, subject, s, e, room)
        }

        // Понедельник
        add(1, 0, "Разговоры о важном", "")
        add(1, 1, "Математика", "307")
        add(1, 2, "Русский язык", "217")
        add(1, 3, "Русский язык", "217")
        add(1, 4, "Физкультура", "208")
        add(1, 5, "Литература", "217")
        add(1, 6, "География", "2004")

        // Вторник
        add(2, 0, "Математика", "307")
        add(2, 1, "Русский язык", "217")
        add(2, 2, "Физкультура", "208")
        add(2, 3, "Русский язык", "217")
        add(2, 4, "Английский язык", "408")
        add(2, 5, "История", "106")
        add(2, 6, "Биология", "402")

        // Среда
        add(3, 0, "Математика", "307")
        add(3, 1, "Математика", "307")
        add(3, 2, "Литература", "106")
        add(3, 3, "История", "106")
        add(3, 4, "Музыка", "107")
        add(3, 5, "Английский язык", "408")

        // Четверг
        add(4, 0, "Россия — мои горизонты", "217")
        add(4, 1, "Русский язык", "217")
        add(4, 2, "Русский язык", "217")
        add(4, 3, "Математика", "307")
        add(4, 4, "Технология", "116")
        add(4, 5, "Технология", "106")
        add(4, 6, "ОБЗР", "219")

        // Пятница
        add(5, 0, "Литература", "106")
        add(5, 1, "ИЗО", "3008А")
        add(5, 2, "Английский язык", "408")
        add(5, 3, "Математика", "307")
        add(5, 4, "История", "106")
        add(5, 5, "Геометрия", "")
        add(5, 6, "Черчение", "")
        return out
    }
}

/** Что показывать «сейчас» и «дальше». */
object ScheduleLogic {
    data class State(val current: Lesson?, val next: Lesson?, val nextDayOffset: Int)

    fun compute(lessons: List<Lesson>, today: Int, nowMin: Int): State {
        val todays = lessons.filter { it.day == today }.sortedBy { it.startMin }
        val cur = todays.firstOrNull { nowMin >= it.startMin && nowMin < it.endMin }
        val nextToday = todays.firstOrNull { it.startMin > nowMin }
        if (nextToday != null) return State(cur, nextToday, 0)
        for (off in 1..7) {
            val d = ((today - 1 + off) % 7) + 1
            val l = lessons.filter { it.day == d }.minByOrNull { it.startMin }
            if (l != null) return State(cur, l, off)
        }
        return State(cur, null, 0)
    }
}
