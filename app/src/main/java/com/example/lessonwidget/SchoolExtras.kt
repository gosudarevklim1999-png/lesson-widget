package com.example.lessonwidget

import android.app.DatePickerDialog
import android.content.Context
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.time.LocalDate
import java.time.LocalTime
import org.json.JSONArray
import org.json.JSONObject

// ───────────────────────── Дни рождения ─────────────────────────

data class Birthday(val name: String, val day: Int, val month: Int)

private val MONTHS_GEN = listOf(
    "января", "февраля", "марта", "апреля", "мая", "июня",
    "июля", "августа", "сентября", "октября", "ноября", "декабря"
)

object Birthdays {
    private fun prefs(ctx: Context) =
        ctx.applicationContext.getSharedPreferences("birthdays_state", Context.MODE_PRIVATE)

    fun all(ctx: Context): List<Birthday> {
        val raw = prefs(ctx).getString("list", null) ?: return emptyList()
        return try {
            val a = JSONArray(raw)
            (0 until a.length()).map {
                val o = a.getJSONObject(it)
                Birthday(o.getString("n"), o.getInt("d"), o.getInt("m"))
            }
        } catch (e: Exception) {
            emptyList()
        }
    }

    fun save(ctx: Context, list: List<Birthday>) {
        val a = JSONArray()
        list.forEach { a.put(JSONObject().put("n", it.name).put("d", it.day).put("m", it.month)) }
        prefs(ctx).edit().putString("list", a.toString()).apply()
        Reminders.refresh(ctx)
    }

    fun hasAny(ctx: Context): Boolean = all(ctx).isNotEmpty()

    fun on(ctx: Context, date: LocalDate): List<Birthday> =
        all(ctx).filter { it.day == date.dayOfMonth && it.month == date.monthValue }

    /** Поздравление для облачка аватара: один раз в день, если у кого-то день рождения. */
    fun greetingForToday(ctx: Context): String? {
        val today = LocalDate.now()
        val list = on(ctx, today)
        if (list.isEmpty()) return null
        val p = prefs(ctx)
        if (p.getString("greeted", "") == today.toString()) return null
        p.edit().putString("greeted", today.toString()).apply()
        val names = list.joinToString(" и ") { it.name }
        val wishes = listOf(
            "С днём рождения! Желаю ярких пятёрок, верных друзей и много радости!",
            "Поздравляю! Пусть все контрольные будут лёгкими, а каникулы длинными!",
            "С праздником! Пусть сбываются мечты и исполняются все желания!",
            "С днём рождения! Здоровья, удачи и отличного настроения каждый день!",
            "Поздравляю тебя! Пусть этот год будет самым весёлым и интересным!"
        )
        return "Сегодня день рождения: $names! 🎂 Не забудь поздравить: «${wishes.random()}»"
    }
}

@Composable
fun BirthdaysDialog(onClose: () -> Unit) {
    val ctx = LocalContext.current
    var list by remember { mutableStateOf(Birthdays.all(ctx)) }
    var name by remember { mutableStateOf("") }
    var day by remember { mutableIntStateOf(0) }
    var month by remember { mutableIntStateOf(0) }

    AlertDialog(
        onDismissRequest = onClose,
        title = { Text("Дни рождения") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    "Напомню вечером накануне и утром в сам день, а аватар подскажет, как поздравить.",
                    fontSize = 12.sp
                )
                if (list.isEmpty()) Text("Пока никого нет.")
                list.sortedWith(compareBy({ it.month }, { it.day })).forEach { b ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("${b.name} · ${b.day} ${MONTHS_GEN[b.month - 1]}", Modifier.weight(1f))
                        TextButton(onClick = {
                            val next = list.filter { it != b }
                            list = next
                            Birthdays.save(ctx, next)
                        }) { Text("Убрать") }
                    }
                }
                OutlinedTextField(
                    value = name, onValueChange = { name = it },
                    label = { Text("Имя") }, singleLine = true, modifier = Modifier.fillMaxWidth()
                )
                OutlinedButton(
                    onClick = {
                        val now = LocalDate.now()
                        DatePickerDialog(
                            ctx, { _, _, m, d -> day = d; month = m + 1 },
                            now.year, if (month > 0) month - 1 else now.monthValue - 1,
                            if (day > 0) day else now.dayOfMonth
                        ).show()
                    },
                    modifier = Modifier.fillMaxWidth()
                ) { Text(if (day > 0) "Дата: $day ${MONTHS_GEN[month - 1]}" else "Выбрать день и месяц") }
                OutlinedButton(
                    onClick = {
                        if (name.isNotBlank() && day > 0) {
                            val next = list + Birthday(name.trim(), day, month)
                            list = next
                            Birthdays.save(ctx, next)
                            name = ""
                            day = 0
                            month = 0
                        }
                    },
                    enabled = name.isNotBlank() && day > 0,
                    modifier = Modifier.fillMaxWidth()
                ) { Text("Добавить") }
            }
        },
        confirmButton = { TextButton(onClick = onClose) { Text("Закрыть") } }
    )
}

