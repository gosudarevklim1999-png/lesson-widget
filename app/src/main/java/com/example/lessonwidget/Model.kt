package com.example.lessonwidget

import java.time.LocalDate
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.net.Uri
import java.io.File
import java.text.SimpleDateFormat
import java.time.LocalDateTime
import java.util.Calendar
import java.util.Date
import java.util.Locale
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
/** Кружок или секция после школы. */
data class Club(val id: Long, val name: String, val day: Int, val start: Int, val end: Int, val room: String)

class ScheduleStore(context: Context) {
    private val prefsName = AccountManager.activePrefs(context)
    private val prefs = context.getSharedPreferences(prefsName, Context.MODE_PRIVATE)
    private val appContext = context.applicationContext

    init {
        val v = prefs.getInt("seed_v", if (prefs.getBoolean("seeded", false)) 1 else 0)
        if (v == 0) {
            // первый запуск: готовое расписание 6М
            if (loadLessons().isEmpty()) {
                val seed = ClassSchedules.forClass(AccountManager.activeClass(appContext))
                if (seed != null) saveLessons(seed)
            }
        } else if (v == 1) {
            // версия 1.2: в среду добавлен 7-й урок
            val list = loadLessons()
            if (list.isNotEmpty() && list.none { it.id == DefaultSchedule.WED7_ID }) {
                saveLessons(list + DefaultSchedule.wed7())
            }
        }
        prefs.edit().putInt("seed_v", 2).putBoolean("seeded", true).apply()
        ensureSubjectColors(loadLessons())
    }

    /** 0 — общие настройки виджета; иначе номер виджета (appWidgetId) со своими настройками. */
    var widgetScope: Int = 0

    private fun wk(key: String) = if (widgetScope == 0) key else "${key}__$widgetScope"

    fun hasWidgetOverrides(id: Int): Boolean = prefs.all.keys.any { it.endsWith("__$id") }

    /** Убрать личные настройки виджета: он снова живёт по общим. */
    fun clearWidgetOverrides(id: Int) {
        val e = prefs.edit()
        prefs.all.keys.filter { it.endsWith("__$id") }.forEach { e.remove(it) }
        e.apply()
    }

    var widgetColor: Int
        get() = prefs.getInt("color", 0xFFD49A35.toInt())
        set(v) = prefs.edit().putInt("color", v).apply()

    /** Непрозрачность фона виджета, 30..100 (%). */
    var glass: Int
        get() = prefs.getInt(wk("glass"), prefs.getInt("glass", 85))
        set(v) = prefs.edit().putInt(wk("glass"), v.coerceIn(30, 100)).apply()

    /** Номер темы фона приложения. */
    var bgTheme: Int
        get() = prefs.getInt("bg", 0)
        set(v) = prefs.edit().putInt("bg", v).apply()

    var snow: Boolean
        get() = prefs.getBoolean("snow", false)
        set(v) = prefs.edit().putBoolean("snow", v).apply()

    /** Свой цвет виджета для каждого урока. */
    var perSubject: Boolean
        get() = prefs.getBoolean("per_subject", true)
        set(v) = prefs.edit().putBoolean("per_subject", v).apply()

    /** «Жидкое стекло» в приложении и на виджете. */
    var liquid: Boolean
        get() = prefs.getBoolean("liquid", true)
        set(v) = prefs.edit().putBoolean("liquid", v).apply()

    /** Прозрачность стекла в приложении, 10..60 (%). */
    var glassUi: Int
        get() = prefs.getInt("glass_ui", 28)
        set(v) = prefs.edit().putInt("glass_ui", v.coerceIn(10, 60)).apply()

    fun subjectColors(): Map<String, Int> {
        val raw = prefs.getString("subject_colors", null) ?: return emptyMap()
        return try {
            val o = JSONObject(raw)
            o.keys().asSequence().associateWith { o.getInt(it) }
        } catch (e: Exception) {
            emptyMap()
        }
    }

    private fun saveSubjectColors(m: Map<String, Int>) {
        val o = JSONObject()
        m.forEach { (k, v) -> o.put(k, v) }
        prefs.edit().putString("subject_colors", o.toString()).apply()
    }

    fun setSubjectColor(subject: String, color: Int) {
        saveSubjectColors(subjectColors() + (subject to color))
    }

    fun clearSubjectColor(subject: String, lessons: List<Lesson>) {
        saveSubjectColors(subjectColors() - subject)
        ensureSubjectColors(lessons)
    }

    private fun baseHue(): Float {
        val a = FloatArray(3)
        android.graphics.Color.colorToHSV(widgetColor, a)
        return a[0]
    }

    /** Предметам без цвета подбирается цвет автоматически (и запоминается). */
    fun ensureSubjectColors(lessons: List<Lesson>) {
        val m = subjectColors().toMutableMap()
        var changed = false
        for (s in lessons.map { it.subject }.distinct()) {
            if (s !in m) {
                m[s] = AutoPalettes.ALL[0].gen(m.size, baseHue())
                changed = true
            }
        }
        if (changed) saveSubjectColors(m)
    }

    /** Раскрасить все предметы выбранным набором. */
    fun applyPalette(index: Int, lessons: List<Lesson>) {
        val m = subjectColors().toMutableMap()
        val hue = baseHue()
        lessons.map { it.subject }.distinct().forEachIndexed { i, s ->
            m[s] = AutoPalettes.ALL[index].gen(i, hue)
        }
        saveSubjectColors(m)
    }

