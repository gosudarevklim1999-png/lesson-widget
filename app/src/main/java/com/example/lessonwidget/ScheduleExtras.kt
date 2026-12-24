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
import androidx.compose.material3.FilterChip
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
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
import java.time.format.DateTimeFormatter

private val DATE_FMT: DateTimeFormatter = DateTimeFormatter.ofPattern("dd.MM.yyyy")

internal fun applyChanges(ctx: Context) {
    LessonWidgetProvider.refreshAll(ctx)
    QuietMode.refresh(ctx)
    Reminders.refresh(ctx)
    LiveNotification.refresh(ctx)
}

private fun showDate(iso: String): String = try {
    LocalDate.parse(iso).format(DATE_FMT)
} catch (e: Exception) {
    iso
}

/** Карточка в настройках: замены на день, каникулы, пометки «что взять». */
@Composable
fun ScheduleExtrasCard() {
    var dialog by remember { mutableIntStateOf(0) } // 0 нет, 1 замены, 2 каникулы, 3 пометки
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("Изменения в расписании", fontWeight = FontWeight.SemiBold)
        Text(
            "Замены на один день, каникулы и пометки, что взять на урок. " +
                "Основное расписание при этом не меняется.",
            fontSize = 12.sp, color = Color.White.copy(alpha = 0.7f)
        )
        OutlinedButton(onClick = { dialog = 1 }, modifier = Modifier.fillMaxWidth()) { Text("Замены на день") }
        OutlinedButton(onClick = { dialog = 2 }, modifier = Modifier.fillMaxWidth()) { Text("Каникулы") }
        OutlinedButton(onClick = { dialog = 3 }, modifier = Modifier.fillMaxWidth()) { Text("Что взять на уроки") }
        OutlinedButton(onClick = { dialog = 6 }, modifier = Modifier.fillMaxWidth()) { Text("Рюкзак на завтра") }
        OutlinedButton(onClick = { dialog = 4 }, modifier = Modifier.fillMaxWidth()) { Text("Кружки и секции") }
        OutlinedButton(onClick = { dialog = 5 }, modifier = Modifier.fillMaxWidth()) { Text("Дни рождения") }
    }
    when (dialog) {
        1 -> ReplacementsDialog { dialog = 0 }
        2 -> VacationsDialog { dialog = 0 }
        3 -> NotesDialog { dialog = 0 }
        4 -> ClubsDialog { dialog = 0 }
        5 -> BirthdaysDialog { dialog = 0 }
        6 -> PackDialog { dialog = 0 }
    }
}

private data class Draft(
    val id: Long, val subject: String, val start: String, val end: String,
    val room: String, val isNew: Boolean
)

@Composable
private fun ReplacementsDialog(onClose: () -> Unit) {
    val ctx = LocalContext.current
    val store = remember { ScheduleStore(ctx) }
    val today = remember { LocalDate.now() }
    var date by remember { mutableStateOf(today) }
    var version by remember { mutableIntStateOf(0) }
    var draft by remember { mutableStateOf<Draft?>(null) }
    var error by remember { mutableStateOf("") }

    val vacation = remember(date, version) { store.isVacation(date) }
    val list = remember(date, version) { store.lessonsOn(date).sortedBy { it.startMin } }
    val hasOverride = remember(date, version) { store.loadOverrides().containsKey(date.toString()) }

    fun commit(newList: List<Lesson>) {
        val map = store.loadOverrides().toMutableMap()
        map[date.toString()] = newList
        // старые даты не храним
        store.saveOverrides(map.filterKeys {
            try { !LocalDate.parse(it).isBefore(today.minusDays(1)) } catch (e: Exception) { false }
        })
        version += 1
        applyChanges(ctx)
    }

    AlertDialog(
        onDismissRequest = onClose,
        title = { Text("Замены на день") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    (0..6).forEach { off ->
                        val d = today.plusDays(off.toLong())
                        val label = when (off) {
                            0 -> "Сегодня"
                            1 -> "Завтра"
                            else -> DAYS[d.dayOfWeek.value - 1] + " " + d.dayOfMonth
                        }
                        FilterChip(
                            selected = d == date,
                            onClick = { date = d; draft = null; error = "" },
                            label = { Text(label) }
                        )
                    }
                }
                if (vacation) {
                    Text("В эту дату каникулы, уроков нет.")
                } else {
                    if (list.isEmpty()) Text("Уроков нет.")
                    list.forEach { l ->
                        val room = if (l.room.isNotBlank()) ", каб. ${l.room}" else ""
                        Column {
                            Text("${fmt(l.startMin)}–${fmt(l.endMin)}  ${l.subject}$room")
                            Row {
                                TextButton(onClick = {
                                    error = ""
                                    draft = Draft(l.id, l.subject, fmt(l.startMin), fmt(l.endMin), l.room, false)
                                }) { Text("Заменить") }
                                TextButton(onClick = { commit(list.filter { it.id != l.id }) }) { Text("Отменить") }
                            }
                        }
                    }
                    TextButton(onClick = {
                        error = ""
                        draft = Draft(System.currentTimeMillis(), "", "", "", "", true)
                    }) { Text("Добавить урок на этот день") }
                    if (hasOverride) {
                        TextButton(onClick = {
                            val map = store.loadOverrides().toMutableMap()
                            map.remove(date.toString())
                            store.saveOverrides(map)
                            draft = null
                            version += 1
                            applyChanges(ctx)
                        }) { Text("Сбросить день: как в основном расписании") }
                    }
                    draft?.let { dr ->
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(if (dr.isNew) "Новый урок" else "Замена урока", fontWeight = FontWeight.SemiBold)
                            OutlinedTextField(
                                value = dr.subject, onValueChange = { draft = dr.copy(subject = it) },
                                label = { Text("Предмет") }, singleLine = true, modifier = Modifier.fillMaxWidth()
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedTextField(
                                    value = dr.start, onValueChange = { draft = dr.copy(start = it) },
                                    label = { Text("Начало") }, placeholder = { Text("08:00") },
                                    singleLine = true, modifier = Modifier.weight(1f)
                                )
                                OutlinedTextField(
                                    value = dr.end, onValueChange = { draft = dr.copy(end = it) },
                                    label = { Text("Конец") }, placeholder = { Text("08:40") },
                                    singleLine = true, modifier = Modifier.weight(1f)
                                )
                            }
                            OutlinedTextField(
                                value = dr.room, onValueChange = { draft = dr.copy(room = it) },
                                label = { Text("Кабинет") }, singleLine = true, modifier = Modifier.fillMaxWidth()
                            )
                            if (error.isNotEmpty()) Text(error, fontSize = 12.sp, color = Color(0xFFFFB74D))
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                TextButton(onClick = {
                                    val s = parseTime(dr.start)
                                    val e = parseTime(dr.end)
                                    when {
                                        dr.subject.isBlank() -> error = "Напиши предмет."
                                        s == null || e == null -> error = "Время в виде 08:00."
                                        e <= s -> error = "Конец должен быть позже начала."
                                        else -> {
                                            val lesson = Lesson(dr.id, date.dayOfWeek.value, dr.subject.trim(), s, e, dr.room.trim())
                                            val newList = if (dr.isNew) list + lesson
                                            else list.map { if (it.id == dr.id) lesson else it }
                                            commit(newList.sortedBy { it.startMin })
                                            draft = null
                                            error = ""
                                        }
                                    }
                                }) { Text("Готово") }
                                TextButton(onClick = { draft = null; error = "" }) { Text("Отмена") }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onClose) { Text("Закрыть") } }
    )
}

