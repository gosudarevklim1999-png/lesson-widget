package com.example.lessonwidget

import android.content.Context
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
import java.time.format.DateTimeFormatter

/** Пробные функции: включаются в настройках. */
object Trial {
    var today by mutableStateOf(false)
        private set
    var mistakes by mutableStateOf(false)
        private set

    private fun prefs(c: Context) = c.applicationContext.getSharedPreferences("trial", Context.MODE_PRIVATE)

    fun load(c: Context) {
        today = prefs(c).getBoolean("today", false)
        mistakes = prefs(c).getBoolean("mistakes", false)
    }

    fun setToday(c: Context, value: Boolean) {
        today = value
        prefs(c).edit().putBoolean("today", value).apply()
    }

    fun setMistakes(c: Context, value: Boolean) {
        mistakes = value
        prefs(c).edit().putBoolean("mistakes", value).apply()
    }
}

/** Всё на сегодня в одном окне. */
@Composable
fun TodayDialog(onClose: () -> Unit) {
    val ctx = LocalContext.current
    val store = remember { ScheduleStore(ctx) }
    val now = LocalDateTime.now()
    val minute = now.hour * 60 + now.minute
    val lessons = remember { store.lessonsOn(LocalDate.now()).sortedBy { it.startMin } }
    // до полудня собираем на сегодня, потом на завтра
    val bagDate = if (now.hour < 12) now.toLocalDate() else now.toLocalDate().plusDays(1)
    val checked = remember { Pack.checked(ctx, bagDate) }
    val bag = remember { Pack.items(store, bagDate).filter { it.first !in checked } }
    val homework = remember {
        val format = DateTimeFormatter.ofPattern("d.M.uuuu")
        val tomorrow = LocalDate.now().plusDays(1)
        HomeworkStore(ctx).load().filter { task ->
            val due = try {
                LocalDate.parse(task.dueDate.trim(), format)
            } catch (e: Exception) {
                null
            }
            !task.done && (due == null || !due.isAfter(tomorrow))
        }
    }
    val exams = remember { Exams.load(ctx).take(3) }
    val next = lessons.firstOrNull { it.endMin > minute }

    @Composable
    fun part(title: String, lines: List<String>, empty: String) {
        Text(title, fontWeight = FontWeight.Bold, fontSize = 17.sp)
        if (lines.isEmpty()) Text(empty)
        lines.take(8).forEach { Text("• $it") }
        if (lines.size > 8) Text("и ещё ${lines.size - 8}")
    }

    AlertDialog(
        onDismissRequest = onClose,
        title = { Text("Сегодня") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                part(
                    "⏰ Ближайший урок",
                    listOfNotNull(next?.let {
                        "${it.subject}, ${"%d:%02d".format(it.startMin / 60, it.startMin % 60)}" +
                            if (it.room.isNotBlank()) ", каб. ${it.room}" else ""
                    }),
                    "На сегодня уроков больше нет."
                )
                part(
                    if (now.hour < 12) "🎒 Собрать на сегодня" else "🎒 Собрать на завтра",
                    bag.map { it.second }, "Всё собрано."
                )
                part("📚 Домашка", homework.map { "${it.subject}: ${it.description}" }, "Долгов нет.")
                part("📝 Контрольные", exams.map { Exams.line(it) }, "Не запланированы.")
            }
        },
        confirmButton = { TextButton(onClick = onClose) { Text("Понятно") } }
    )
}

/** Ошибки по темам учебника: помощник спрашивает их снова. */
object Mistakes {
    private val WRONG = Regex("\\[ОШИБКА:([^\\]]*)\\]")
    private val FIXED = Regex("\\[ИСПРАВЛЕНО:([^\\]]*)\\]")

    private fun prefs(c: Context) = c.applicationContext.getSharedPreferences("mistakes", Context.MODE_PRIVATE)

    fun list(c: Context, topic: Long): Set<String> = prefs(c).getStringSet("$topic", emptySet()).orEmpty().toSet()

    fun clear(c: Context, topic: Long) = prefs(c).edit().remove("$topic").apply()

    fun prompt(c: Context, topic: Long): String {
        if (!Trial.mistakes) return ""
        val old = list(c, topic)
        return " Если ответ ученика неверный, добавь в самом конце пометку [ОШИБКА: короткий вопрос]. " +
            "Если ученик верно ответил на вопрос из списка прошлых ошибок, добавь [ИСПРАВЛЕНО: тот же вопрос слово в слово]. " +
            if (old.isEmpty()) "" else "Прошлые ошибки, спроси их первыми: " + old.joinToString("; ") + ". "
    }

    /** Запоминает пометки и убирает их из ответа. */
    fun handle(c: Context, answer: String): String {
        Textbooks.study?.let { topic ->
            if (Trial.mistakes) {
                var set = list(c, topic.id)
                WRONG.findAll(answer).forEach { set = set + it.groupValues[1].trim() }
                FIXED.findAll(answer).forEach { set = set - it.groupValues[1].trim() }
                prefs(c).edit().putStringSet("${topic.id}", set.toList().takeLast(10).toSet()).apply()
            }
        }
        return answer.replace(WRONG, "").replace(FIXED, "").trim()
    }
}