    // ── Настройки виджета ──
    /** 0 Стекло, 1 Обычный, 2 Неон, 3 Чёрный, 4 Пастель, 5 Космос, 6 Фото */
    var wStyle: Int
        get() = prefs.getInt(wk("w_style"), prefs.getInt("w_style", 0))
        set(v) = prefs.edit().putInt(wk("w_style"), v).apply()

    /** Вид виджета: 0 «Карточки» (как в школьном приложении), 1 «Классика». */
    var wLayout: Int
        get() = prefs.getInt(wk("w_layout"), prefs.getInt("w_layout", 0))
        set(v) = prefs.edit().putInt(wk("w_layout"), v).apply()

    /** Закругление углов виджета, dp. */
    var wCorner: Int
        get() = prefs.getInt(wk("w_corner"), prefs.getInt("w_corner", 22))
        set(v) = prefs.edit().putInt(wk("w_corner"), v.coerceIn(0, 40)).apply()

    /** Размер текста виджета, %. */
    var wTextScale: Int
        get() = prefs.getInt(wk("w_text"), prefs.getInt("w_text", 100))
        set(v) = prefs.edit().putInt(wk("w_text"), v.coerceIn(70, 150)).apply()

    /** Где блок «Дальше»: 0 справа, 1 снизу, 2 скрыть. */
    var wNextPos: Int
        get() = prefs.getInt(wk("w_next_pos"), prefs.getInt("w_next_pos", 0))
        set(v) = prefs.edit().putInt(wk("w_next_pos"), v).apply()

    var wShowRoom: Boolean
        get() = prefs.getBoolean(wk("w_room"), prefs.getBoolean("w_room", true))
        set(v) = prefs.edit().putBoolean(wk("w_room"), v).apply()

    var wShowCountdown: Boolean
        get() = prefs.getBoolean(wk("w_countdown"), prefs.getBoolean("w_countdown", true))
        set(v) = prefs.edit().putBoolean(wk("w_countdown"), v).apply()

    var wShowNext: Boolean
        get() = prefs.getBoolean(wk("w_next"), prefs.getBoolean("w_next", true))
        set(v) = prefs.edit().putBoolean(wk("w_next"), v).apply()

    var wShowEmoji: Boolean
        get() = prefs.getBoolean(wk("w_emoji"), prefs.getBoolean("w_emoji", true))
        set(v) = prefs.edit().putBoolean(wk("w_emoji"), v).apply()

    var wShowFlakes: Boolean
        get() = prefs.getBoolean(wk("w_flakes"), prefs.getBoolean("w_flakes", true))
        set(v) = prefs.edit().putBoolean(wk("w_flakes"), v).apply()

    /** Полоска прогресса текущего урока. */
    var wShowProgress: Boolean
        get() = prefs.getBoolean(wk("w_progress"), prefs.getBoolean("w_progress", true))
        set(v) = prefs.edit().putBoolean(wk("w_progress"), v).apply()

    /** Аватар-помощник в углу виджета. */
    var wShowMascot: Boolean
        get() = prefs.getBoolean(wk("w_mascot"), prefs.getBoolean("w_mascot", true))
        set(v) = prefs.edit().putBoolean(wk("w_mascot"), v).apply()

    /** Размер текста в приложении, %. */
    var appText: Int
        get() = prefs.getInt("app_text", 100)
        set(v) = prefs.edit().putInt("app_text", v.coerceIn(80, 130)).apply()

    /** Приветствие при запуске приложения. */
    var greeting: Boolean
        get() = prefs.getBoolean("greeting", true)
        set(v) = prefs.edit().putBoolean("greeting", v).apply()

    /** Сугробы на карточках и внизу экрана. */
    var drifts: Boolean
        get() = prefs.getBoolean("drifts", true)
        set(v) = prefs.edit().putBoolean("drifts", v).apply()

    // ── Оценки ──
    /** Округлять четвертную от 0,6 (строго), а не от 0,5. */
    var gradeStrict: Boolean
        get() = prefs.getBoolean("grade_strict", false)
        set(v) = prefs.edit().putBoolean("grade_strict", v).apply()

    fun grades(): Map<String, List<Grade>> {
        val raw = prefs.getString("grades", null) ?: return emptyMap()
        return try {
            val o = JSONObject(raw)
            o.keys().asSequence().associateWith { k ->
                val arr = o.getJSONArray(k)
                (0 until arr.length()).map { i ->
                    val p = arr.getJSONArray(i)
                    Grade(p.getInt(0), p.getInt(1), if (p.length() > 2) p.optLong(2, 0L) else 0L)
                }
            }
        } catch (e: Exception) {
            emptyMap()
        }
    }

    private fun saveGrades(m: Map<String, List<Grade>>) {
        val o = JSONObject()
        m.forEach { (k, list) ->
            val arr = JSONArray()
            list.forEach { arr.put(JSONArray().put(it.value).put(it.weight).put(it.time)) }
            o.put(k, arr)
        }
        prefs.edit().putString("grades", o.toString()).apply()
    }

    fun addGrade(subject: String, value: Int, weight: Int, time: Long = 0L) {
        val m = grades().toMutableMap()
        m[subject] = (m[subject] ?: emptyList()) + Grade(value, weight, time)
        saveGrades(m)
    }

    fun removeGrade(subject: String, index: Int) {
        val m = grades().toMutableMap()
        val list = (m[subject] ?: return).toMutableList()
        if (index in list.indices) list.removeAt(index)
        m[subject] = list
        saveGrades(m)
    }

