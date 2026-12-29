@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package com.example.lessonwidget

import android.content.Context
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.temporal.ChronoUnit
import kotlin.math.ceil

data class TeacherType(val trait: String, val name: String, val plan: String, val plus: String, val avoid: String)

private val TYPES = listOf(
    TeacherType("Строгий", "Командир", "Всё сдавай вовремя и расти спокойно, шаг за шагом.",
        "Тишина, готовая домашка и аккуратная тетрадь.", "Спорить и выпрашивать оценку."),
    TeacherType("Требовательный", "Знаток", "Учи определения точно и спрашивай, что непонятно.",
        "Полные ответы с примерами.", "Отвечать наугад."),
    TeacherType("Вспыльчивый", "Вулкан", "Приходи готовым и говори спокойно.",
        "Внимание на уроке и всё на парте.", "Перебивать и шуметь."),
    TeacherType("Добрый", "Наставник", "Поднимай руку: попытка здесь ценится.",
        "Участие и вежливость.", "Пользоваться добротой и не делать домашку."),
    TeacherType("Справедливый", "Судья", "Работай честно: что сделал, то и получишь.",
        "Регулярная домашка и ответы на уроке.", "Списывать."),
    TeacherType("Непредсказуемый", "Загадка", "Будь готов каждый урок: повтори прошлую тему.",
        "Короткое повторение перед уроком.", "Надеяться, что сегодня не спросят.")
)
private val GRADES_FOR = listOf("Домашку", "Ответы у доски", "Тетрадь", "Контрольные", "Поведение")

object Teachers {
    private fun prefs(c: Context) = c.applicationContext.getSharedPreferences("teachers", Context.MODE_PRIVATE)
    fun set(c: Context, key: String): Set<String> = prefs(c).getStringSet(key, emptySet()).orEmpty().toSet()
    fun save(c: Context, key: String, value: Set<String>) = prefs(c).edit().putStringSet(key, value).apply()
    fun text(c: Context, key: String): String = prefs(c).getString(key, "").orEmpty()
    fun save(c: Context, key: String, value: String) = prefs(c).edit().putString(key, value).apply()

    fun types(c: Context, subject: String): List<TeacherType> {
        val traits = set(c, "t_$subject")
        return TYPES.filter { it.trait in traits }
    }

    fun title(c: Context, subject: String): String = types(c, subject).joinToString(" + ") { it.name }

    fun advice(c: Context, subject: String): String {
        val wants = set(c, "g_$subject")
        val tips = mutableListOf<String>()
        if ("Домашку" in wants) tips.add("проверь домашку")
        if ("Тетрадь" in wants) tips.add("открой тетрадь")
        if ("Ответы у доски" in wants) tips.add("повтори прошлую тему")
        if ("Контрольные" in wants) tips.add("вспомни правила к контрольной")
        if ("Поведение" in wants) tips.add("убери телефон")
        // о вызове напоминаем, только если сын сам отмечал, когда его спрашивали
        val asked = try {
            LocalDate.parse(text(c, "a_$subject"))
        } catch (e: Exception) {
            null
        }
        val days = asked?.let { ChronoUnit.DAYS.between(it, LocalDate.now()) }
        val long = if (days != null && days >= 14) " Давно не спрашивали, будь готов." else ""
        return (if (tips.isEmpty()) "Будь готов к уроку." else "Совет: " + tips.joinToString(", ") + ".") + long
    }

    /** Сколько пятёрок подряд нужно, чтобы средний стал 4,5. */
    fun goal(c: Context, subject: String): String {
        val grades = ScheduleStore(c).grades()[subject].orEmpty()
        if (grades.isEmpty()) return "Оценок пока нет."
        val weight = grades.sumOf { it.weight }
        if (weight == 0) return "Оценок пока нет."
        val sum = grades.sumOf { it.value * it.weight }
        val average = String.format("%.2f", sum.toDouble() / weight)
        val need = ceil((4.5 * weight - sum) / 0.5 - 1e-9).toInt()
        return if (need <= 0) "Средний $average: пятёрка выходит." else "Средний $average. До пятёрки нужно пятёрок: $need"
    }
}