// ───────────────────────── Кружки и секции ─────────────────────────

@Composable
fun ClubsDialog(onClose: () -> Unit) {
    val ctx = LocalContext.current
    val store = remember { ScheduleStore(ctx) }
    var clubs by remember { mutableStateOf(store.loadClubs()) }
    var name by remember { mutableStateOf("") }
    var days by remember { mutableStateOf(setOf<Int>()) }
    var start by remember { mutableStateOf("") }
    var end by remember { mutableStateOf("") }
    var room by remember { mutableStateOf("") }
    var error by remember { mutableStateOf("") }
    var painting by remember { mutableStateOf<String?>(null) }
    var colors by remember { mutableStateOf(store.subjectColors()) }

    fun save(list: List<Club>) {
        store.saveClubs(list)
        clubs = list
        applyChanges(ctx)
    }

    AlertDialog(
        onDismissRequest = onClose,
        title = { Text("Кружки и секции") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    "Занятия после школы попадают в виджеты, напоминания и «что дальше». Тихий режим на них не включается.",
                    fontSize = 12.sp
                )
                if (clubs.isEmpty()) Text("Пока ничего нет.")
                clubs.sortedWith(compareBy({ it.day }, { it.start })).forEach { c ->
                    val r = if (c.room.isNotBlank()) ", каб. ${c.room}" else ""
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            "${c.name} · ${DAYS[c.day - 1]} ${fmt(c.start)}–${fmt(c.end)}$r",
                            Modifier.weight(1f)
                        )
                        TextButton(onClick = { painting = if (painting == c.name) null else c.name }) {
                            Text("🎨", color = colors[c.name]?.let { Color(it) } ?: Color.Unspecified)
                        }
                        TextButton(onClick = { save(clubs.filter { it.id != c.id }) }) { Text("Убрать") }
                    }
                    if (painting == c.name) ColorGrid(selected = colors[c.name], size = 28.dp, gap = 4.dp) { color ->
                        store.setSubjectColor(c.name, color)
                        store.perSubject = true
                        colors = store.subjectColors()
                        painting = null
                        applyChanges(ctx)
                    }
                }
                Text("Новый кружок", fontWeight = FontWeight.SemiBold)
                OutlinedTextField(
                    value = name, onValueChange = { name = it },
                    label = { Text("Название") }, singleLine = true, modifier = Modifier.fillMaxWidth()
                )
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    DAYS.forEachIndexed { i, d ->
                        val n = i + 1
                        FilterChip(
                            selected = n in days,
                            onClick = { days = if (n in days) days - n else days + n },
                            label = { Text(d) }
                        )
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = start, onValueChange = { start = it },
                        label = { Text("Начало") }, placeholder = { Text("16:00") },
                        singleLine = true, modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = end, onValueChange = { end = it },
                        label = { Text("Конец") }, placeholder = { Text("17:00") },
                        singleLine = true, modifier = Modifier.weight(1f)
                    )
                }
                OutlinedTextField(
                    value = room, onValueChange = { room = it },
                    label = { Text("Кабинет или место") }, singleLine = true, modifier = Modifier.fillMaxWidth()
                )
                if (error.isNotEmpty()) Text(error, fontSize = 12.sp, color = Color(0xFFFFB74D))
                OutlinedButton(
                    onClick = {
                        val s = parseTime(start)
                        val e = parseTime(end)
                        when {
                            name.isBlank() -> error = "Напиши название."
                            days.isEmpty() -> error = "Выбери хотя бы один день."
                            s == null || e == null -> error = "Время в виде 16:00."
                            e <= s -> error = "Конец должен быть позже начала."
                            else -> {
                                val base = System.currentTimeMillis()
                                val added = days.sorted().mapIndexed { i, d ->
                                    Club(base + i, name.trim(), d, s, e, room.trim())
                                }
                                save(clubs + added)
                                name = ""
                                days = emptySet()
                                start = ""
                                end = ""
                                room = ""
                                error = ""
                            }
                        }
                    },
                    modifier = Modifier.fillMaxWidth()
                ) { Text("Добавить") }
            }
        },
        confirmButton = { TextButton(onClick = onClose) { Text("Закрыть") } }
    )
}