    // ── Оценки из уведомлений школьного приложения ──
    fun gradeLog(): List<GradeLogEntry> {
        val raw = prefs.getString("grade_log", null) ?: return emptyList()
        return try {
            val arr = JSONArray(raw)
            (0 until arr.length()).map { i ->
                val o = arr.getJSONObject(i)
                GradeLogEntry(o.getString("s"), o.getString("r"), o.getInt("v"), o.getLong("t"))
            }
        } catch (e: Exception) {
            emptyList()
        }
    }

    /** Сколько оценок было принято из уведомлений за всё время (меняется при каждой новой). */
    fun gradeLogCount(): Int = prefs.getInt("grade_log_count", 0)

    /** Принимает оценку из уведомления. Возвращает предмет или null, если это уведомление уже учтено. */
    fun importGrade(key: String, school: String, value: Int): String? {
        val keys = try {
            JSONArray(prefs.getString("grade_keys", "[]"))
        } catch (e: Exception) {
            JSONArray()
        }
        for (i in 0 until keys.length()) if (keys.getString(i) == key) return null

        val subject = SubjectMatch.resolve(school, loadLessons().map { it.subject }.distinct())
        addGrade(subject, value, 1, System.currentTimeMillis())

        val log = JSONArray()
        log.put(JSONObject().put("s", school).put("r", subject).put("v", value).put("t", System.currentTimeMillis()))
        val old = gradeLog()
        old.take(29).forEach {
            log.put(JSONObject().put("s", it.school).put("r", it.subject).put("v", it.value).put("t", it.time))
        }
        val newKeys = JSONArray()
        newKeys.put(key)
        for (i in 0 until minOf(keys.length(), 199)) newKeys.put(keys.getString(i))
        prefs.edit()
            .putString("grade_log", log.toString())
            .putString("grade_keys", newKeys.toString())
            .putInt("grade_log_count", gradeLogCount() + 1)
            .apply()
        return subject
    }

    fun setGradeWeight(subject: String, index: Int, weight: Int) {
        val m = grades().toMutableMap()
        val list = (m[subject] ?: return).toMutableList()
        if (index in list.indices) list[index] = Grade(list[index].value, weight.coerceIn(1, 3), list[index].time)
        m[subject] = list
        saveGrades(m)
    }

    // ── Заходы в приложение (для опыта и значков) ──
    fun visitDays(): Int = prefs.getInt("visit_days", 0)
    fun visitBest(): Int = prefs.getInt("visit_best", 0)

    /** Отмечает, что сегодня приложение открывали. Считает дни и серию заходов подряд. */
    fun touchVisit() {
        val f = SimpleDateFormat("yyyyMMdd", Locale.US)
        val today = f.format(Date())
        val last = prefs.getString("visit_last", null)
        if (last == today) return
        val cal = Calendar.getInstance()
        cal.add(Calendar.DAY_OF_YEAR, -1)
        val yesterday = f.format(cal.time)
        val streak = if (last == yesterday) prefs.getInt("visit_streak", 0) + 1 else 1
        prefs.edit()
            .putString("visit_last", today)
            .putInt("visit_streak", streak)
            .putInt("visit_days", visitDays() + 1)
            .putInt("visit_best", maxOf(visitBest(), streak))
            .apply()
    }

    // ── Смайлики предметов ──
    fun subjectEmojis(): Map<String, String> {
        val raw = prefs.getString("subject_emojis", null) ?: return emptyMap()
        return try {
            val o = JSONObject(raw)
            o.keys().asSequence().associateWith { o.getString(it) }
        } catch (e: Exception) {
            emptyMap()
        }
    }

    private fun saveSubjectEmojis(m: Map<String, String>) {
        val o = JSONObject()
        m.forEach { (k, v) -> o.put(k, v) }
        prefs.edit().putString("subject_emojis", o.toString()).apply()
    }

    fun emojiFor(subject: String): String = subjectEmojis()[subject] ?: Emojis.auto(subject)

    fun setSubjectEmoji(subject: String, emoji: String) {
        saveSubjectEmojis(subjectEmojis() + (subject to emoji))
    }

    fun clearSubjectEmoji(subject: String) {
        saveSubjectEmojis(subjectEmojis() - subject)
    }

    // ── Своё фото на фон виджета ──
    fun photoFile(): File = File(appContext.filesDir, AccountManager.photoName(prefsName))

    fun hasPhoto(): Boolean = photoFile().exists()

    fun clearPhoto() {
        photoFile().delete()
    }