/** Карточка на экране расписания: совет перед уроком и вопрос после него. */
@Composable
fun TeacherNow() {
    val ctx = LocalContext.current
    var now by remember { mutableStateOf(LocalDateTime.now()) }
    var answered by remember { mutableIntStateOf(0) }
    LaunchedEffect(Unit) {
        while (true) {
            kotlinx.coroutines.delay(30_000)
            now = LocalDateTime.now()
        }
    }
    val minute = now.hour * 60 + now.minute
    val today = remember(now) {
        ScheduleStore(ctx).loadLessonsEffective()
            .filter { it.day == now.dayOfWeek.value && Teachers.types(ctx, it.subject).isNotEmpty() }
    }
    val date = now.toLocalDate().toString()
    val ended = remember(today, answered) {
        today.filter { it.endMin <= minute && minute - it.endMin < 180 }
            .filter { Teachers.text(ctx, "f_${it.subject}_${date}_${it.startMin}").isEmpty() }
            .maxByOrNull { it.endMin }
    }
    val next = today.filter { it.endMin > minute && it.startMin - minute <= 30 }.minByOrNull { it.startMin }
    if (ended == null && next == null) return

    Card(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp)) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            if (next != null) {
                Text("${next.subject}: ${Teachers.title(ctx, next.subject)}", fontWeight = FontWeight.Bold)
                Text(Teachers.advice(ctx, next.subject), fontSize = 16.sp)
            }
            if (ended != null) {
                Text("Урок «${ended.subject}» закончился. Как прошёл?")
                var asked by remember(ended) { mutableStateOf(false) }
                Row {
                    FilterChip(asked, { asked = !asked }, label = { Text("Меня спросили") })
                }
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    listOf("Хорошо", "Так себе", "Плохо").forEach { mood ->
                        TextButton(onClick = {
                            Teachers.save(ctx, "f_${ended.subject}_${date}_${ended.startMin}", mood)
                            if (asked) Teachers.save(ctx, "a_${ended.subject}", date)
                            answered++
                        }) { Text(mood) }
                    }
                }
            }
        }
    }
}

@Composable
fun TeachersDialog(lessons: List<Lesson>, onClose: () -> Unit) {
    val subjects = remember(lessons) { lessons.map { it.subject }.distinct().sorted() }
    var subject by remember { mutableStateOf(subjects.firstOrNull().orEmpty()) }
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text("👩‍🏫 Учителя") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (subjects.isEmpty()) Text("Сначала добавьте уроки в расписание.")
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    subjects.forEach { s -> FilterChip(s == subject, { subject = s }, label = { Text(s) }) }
                }
                if (subject.isNotEmpty()) key(subject) { TeacherEditor(subject) }
            }
        },
        confirmButton = { TextButton(onClick = onClose) { Text("Готово") } }
    )
}

@Composable
fun TeacherEditor(subject: String) {
    val ctx = LocalContext.current
    var name by remember { mutableStateOf(Teachers.text(ctx, "n_$subject")) }
    OutlinedTextField(name, {
        name = it
        Teachers.save(ctx, "n_$subject", it)
    }, label = { Text("Фамилия, имя, отчество") }, modifier = Modifier.fillMaxWidth())
    var traits by remember { mutableStateOf(Teachers.set(ctx, "t_$subject")) }
    var wants by remember { mutableStateOf(Teachers.set(ctx, "g_$subject")) }

    Text("Какой у учителя характер? (до 3)", fontWeight = FontWeight.SemiBold)
    androidx.compose.foundation.layout.FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        TYPES.map { it.trait }.forEach { trait ->
                FilterChip(trait in traits, {
                    traits = if (trait in traits) traits - trait else if (traits.size < 3) traits + trait else traits
                    Teachers.save(ctx, "t_$subject", traits)
                }, label = { Text(trait) })
        }
    }
    Text("За что ставит оценки?", fontWeight = FontWeight.SemiBold)
    androidx.compose.foundation.layout.FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        GRADES_FOR.forEach { item ->
                FilterChip(item in wants, {
                    wants = if (item in wants) wants - item else wants + item
                    Teachers.save(ctx, "g_$subject", wants)
                }, label = { Text(item) })
        }
    }
    val chosen = TYPES.filter { it.trait in traits }
    if (chosen.isNotEmpty()) {
        HorizontalDivider()
        Text("Похоже, это «${chosen.joinToString(" + ") { it.name }}»", fontSize = 18.sp, fontWeight = FontWeight.Bold)
        chosen.forEach { type ->
            Text(type.trait, fontWeight = FontWeight.SemiBold)
            Text("Стратегия: ${type.plan}")
            Text("Плюс: ${type.plus}")
            Text("Нельзя: ${type.avoid}")
        }
    }
    Text(Teachers.goal(ctx, subject), fontWeight = FontWeight.SemiBold)
}
