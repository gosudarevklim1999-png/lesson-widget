package com.example.lessonwidget

import android.content.Context
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.json.JSONArray
import org.json.JSONObject

data class HomeworkTask(
    val id: Long,
    val subject: String,
    val description: String,
    val dueDate: String,
    val done: Boolean = false
)

class HomeworkStore(private val context: Context) {
    private val prefs = context.getSharedPreferences(
        AccountManager.activePrefs(context), Context.MODE_PRIVATE
    )

    fun load(): List<HomeworkTask> {
        return try {
            val array = JSONArray(prefs.getString("homework_tasks", "[]"))
            (0 until array.length()).map { i ->
                val item = array.getJSONObject(i)
                HomeworkTask(
                    id = item.getLong("id"),
                    subject = item.getString("subject"),
                    description = item.getString("description"),
                    dueDate = item.getString("dueDate"),
                    done = item.optBoolean("done", false)
                )
            }
        } catch (e: Exception) {
            emptyList()
        }
    }

    fun save(tasks: List<HomeworkTask>) {
        write(tasks)
        HomeworkWidgetProvider.refreshAll(context.applicationContext)
    }

    private fun write(tasks: List<HomeworkTask>) {
        val array = JSONArray()
        tasks.forEach { task ->
            array.put(JSONObject().apply {
                put("id", task.id)
                put("subject", task.subject)
                put("description", task.description)
                put("dueDate", task.dueDate)
                put("done", task.done)
            })
        }
        prefs.edit().putString("homework_tasks", array.toString()).apply()
    }
}

@Composable
fun HomeworkScreen(lessons: List<Lesson>) {
    val context = LocalContext.current
    val store = remember { HomeworkStore(context) }
    val coinsContext = androidx.compose.ui.platform.LocalContext.current
    var tasks by remember { mutableStateOf(store.load()) }
    var subject by remember { mutableStateOf("") }
    var description by remember { mutableStateOf("") }
    var dueDate by remember { mutableStateOf("") }
    val subjects = remember(lessons) { lessons.map { it.subject }.distinct() }

    fun update(newTasks: List<HomeworkTask>) {
        tasks = newTasks
        store.save(newTasks)
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            var diary by remember { mutableStateOf(false) }
            if (diary) DiaryDialog {
                diary = false
                tasks = store.load()
            }
            Button(onClick = { diary = true }, modifier = Modifier.fillMaxWidth()) { Text("📥 Забрать из дневника") }
        }
        item {
            GlassCard {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Новое задание", fontWeight = FontWeight.SemiBold)
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(subjects) { s ->
                            FilterChip(
                                selected = subject == s,
                                onClick = { subject = s },
                                label = { Text(s) }
                            )
                        }
                    }
                    OutlinedTextField(
                        value = subject,
                        onValueChange = { subject = it },
                        label = { Text("Предмет") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = description,
                        onValueChange = { description = it },
                        label = { Text("Что задали?") },
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = dueDate,
                        onValueChange = { dueDate = it },
                        label = { Text("Срок (например, 15.12.2026)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Button(
                        onClick = {
                            if (subject.isNotBlank() && description.isNotBlank()) {
                                update(
                                    tasks + HomeworkTask(
                                        id = System.currentTimeMillis(),
                                        subject = subject.trim(),
                                        description = description.trim(),
                                        dueDate = dueDate.trim()
                                    )
                                )
                                subject = ""
                                description = ""
                                dueDate = ""
                            }
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) { Text("Добавить задание") }
                }
            }
        }

        if (tasks.isEmpty()) {
            item {
                Text(
                    "Пока заданий нет. Их можно добавить вручную или через «Поделиться» из школьного приложения.",
                    color = Ink.copy(alpha = 0.7f)
                )
            }
        }

        items(tasks.filter { !it.done } + tasks.filter { it.done }, key = { it.id }) { task ->
            GlassCard {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        Emojis.auto(task.subject) + "  " + task.subject,
                        fontWeight = FontWeight.Bold,
                        fontSize = 18.sp
                    )
                    Text(
                        task.description,
                        textDecoration = if (task.done) TextDecoration.LineThrough else null,
                        color = Ink.copy(alpha = if (task.done) 0.5f else 1f)
                    )
                    if (task.dueDate.isNotBlank()) {
                        Text("Срок: ${task.dueDate}", fontSize = 13.sp, color = Ink.copy(alpha = 0.7f))
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        TextButton(onClick = {
                            if (!task.done) Coins.reward(coinsContext, "h:${task.id}", 3)
                            if (!task.done) Characters.homeworkDone(coinsContext, task.subject)
                            update(tasks.map { if (it.id == task.id) it.copy(done = !it.done) else it })
                        }) { Text(if (task.done) "Вернуть" else "Выполнено") }
                        var help by remember { mutableStateOf(false) }
                        if (help) ChatDialog(
                            "Помоги с домашкой по предмету ${task.subject}: «${task.description}». " +
                                "Не решай за меня и не называй ответ: веди по шагам, по одному вопросу."
                        ) { help = false }
                        TextButton(onClick = {
                            MascotAi.reset()
                            help = true
                        }) { Text("💡 Подскажи") }
                        TextButton(onClick = {
                            update(tasks.filterNot { it.id == task.id })
                        }) { Text("Удалить", color = Color(0xFFFF6B6B)) }
                    }
                }
            }
        }
    }
}
