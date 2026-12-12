package com.example.lessonwidget

import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge

class MainActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        handleSharedText(intent)

        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT)
        )

        setContent {
            AppRoot()
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleSharedText(intent)
        recreate()
    }

    private fun handleSharedText(intent: Intent?) {
        if (intent?.action != Intent.ACTION_SEND) return

        val sharedText = intent.getStringExtra(Intent.EXTRA_TEXT)
            ?.trim()
            ?.takeIf { it.isNotBlank() }
            ?: return

        val lines = sharedText.lines()
            .map { it.trim() }
            .filter { it.isNotBlank() }

        val date = lines.firstOrNull {
            Regex("""\d{1,2}\s+[а-яА-ЯёЁ]+""").containsMatchIn(it)
        } ?: ""

        val timeIndex = lines.indexOfFirst {
            Regex("""\d{1,2}:\d{2}""").containsMatchIn(it)
        }

        val subject = if (timeIndex > 1) {
            lines[timeIndex - 1]
        } else {
            "Без предмета"
        }

        val homeworkIndex = lines.indexOfFirst {
            it.startsWith("Домашнее задание:", ignoreCase = true)
        }

        if (homeworkIndex == -1) return

        val description = lines
            .drop(homeworkIndex + 1)
            .takeWhile {
                !it.startsWith("Отправлено из приложения")
            }
            .joinToString("\n")
            .trim()

        if (description.isBlank()) return

        val store = HomeworkStore(this)
        val tasks = store.load()

        val alreadyExists = tasks.any {
            it.subject == subject &&
            it.description == description &&
            it.dueDate == date
        }

        if (!alreadyExists) {
            store.save(
                tasks + HomeworkTask(
                    id = System.currentTimeMillis(),
                    subject = subject,
                    description = description,
                    dueDate = date
                )
            )
        }
    }
}
