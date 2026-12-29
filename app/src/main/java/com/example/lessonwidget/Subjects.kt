package com.example.lessonwidget

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/** Длинный текст: две строки, по нажатию весь. */
@Composable
fun Expandable(text: String) {
    var full by remember(text) { mutableStateOf(false) }
    var cut by remember(text) { mutableStateOf(false) }
    Column(Modifier.fillMaxWidth().clickable { full = !full }) {
        Text(
            text, maxLines = if (full) Int.MAX_VALUE else 2, overflow = TextOverflow.Ellipsis,
            onTextLayout = { if (!full) cut = it.hasVisualOverflow }
        )
        if (cut || full) Text(if (full) "Свернуть" else "Показать полностью…", fontSize = 13.sp, color = MaterialTheme.colorScheme.primary)
    }
}

/** Страница предмета. С пустым названием сначала показывает список предметов. */
@Composable
fun SubjectsDialog(start: String, onClose: () -> Unit) {
    val ctx = LocalContext.current
    val store = remember { ScheduleStore(ctx) }
    var subject by remember { mutableStateOf(start) }
    val grades = remember { store.grades() }
    val homework = remember { HomeworkStore(ctx).load() }
    val subjects = remember {
        (store.loadLessons().map { it.subject } + grades.keys + homework.map { it.subject })
            .filter { it.isNotBlank() }.distinct().sorted()
    }
    fun average(name: String): String {
        val list = grades[name].orEmpty()
        val weight = list.sumOf { it.weight }
        return if (weight == 0) "—" else String.format("%.2f", list.sumOf { it.value * it.weight }.toDouble() / weight)
    }
    // из списка «назад» ведёт в список, а не закрывает окно
    fun back() {
        if (start.isEmpty() && subject.isNotEmpty()) subject = "" else onClose()
    }

    Dialog(onDismissRequest = { back() }, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(Modifier.fillMaxSize(), color = Paper, contentColor = Ink) {
            Column(
                Modifier.systemBarsPadding().imePadding().verticalScroll(rememberScrollState()).padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                TextButton(onClick = { back() }) { Text("← Назад", fontSize = 16.sp) }
                if (subject.isEmpty()) {
                    Text("Предметы", fontSize = 28.sp, fontWeight = FontWeight.Bold)
                    if (subjects.isEmpty()) Text("Добавьте уроки в расписание.")
                    subjects.forEach { name ->
                        val debts = homework.count { it.subject == name && !it.done }
                        Row(
                            Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(CardFill)
                                .clickable { subject = name }.padding(16.dp)
                        ) {
                            Column(Modifier.weight(1f)) {
                                Text(name, fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
                                if (debts > 0) Text("Заданий не сделано: $debts", fontSize = 13.sp)
                            }
                            Text(average(name), fontSize = 18.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                } else key(subject) { SubjectPage(subject, grades[subject].orEmpty(), average(subject), homework) }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SubjectPage(subject: String, grades: List<Grade>, average: String, homework: List<HomeworkTask>) {
    val ctx = LocalContext.current
    var edit by remember { mutableStateOf(false) }
    val card = Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(CardFill).padding(14.dp)

    Text(subject, fontSize = 28.sp, fontWeight = FontWeight.Bold)

    Column(card, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("👩‍🏫 Учитель", fontSize = 13.sp)
                if (!edit) Text(Teachers.text(ctx, "n_$subject").ifBlank { "Имя не указано" }, fontSize = 18.sp)
            }
            TextButton(onClick = { edit = !edit }) { Text(if (edit) "Готово" else "✏️ Изменить") }
        }
        if (edit) TeacherEditor(subject)
        else {
            val traits = Teachers.set(ctx, "t_$subject")
            if (traits.isNotEmpty()) Text("Характер: " + traits.joinToString(", "))
        }
    }

    Column(card, verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text("⭐ Оценки", Modifier.weight(1f), fontWeight = FontWeight.Bold)
            if (grades.isNotEmpty()) Text("средний ", fontSize = 13.sp)
            if (grades.isNotEmpty()) Text(average, fontSize = 26.sp, fontWeight = FontWeight.Bold)
        }
        if (grades.isEmpty()) Text("Пока нет.")
        val format = DateTimeFormatter.ofPattern("dd.MM")
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            grades.sortedByDescending { it.time }.forEach { grade ->
                val date = if (grade.time > 0) {
                    Instant.ofEpochMilli(grade.time).atZone(ZoneId.systemDefault()).toLocalDate().format(format)
                } else ""
                val color = when {
                    grade.value >= 5 -> Color(0xFF2E7D32)
                    grade.value == 4 -> Color(0xFF1565C0)
                    grade.value == 3 -> Color(0xFFA85800)
                    else -> Color(0xFFC62828)
                }
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Box(
                        Modifier.size(44.dp).clip(RoundedCornerShape(12.dp)).background(color),
                        contentAlignment = Alignment.Center
                    ) { Text("${grade.value}", color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Bold) }
                    Text(date, fontSize = 12.sp)
                    if (grade.weight > 1) Text("вес ${grade.weight}", fontSize = 12.sp)
                }
            }
        }
    }

    Column(card, verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text("📝 Домашка", fontWeight = FontWeight.Bold)
        val tasks = homework.filter { it.subject == subject }.sortedBy { it.done }
        if (tasks.isEmpty()) Text("Нет заданий.")
        tasks.take(15).forEach { task ->
            Column {
                Text((if (task.done) "✅ " else "⬜ ") + task.dueDate, fontSize = 13.sp)
                Expandable(task.description)
            }
        }
    }
}
