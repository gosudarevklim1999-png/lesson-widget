package com.example.lessonwidget

import android.content.Context

/** Настроение аватара «по жизни»: зависит от среднего балла по предметам. */
object MascotMood {
    /** Средний из средних по предметам. Если оценок меньше трёх, не судим. */
    fun average(ctx: Context): Double? {
        val grades = ScheduleStore(ctx).grades()
        val count = grades.values.sumOf { it.size }
        val avgs = grades.values.mapNotNull { if (it.isEmpty()) null else GradeMath.avg(it) }
        return if (count >= 3 && avgs.isNotEmpty()) avgs.average() else null
    }

    /** 1 бодрый (от 4,6), -1 озабоченный (ниже 3,5), 0 обычный. */
    fun level(ctx: Context): Int {
        val a = average(ctx) ?: return 0
        return when {
            a >= 4.6 -> 1
            a < 3.5 -> -1
            else -> 0
        }
    }

    /** Фраза про средний балл для облачка. */
    fun comment(ctx: Context): String {
        val a = average(ctx) ?: return ""
        return when {
            a >= 4.6 -> " Средний балл ${GradeMath.text(a)}: так держать!"
            a < 3.5 -> " Средний балл ${GradeMath.text(a)}. Ничего, вместе подтянем!"
            else -> ""
        }
    }
}
