package com.example.lessonwidget

import android.content.Context
import androidx.compose.runtime.*

/** Экономия батареи: без снега и гуляющего аватара. */
object Eco {
    var on by mutableStateOf(false)
        private set

    /** Насколько затемнён фон под текстом. */
    var dim by mutableFloatStateOf(0.35f)
        private set

    fun setDim(c: Context, value: Float) {
        dim = value
        prefs(c).edit().putFloat("dim", value).apply()
    }

    private fun prefs(c: Context) = c.applicationContext.getSharedPreferences("eco", Context.MODE_PRIVATE)

    fun load(c: Context) {
        on = prefs(c).getBoolean("on", false)
        dim = prefs(c).getFloat("dim", 0.35f)
    }

    fun set(c: Context, value: Boolean) {
        on = value
        prefs(c).edit().putBoolean("on", value).apply()
    }
}