// ───────────────────────── Рюкзак ─────────────────────────

object Pack {
    private fun prefs(ctx: Context) =
        ctx.applicationContext.getSharedPreferences("pack_state", Context.MODE_PRIVATE)

    fun morningOn(ctx: Context): Boolean = prefs(ctx).getBoolean("morning", false)

    fun setMorning(ctx: Context, value: Boolean) {
        prefs(ctx).edit().putBoolean("morning", value).apply()
        Reminders.refresh(ctx)
    }

    fun checked(ctx: Context, date: LocalDate): Set<String> =
        prefs(ctx).getStringSet("c_$date", emptySet())?.toSet() ?: emptySet()

    fun setChecked(ctx: Context, date: LocalDate, key: String, on: Boolean) {
        val s = checked(ctx, date).toMutableSet()
        if (on) s.add(key) else s.remove(key)
        val e = prefs(ctx).edit().putStringSet("c_$date", s)
        // старые дни не храним
        val limit = LocalDate.now().minusDays(14).toString()
        prefs(ctx).all.keys.filter { it.startsWith("c_") && it.substring(2) < limit }.forEach { e.remove(it) }
        e.apply()
        BagWidgetProvider.refreshAll(ctx)
    }

    fun clear(ctx: Context, date: LocalDate) {
        prefs(ctx).edit().remove("c_$date").apply()
        BagWidgetProvider.refreshAll(ctx)
    }

    /** Что собрать на день: учебники по предметам и пометки «что взять». Пары «ключ, подпись». */
    fun items(store: ScheduleStore, date: LocalDate): List<Pair<String, String>> {
        val lessons = store.lessonsOn(date).sortedBy { it.startMin }
        val notes = store.loadNotes()
        val school = lessons.filter { it.id >= 0 }.map { it.subject }.distinct()
        val out = ArrayList<Pair<String, String>>()
        school.forEach { s ->
            val low = s.lowercase()
            when {
                listOf("разговоры о важном", "классный час").any { it in low } -> {}
                listOf("физкульт", "физ-ра", "физра", "физическая культура").any { it in low } ->
                    out.add("t:$s" to "👟 $s: спортивная форма")
                else -> out.add("t:$s" to "📚 $s: учебник и тетрадь")
            }
        }
        lessons.map { it.subject }.distinct().forEach { s ->
            val note = notes[s]
            if (!note.isNullOrBlank()) out.add("n:$s" to "🎒 ${DayWidgetProvider.shortSubject(s)}: $note")
        }
        return out
    }
}

@Composable
fun PackDialog(onClose: () -> Unit) {
    val ctx = LocalContext.current
    val store = remember { ScheduleStore(ctx) }
    val today = remember { LocalDate.now() }
    var date by remember { mutableStateOf(if (LocalTime.now().hour >= 15) today.plusDays(1) else today) }
    var version by remember { mutableIntStateOf(0) }
    var morning by remember { mutableStateOf(Pack.morningOn(ctx)) }
    val items = remember(date, version) { Pack.items(store, date) }
    val checked = remember(date, version) { Pack.checked(ctx, date) }

    AlertDialog(
        onDismissRequest = onClose,
        title = { Text("Рюкзак") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(selected = date == today, onClick = { date = today }, label = { Text("Сегодня") })
                    FilterChip(
                        selected = date == today.plusDays(1),
                        onClick = { date = today.plusDays(1) },
                        label = { Text("Завтра") }
                    )
                }
                if (items.isEmpty()) {
                    Text("На этот день уроков нет.")
                } else {
                    Text("Собрано ${items.count { it.first in checked }} из ${items.size}", fontWeight = FontWeight.SemiBold)
                    items.forEach { (key, label) ->
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Checkbox(
                                checked = key in checked,
                                onCheckedChange = {
                                    Pack.setChecked(ctx, date, key, it)
                                    val now = Pack.checked(ctx, date)
                                    if (!date.isBefore(today) && items.all { x -> x.first in now }) {
                                        Coins.reward(ctx, "p:$date", 3)
                                    }
                                    version += 1
                                }
                            )
                            Text(label, fontSize = 14.sp)
                        }
                    }
                    TextButton(onClick = {
                        Pack.clear(ctx, date)
                        version += 1
                    }) { Text("Снять все галочки") }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Напомнить утром (7:15), если что-то не собрано", Modifier.weight(1f), fontSize = 13.sp)
                    Switch(checked = morning, onCheckedChange = {
                        morning = it
                        Pack.setMorning(ctx, it)
                    })
                }
            }
        },
        confirmButton = { TextButton(onClick = onClose) { Text("Закрыть") } }
    )
}