    fun savePhoto(uri: Uri): Boolean = try {
        val cr = appContext.contentResolver
        val bounds = BitmapFactory.Options()
        bounds.inJustDecodeBounds = true
        cr.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
        var sample = 1
        while (bounds.outWidth / sample > 1600 || bounds.outHeight / sample > 1600) sample *= 2
        val opts = BitmapFactory.Options()
        opts.inSampleSize = sample
        val bmp = cr.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, opts) }
        if (bmp == null) {
            false
        } else {
            var rotation = 0
            try {
                cr.openInputStream(uri)?.use { ins ->
                    val ex = android.media.ExifInterface(ins)
                    rotation = when (ex.getAttributeInt(android.media.ExifInterface.TAG_ORIENTATION, 1)) {
                        6 -> 90
                        3 -> 180
                        8 -> 270
                        else -> 0
                    }
                }
            } catch (e: Exception) {
                rotation = 0
            }
            val out = if (rotation != 0) {
                val m = Matrix()
                m.postRotate(rotation.toFloat())
                Bitmap.createBitmap(bmp, 0, 0, bmp.width, bmp.height, m, true)
            } else bmp
            photoFile().outputStream().use { out.compress(Bitmap.CompressFormat.JPEG, 90, it) }
            true
        }
    } catch (e: Exception) {
        false
    }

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

    // ───── Замены на один день, каникулы, пометки «что взять» ─────

    /** Замены: дата (гггг-мм-дд) → полный список уроков этого дня. */
    fun loadOverrides(): Map<String, List<Lesson>> {
        val raw = prefs.getString("overrides", null) ?: return emptyMap()
        return try {
            val o = JSONObject(raw)
            val result = LinkedHashMap<String, List<Lesson>>()
            o.keys().forEach { date ->
                val arr = o.getJSONArray(date)
                result[date] = (0 until arr.length()).map {
                    val l = arr.getJSONObject(it)
                    Lesson(l.getLong("id"), l.getInt("day"), l.getString("subject"),
                        l.getInt("start"), l.getInt("end"), l.optString("room", ""))
                }
            }
            result
        } catch (e: Exception) {
            emptyMap()
        }
    }

    fun saveOverrides(map: Map<String, List<Lesson>>) {
        val o = JSONObject()
        map.forEach { (date, list) ->
            val arr = JSONArray()
            list.forEach {
                arr.put(JSONObject()
                    .put("id", it.id).put("day", it.day).put("subject", it.subject)
                    .put("start", it.startMin).put("end", it.endMin).put("room", it.room))
            }
            o.put(date, arr)
        }
        prefs.edit().putString("overrides", o.toString()).apply()
    }

    /** Каникулы: пары «первый день, последний день» в формате гггг-мм-дд. */
    fun loadVacations(): List<Pair<String, String>> {
        val raw = prefs.getString("vacations", null) ?: return emptyList()
        return try {
            val arr = JSONArray(raw)
            (0 until arr.length()).map {
                val o = arr.getJSONObject(it)
                Pair(o.getString("from"), o.getString("to"))
            }
        } catch (e: Exception) {
            emptyList()
        }
    }

    fun saveVacations(list: List<Pair<String, String>>) {
        val arr = JSONArray()
        list.forEach { arr.put(JSONObject().put("from", it.first).put("to", it.second)) }
        prefs.edit().putString("vacations", arr.toString()).apply()
    }

    fun isVacation(date: LocalDate): Boolean = loadVacations().any {
        try {
            !date.isBefore(LocalDate.parse(it.first)) && !date.isAfter(LocalDate.parse(it.second))
        } catch (e: Exception) {
            false
        }
    }

    /** Пометки к предметам: «Физкультура» → «форма». */
    fun loadNotes(): Map<String, String> {
        val raw = prefs.getString("subject_notes", null) ?: return emptyMap()
        return try {
            val o = JSONObject(raw)
            val result = LinkedHashMap<String, String>()
            o.keys().forEach { result[it] = o.getString(it) }
            result
        } catch (e: Exception) {
            emptyMap()
        }
    }

    fun saveNotes(map: Map<String, String>) {
        val o = JSONObject()
        map.forEach { (k, v) -> o.put(k, v) }
        prefs.edit().putString("subject_notes", o.toString()).apply()
    }

    // ───── Кружки и секции ─────

    fun loadClubs(): List<Club> {
        val raw = prefs.getString("clubs", null) ?: return emptyList()
        return try {
            val arr = JSONArray(raw)
            (0 until arr.length()).map {
                val o = arr.getJSONObject(it)
                Club(o.getLong("id"), o.getString("name"), o.getInt("day"), o.getInt("start"), o.getInt("end"), o.optString("room", ""))
            }
        } catch (e: Exception) {
            emptyList()
        }
    }

    fun saveClubs(list: List<Club>) {
        val arr = JSONArray()
        list.forEach {
            arr.put(JSONObject().put("id", it.id).put("name", it.name).put("day", it.day)
                .put("start", it.start).put("end", it.end).put("room", it.room))
        }
        prefs.edit().putString("clubs", arr.toString()).apply()
    }

    /** Кружки как уроки (с отрицательным id, чтобы отличать от школьных). */
    fun clubLessons(dow: Int): List<Lesson> = loadClubs().filter { it.day == dow }
        .map { Lesson(-it.id, it.day, it.name, it.start, it.end, it.room) }

    /** Уроки на конкретную дату с учётом каникул и замен. */
    fun lessonsOn(date: LocalDate): List<Lesson> {
        if (isVacation(date)) return emptyList()
        val dow = date.dayOfWeek.value
        val school = loadOverrides()[date.toString()] ?: loadLessons().filter { it.day == dow }
        return school + clubLessons(dow)
    }

    /**
     * Расписание на ближайшие 7 дней, начиная с сегодняшнего, в привычном виде «по дням недели».
     * Подходит всему, что считает по дням недели (виджеты, тихий режим): замены и каникулы уже учтены.
     */
    fun loadLessonsEffective(from: LocalDate = LocalDate.now(), includeClubs: Boolean = true): List<Lesson> {
        val base = loadLessons()
        val overrides = loadOverrides()
        val vacations = loadVacations()
        val out = ArrayList<Lesson>()
        for (off in 0..6) {
            val date = from.plusDays(off.toLong())
            val vacation = vacations.any {
                try {
                    !date.isBefore(LocalDate.parse(it.first)) && !date.isAfter(LocalDate.parse(it.second))
                } catch (e: Exception) {
                    false
                }
            }
            when {
                vacation -> {}
                overrides[date.toString()] != null -> out.addAll(overrides[date.toString()]!!)
                else -> out.addAll(base.filter { it.day == date.dayOfWeek.value })
            }
            if (!vacation && includeClubs) out.addAll(clubLessons(date.dayOfWeek.value))
        }
        return out
    }

    fun saveLessons(list: List<Lesson>) {
        val arr = JSONArray()
        list.forEach {
            arr.put(JSONObject()
                .put("id", it.id).put("day", it.day).put("subject", it.subject)
                .put("start", it.startMin).put("end", it.endMin).put("room", it.room))
        }
        prefs.edit().putString("lessons", arr.toString()).apply()
        ensureSubjectColors(list)
    }

    /** Резервная копия: расписание + оформление виджета. */
    fun exportJson(): String {
        val arr = JSONArray()
        loadLessons().forEach {
            arr.put(JSONObject()
                .put("id", it.id).put("day", it.day).put("subject", it.subject)
                .put("start", fmt(it.startMin)).put("end", fmt(it.endMin)).put("room", it.room))
        }
        val gradesObj = JSONObject()
        grades().forEach { (k, list) ->
            val a = JSONArray()
            list.forEach { a.put(JSONArray().put(it.value).put(it.weight).put(it.time)) }
            gradesObj.put(k, a)
        }
        return JSONObject()
            .put("version", 2)
            .put("widgetColor", widgetColor)
            .put("glass", glass)
            .put("lessons", arr)
            .put("grades", gradesObj)
            .toString(2)
    }

    /** Принимает файл с расписанием и/или оценками. Любая из частей может отсутствовать. */
    fun importJson(text: String): Boolean = try {
        val o = JSONObject(text)
        var any = false
        if (o.has("lessons")) {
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
            any = true
        }
        if (o.has("grades")) {
            val g = o.getJSONObject("grades")
            val imported = g.keys().asSequence().associateWith { k ->
                val arr = g.getJSONArray(k)
                (0 until arr.length()).map { i ->
                    val p = arr.getJSONArray(i)
                    Grade(p.getInt(0).coerceIn(2, 5), p.getInt(1).coerceIn(1, 3), if (p.length() > 2) p.optLong(2, 0L) else 0L)
                }
            }
            saveGrades(grades() + imported)
            any = true
        }
        if (o.has("widgetColor")) widgetColor = o.getInt("widgetColor")
        if (o.has("glass")) glass = o.getInt("glass")
        any
    } catch (e: Exception) {
        false
    }
}

