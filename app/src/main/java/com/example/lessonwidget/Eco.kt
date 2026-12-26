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

    /** Мягкая ночная тема по вечерам, до 7:00. */
    var night by mutableStateOf(true)
        private set
    var nightFrom by mutableIntStateOf(20)
        private set

    fun setNight(c: Context, value: Boolean) {
        night = value
        prefs(c).edit().putBoolean("night", value).apply()
    }

    fun setNightFrom(c: Context, hour: Int) {
        nightFrom = hour
        prefs(c).edit().putInt("night_from", hour).apply()
    }

    fun isNight(hour: Int): Boolean = night && (hour >= nightFrom || hour < 7)

    private fun prefs(c: Context) = c.applicationContext.getSharedPreferences("eco", Context.MODE_PRIVATE)

    fun load(c: Context) {
        on = prefs(c).getBoolean("on", false)
        night = prefs(c).getBoolean("night", true)
        nightFrom = prefs(c).getInt("night_from", 20)
        dim = prefs(c).getFloat("dim", 0.35f)
    }

    fun set(c: Context, value: Boolean) {
        on = value
        prefs(c).edit().putBoolean("on", value).apply()
    }
}
