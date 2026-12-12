package com.example.lessonwidget

import java.time.LocalDateTime

/** Помощник без интернета: понимает вопросы про расписание. */
object Helper {
    private val DAY_KEYS = listOf(
        listOf("понедельн", "пн"), listOf("вторн", "вт"), listOf("сред", "ср"), listOf("четверг", "чт"),
        listOf("пятниц", "пт"), listOf("суббот", "сб"), listOf("воскрес", "вс")
    )
    private val ALIASES = listOf(
        "физра" to "физкульт", "физре" to "физкульт", "матеш" to "математ", "матан" to "математ",
        "русич" to "русск", "англ" to "английск", "лит-ра" to "литератур", "обж" to "обзр"
    )
    private val STOP = setOf("язык", "урок", "мои", "для", "при", "уроки", "урока")

    const val HELP = "Я знаю твоё расписание и отвечаю без интернета. Спроси, например:\n" +
        "• Что сейчас? Что дальше?\n" +
        "• Сколько до конца урока?\n" +
        "• Что завтра? Что в пятницу?\n" +
        "• Когда физкультура? Когда математика?\n" +
        "• Когда перемена? Во сколько кончаются уроки?\n" +
        "• Сколько уроков сегодня?"

    private fun norm(s: String) = s.lowercase().replace('ё', 'е')

    private fun words(s: String) = norm(s).split(Regex("[^а-я0-9]+")).filter { it.isNotEmpty() }

    private fun describe(l: Lesson): String =
        "${l.subject} (${fmt(l.startMin)}–${fmt(l.endMin)}" +
            (if (l.room.isNotBlank()) ", каб. ${l.room}" else "") + ")"

    private fun dayName(d: Int) = ScheduleText.DAY_FULL[d - 1]

    private fun plural(n: Int): String = when {
        n % 100 in 11..14 -> "уроков"
        n % 10 == 1 -> "урок"
        n % 10 in 2..4 -> "урока"
        else -> "уроков"
    }

    private fun listDay(lessons: List<Lesson>, day: Int, title: String): String {
        val list = lessons.filter { it.day == day }.sortedBy { it.startMin }
        if (list.isEmpty()) return "$title: уроков нет."
        return "$title — ${list.size} ${plural(list.size)}:\n" +
            list.mapIndexed { i, l -> "${i + 1}) ${describe(l)}" }.joinToString("\n")
    }

    private fun matchSubjects(q: String, lessons: List<Lesson>): List<String> =
        lessons.map { it.subject }.distinct().filter { s ->
            words(s).filter { it.length >= 3 && it !in STOP }.any { w -> q.contains(w.take(5)) }
        }

    private fun findDay(tokens: List<String>): Int? {
        for (i in DAY_KEYS.indices) {
            val hit = tokens.any { t ->
                DAY_KEYS[i].any { k -> if (k.length == 2) t == k else t.startsWith(k) }
            }
            if (hit) return i + 1
        }
        return null
    }