/** Расписание 6М (по скриншотам из школьного приложения). */
object DefaultSchedule {
    const val WED7_ID = 1999L

    /** Среда, 7 урок: математика в том же кабинете. */
    fun wed7() = Lesson(WED7_ID, 3, "Математика", 790, 830, "307")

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
        out += wed7()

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

    /**
     * Что рисовать на виджете.
     * cur — идущий урок, big — самый крупный блок, nextLine — «следующий» внизу слева,
     * list — блок «Дальше» (остальные), breakMin — длина перемены, если сейчас перемена.
     */
    class WidgetData(
        val cur: Lesson?,
        val big: Lesson?,
        val nextLine: Lesson?,
        val list: List<Lesson>,
        val nextDayOffset: Int,
        val breakMin: Int
    )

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

    fun widgetData(lessons: List<Lesson>, today: Int, nowMin: Int): WidgetData {
        val st = compute(lessons, today, nowMin)
        val nxt = st.next
        val upcoming: List<Lesson> = when {
            nxt == null -> emptyList()
            st.nextDayOffset == 0 ->
                lessons.filter { it.day == today && it.startMin > nowMin }.sortedBy { it.startMin }
            else -> lessons.filter { it.day == nxt.day }.sortedBy { it.startMin }
        }
        val big = st.current ?: upcoming.firstOrNull()
        val after = if (st.current != null) upcoming else upcoming.drop(1)
        val prev = lessons.filter { it.day == today && it.endMin <= nowMin }.maxByOrNull { it.endMin }
        val brk = if (st.current == null && big != null && st.nextDayOffset == 0 && prev != null)
            big.startMin - prev.endMin else 0
        return WidgetData(st.current, big, after.firstOrNull(), after.drop(1), st.nextDayOffset,
            if (brk in 1..45) brk else 0)
    }
}

/** Наборы цветов для автоподборки. gen(номер предмета, оттенок акцента) → цвет. */
class AutoPalette(val name: String, val gen: (Int, Float) -> Int)

object AutoPalettes {
    private fun hsv(h: Float, s: Float, v: Float): Int =
        android.graphics.Color.HSVToColor(floatArrayOf(((h % 360f) + 360f) % 360f, s, v))

    val ALL = listOf(
        AutoPalette("Радуга") { i, b -> hsv(b + i * 137.5f, 0.60f, 0.75f) },
        AutoPalette("Тёплая") { i, _ -> hsv(335f + (i * 37) % 80, 0.65f, 0.80f) },
        AutoPalette("Холодная") { i, _ -> hsv(170f + (i * 43) % 100, 0.55f, 0.72f) },
        AutoPalette("Пастель") { i, b -> hsv(b + i * 137.5f, 0.35f, 0.90f) },
        AutoPalette("Вокруг моего цвета") { i, b ->
            hsv(b + ((i % 7) - 3) * 14f, 0.50f + (i % 3) * 0.15f, 0.55f + (i % 4) * 0.08f)
        }
    )
}

