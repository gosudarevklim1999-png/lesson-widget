@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package com.example.lessonwidget

import android.content.Context
import androidx.compose.foundation.layout.*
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
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import org.json.JSONArray
import org.json.JSONObject

private data class Note(val title: String, val text: String)
private data class Question(val text: String, val options: List<String>, val right: Int, val why: String, val hint: String)

private val COMMON = listOf(
    "Объяснение" to "Объясни тему простыми словами: правило или формулу и один пример.",
    "Пример по шагам" to "Дай одно типовое задание и разбери по шагам. Сначала напиши задание и подсказку, " +
        "потом на отдельной строке слово РЕШЕНИЕ: и решение с проверкой.",
    "Шпаргалка" to "Сделай короткую шпаргалку: главные определения, правила и формулы."
)
private val LITERATURE = listOf(
    "Кратко" to "Дай краткий пересказ произведения.",
    "План" to "Составь план пересказа из 5–7 пунктов.",
    "Герои" to "Разбери главных героев: какие они и почему так поступают.",
    "У доски" to "Подскажи, как коротко ответить по произведению у доски: о чём сказать и в каком порядке."
)

private object Favorites {
    private fun prefs(c: Context) = c.applicationContext.getSharedPreferences("materials", Context.MODE_PRIVATE)

    fun load(c: Context): List<Note> = try {
        val a = JSONArray(prefs(c).getString("list", "[]"))
        (0 until a.length()).map { a.getJSONObject(it).let { o -> Note(o.getString("title"), o.getString("text")) } }
    } catch (e: Exception) {
        emptyList()
    }

    fun save(c: Context, list: List<Note>) {
        val a = JSONArray()
        list.forEach { a.put(JSONObject().put("title", it.title).put("text", it.text)) }
        prefs(c).edit().putString("list", a.toString()).apply()
    }
}

/** Разбирает тест из ответа; битые вопросы пропускаются. */
private fun questions(answer: String): List<Question> = try {
    val a = JSONArray(answer.substring(answer.indexOf('['), answer.lastIndexOf(']') + 1))
    (0 until a.length()).mapNotNull { i ->
        val o = a.getJSONObject(i)
        val options = o.getJSONArray("options").let { v -> (0 until v.length()).map { v.getString(it) } }
        val right = o.optInt("right", -1)
        if (right !in options.indices) null
        else Question(o.getString("question"), options, right, o.optString("why"), o.optString("hint"))
    }
} catch (e: Exception) {
    emptyList()
}

