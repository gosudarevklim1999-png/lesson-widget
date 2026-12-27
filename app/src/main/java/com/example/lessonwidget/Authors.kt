package com.example.lessonwidget

import android.content.Context
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** По какому учебнику учится ребёнок: автор, часть и своё оглавление. */
object Authors {
    private fun prefs(c: Context) = c.applicationContext.getSharedPreferences("authors", Context.MODE_PRIVATE)

    fun author(c: Context, subject: String): String = prefs(c).getString("a_$subject", "").orEmpty()
    fun part(c: Context, subject: String): Int = prefs(c).getInt("p_$subject", 0)
    fun setAuthor(c: Context, subject: String, value: String) = prefs(c).edit().putString("a_$subject", value).apply()
    fun setPart(c: Context, subject: String, value: Int) = prefs(c).edit().putInt("p_$subject", value).apply()

    fun book(c: Context, subject: String): String = prefs(c).getString("b_$subject", "").orEmpty()
    fun setBook(c: Context, subject: String, value: String) = prefs(c).edit().putString("b_$subject", value).apply()

    private fun key(c: Context, subject: String) =
        "t_${subject}_${author(c, subject)}_${part(c, subject)}_${book(c, subject)}"
    fun contents(c: Context, subject: String): String = prefs(c).getString(key(c, subject), "").orEmpty()
    fun setContents(c: Context, subject: String, value: String) =
        prefs(c).edit().putString(key(c, subject), value).apply()

    fun describe(c: Context, subject: String): String {
        val author = author(c, subject)
        val part = part(c, subject)
        val book = book(c, subject)
        return listOf(
            if (book.isNotBlank()) "учебник «$book»" else "",
            if (author.isNotBlank()) "учебник автора $author" else "",
            if (part > 0) "часть $part" else ""
        ).filter { it.isNotEmpty() }.joinToString(", ")
    }

    /** Для помощника: все выбранные учебники. */
    fun prompt(c: Context): String {
        val subjects = prefs(c).all.keys.filter { it.startsWith("a_") || it.startsWith("p_") || it.startsWith("b_") }
            .map { it.substring(2) }.distinct()
        val list = subjects.mapNotNull { s -> describe(c, s).takeIf { it.isNotEmpty() }?.let { "$s: $it" } }
        return if (list.isEmpty()) "" else " Учебники ученика: " + list.joinToString("; ") + "."
    }

    /** Названия государственных учебников истории по классам. */
    fun titles(subject: String, grade: Int): List<String> {
        if ("истор" !in subject.lowercase()) return emptyList()
        return when (grade) {
            5 -> listOf("Всеобщая история. История Древнего мира")
            6 -> listOf("История России, IX — начало XVI в.", "Всеобщая история. История Средних веков")
            7 -> listOf("История России, XVI–XVII вв.", "Всеобщая история. Новое время, конец XV — XVII в.")
            8 -> listOf("История России, XVIII — начало XIX в.", "Всеобщая история. Новое время, XVIII — начало XIX в.")
            9 -> listOf("История России, 1825–1914 гг.", "Всеобщая история. Новое время, XIX — начало XX в.")
            else -> emptyList()
        }
    }

    fun suggestions(subject: String): List<String> {
        val s = subject.lowercase()
        return when {
            "истор" in s -> listOf("Мединский", "Арсентьев")
            "матем" in s || "алгебр" in s -> listOf("Петерсон", "Виленкин", "Мерзляк", "Никольский", "Дорофеев")
            "геометр" in s -> listOf("Атанасян", "Мерзляк", "Погорелов")
            "русск" in s -> listOf("Ладыженская", "Разумовская", "Быстрова")
            "литератур" in s -> listOf("Коровина", "Меркин")
            "англ" in s -> listOf("Spotlight", "Rainbow English", "Forward")
            "биолог" in s -> listOf("Пасечник", "Пономарёва")
            "географ" in s -> listOf("Алексеев", "Герасимова")
            else -> emptyList()
        }
    }
}

@Composable
fun AuthorChoice(subject: String, onChange: () -> Unit) {
    val ctx = LocalContext.current
    var author by remember { mutableStateOf(Authors.author(ctx, subject)) }
    var part by remember { mutableIntStateOf(Authors.part(ctx, subject)) }
    var book by remember { mutableStateOf(Authors.book(ctx, subject)) }
    val titles = Authors.titles(subject, SchoolClass.get(ctx))

    fun choose(value: String) {
        book = value
        Authors.setBook(ctx, subject, value)
        // у истории выбирают название, а не часть
        if (titles.isNotEmpty()) {
            part = 0
            Authors.setPart(ctx, subject, 0)
        }
        onChange()
    }

    fun pick(value: String) {
        author = value
        Authors.setAuthor(ctx, subject, value)
        onChange()
    }

    Text("Учебник по предмету «$subject»", fontSize = 14.sp)
    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Authors.suggestions(subject).forEach { name ->
            FilterChip(author == name, { pick(if (author == name) "" else name) }, label = { Text(name) })
        }
    }
    OutlinedTextField(author, { pick(it) }, label = { Text("Автор (можно вписать своего)") }, singleLine = true,
        modifier = Modifier.fillMaxWidth())
    titles.forEach { name ->
        FilterChip(book == name, { choose(if (book == name) "" else name) }, label = { Text(name) })
    }
    OutlinedTextField(book, { choose(it) }, label = { Text("Название учебника, как на обложке") },
        modifier = Modifier.fillMaxWidth())
    if (titles.isEmpty()) Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        listOf("Вся книга", "Часть 1", "Часть 2", "Часть 3").forEachIndexed { i, name ->
            FilterChip(part == i, {
                part = i
                Authors.setPart(ctx, subject, i)
                onChange()
            }, label = { Text(name, fontSize = 12.sp) })
        }
    }
}