    fun answer(question: String, lessons: List<Lesson>, now: LocalDateTime): String {
        if (lessons.isEmpty()) return "Расписание пока пустое. Добавь уроки на вкладке «Расписание»."
        var q = norm(question)
        for ((a, b) in ALIASES) q = q.replace(a, b)
        val tokens = words(q)
        fun has(vararg k: String) = k.any { q.contains(it) }

        val today = now.dayOfWeek.value
        val nowMin = now.hour * 60 + now.minute
        val d = ScheduleLogic.widgetData(lessons, today, nowMin)
        val big = d.big
        val cur = d.cur

        // про конкретный предмет
        val subs = matchSubjects(q, lessons)
        if (subs.isNotEmpty() && !has("сейчас", "сегодня", "завтра")) {
            return subs.joinToString("\n\n") { sbj ->
                val items = lessons.filter { it.subject == sbj }
                var nextText = ""
                for (off in 0..7) {
                    val day = ((today - 1 + off) % 7) + 1
                    val l = items.filter { it.day == day && (off > 0 || it.startMin > nowMin) }
                        .minByOrNull { it.startMin }
                    if (l != null) {
                        val whenText = when (off) {
                            0 -> "сегодня"
                            1 -> "завтра"
                            else -> dayName(day).lowercase()
                        }
                        nextText = "Ближайший раз: $whenText, ${fmt(l.startMin)}–${fmt(l.endMin)}" +
                            (if (l.room.isNotBlank()) ", каб. ${l.room}" else "") + "."
                        break
                    }
                }
                val byDay = (1..7).mapNotNull { day ->
                    val ls = items.filter { it.day == day }.sortedBy { it.startMin }
                    if (ls.isEmpty()) null
                    else DAY_KEYS[day - 1][1].replaceFirstChar { it.uppercase() } + " " +
                        ls.joinToString(", ") { fmt(it.startMin) }
                }
                "$sbj\n$nextText\nПо дням: ${byDay.joinToString("; ")}"
            }
        }

        if (has("сколько") && has("урок") && !has("конца")) {
            val day = when {
                has("послезавтра") -> (today + 1) % 7 + 1
                has("завтра") -> today % 7 + 1
                else -> findDay(tokens) ?: today
            }
            val n = lessons.count { it.day == day }
            return "${dayName(day)}: $n ${plural(n)}."
        }

        if (has("до конца", "закончится", "заканчивается", "конец урока", "сколько осталось")) {
            return if (cur != null)
                "До конца урока ${Cards.durationText(cur.endMin - nowMin)} (закончится в ${fmt(cur.endMin)})."
            else if (big != null && d.nextDayOffset == 0)
                "Сейчас урока нет. Следующий начнётся через ${Cards.durationText(big.startMin - nowMin)}."
            else "Сейчас урока нет."
        }

        if (has("перемен")) {
            if (d.breakMin > 0 && big != null) {
                return "Сейчас перемена. До урока ${Cards.durationText(big.startMin - nowMin)} " +
                    "(начнётся в ${fmt(big.startMin)})."
            }
            val after = if (cur != null)
                lessons.filter { it.day == today && it.startMin >= cur.endMin }.minByOrNull { it.startMin }
            else null
            return if (cur != null && after != null)
                "После этого урока перемена ${after.startMin - cur.endMin} мин (${fmt(cur.endMin)}–${fmt(after.startMin)})."
            else "Ближайшей перемены сегодня нет."
        }

        if (has("во сколько") && has("начин", "конч", "заканч")) {
            val day = findDay(tokens) ?: if (has("завтра")) today % 7 + 1 else today
            val list = lessons.filter { it.day == day }.sortedBy { it.startMin }
            return if (list.isEmpty()) "${dayName(day)}: уроков нет."
            else "${dayName(day)}: начало в ${fmt(list.first().startMin)}, конец в ${fmt(list.last().endMin)}."
        }

        if (has("сейчас", "идет", "идёт")) {
            return when {
                cur != null ->
                    "Сейчас идёт: ${describe(cur)}. До конца ${Cards.durationText(cur.endMin - nowMin)}."
                d.breakMin > 0 && big != null ->
                    "Сейчас перемена. Дальше: ${describe(big)}, начнётся через ${Cards.durationText(big.startMin - nowMin)}."
                big != null && d.nextDayOffset == 0 ->
                    "Сейчас уроков нет. Ближайший: ${describe(big)}, через ${Cards.durationText(big.startMin - nowMin)}."
                big != null ->
                    "Сегодня уроков больше нет. Дальше — ${dayName(big.day)}: ${describe(big)}."
                else -> "Уроков нет."
            }
        }

        if (has("следующ", "дальше", "потом", "после")) {
            val nl = if (cur != null) d.nextLine else big
            return when {
                nl == null -> "Дальше уроков нет."
                d.nextDayOffset > 0 -> "Следующий урок — ${dayName(nl.day)}: ${describe(nl)}."
                else -> "Следующий урок: ${describe(nl)}."
            }
        }

        if (has("кабинет", "каб", "где")) {
            val l = cur ?: big
            return if (l != null && l.room.isNotBlank()) "${l.subject}: кабинет ${l.room}."
            else "Кабинет не указан."
        }

        val dayWord = when {
            has("послезавтра") -> (today + 1) % 7 + 1 to "Послезавтра (${dayName((today + 1) % 7 + 1).lowercase()})"
            has("завтра") -> today % 7 + 1 to "Завтра (${dayName(today % 7 + 1).lowercase()})"
            has("сегодня") -> today to "Сегодня (${dayName(today).lowercase()})"
            else -> findDay(tokens)?.let { it to dayName(it) }
        }
        if (dayWord != null) return listDay(lessons, dayWord.first, dayWord.second)

        return HELP
    }
}
