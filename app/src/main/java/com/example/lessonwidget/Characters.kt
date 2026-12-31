package com.example.lessonwidget

import android.content.Context
import java.time.LocalDate

/** Характеры героев: свои реплики на пятёрку, оценки, домашку и контрольную. */
object Characters {
    private class Lines(val five: String, val four: String, val low: String, val homework: String, val exam: String)

    // %s заменяется названием предмета
    private val all = mapOf(
        "snowman" to Lines(
            "Отличная работа! Пятёрка по предмету «%s», я чуть не растаял!",
            "Четвёрка по предмету «%s». Хорошо идёшь.",
            "По предмету «%s» пока не вышло. Ничего, спокойно разберёмся.",
            "Домашка по предмету «%s» сделана. Теперь и отдохнуть можно.",
            "Завтра контрольная: %s. Повторим немного и спать пораньше."
        ),
        "robot" to Lines(
            "Пятёрка, предмет «%s». Результат принят. Так держать.",
            "Четвёрка, предмет «%s». Хороший показатель.",
            "Предмет «%s»: ошибка исправима. Предлагаю разобрать вместе.",
            "Задание «%s» выполнено. Список стал короче.",
            "Внимание: завтра контрольная, %s. Рекомендую повторить тему."
        ),
        "cat" to Lines(
            "Мур! Пятёрка по предмету «%s». Это надо отметить сном.",
            "Четвёрка по предмету «%s». Неплохо, мур.",
            "«%s» сегодня вредничает. Я рядом, попробуем ещё раз.",
            "«%s» сделано? Тогда чеши за ухом.",
            "Мяу, завтра контрольная: %s. Полистаем тетрадку?"
        ),
        "penguin" to Lines(
            "Превосходно, коллега! Пятёрка по предмету «%s».",
            "Достойно, коллега: четвёрка по предмету «%s».",
            "Не беда, коллега. Предмет «%s» покорится, разберём по шагам.",
            "Задание по предмету «%s» выполнено. Безупречный порядок.",
            "Позвольте напомнить: завтра контрольная, %s."
        ),
        "fox" to Lines(
            "А я знала, что ты сможешь! Пятёрка по предмету «%s»!",
            "Четвёрка по предмету «%s». Ловко!",
            "«%s» нас не проведёт. Найдём хитрость и исправим.",
            "Раз, и «%s» готово! Быстро ты.",
            "Завтра контрольная: %s. Есть план: повторить сегодня!"
        )
    )

    private fun mine() = all[MascotPrefs.id] ?: all.getValue("snowman")

    fun grade(value: Int, subject: String): String = when (value) {
        5 -> mine().five
        4 -> mine().four
        else -> mine().low
    }.replace("%s", subject)

    fun homeworkDone(c: Context, subject: String) {
        MascotPrefs.load(c)
        MascotEvents.post(c, "happy", mine().homework.replace("%s", subject))
    }

    /** Напоминает о завтрашней контрольной один раз в день. */
    fun remindExam(c: Context) {
        val tomorrow = LocalDate.now().plusDays(1)
        val exam = Exams.load(c).firstOrNull { it.date == tomorrow } ?: return
        val prefs = c.getSharedPreferences("mascot_state", Context.MODE_PRIVATE)
        if (prefs.getString("exam_said", "") == tomorrow.toString() || MascotEvents.pending != null) return
        prefs.edit().putString("exam_said", tomorrow.toString()).apply()
        MascotPrefs.load(c)
        MascotEvents.post(c, "happy", mine().exam.replace("%s", exam.subject))
    }
}
