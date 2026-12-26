package com.example.lessonwidget

import android.content.Context
import androidx.compose.runtime.*

/** Экономия батареи: без снега и гуляющего аватара. */
object Eco {
    var on by mutableStateOf(false)
        private set

    private fun prefs(c: Context) = c.applicationContext.getSharedPreferences("eco", Context.MODE_PRIVATE)

    fun load(c: Context) {
        on = prefs(c).getBoolean("on", false)
    }

    fun set(c: Context, value: Boolean) {
        on = value
        prefs(c).edit().putBoolean("on", value).apply()
    }
}