@Composable
private fun VacationsDialog(onClose: () -> Unit) {
    val ctx = LocalContext.current
    val store = remember { ScheduleStore(ctx) }
    var ranges by remember { mutableStateOf(store.loadVacations()) }

    fun save(list: List<Pair<String, String>>) {
        store.saveVacations(list)
        ranges = list
        applyChanges(ctx)
    }

    fun pick(initial: LocalDate, onDate: (LocalDate) -> Unit) {
        DatePickerDialog(
            ctx, { _, y, m, d -> onDate(LocalDate.of(y, m + 1, d)) },
            initial.year, initial.monthValue - 1, initial.dayOfMonth
        ).show()
    }

    AlertDialog(
        onDismissRequest = onClose,
        title = { Text("Каникулы") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    "В каникулы нет уроков: виджеты показывают «Каникулы», напоминания и тихий режим молчат.",
                    fontSize = 12.sp
                )
                if (ranges.isEmpty()) Text("Каникул пока нет.")
                ranges.forEachIndexed { i, r ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("${showDate(r.first)} – ${showDate(r.second)}", Modifier.weight(1f))
                        TextButton(onClick = { save(ranges.filterIndexed { j, _ -> j != i }) }) { Text("Убрать") }
                    }
                }
                OutlinedButton(
                    onClick = {
                        pick(LocalDate.now()) { start ->
                            pick(start) { end ->
                                if (!end.isBefore(start)) save(ranges + (start.toString() to end.toString()))
                            }
                        }
                    },
                    modifier = Modifier.fillMaxWidth()
                ) { Text("Добавить: первый и последний день") }
            }
        },
        confirmButton = { TextButton(onClick = onClose) { Text("Закрыть") } }
    )
}

@Composable
private fun NotesDialog(onClose: () -> Unit) {
    val ctx = LocalContext.current
    val store = remember { ScheduleStore(ctx) }
    val subjects = remember { store.loadLessons().map { it.subject }.distinct().sorted() }
    val notes = remember { mutableStateMapOf<String, String>().apply { putAll(store.loadNotes()) } }

    AlertDialog(
        onDismissRequest = onClose,
        title = { Text("Что взять на уроки") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    "Например: форма, краски, циркуль. Пометка попадёт в вечернее напоминание, если завтра есть этот урок.",
                    fontSize = 12.sp
                )
                if (subjects.isEmpty()) Text("Сначала добавь уроки в расписание.")
                subjects.forEach { s ->
                    OutlinedTextField(
                        value = notes[s] ?: "",
                        onValueChange = { v ->
                            notes[s] = v
                            store.saveNotes(notes.filterValues { it.isNotBlank() }.toMap())
                        },
                        label = { Text(s) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                Reminders.refresh(ctx)
                onClose()
            }) { Text("Готово") }
        }
    )
}