/** Смайлики предметов. */
object Emojis {
    val PICK = listOf(
        "🧮", "➗", "📐", "📏", "✏️", "📖",
        "📚", "🌐", "🏛️", "🌍", "🌿", "🧬",
        "⚛️", "🧪", "💻", "⚽", "🏃", "🎵",
        "🎨", "🛠️", "🛡️", "💬", "🧭", "📘",
        "🔬", "🎭", "🎤", "🏆", "🌟", "❄️",
        "🔥", "⭐", "📝", "🧠", "🎯", "🍀"
    )

    fun auto(subject: String): String {
        val s = subject.lowercase()
        return when {
            "геометр" in s -> "📐"
            "алгебр" in s -> "➗"
            "математ" in s -> "🧮"
            "черч" in s -> "📏"
            "русск" in s -> "✏️"
            "литератур" in s -> "📖"
            "англ" in s || "иностр" in s -> "🌐"
            "истор" in s -> "🏛️"
            "общество" in s -> "🌟"
            "географ" in s -> "🌍"
            "биолог" in s -> "🌿"
            "физкульт" in s || "физическ" in s -> "⚽"
            "физик" in s -> "⚛️"
            "хими" in s -> "🧪"
            "информат" in s -> "💻"
            "музык" in s -> "🎵"
            "изо" in s || "изобраз" in s -> "🎨"
            "технолог" in s || "труд" in s -> "🛠️"
            "обзр" in s || "безопасн" in s -> "🛡️"
            "разговор" in s -> "💬"
            "россия" in s || "горизонт" in s -> "🧭"
            else -> "📘"
        }
    }
}

/** Тексты для вида «Карточки». Одни и те же для виджета и для превью в приложении. */
class CardsContent(
    val big: Lesson?,
    val cur: Lesson?,
    val label: String,
    val date: String,
    val emoji: String,
    val subject: String,
    val sub: String,
    val time: String,
    val pill: String,
    val nowSubject: String,
    val nowSub: String,
    val following: List<Pair<String, String>>
)

object Cards {
    private val MONTHS = listOf(
        "янв.", "февр.", "мар.", "апр.", "мая", "июн.",
        "июл.", "авг.", "сент.", "окт.", "нояб.", "дек."
    )

    fun durationText(min: Int): String {
        val m = maxOf(min, 1)
        return if (m >= 60) "${m / 60} ч ${m % 60} мин" else "$m мин"
    }

    fun build(store: ScheduleStore, lessons: List<Lesson>, now: LocalDateTime): CardsContent {
        val nowMin = now.hour * 60 + now.minute
        val d = ScheduleLogic.widgetData(lessons, now.dayOfWeek.value, nowMin)
        val big = d.big
        val offset = d.nextDayOffset
        val date = "${DAYS[now.dayOfWeek.value - 1]} · ${now.dayOfMonth} ${MONTHS[now.monthValue - 1]} · ${fmt(nowMin)}"

        val following = (listOfNotNull(d.nextLine) + d.list).map {
            val name = (if (store.wShowEmoji) store.emojiFor(it.subject) + " " else "") + it.subject
            Pair(name, "${fmt(it.startMin)} — ${fmt(it.endMin)}")
        }

        if (big == null) {
            return CardsContent(
                null, null, "РАСПИСАНИЕ", date, "📘", "Пока пусто", "Добавьте уроки в приложении",
                "", "", "Свободное время", "Занятий сейчас нет", emptyList()
            )
        }

        val label = if (d.cur != null) "ТЕКУЩИЙ УРОК" else "СЛЕДУЮЩИЙ УРОК"
        val sub = if (store.wShowRoom && big.room.isNotBlank()) "каб. ${big.room}" else "Школьный урок"
        val pill = when {
            !store.wShowCountdown -> ""
            d.cur != null -> "ОСТАЛОСЬ " + durationText(big.endMin - nowMin).uppercase()
            offset == 0 -> "ЧЕРЕЗ " + durationText(big.startMin - nowMin).uppercase()
            offset == 1 -> "ЗАВТРА"
            else -> DAYS[big.day - 1]
        }
        val nowSubject: String
        val nowSub: String
        if (d.cur != null) {
            nowSubject = "Идёт урок"
            nowSub = "до ${fmt(d.cur.endMin)}"
        } else if (d.breakMin > 0) {
            nowSubject = "Перемена"
            nowSub = "до ${fmt(big.startMin)}"
        } else {
            nowSubject = "Свободное время"
            nowSub = "Занятий сейчас нет"
        }
        return CardsContent(
            big, d.cur, label, date, store.emojiFor(big.subject), big.subject, sub,
            "${fmt(big.startMin)} — ${fmt(big.endMin)}", pill, nowSubject, nowSub, following
        )
    }
}

class Grade(val value: Int, val weight: Int, val time: Long = 0L)

object GradeMath {
    fun avg(list: List<Grade>): Double? {
        val w = list.sumOf { it.weight }
        if (w == 0) return null
        return list.sumOf { it.value * it.weight }.toDouble() / w
    }

