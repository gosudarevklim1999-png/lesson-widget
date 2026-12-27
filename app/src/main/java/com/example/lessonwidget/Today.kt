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
