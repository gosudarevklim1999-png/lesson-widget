package com.example.lessonwidget

import android.content.Context
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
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

class HomeworkStore(context: Context) {
    private val prefs = context.getSharedPreferences(
        "lesson_widget", Context.MODE_PRIVATE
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
        } catch (_: Exception) {
            emptyList()
        }
    }

    fun save(tasks: List<HomeworkTask>) {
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
    val context = androidx.compose.ui.platform.LocalContext.current
    val store = remember { HomeworkStore(context) }
    var tasks by remember { mutableStateOf(store.load()) }
    var subject by remember { mutableStateOf("") }
    var description by remember { mutableStateOf("") }
    var dueDate by remember { mutableStateOf("") }

    fun update(newTasks: List<HomeworkTask>) {
        tasks = newTasks
        store.save(newTasks)
    }

    Column(
        Modifier.fillMaxSize().padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text("Домашние задания", fontSize = 26.sp, fontWeight = FontWeight.Bold)

        OutlinedTextField(
            value = subject,
            onValueChange = { subject = it },
            label = { Text("Предмет") },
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
            modifier = Modifier.fillMaxWidth()
        )

        Button(
            onClick = {
                if (subject.isNotBlank() && description.isNotBlank()) {
                    update(tasks + HomeworkTask(
                        id = System.currentTimeMillis(),
                        subject = subject.trim(),
                        description = description.trim(),
                        dueDate = dueDate.trim()
                    ))
                    subject = ""
                    description = ""
                    dueDate = ""
                }
            },
            modifier = Modifier.fillMaxWidth()
        ) {
            Text("Добавить задание")
        }

        HorizontalDivider()

        if (tasks.isEmpty()) {
            Text("Пока заданий нет")
        }

        LazyColumn(
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            items(tasks, key = { it.id }) { task ->
                Card(modifier = Modifier.fillMaxWidth()) {
                    Column(
                        Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(task.subject, fontWeight = FontWeight.Bold)
                        Text(task.description)
                        if (task.dueDate.isNotBlank()) {
                            Text("Срок: ${task.dueDate}")
                        }
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            TextButton(onClick = {
                                update(tasks.map {
                                    if (it.id == task.id) it.copy(done = !it.done) else it
                                })
                            }) {
                                Text(if (task.done) "Вернуть" else "Выполнено")
                            }
                            TextButton(onClick = {
                                update(tasks.filterNot { it.id == task.id })
                            }) {
                                Text("Удалить", color = Color.Red)
                            }
                        }
                        if (task.done) {
                            Text("✓ Выполнено", color = Color(0xFF4CAF50))
                        }
                    }
                }
            }
        }
    }
}