    /** Четвертная оценка из среднего. strict — округлять от 0,6. */
    fun rounded(avg: Double, strict: Boolean): Int {
        val th = if (strict) 0.6 else 0.5
        val fl = kotlin.math.floor(avg)
        return (if (avg - fl + 1e-9 >= th) fl + 1 else fl).toInt()
    }

    /** Сколько пятёрок (с весом 1) нужно, чтобы выйти на оценку target. */
    fun need(list: List<Grade>, target: Int, strict: Boolean): Int {
        val t = target - (if (strict) 0.4 else 0.5)
        val w = list.sumOf { it.weight }
        val s = list.sumOf { it.value * it.weight }
        if (w == 0) return 1
        if (s.toDouble() / w + 1e-9 >= t) return 0
        return kotlin.math.ceil((t * w - s) / (5 - t) - 1e-9).toInt()
    }

    fun text(x: Double): String = "%.2f".format(java.util.Locale.US, x).replace('.', ',')
}

/** Расписание обычным текстом: для помощника и для вставки в чат. */
object ScheduleText {
    val DAY_FULL = listOf("Понедельник", "Вторник", "Среда", "Четверг", "Пятница", "Суббота", "Воскресенье")

    fun build(lessons: List<Lesson>): String {
        val sb = StringBuilder("Моё школьное расписание:\n")
        for (d in 1..7) {
            val list = lessons.filter { it.day == d }.sortedBy { it.startMin }
            if (list.isEmpty()) continue
            sb.append(DAY_FULL[d - 1]).append(": ")
            sb.append(list.joinToString("; ") {
                "${fmt(it.startMin)}–${fmt(it.endMin)} ${it.subject}" +
                    if (it.room.isNotBlank()) " (каб. ${it.room})" else ""
            })
            sb.append("\n")
        }
        return sb.toString().trim()
    }
}

class GradeLogEntry(val school: String, val subject: String, val value: Int, val time: Long)

class Achievement(
    val emoji: String,
    val title: String,
    val hint: String,
    val xp: Int,
    val unlocked: Boolean,
    val progress: String
)

class WeekSummary(
    val count: Int,
    val avg: Double?,
    val fives: Int,
    val bestSubject: String?,
    val bestAvg: Double?,
    val cleanDays: Int?
)

class Visits(val days: Int, val best: Int)

class Level(val level: Int, val title: String, val into: Int, val need: Int, val total: Int)

/** Значки, опыт и уровни. Оценки считаются по порядку, даты есть только у пришедших из уведомлений. */
object Achievements {
    private const val DAY = 24L * 60 * 60 * 1000
    private val TITLES = listOf(
        "Новичок", "Ученик", "Знаток", "Умница", "Эрудит",
        "Отличник", "Мастер", "Профессор", "Академик", "Легенда"
    )

    /** (лучшая серия пятёрок подряд, текущая серия) по порядку оценок предмета. */
    fun streaks(list: List<Grade>): Pair<Int, Int> {
        var best = 0
        var run = 0
        for (g in list) {
            if (g.value == 5) {
                run += 1
                if (run > best) best = run
            } else {
                run = 0
            }
        }
        return best to run
    }

    private fun gradeXpOf(g: Grade): Int =
        when (g.value) {
            5 -> 10
            4 -> 6
            3 -> 2
            else -> 0
        } * g.weight

    /** Опыт за оценки: пятёрка 10, четвёрка 6, тройка 2, умножается на вес. */
    fun gradeXp(all: Map<String, List<Grade>>): Int = all.values.flatten().sumOf { gradeXpOf(it) }

    /** Опыт за дни в приложении: 5 за каждый день, когда его открывали. */
    fun visitXp(v: Visits): Int = v.days * 5

    fun levelOf(xp: Int): Level {
        var l = 1
        var need = 50
        var rest = xp
        while (rest >= need) {
            rest -= need
            l += 1
            need = 50 + (l - 1) * 25
        }
        return Level(l, TITLES[minOf(l, TITLES.size) - 1], rest, need, xp)
    }

    fun week(all: Map<String, List<Grade>>, now: Long): WeekSummary {
        val dated = all.flatMap { (s, l) -> l.filter { it.time > 0L }.map { s to it } }
        val recent = dated.filter { now - it.second.time <= 7 * DAY }
        val avg = if (recent.isEmpty()) null else GradeMath.avg(recent.map { it.second })
        val bySubject = recent.groupBy({ it.first }, { it.second })
            .mapNotNull { (s, l) -> GradeMath.avg(l)?.let { a -> s to a } }
        val best = bySubject.maxByOrNull { it.second }
        val clean = if (dated.isEmpty()) null else {
            val lastLow = dated.filter { it.second.value <= 3 }.maxOfOrNull { it.second.time }
            val from = lastLow ?: dated.minOf { it.second.time }
            ((now - from) / DAY).toInt()
        }
        return WeekSummary(
            recent.size, avg, recent.count { it.second.value == 5 }, best?.first, best?.second, clean
        )
    }

