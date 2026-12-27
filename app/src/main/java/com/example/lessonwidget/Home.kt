package com.example.lessonwidget

import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter

/** Главный экран: только то, что нужно сегодня. */
@Composable
fun HomeScreen(onStudy: () -> Unit, onSchedule: () -> Unit, onHelper: () -> Unit) {
    val ctx = LocalContext.current
    var diary by remember { mutableStateOf(false) }
    var reload by remember { mutableIntStateOf(0) }
    var now by remember { mutableStateOf(LocalDateTime.now()) }
    LaunchedEffect(Unit) {
        while (true) {
            kotlinx.coroutines.delay(30_000)
            now = LocalDateTime.now()
        }
    }
    if (diary) DiaryDialog {
        diary = false
        reload++
    }

    val store = remember { ScheduleStore(ctx) }
    val minute = now.hour * 60 + now.minute
    val next = remember(now, reload) {
        store.lessonsOn(now.toLocalDate()).filter { it.endMin > minute }.minByOrNull { it.startMin }
    }
    val bagDate = if (now.hour < 12) now.toLocalDate() else now.toLocalDate().plusDays(1)
    val bag = remember(now, reload) {
        val checked = Pack.checked(ctx, bagDate)
        Pack.items(store, bagDate).filter { it.first !in checked }.map { it.second }
    }
    val homework = remember(now, reload) {
        val format = DateTimeFormatter.ofPattern("d.M.uuuu")
        val tomorrow = LocalDate.now().plusDays(1)
        HomeworkStore(ctx).load().filter { task ->
            val due = try {
                LocalDate.parse(task.dueDate.trim(), format)
            } catch (e: Exception) {
                null
            }
            !task.done && (due == null || !due.isAfter(tomorrow))
        }.map { "${it.subject}: ${it.description}" }
    }
    val exams = remember(now, reload) { Exams.load(ctx).take(3).map { Exams.line(it) } }

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Column {
            Text(
                when (now.hour) {
                    in 5..11 -> "Доброе утро! ☀️"
                    in 12..17 -> "Добрый день! 👋"
                    else -> "Добрый вечер! 🌙"
                },
                fontSize = 28.sp, fontWeight = FontWeight.Bold
            )
            Text(
                now.format(DateTimeFormatter.ofPattern("EEEE, d MMMM", java.util.Locale("ru"))),
                color = Color.White.copy(alpha = 0.7f)
            )
        }
        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(soft(0xFF3D7BD9)).padding(18.dp)) {
            CompositionLocalProvider(LocalContentColor provides Color.White) {
                if (next == null) Text("Уроки на сегодня закончились", fontSize = 18.sp)
                else {
                    Text(if (next.startMin <= minute) "Сейчас" else "Дальше", fontSize = 13.sp)
                    Text(next.subject, fontSize = 26.sp, fontWeight = FontWeight.Bold)
                    Text(
                        "%d:%02d".format(next.startMin / 60, next.startMin % 60) +
                            if (next.room.isNotBlank()) ", каб. ${next.room}" else ""
                    )
                }
                TextButton(onClick = onSchedule) { Text("Всё расписание →", color = Color.White) }
            }
        }
        TeacherNow()
        Tiles(
            listOf(
                Tile("📥", "Дневник", "Забрать домашку и оценки", 0xFF2E9E6B) { diary = true },
                Tile("💬", "Помощник", "Спросить о чём угодно", 0xFF7B5BD6) { onHelper() }
            )
        )
        Tiles(listOf(Tile("📚", "Учиться", "Разборы, учебники и тесты", 0xFFD99A2B) { onStudy() }))
        Block("📚 Домашка", homework, "Долгов нет 👍")
        Block(if (now.hour < 12) "🎒 Собрать на сегодня" else "🎒 Собрать на завтра", bag, "Всё собрано")
        Block("📝 Контрольные", exams, "Не запланированы")
        Spacer(Modifier.height(120.dp))
    }
}

@Composable
private fun Block(title: String, lines: List<String>, empty: String) {
    GlassCard {
        Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(title, fontWeight = FontWeight.Bold, fontSize = 18.sp)
            if (lines.isEmpty()) Text(empty, color = Color.White.copy(alpha = 0.7f))
            lines.take(5).forEach { Text("• $it", maxLines = 2) }
            if (lines.size > 5) Text("и ещё ${lines.size - 5}")
        }
    }
}

object Tour {
    private fun prefs(c: Context) = c.applicationContext.getSharedPreferences("profile", Context.MODE_PRIVATE)
    fun done(c: Context): Boolean = prefs(c).getBoolean("tour", false)
    fun finish(c: Context) = prefs(c).edit().putBoolean("tour", true).apply()
}

/** Короткое обучение: что где лежит и три первых шага. */
@Composable
fun TourDialog(onClose: () -> Unit) {
    val ctx = LocalContext.current
    var page by remember { mutableIntStateOf(0) }
    var pickClass by remember { mutableStateOf(false) }
    var diary by remember { mutableStateOf(false) }
    if (pickClass) ClassDialog { pickClass = false }
    if (diary) DiaryDialog { diary = false }
    val pages = listOf(
        "Привет! 👋" to "Это «Дневник+»: уроки, домашка, оценки и помощник в одном месте. " +
            "Покажу, где что лежит. Это займёт минуту.",
        "Шаг 1. Класс" to "Выберите класс, чтобы помощник объяснял на нужном уровне.",
        "Шаг 2. Дневник" to "Войдите в дневник: домашка, оценки и контрольные подтянутся сами. " +
            "Можно сделать это позже с главного экрана.",
        "Сегодня" to "Первая вкладка: ближайший урок, что задано, что собрать и когда контрольная.",
        "Расписание" to "Уроки по дням. Замены, кружки и рюкзак спрятаны под кнопкой «☰ Ещё».",
        "Учёба" to "Крупные плитки: оценки, домашка, разборы, учебники, контрольные, учителя и фокус.",
        "Ещё" to "Аватар и игры, оформление и настройки. Ключ помощника вводится в разделе " +
            "«Помощник и голос». Это обучение тоже можно открыть здесь снова."
    )
    fun close() {
        Tour.finish(ctx)
        onClose()
    }
    AlertDialog(
        onDismissRequest = { close() },
        title = { Text(pages[page].first) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(pages[page].second)
                if (page == 1) OutlinedButton(onClick = { pickClass = true }) { Text("Выбрать класс") }
                if (page == 2) OutlinedButton(onClick = { diary = true }) { Text("Войти в дневник") }
                Text("${page + 1} из ${pages.size}", fontSize = 12.sp)
            }
        },
        confirmButton = {
            TextButton(onClick = { if (page < pages.lastIndex) page++ else close() }) {
                Text(if (page < pages.lastIndex) "Дальше" else "Начать")
            }
        },
        dismissButton = { TextButton(onClick = { close() }) { Text("Пропустить") } }
    )
}
