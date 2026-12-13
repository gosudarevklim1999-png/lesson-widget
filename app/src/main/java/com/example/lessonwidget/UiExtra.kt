package com.example.lessonwidget

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.SuggestionChip
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.time.LocalDateTime

private fun fives(n: Int): String = when {
    n % 100 in 11..14 -> "пятёрок"
    n % 10 == 1 -> "пятёрка"
    n % 10 in 2..4 -> "пятёрки"
    else -> "пятёрок"
}

// ───────────────────────── Калькулятор оценок ─────────────────────────

@Composable
fun GradesScreen(store: ScheduleStore, lessons: List<Lesson>) {
    val subjects = remember(lessons) { lessons.map { it.subject }.distinct() }
    var selected by remember { mutableStateOf<String?>(null) }
    var version by remember { mutableIntStateOf(0) }
    var weight by remember { mutableIntStateOf(1) }
    var strict by remember { mutableStateOf(store.gradeStrict) }
    var attendanceVersion by remember { mutableIntStateOf(0) }
    var attendanceDate by remember { mutableStateOf(java.time.LocalDate.now()) }
    val all = remember(version) { store.grades() }
    val sel = selected?.takeIf { it in subjects } ?: subjects.firstOrNull()
    val list: List<Grade> = (if (sel != null) all[sel] else null) ?: emptyList()
    val avg = GradeMath.avg(list)

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text("Оценки", fontSize = 26.sp, fontWeight = FontWeight.Bold)

        if (sel == null) {
            Text("Сначала добавь уроки на вкладке «Расписание».", color = Color.White.copy(alpha = 0.7f))
        } else {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(subjects) { s ->
                    FilterChip(selected = s == sel, onClick = { selected = s }, label = { Text(s) })
                }
            }

            GlassCard {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    if (avg == null) {
                        Text("Оценок по предмету пока нет")
                    } else {
                        Text("Средний балл: ${GradeMath.text(avg)}", fontSize = 22.sp, fontWeight = FontWeight.Bold)
                        Text("Четвертная: ${GradeMath.rounded(avg, strict)}",
                            color = Color.White.copy(alpha = 0.8f))
                    }
                }
            }

            GlassCard {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Добавить оценку", fontWeight = FontWeight.SemiBold)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(1, 2, 3).forEach { w ->
                            FilterChip(
                                selected = weight == w,
                                onClick = { weight = w },
                                label = { Text(if (w == 1) "обычная" else "×$w") }
                            )
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(5, 4, 3, 2).forEach { v ->
                            Button(
                                onClick = { store.addGrade(sel, v, weight); version += 1 },
                                modifier = Modifier.weight(1f)
                            ) { Text("$v", fontSize = 18.sp) }
                        }
                    }
                    if (list.isNotEmpty()) {
                        Text("Нажми на оценку, чтобы удалить", fontSize = 12.sp,
                            color = Color.White.copy(alpha = 0.7f))
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(list.size) { i ->
                                val g = list[i]
                                FilterChip(
                                    selected = false,
                                    onClick = { store.removeGrade(sel, i); version += 1 },
                                    label = { Text(if (g.weight > 1) "${g.value}×${g.weight}" else "${g.value}") }
                                )
                            }
                        }
                    }
                }
            }

            GlassCard {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Что нужно для оценки", fontWeight = FontWeight.SemiBold)
                    val curGrade = avg?.let { GradeMath.rounded(it, strict) }
                    listOf(5, 4).forEach { t ->
                        if (curGrade != null && curGrade >= t) {
                            Text("На $t: уже хватает ✓")
                        } else {
                            val n = GradeMath.need(list, t, strict)
                            Text("На $t: нужно $n ${fives(n)}")
                        }
                    }
                    Text("А если получу…", fontSize = 12.sp, color = Color.White.copy(alpha = 0.7f))
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf(5, 4, 3, 2).forEach { v ->
                            val na = GradeMath.avg(list + Grade(v, weight)) ?: v.toDouble()
                            Text(
                                "$v → ${GradeMath.text(na)} (${GradeMath.rounded(na, strict)})",
                                Modifier.weight(1f), fontSize = 12.sp
                            )
                        }
                    }
                }
            }

            GlassCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("Строгое округление", fontWeight = FontWeight.SemiBold)
                        Text("Четвертная округляется вверх от 0,6, а не от 0,5. Проверь правило своей школы.",
                            fontSize = 12.sp, color = Color.White.copy(alpha = 0.7f))
                    }
                    Switch(checked = strict, onCheckedChange = { strict = it; store.gradeStrict = it })
                }
            }


            // ── Посещаемость ──
            val attendance = remember(attendanceVersion) {
                store.attendanceRecords()
            }
            val dayLessons = lessons
                .filter { it.day == attendanceDate.dayOfWeek.value }
                .sortedBy { it.startMin }
            val dateKey = attendanceDate.toString()
            val dayRecords = attendance.filter { it.date == dateKey }
            val markedCount = attendance.size
            val presentCount = attendance.count { it.present }
            val percent = if (markedCount > 0) presentCount * 100 / markedCount else 0

            GlassCard {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Посещаемость", fontSize = 20.sp, fontWeight = FontWeight.Bold)

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        TextButton(onClick = { attendanceDate = attendanceDate.minusDays(1) }) {
                            Text("←")
                        }
                        Text(
                            "%02d.%02d.%04d".format(
                                attendanceDate.dayOfMonth,
                                attendanceDate.monthValue,
                                attendanceDate.year
                            ),
                            fontWeight = FontWeight.SemiBold
                        )
                        TextButton(onClick = { attendanceDate = attendanceDate.plusDays(1) }) {
                            Text("→")
                        }
                    }

                    if (dayLessons.isEmpty()) {
                        Text("На этот день уроков в расписании нет.")
                    } else {
                        dayLessons.forEach { lesson ->
                            val record = dayRecords.firstOrNull {
                                it.lessonId == lesson.id
                            }

                            Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                                Text(
                                    "${lesson.subject} · ${fmt(lesson.startMin)}",
                                    fontWeight = FontWeight.SemiBold
                                )
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    OutlinedButton(
                                        onClick = {
                                            store.setAttendance(dateKey, lesson, true)
                                            attendanceVersion++
                                        },
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Text(if (record?.present == true) "✓ Был" else "Был")
                                    }
                                    OutlinedButton(
                                        onClick = {
                                            store.setAttendance(dateKey, lesson, false)
                                            attendanceVersion++
                                        },
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Text(if (record?.present == false) "✓ Пропуск" else "Пропуск")
                                    }
                                    TextButton(
                                        onClick = {
                                            store.setAttendance(dateKey, lesson, null)
                                            attendanceVersion++
                                        },
                                        enabled = record != null
                                    ) {
                                        Text("Сброс")
                                    }
                                }
                            }
                        }
                    }

                    Text(
                        "Всего отмечено: $markedCount · Был: $presentCount · Пропусков: ${markedCount - presentCount}"
                    )
                    Text(
                        "Посещаемость: ${if (markedCount > 0) "$percent%" else "пока нет данных"}",
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }

            val avgs = all.mapNotNull { (_, l) -> GradeMath.avg(l) }
            if (avgs.isNotEmpty()) {
                Text("Средний балл по всем предметам: ${GradeMath.text(avgs.average())}",
                    color = Color.White.copy(alpha = 0.8f))
            }
        }
        Spacer(Modifier.padding(bottom = 80.dp))
    }
}

