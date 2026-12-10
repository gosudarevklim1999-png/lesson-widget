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
    val endMin: Int
)

fun fmt(min: Int): String = "%02d:%02d".format(min / 60, min % 60)

fun parseTime(s: String): Int? {
    val m = Regex("^(\\d{1,2}):(\\d{2})$").matchEntire(s.trim()) ?: return null
    val h = m.groupValues[1].toInt()
    val mm = m.groupValues[2].toInt()
    return if (h in 0..23 && mm in 0..59) h * 60 + mm else null
}

/** Хранилище: расписание и настройки виджета в SharedPreferences. */
class ScheduleStore(context: Context) {
    private val prefs = context.getSharedPreferences("lesson_widget", Context.MODE_PRIVATE)

    var widgetColor: Int
        get() = prefs.getInt("color", 0xFFD49A35.toInt())
        set(v) = prefs.edit().putInt("color", v).apply()

    /** Непрозрачность фона виджета, 30..100 (%). */
    var glass: Int
        get() = prefs.getInt("glass", 85)
        set(v) = prefs.edit().putInt("glass", v.coerceIn(30, 100)).apply()

    fun loadLessons(): List<Lesson> {
        val raw = prefs.getString("lessons", null) ?: return emptyList()
        return try {
            val arr = JSONArray(raw)
            (0 until arr.length()).map {
                val o = arr.getJSONObject(it)
                Lesson(o.getLong("id"), o.getInt("day"), o.getString("subject"),
                    o.getInt("start"), o.getInt("end"))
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
                .put("start", it.startMin).put("end", it.endMin))
        }
        prefs.edit().putString("lessons", arr.toString()).apply()
    }

    /** Резервная копия: расписание + оформление виджета. */
    fun exportJson(): String {
        val arr = JSONArray()
        loadLessons().forEach {
            arr.put(JSONObject()
                .put("id", it.id).put("day", it.day).put("subject", it.subject)
                .put("start", fmt(it.startMin)).put("end", fmt(it.endMin)))
        }
        return JSONObject()
            .put("version", 1)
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
            else Lesson(j.optLong("id", System.nanoTime() + i), d, j.getString("subject"), st, en)
        }
        saveLessons(list)
        if (o.has("widgetColor")) widgetColor = o.getInt("widgetColor")
        if (o.has("glass")) glass = o.getInt("glass")
        true
    } catch (e: Exception) {
        false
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