@Composable
fun MaterialsDialog(lessons: List<Lesson>, onClose: () -> Unit) {
    val ctx = LocalContext.current
    var subject by remember { mutableStateOf("") }
    var topic by remember { mutableStateOf("") }
    var grade by remember { mutableStateOf(SchoolClass.get(ctx).let { if (it > 0) "$it" else "6" }) }
    var topics by remember { mutableStateOf(emptyList<String>()) }
    var title by remember { mutableStateOf("") }
    var text by remember { mutableStateOf("") }
    var test by remember { mutableStateOf(emptyList<Question>()) }
    var waiting by remember { mutableStateOf(false) }
    var saved by remember { mutableStateOf(Favorites.load(ctx)) }
    var favorites by remember { mutableStateOf(false) }
    val literature = subject.lowercase().let { "литератур" in it || "чтени" in it }

    fun ask(format: String, task: String, isTest: Boolean) {
        waiting = true
        title = "$subject, $topic: $format"
        text = ""
        test = emptyList()
        MascotAi.material(ctx, "Класс: $grade. Предмет: $subject, ${Authors.describe(ctx, subject)}. Тема: $topic. $task") { result ->
            waiting = false
            val answer = result.getOrElse { it.message ?: "Не получилось." }
            if (isTest && result.isSuccess) {
                test = questions(answer)
                if (test.isEmpty()) text = "Тест не получился. Нажмите ещё раз."
            } else {
                text = answer
            }
        }
    }

    Dialog(onDismissRequest = onClose, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(Modifier.fillMaxSize(), color = Paper, contentColor = Ink) {
            Column(
                Modifier.systemBarsPadding().imePadding().verticalScroll(rememberScrollState()).padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row {
                    Text("📖 Разборы", Modifier.weight(1f), fontSize = 18.sp, fontWeight = FontWeight.Bold)
                    TextButton(onClick = { favorites = !favorites }) { Text(if (favorites) "Новый" else "⭐ Избранное") }
                    TextButton(onClick = onClose) { Text("✕") }
                }
                if (favorites) {
                    if (saved.isEmpty()) Text("Пока пусто. Сохраняйте нужные разборы звёздочкой.")
                    saved.forEach { note ->
                        var open by remember(note) { mutableStateOf(false) }
                        OutlinedButton(onClick = { open = !open }, modifier = Modifier.fillMaxWidth()) { Text(note.title) }
                        if (open) {
                            Text(note.text)
                            TextButton(onClick = {
                                saved = saved - note
                                Favorites.save(ctx, saved)
                            }) { Text("Удалить", color = Color(0xFFFF6B6B)) }
                        }
                    }
                } else {
                    androidx.compose.foundation.layout.FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        lessons.map { it.subject }.distinct().sorted().forEach { s -> FilterChip(subject == s, { subject = s; topics = emptyList() }, label = { Text(s) })
                        }
                    }
                    OutlinedTextField(subject, { subject = it }, label = { Text("Предмет") }, singleLine = true,
                        modifier = Modifier.fillMaxWidth())
                    if (subject.isNotBlank()) key(subject) { AuthorChoice(subject) { topics = emptyList() } }
                    OutlinedTextField(grade, {
                        grade = it.take(2)
                        grade.toIntOrNull()?.takeIf { n -> n in 1..11 }?.let { n -> SchoolClass.set(ctx, n) }
                    }, label = { Text("Класс") }, singleLine = true)
                    OutlinedTextField(topic, { topic = it },
                        label = { Text(if (literature) "Произведение и автор" else "Тема") },
                        modifier = Modifier.fillMaxWidth())
                    OutlinedButton(
                        enabled = subject.isNotBlank() && !waiting,
                        onClick = {
                            waiting = true
                            topics = emptyList()
                            val asked = subject
                            MascotAi.material(ctx, "Класс: $grade. Предмет: $asked, ${Authors.describe(ctx, asked)}. Перечисли 12 главных тем " +
                                "именно этого учебника и этой части; если оглавление не знаешь точно, перечисли темы по программе. " +
                                "Только названия, каждое с новой строки, без номеров.") { result ->
                                waiting = false
                                result.onSuccess { answer ->
                                    if (subject == asked) topics = answer.lines()
                                        .map { it.trim().trimStart('-', '•', ' ') }
                                        .filter { it.length in 3..80 }.take(15)
                                }.onFailure { text = it.message ?: "Не получилось." }
                            }
                        }
                    ) { Text("Показать темы") }
                    if (subject.isNotBlank()) key(subject, Authors.author(ctx, subject), Authors.part(ctx, subject), topics) {
                        var own by remember { mutableStateOf(Authors.contents(ctx, subject)) }
                        var edit by remember { mutableStateOf(false) }
                        TextButton(onClick = { edit = !edit }) {
                            Text(if (edit) "Скрыть оглавление" else "✏️ Оглавление из учебника")
                        }
                        if (edit) {
                            OutlinedTextField(own, { own = it; Authors.setContents(ctx, subject, it) },
                                label = { Text("Темы, каждая с новой строки") }, modifier = Modifier.fillMaxWidth(),
                                maxLines = 10)
                            if (own.isBlank() && topics.isNotEmpty()) TextButton(onClick = {
                                own = topics.joinToString("\n")
                                Authors.setContents(ctx, subject, own)
                            }) { Text("Взять список помощника и поправить") }
                        }
                        own.lines().map { it.trim() }.filter { it.isNotEmpty() }.forEach { name ->
                            FilterChip(topic == name, { topic = name }, label = { Text(name) })
                        }
                    }
                    // своё оглавление главнее списка помощника
                    val mine = subject.isNotBlank() && Authors.contents(ctx, subject).isNotBlank()
                    if (!mine) topics.forEach { name ->
                        FilterChip(topic == name, { topic = name }, label = { Text(name) })
                    }
                    val ready = subject.isNotBlank() && topic.isNotBlank() && !waiting
                    (if (literature) LITERATURE else COMMON).chunked(2).forEach { pair ->
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            pair.forEach { (name, task) ->
                                Button(onClick = { ask(name, task, false) }, enabled = ready) { Text(name) }
                            }
                        }
                    }
                    Button(
                        onClick = {
                            ask("Тренировка", "Составь 5 вопросов с 4 вариантами. Ответь только JSON-массивом: " +
                                "[{\"question\":\"\",\"options\":[\"\",\"\",\"\",\"\"],\"right\":0," +
                                "\"hint\":\"\",\"why\":\"\"}], где right это номер верного варианта с нуля.", true)
                        },
                        enabled = ready, modifier = Modifier.fillMaxWidth()
                    ) { Text("🎯 Тренировка") }
                    if (waiting) LinearProgressIndicator(Modifier.fillMaxWidth())
                    if (text.isNotEmpty()) key(text) {
                        var shown by remember { mutableStateOf(false) }
                        val parts = text.split("РЕШЕНИЕ:", limit = 2)
                        Text(parts[0].trim())
                        if (parts.size == 2) {
                            if (shown) Text(parts[1].trim())
                            else OutlinedButton(onClick = { shown = true }) { Text("Показать решение") }
                        }
                        var board by remember { mutableStateOf(false) }
                        if (board) BoardDialog(title, text) { board = false }
                        Button(onClick = { board = true }, modifier = Modifier.fillMaxWidth()) {
                            Text("👨‍🏫 Объяснить у доски")
                        }
                        val note = Note(title, text)
                        TextButton(onClick = {
                            saved = listOf(note) + (saved - note)
                            Favorites.save(ctx, saved)
                        }) { Text(if (note in saved) "⭐ Сохранено" else "☆ В избранное") }
                    }
                    test.forEachIndexed { i, q ->
                        key(q) {
                            var picked by remember { mutableStateOf<Int?>(null) }
                            var hint by remember { mutableStateOf(false) }
                            HorizontalDivider()
                            Text("${i + 1}. ${q.text}", fontWeight = FontWeight.SemiBold)
                            q.options.forEachIndexed { n, option ->
                                val color = when {
                                    picked == null -> Ink
                                    n == q.right -> Color(0xFF6BD68A)
                                    n == picked -> Color(0xFFFF6B6B)
                                    else -> Ink
                                }
                                OutlinedButton(
                                    onClick = { if (picked == null) picked = n },
                                    modifier = Modifier.fillMaxWidth()
                                ) { Text(option, color = color) }
                            }
                            if (picked == null && q.hint.isNotBlank()) {
                                TextButton(onClick = { hint = true }) { Text(if (hint) q.hint else "Подсказка") }
                            }
                            if (picked != null) Text((if (picked == q.right) "Верно! " else "Не совсем. ") + q.why)
                        }
                    }
                }
            }
        }
    }
}