// ───────────────────────── Помощник ─────────────────────────

private val SUGGEST = listOf(
    "Что сейчас?", "Что дальше?", "Что завтра?",
    "Сколько до конца урока?", "Когда физкультура?", "Когда перемена?"
)

@Composable
private fun Bubble(isUser: Boolean, text: String) {
    Box(Modifier.fillMaxWidth(), contentAlignment = if (isUser) Alignment.CenterEnd else Alignment.CenterStart) {
        Box(
            Modifier.widthIn(max = 300.dp)
                .clip(RoundedCornerShape(18.dp))
                .background(
                    if (isUser) MaterialTheme.colorScheme.primary.copy(alpha = 0.85f)
                    else Color.White.copy(alpha = 0.12f)
                )
                .padding(12.dp)
        ) {
            Text(text, color = if (isUser) MaterialTheme.colorScheme.onPrimary else Color.White)
        }
    }
}

@Composable
fun HelperScreen(lessons: List<Lesson>, onClose: () -> Unit) {
    val ctx = LocalContext.current
    val msgs = remember { mutableStateListOf<Pair<Boolean, String>>() }
    var input by remember { mutableStateOf("") }
    val listState = rememberLazyListState()

    fun ask(text: String) {
        val t = text.trim()
        if (t.isEmpty()) return
        msgs.add(Pair(true, t))
        msgs.add(Pair(false, Helper.answer(t, lessons, LocalDateTime.now())))
        input = ""
    }

    fun askAi() {
        val q = input.trim().ifEmpty { "(напиши свой вопрос здесь)" }
        val text = ScheduleText.build(lessons) + "\n\nВопрос: " + q
        val cm = ctx.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        cm.setPrimaryClip(ClipData.newPlainText("Расписание", text))
        Toast.makeText(ctx, "Скопировано. Вставь сообщение в чат", Toast.LENGTH_LONG).show()
        try {
            ctx.startActivity(
                Intent(Intent.ACTION_VIEW, Uri.parse("https://chat.deepseek.com"))
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            )
        } catch (e: Exception) {
            Toast.makeText(ctx, "Не удалось открыть браузер", Toast.LENGTH_LONG).show()
        }
    }

    fun openNerd() {
        val q = input.trim()
        if (q.isNotEmpty()) {
            val cm = ctx.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
            cm.setPrimaryClip(ClipData.newPlainText("Вопрос", q))
            Toast.makeText(ctx, "Вопрос скопирован. Вставь его в Nerd AI", Toast.LENGTH_LONG).show()
        }
        try {
            val launch = ctx.packageManager.getLaunchIntentForPackage("com.codeway.homework")
            if (launch != null) {
                ctx.startActivity(launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            } else {
                ctx.startActivity(
                    Intent(
                        Intent.ACTION_VIEW,
                        Uri.parse("https://play.google.com/store/apps/details?id=com.codeway.homework")
                    ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                )
            }
        } catch (e: Exception) {
            Toast.makeText(ctx, "Не удалось открыть Nerd AI", Toast.LENGTH_LONG).show()
        }
    }

    LaunchedEffect(msgs.size) {
        if (msgs.isNotEmpty()) listState.animateScrollToItem(msgs.size - 1)
    }

    Column(Modifier.fillMaxSize()) {
        Row(
            Modifier.fillMaxWidth().padding(start = 16.dp, end = 8.dp, top = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("Помощник", fontSize = 26.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
            TextButton(onClick = onClose) { Text("Закрыть") }
        }
        LazyColumn(
            modifier = Modifier.weight(1f).fillMaxWidth(),
            state = listState,
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            if (msgs.isEmpty()) item { GlassCard { Text(Helper.HELP) } }
            items(msgs.size) { i ->
                val m = msgs[i]
                Bubble(m.first, m.second)
            }
        }
        LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            items(SUGGEST) { s ->
                SuggestionChip(onClick = { ask(s) }, label = { Text(s) })
            }
        }
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            OutlinedTextField(
                value = input,
                onValueChange = { input = it },
                modifier = Modifier.weight(1f),
                placeholder = { Text("Спроси про расписание") },
                singleLine = true
            )
            Spacer(Modifier.width(8.dp))
            Button(onClick = { ask(input) }) { Text("Ок") }
        }
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OutlinedButton(onClick = { askAi() }, modifier = Modifier.weight(1f)) { Text("ИИ: DeepSeek") }
            OutlinedButton(onClick = { openNerd() }, modifier = Modifier.weight(1f)) { Text("ИИ: Nerd AI") }
        }
        Text(
            "DeepSeek: копирует расписание и вопрос и открывает чат. " +
                "Nerd AI: копирует вопрос и открывает приложение (нужно установить отдельно). " +
                "Вставь сообщение и отправь. Не пиши личное: это сторонние сервисы.",
            fontSize = 11.sp,
            color = Color.White.copy(alpha = 0.6f),
            modifier = Modifier.padding(start = 16.dp, top = 4.dp, end = 16.dp, bottom = 8.dp)
        )
    }
}
