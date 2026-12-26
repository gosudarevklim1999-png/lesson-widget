package com.example.lessonwidget

import android.content.Context
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.temporal.ChronoUnit

/** Серия дней без троек (и двоек) и опозданий. За каждую неделю монеты. */
object Streak {
    private const val PRIZE = 30

    private fun prefs(c: Context) = c.applicationContext.getSharedPreferences("streak", Context.MODE_PRIVATE)

    private fun date(text: String?): LocalDate? = try {
        text?.let { LocalDate.parse(it) }
    } catch (e: Exception) {
        null
    }

    fun lateToday(c: Context): Boolean = date(prefs(c).getString("late", null)) == LocalDate.now()

    fun setLate(c: Context, value: Boolean) {
        val edit = prefs(c).edit()
        if (value) edit.putString("late", LocalDate.now().toString()) else edit.remove("late")
        edit.apply()
    }

    /** Считает дни серии и один раз выдаёт монеты за каждую полную неделю. */
    fun days(c: Context): Int {
        val today = LocalDate.now()
        val start = date(prefs(c).getString("start", null))
            ?: today.also { prefs(c).edit().putString("start", it.toString()).apply() }
        val bad = ScheduleStore(c).grades().values.flatten()
            .filter { it.value <= 3 && it.time > 0 }
            .maxOfOrNull { it.time }
            ?.let { Instant.ofEpochMilli(it).atZone(ZoneId.systemDefault()).toLocalDate() }
        val from = listOfNotNull(start, bad, date(prefs(c).getString("late", null))).reduce { a, b -> if (b.isAfter(a)) b else a }
        val days = ChronoUnit.DAYS.between(from, today).toInt().coerceAtLeast(0)
        // ключ по номеру недели календаря: повторно за ту же неделю монеты не начислятся
        for (week in 1..days / 7) {
            val end = from.plusDays(week * 7L)
            Coins.reward(c, "streak:${end.toEpochDay() / 7}", PRIZE)
        }
        return days
    }

    /** Что ждёт героя: "test" перед контрольной, "pe" перед физкультурой. */
    fun feeling(c: Context, lessons: List<Lesson>, now: LocalDateTime): String {
        val minute = now.hour * 60 + now.minute
        val next = lessons
            .filter { it.day == now.dayOfWeek.value && it.endMin > minute && it.startMin - minute <= 30 }
            .minByOrNull { it.startMin } ?: return ""
        val subject = next.subject.lowercase()
        Textbooks.load(c)
        val test = Textbooks.topics.any { topic ->
            val book = Textbooks.books.firstOrNull { it.id == topic.book }?.name?.trim()?.lowercase().orEmpty()
            topic.mark == 2 && book.isNotEmpty() && (subject.contains(book) || book.contains(subject))
        }
        return when {
            test -> "test"
            listOf("физкульт", "физ-ра", "физра", "физическая культура").any { it in subject } -> "pe"
            else -> ""
        }
    }

    const val TEXT = "За каждые 7 дней без троек и опозданий: 30 монет на наряды и обои в «Комнате»."
}

@Composable
fun StreakCard() {
    val ctx = LocalContext.current
    var late by remember { mutableStateOf(Streak.lateToday(ctx)) }
    val days = remember(late) { Streak.days(ctx) }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("🔥 Серия: $days дн.", fontSize = 20.sp, fontWeight = FontWeight.Bold)
        LinearProgressIndicator(progress = { (days % 7) / 7f }, modifier = Modifier.fillMaxWidth())
        Text("До награды ${7 - days % 7} дн. " + Streak.TEXT, fontSize = 12.sp)
        Row {
            FilterChip(
                selected = late,
                onClick = {
                    late = !late
                    Streak.setLate(ctx, late)
                },
                label = { Text("Сегодня было опоздание") }
            )
        }
    }
}
