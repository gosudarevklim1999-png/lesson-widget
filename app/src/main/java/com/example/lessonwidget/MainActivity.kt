package com.example.lessonwidget

import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge

class MainActivity : ComponentActivity() {

    companion object {
        /** Вкладка, которую открыть при запуске (3 — «ДЗ» после «Поделиться»). */
        @Volatile var openTab = 0

        /** После «Поделиться» приветствие не показываем. */
        @Volatile var skipGreeting = false
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        handleSharedText(intent)

        // Приложение рисуется под статус-баром и панелью навигации: никаких «шторок»
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT)
        )

        setContent {
            AuthGate { logout -> AppRoot(onLogout = logout) }
            UpdateHost()
            NotifAccessHost()
        }
    }

    override fun onResume() {
        super.onResume()
        QuietMode.resumeTick.value++
        QuietMode.refresh(this)
        Reminders.refresh(this)
        LiveNotification.refresh(this)
        NotifWatch.resumeTick.intValue++
        NotifWatch.ensure(this)
    }

    override fun onPause() {
        super.onPause()
        // Расписание могли изменить: пересчитываем границы уроков
        QuietMode.refresh(this)
        Reminders.refresh(this)
        LiveNotification.refresh(this)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        if (handleSharedText(intent)) recreate()
    }

    /** Принимает текст «Поделиться» из школьного приложения. Возвращает true, если задание добавлено. */
    private fun handleSharedText(intent: Intent?): Boolean {
        if (intent?.action != Intent.ACTION_SEND) return false
        skipGreeting = true

        val sharedText = intent.getStringExtra(Intent.EXTRA_TEXT)
            ?.trim()
            ?.takeIf { it.isNotBlank() }
            ?: return false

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
        if (homeworkIndex == -1) {
            Toast.makeText(this, "В тексте не нашлось «Домашнее задание:»", Toast.LENGTH_LONG).show()
            return false
        }

        val description = lines
            .drop(homeworkIndex + 1)
            .takeWhile { !it.startsWith("Отправлено из приложения") }
            .joinToString("\n")
            .trim()
        if (description.isBlank()) {
            Toast.makeText(this, "Не нашёл текст задания", Toast.LENGTH_LONG).show()
            return false
        }

        val store = HomeworkStore(this)
        val tasks = store.load()
        val alreadyExists = tasks.any {
            it.subject == subject && it.description == description && it.dueDate == date
        }
        if (alreadyExists) return false

        store.save(
            tasks + HomeworkTask(
                id = System.currentTimeMillis(),
                subject = subject,
                description = description,
                dueDate = date
            )
        )
        openTab = 3
        Toast.makeText(this, "Домашнее задание добавлено", Toast.LENGTH_SHORT).show()
        return true
    }
}
