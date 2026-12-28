package com.example.lessonwidget

import android.content.Context
import androidx.compose.runtime.*
import androidx.compose.ui.graphics.Color

/** 0 тёмная, 1 светлая, 2 авто: светлая с 7:00 до 19:00. */
object ThemeMode {
    var mode by mutableIntStateOf(0)
        private set
    var hour by mutableIntStateOf(java.time.LocalTime.now().hour)
    val light: Boolean get() = mode == 1 || (mode == 2 && hour in 7..18)

    private fun prefs(c: Context) = c.applicationContext.getSharedPreferences("theme", Context.MODE_PRIVATE)

    fun load(c: Context) {
        mode = prefs(c).getInt("mode", 0)
    }

    fun set(c: Context, value: Int) {
        mode = value
        prefs(c).edit().putInt("mode", value).apply()
    }
}

/** Цвет надписей, фона окон и карточек для текущей темы. */
val Ink: Color get() = if (ThemeMode.light) Color(0xFF14213D) else Color.White
val Paper: Color get() = if (ThemeMode.light) Color(0xFFF3F6FB) else Color(0xFF101C2E)
val CardFill: Color get() = if (ThemeMode.light) Color.White else Color(0xFF24344D)
