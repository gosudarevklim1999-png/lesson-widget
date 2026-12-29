@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package com.example.lessonwidget

import android.app.DatePickerDialog
import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.json.JSONArray
import org.json.JSONObject
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit

data class Exam(val subject: String, val date: LocalDate)

/** Контрольные: из дневника и добавленные вручную. Прошедшие не хранятся. */
object Exams {
    private val WORDS = Regex("контрольн|проверочн|самостоятельн|диктант|(^|[^а-яё])кр([^а-яё]|$)", RegexOption.IGNORE_CASE)

    private fun prefs(c: Context) = c.applicationContext.getSharedPreferences("exams", Context.MODE_PRIVATE)

    fun load(c: Context): List<Exam> = prefs(c).getStringSet("list", emptySet()).orEmpty()
        .mapNotNull {
            try {
                Exam(it.substringAfter('|'), LocalDate.parse(it.substringBefore('|')))
            } catch (e: Exception) {
                null
            }
        }
        .filter { !it.date.isBefore(LocalDate.now()) }
        .sortedBy { it.date }

    private fun save(c: Context, list: List<Exam>) {
        prefs(c).edit().putStringSet("list", list.map { "${it.date}|${it.subject}" }.toSet()).apply()
        ExamWidgetProvider.refreshAll(c)
        Reminders.refresh(c)
    }

    fun add(c: Context, found: Collection<Exam>): Int {
        val old = load(c)
        val new = found.filter { !it.date.isBefore(LocalDate.now()) && it !in old }.distinct()
        if (new.isNotEmpty()) save(c, old + new)
        return new.size
    }

    fun remove(c: Context, exam: Exam) = save(c, load(c) - exam)

    /** Ищет в ответе дневника записи, где рядом с предметом и датой написано про контрольную. */
    fun find(node: Any?, subject: String, date: LocalDate?, out: MutableSet<Exam>) {
        if (node is JSONArray) {
            for (i in 0 until node.length()) find(node.opt(i), subject, date, out)
            return
        }
        if (node !is JSONObject) return
        val name = node.optString("subject_name").ifBlank { node.optString("subjectName") }.ifBlank { subject }
        val day = listOf("date_prepared_for", "date", "start_at").firstNotNullOfOrNull {
            try {
                LocalDate.parse(node.optString(it).take(10))
            } catch (e: Exception) {
                null
            }
        } ?: date
        val keys = node.keys().asSequence().toList()
        val marked = keys.any { key ->
            val value = node.opt(key)
            value is String && WORDS.containsMatchIn(value)
        }
        if (marked && name.isNotBlank() && day != null) out.add(Exam(name, day))
        keys.forEach { find(node.opt(it), name, day, out) }
    }

    fun left(date: LocalDate): String = when (val days = ChronoUnit.DAYS.between(LocalDate.now(), date)) {
        0L -> "сегодня"
        1L -> "завтра"
        else -> "через $days дн."
    }

    fun line(e: Exam) = "КР: ${e.subject}, ${left(e.date)} (${e.date.format(DateTimeFormatter.ofPattern("dd.MM"))})"
}

/** Строка о ближайшей контрольной на экране расписания. */
@Composable
fun ExamNext() {
    val ctx = LocalContext.current
    val next = remember { Exams.load(ctx).firstOrNull() } ?: return
    Text("📝 " + Exams.line(next), Modifier.padding(horizontal = 16.dp, vertical = 2.dp), fontSize = 16.sp)
}

@Composable
fun ExamsDialog(lessons: List<Lesson>, onClose: () -> Unit) {
    val ctx = LocalContext.current
    var list by remember { mutableStateOf(Exams.load(ctx)) }
    var subject by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text("📝 Контрольные") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (list.isEmpty()) Text("Пока нет. Они добавятся из дневника или вручную.")
                list.forEach { exam ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(Exams.line(exam), Modifier.weight(1f))
                        TextButton(onClick = {
                            Exams.remove(ctx, exam)
                            list = Exams.load(ctx)
                        }) { Text("✕") }
                    }
                }
                HorizontalDivider()
                Text("Добавить: выберите предмет, потом дату.")
                androidx.compose.foundation.layout.FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    lessons.map { it.subject }.distinct().sorted().forEach { s -> FilterChip(subject == s, { subject = s }, label = { Text(s) })
                    }
                }
                Button(enabled = subject.isNotEmpty(), onClick = {
                    val today = LocalDate.now()
                    DatePickerDialog(ctx, { _, y, m, d ->
                        Exams.add(ctx, listOf(Exam(subject, LocalDate.of(y, m + 1, d))))
                        list = Exams.load(ctx)
                    }, today.year, today.monthValue - 1, today.dayOfMonth).show()
                }) { Text("Выбрать дату") }
            }
        },
        confirmButton = { TextButton(onClick = onClose) { Text("Готово") } }
    )
}

/** Виджет с отсчётом до контрольных. */
class ExamWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(context: Context, manager: AppWidgetManager, appWidgetIds: IntArray) {
        refreshAll(context)
    }

    companion object {
        fun refreshAll(context: Context) {
            val manager = AppWidgetManager.getInstance(context)
            val ids = manager.getAppWidgetIds(ComponentName(context, ExamWidgetProvider::class.java))
            if (ids.isEmpty()) return
            val list = Exams.load(context).take(3)
            val text = if (list.isEmpty()) "Контрольных нет"
            else list.joinToString("\n") { "${it.subject}: ${Exams.left(it.date)}" }
            val views = RemoteViews(context.packageName, R.layout.widget_exam)
            views.setTextViewText(R.id.exam_text, text)
            views.setOnClickPendingIntent(
                R.id.exam_root,
                PendingIntent.getActivity(
                    context, 701, Intent(context, MainActivity::class.java),
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                )
            )
            ids.forEach { manager.updateAppWidget(it, views) }
        }
    }
}