    fun compute(all: Map<String, List<Grade>>, visits: Visits, now: Long): List<Achievement> {
        val subjects = all.filter { it.value.isNotEmpty() }
        val flat = subjects.values.flatten()
        val fives = flat.count { it.value == 5 }
        val bestStreak = subjects.values.maxOfOrNull { streaks(it).first } ?: 0
        val perfect = subjects.filter { (_, l) -> l.size >= 3 && l.all { it.value == 5 } }.keys
        val noLow = flat.size >= 5 && flat.all { it.value >= 4 }
        val fixed = subjects.values.any { l ->
            l.indices.any { i -> l[i].value <= 3 && l.drop(i + 1).any { it.value >= 4 } }
        }
        val avgs = subjects.values.mapNotNull { GradeMath.avg(it) }
        val overall = if (avgs.isEmpty()) 0.0 else avgs.average()
        val bigFive = flat.count { it.value == 5 && it.weight >= 2 }
        val maxInSubject = subjects.values.maxOfOrNull { it.size } ?: 0
        val math = all["Математика"] ?: emptyList()
        val rus = all["Русский язык"] ?: emptyList()
        val pe = all["Физкультура"] ?: emptyList()
        val mathAvg = GradeMath.avg(math)
        val rusAvg = GradeMath.avg(rus)
        val weekGrades = all.values.flatten().filter { it.time > 0L && now - it.time <= 7 * DAY }
        val perfectWeek = weekGrades.size >= 3 && weekGrades.all { it.value >= 4 }

        return listOf(
            Achievement("🌱", "Первая пятёрка", "Получи первую пятёрку", 10, fives >= 1, "$fives из 1"),
            Achievement("⭐", "10 пятёрок", "Набери десять пятёрок", 20, fives >= 10, "${minOf(fives, 10)} из 10"),
            Achievement("🌟", "25 пятёрок", "Набери двадцать пять пятёрок", 40, fives >= 25, "${minOf(fives, 25)} из 25"),
            Achievement("💫", "50 пятёрок", "Набери пятьдесят пятёрок", 80, fives >= 50, "${minOf(fives, 50)} из 50"),
            Achievement("✨", "Серия из 3", "3 пятёрки подряд по одному предмету", 10, bestStreak >= 3, "${minOf(bestStreak, 3)} из 3"),
            Achievement("🔥", "Серия из 5", "5 пятёрок подряд по одному предмету", 30, bestStreak >= 5, "${minOf(bestStreak, 5)} из 5"),
            Achievement("🚀", "Серия из 10", "10 пятёрок подряд по одному предмету", 60, bestStreak >= 10, "${minOf(bestStreak, 10)} из 10"),
            Achievement("🏅", "Отличник предмета", "Средний 5,00 по предмету (от 3 оценок)", 30, perfect.isNotEmpty(), "${perfect.size} предм."),
            Achievement("🎖️", "Три отличных предмета", "Средний 5,00 сразу по трём предметам", 60, perfect.size >= 3, "${minOf(perfect.size, 3)} из 3"),
            Achievement("🛡️", "Без троек", "Нет оценок ниже 4 (минимум 5 оценок)", 40, noLow, "${flat.count { it.value <= 3 }} ниже 4"),
            Achievement("🔧", "Исправил оценку", "После тройки или двойки получил 4 или 5", 30, fixed, "пока нет"),
            Achievement("📈", "Средний выше 4,5", "Средний балл по предметам от 4,5", 40, avgs.isNotEmpty() && overall >= 4.5, GradeMath.text(overall)),
            Achievement("💎", "Средний выше 4,8", "Средний балл по предметам от 4,8", 80, avgs.isNotEmpty() && overall >= 4.8, GradeMath.text(overall)),
            Achievement("✍️", "Пятёрка за важную работу", "Пятёрка с весом 2 или больше", 20, bigFive >= 1, "$bigFive"),
            Achievement("🗂️", "Разносторонний", "Оценки по пяти предметам", 20, subjects.size >= 5, "${minOf(subjects.size, 5)} из 5"),
            Achievement("🌈", "Все предметы", "Оценки по восьми предметам", 40, subjects.size >= 8, "${minOf(subjects.size, 8)} из 8"),
            Achievement("📚", "Марафонец", "Десять оценок по одному предмету", 30, maxInSubject >= 10, "${minOf(maxInSubject, 10)} из 10"),
            Achievement("🧮", "Математик", "Математика от 4,5 (минимум 5 оценок)", 30, math.size >= 5 && (mathAvg ?: 0.0) >= 4.5, mathAvg?.let { GradeMath.text(it) } ?: "нет оценок"),
            Achievement("✏️", "Грамотей", "Русский язык от 4,5 (минимум 5 оценок)", 30, rus.size >= 5 && (rusAvg ?: 0.0) >= 4.5, rusAvg?.let { GradeMath.text(it) } ?: "нет оценок"),
            Achievement("⚽", "Спортсмен", "Физкультура: все пятёрки (от 3 оценок)", 20, pe.size >= 3 && pe.all { it.value == 5 }, "${pe.size} оц."),
            Achievement("🗓️", "Идеальная неделя", "За 7 дней три оценки и все не ниже 4", 50, perfectWeek, "${weekGrades.size} оц."),
            Achievement("📆", "3 дня подряд", "Заходи в приложение три дня подряд", 10, visits.best >= 3, "${minOf(visits.best, 3)} из 3"),
            Achievement("📅", "7 дней подряд", "Заходи в приложение неделю подряд", 30, visits.best >= 7, "${minOf(visits.best, 7)} из 7"),
            Achievement("🏆", "30 дней подряд", "Заходи в приложение месяц подряд", 100, visits.best >= 30, "${minOf(visits.best, 30)} из 30"),
            Achievement("🎒", "Постоянный", "30 дней в приложении всего", 50, visits.days >= 30, "${minOf(visits.days, 30)} из 30")
        )
    }
}
