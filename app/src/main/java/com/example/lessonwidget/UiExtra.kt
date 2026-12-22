package com.example.lessonwidget

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.Typeface
import android.net.Uri
import android.provider.Settings
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.LinearProgressIndicator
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
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.app.NotificationManagerCompat
import java.text.SimpleDateFormat
import java.time.LocalDateTime
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.delay

private fun fives(n: Int): String = when {
    n % 100 in 11..14 -> "пятёрок"
    n % 10 == 1 -> "пятёрка"
    n % 10 in 2..4 -> "пятёрки"
    else -> "пятёрок"
}

// ───────────────────────── Оценки ─────────────────────────

private fun isToday(t: Long): Boolean {
    val f = SimpleDateFormat("yyyyMMdd", Locale.US)
    return f.format(Date(t)) == f.format(Date())
}

private fun gradeText(g: Grade): String = if (g.weight > 1) "${g.value}×${g.weight}" else "${g.value}"

@Composable
private fun GradeChip(g: Grade, onClick: (() -> Unit)? = null) {
    Box(
        Modifier.clip(RoundedCornerShape(10.dp))
            .background(Color.White.copy(alpha = 0.16f))
            .then(if (onClick != null) Modifier.clickable { onClick() } else Modifier)
            .padding(horizontal = 12.dp, vertical = 8.dp)
    ) { Text(gradeText(g), fontWeight = FontWeight.Bold, fontSize = 16.sp) }
}

/** Только сегодняшние оценки из уведомлений, чтобы не засорять экран. */
@Composable
private fun GradesInbox(listening: Boolean, today: List<GradeLogEntry>, onOpenSettings: () -> Unit) {
    GlassCard {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Сегодня из «Моей школы»", fontWeight = FontWeight.SemiBold)
            if (listening) {
                Text("Чтение уведомлений включено ✓", fontSize = 13.sp, color = Color.White.copy(alpha = 0.8f))
                if (today.isEmpty()) {
                    Text("Новых оценок сегодня нет. Они появятся здесь сами, когда придёт «Новая оценка».",
                        fontSize = 12.sp, color = Color.White.copy(alpha = 0.7f))
                }
            } else {
                Text(
                    "Включи доступ к уведомлениям, и новые оценки будут появляться здесь сами вместе с предметом. " +
                        "Приложение разбирает только уведомления «Новая оценка», остальные сразу игнорирует.",
                    fontSize = 12.sp, color = Color.White.copy(alpha = 0.75f)
                )
                if (NotifWatch.granted(LocalContext.current)) {
                    Text(
                        "Доступ выдан, но система отключила службу. Выключи доступ и включи снова " +
                            "или перезапусти телефон.",
                        fontSize = 12.sp, color = Color(0xFFFFB74D)
                    )
                }
                Button(onClick = onOpenSettings) { Text("Включить чтение уведомлений") }
                Text(
                    "Если на Android 13 и новее переключатель недоступен: Настройки → Приложения → Lesson Widget → " +
                        "⋮ → «Разрешить ограниченные настройки», потом включи доступ снова.",
                    fontSize = 11.sp, color = Color.White.copy(alpha = 0.6f)
                )
            }
            today.forEach {
                val t = SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(it.time))
                Text("${it.value} · ${it.subject} · $t", fontWeight = FontWeight.Medium)
            }
        }
    }
}

@Composable
fun GradesScreen(store: ScheduleStore, lessons: List<Lesson>) {
    val ctx = LocalContext.current
    var version by remember { mutableIntStateOf(0) }
    var open by remember { mutableStateOf<String?>(null) } // null = «Сегодня»
    var showAch by remember { mutableStateOf(false) }
    var showChart by remember { mutableStateOf(false) }
    var strict by remember { mutableStateOf(store.gradeStrict) }
    val all = remember(version) { store.grades() }
    val log = remember(version) { store.gradeLog() }
    var listening by remember { mutableStateOf(false) }

    // следим за доступом к уведомлениям и за новыми оценками, пока экран открыт
    LaunchedEffect(Unit) {
        var last = store.gradeLogCount()
        while (true) {
            listening = NotifWatch.granted(ctx) && NotifWatch.connected
            val now = store.gradeLogCount()
            if (now != last) {
                last = now
                version += 1
            }
            delay(1500)
        }
    }

    val order = remember(lessons) { lessons.map { it.subject }.distinct() }
    val withGrades = all.filter { it.value.isNotEmpty() }.keys
    val subjects = order + withGrades.filter { it !in order }
    val sel = open?.takeIf { it in subjects }

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text("Оценки", fontSize = 26.sp, fontWeight = FontWeight.Bold)

        // сверху уроки: нажми на урок, чтобы увидеть оценки по нему
        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            item {
                FilterChip(
                    selected = !showAch && !showChart && sel == null,
                    onClick = { showAch = false; showChart = false; open = null },
                    label = { Text("Сегодня") }
                )
            }
            item {
                FilterChip(
                    selected = showAch,
                    onClick = { showAch = true; showChart = false },
                    label = { Text("🏆 Достижения") }
                )
            }
            item {
                FilterChip(
                    selected = showChart,
                    onClick = { showChart = true; showAch = false },
                    label = { Text("📈 График") }
                )
            }
            items(subjects) { s ->
                FilterChip(
                    selected = !showAch && !showChart && s == sel,
                    onClick = { showAch = false; showChart = false; open = s },
                    label = { Text(store.emojiFor(s) + " " + s) }
                )
            }
        }

        if (showAch) {
            AchievementsView(all, Visits(store.visitDays(), store.visitBest()))
        } else if (showChart) {
            GradesChartView(store, all, subjects)
        } else if (sel == null) {
            GradesInbox(listening, log.filter { isToday(it.time) }) {
                try {
                    ctx.startActivity(
                        Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    )
                } catch (e: Exception) {
                    Toast.makeText(ctx, "Не удалось открыть настройки", Toast.LENGTH_LONG).show()
                }
            }
            val avgs = subjects.mapNotNull { s -> all[s]?.let { GradeMath.avg(it) } }
            if (avgs.isNotEmpty()) {
                Text("Средний балл по предметам: ${GradeMath.text(avgs.average())}",
                    color = Color.White.copy(alpha = 0.85f))
            } else {
                Text(
                    "Оценок пока нет. Они появятся из уведомлений «Моей школы» или после импорта файла " +
                        "(Настройки → Импорт).",
                    color = Color.White.copy(alpha = 0.7f)
                )
            }
        } else {
            SubjectGrades(
                store = store,
                subject = sel,
                list = all[sel] ?: emptyList(),
                strict = strict,
                onStrict = { strict = it; store.gradeStrict = it },
                onChanged = { version += 1 }
            )
        }
        Spacer(Modifier.padding(bottom = 80.dp))
    }
}

private fun gradesWord(n: Int): String = when {
    n % 100 in 11..14 -> "оценок"
    n % 10 == 1 -> "оценка"
    n % 10 in 2..4 -> "оценки"
    else -> "оценок"
}

@Composable
private fun BadgeCard(a: Achievement, modifier: Modifier) {
    GlassCard(modifier) {
        Column(Modifier.alpha(if (a.unlocked) 1f else 0.45f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(a.emoji, fontSize = 28.sp)
            Text(a.title, fontWeight = FontWeight.Bold, fontSize = 14.sp)
            Text(a.hint, fontSize = 11.sp, color = Color.White.copy(alpha = 0.75f))
            Text(
                if (a.unlocked) "✓ получено · +${a.xp} XP" else "${a.progress} · +${a.xp} XP",
                fontSize = 11.sp, color = Color.White.copy(alpha = 0.85f)
            )
        }
    }
}

/** Уровень и опыт, итоги недели, серии пятёрок и значки. */
@Composable
private fun AchievementsView(all: Map<String, List<Grade>>, visits: Visits) {
    val now = System.currentTimeMillis()
    val week = remember(all) { Achievements.week(all, now) }
    val badges = remember(all, visits) { Achievements.compute(all, visits, now) }
    val streaks = remember(all) {
        all.filter { it.value.isNotEmpty() }.map { (s, l) ->
            val st = Achievements.streaks(l)
            Triple(s, st.first, st.second)
        }
    }
    val gradesXp = remember(all) { Achievements.gradeXp(all) }
    val badgesXp = badges.filter { it.unlocked }.sumOf { it.xp }
    val visitXp = Achievements.visitXp(visits)
    val lv = Achievements.levelOf(gradesXp + badgesXp + visitXp)

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        GlassCard {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        Modifier.size(56.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primary),
                        contentAlignment = Alignment.Center
                    ) {
                        Text("${lv.level}", fontSize = 26.sp, fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onPrimary)
                    }
                    Spacer(Modifier.width(12.dp))
                    Column {
                        Text(lv.title, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                        Text("Уровень ${lv.level} · ${lv.total} XP", color = Color.White.copy(alpha = 0.8f))
                    }
                }
                LinearProgressIndicator(
                    progress = { lv.into.toFloat() / lv.need },
                    modifier = Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(4.dp))
                )
                Text("До следующего уровня: ${lv.need - lv.into} XP", fontSize = 12.sp,
                    color = Color.White.copy(alpha = 0.8f))
                Text(
                    "Оценки +$gradesXp · Значки +$badgesXp · Дни в приложении +$visitXp (заходов: ${visits.days}, " +
                        "лучшая серия: ${visits.best})",
                    fontSize = 11.sp, color = Color.White.copy(alpha = 0.6f)
                )
            }
        }

        GlassCard {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text("Итоги недели", fontWeight = FontWeight.SemiBold)
                if (week.count == 0) {
                    Text("За последние 7 дней новых оценок из «Моей школы» ещё не было.",
                        fontSize = 13.sp, color = Color.White.copy(alpha = 0.75f))
                } else {
                    Text("${week.count} ${gradesWord(week.count)}", fontSize = 26.sp, fontWeight = FontWeight.Bold)
                    week.avg?.let { Text("Средний балл: ${GradeMath.text(it)}") }
                    Text("Пятёрок: ${week.fives}")
                    val bs = week.bestSubject
                    val ba = week.bestAvg
                    if (bs != null && ba != null) Text("Лучший предмет: $bs (${GradeMath.text(ba)})")
                }
                week.cleanDays?.let { Text("Дней без троек и двоек: $it") }
                Text(
                    "Учитываются оценки, которые пришли в приложение. У загруженных из файла даты нет.",
                    fontSize = 11.sp, color = Color.White.copy(alpha = 0.6f)
                )
            }
        }

        GlassCard {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text("Серии пятёрок", fontWeight = FontWeight.SemiBold)
                val best = streaks.maxByOrNull { it.second }
                val cur = streaks.maxByOrNull { it.third }
                if (best == null || best.second == 0) {
                    Text("Пока нет серий.", color = Color.White.copy(alpha = 0.75f))
                } else {
                    Text("Лучшая серия: ${best.second} подряд (${best.first})")
                    if (cur != null && cur.third > 0) Text("Сейчас идёт: ${cur.third} подряд (${cur.first})")
                }
            }
        }

        val got = badges.count { it.unlocked }
        Text("Значки: $got из ${badges.size}", fontWeight = FontWeight.SemiBold)
        (badges.filter { it.unlocked } + badges.filter { !it.unlocked }).chunked(2).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                row.forEach { BadgeCard(it, Modifier.weight(1f)) }
                if (row.size == 1) Spacer(Modifier.weight(1f))
            }
        }
    }
}

/** Страница предмета: оценки, средний балл и сколько нужно до следующей оценки. */
@Composable
private fun SubjectGrades(
    store: ScheduleStore,
    subject: String,
    list: List<Grade>,
    strict: Boolean,
    onStrict: (Boolean) -> Unit,
    onChanged: () -> Unit
) {
    var editing by remember { mutableStateOf<Int?>(null) }
    val avg = GradeMath.avg(list)
    val cur = avg?.let { GradeMath.rounded(it, strict) }

    Column(
        Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text(store.emojiFor(subject) + "  " + subject, fontSize = 22.sp, fontWeight = FontWeight.Bold)

        GlassCard {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                if (avg == null) {
                    Text("Оценок по предмету пока нет")
                } else {
                    Text("Средний балл: ${GradeMath.text(avg)}", fontSize = 22.sp, fontWeight = FontWeight.Bold)
                    Text("Вероятная оценка за триместр: $cur", color = Color.White.copy(alpha = 0.85f))
                    Text("Правила округления в школе могут отличаться.", fontSize = 11.sp,
                        color = Color.White.copy(alpha = 0.6f))
                }
            }
        }

        if (list.isNotEmpty()) {
            GlassCard {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Оценки", fontWeight = FontWeight.SemiBold)
                    list.withIndex().chunked(5).forEach { row ->
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            row.forEach { (i, g) -> GradeChip(g) { editing = i } }
                        }
                    }
                    Text("Нажми на оценку, чтобы изменить вес или удалить.", fontSize = 11.sp,
                        color = Color.White.copy(alpha = 0.6f))
                }
            }
        }

        GlassCard {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("Что нужно для оценки", fontWeight = FontWeight.SemiBold)
                listOf(5, 4).forEach { t ->
                    if (cur != null && cur >= t) {
                        Text("На $t: уже хватает ✓")
                    } else {
                        val n = GradeMath.need(list, t, strict)
                        Text("До $t: нужно $n ${fives(n)}")
                    }
                }
            }
        }

        GlassCard {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Строгое округление", fontWeight = FontWeight.SemiBold)
                    Text("Округлять вверх от 0,6, а не от 0,5. Проверь правило своей школы.",
                        fontSize = 12.sp, color = Color.White.copy(alpha = 0.7f))
                }
                Switch(checked = strict, onCheckedChange = onStrict)
            }
        }
    }

    val idx = editing
    if (idx != null && idx in list.indices) {
        val g = list[idx]
        AlertDialog(
            onDismissRequest = { editing = null },
            title = { Text("Оценка ${g.value}") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Вес оценки (в уведомлении он не указан, поэтому по умолчанию 1):", fontSize = 13.sp)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(1, 2, 3).forEach { w ->
                            FilterChip(
                                selected = g.weight == w,
                                onClick = {
                                    store.setGradeWeight(subject, idx, w)
                                    onChanged()
                                    editing = null
                                },
                                label = { Text("×$w") }
                            )
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    store.removeGrade(subject, idx)
                    onChanged()
                    editing = null
                }) { Text("Удалить", color = Color(0xFFFF6B6B)) }
            },
            dismissButton = { TextButton(onClick = { editing = null }) { Text("Закрыть") } }
        )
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
    var withSchedule by remember { mutableStateOf(true) }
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
        // сначала вопрос, потом (по желанию) расписание для справки
        val text = if (withSchedule)
            q + "\n\nДля справки, моё расписание:\n" + ScheduleText.build(lessons).substringAfter("\n")
        else q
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
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("Добавлять расписание к вопросу для DeepSeek", Modifier.weight(1f), fontSize = 13.sp)
            Switch(checked = withSchedule, onCheckedChange = { withSchedule = it })
        }
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OutlinedButton(onClick = { askAi() }, modifier = Modifier.weight(1f)) { Text("ИИ: DeepSeek") }
            OutlinedButton(onClick = { openNerd() }, modifier = Modifier.weight(1f)) { Text("ИИ: Nerd AI") }
        }
        Text(
            "DeepSeek: копирует вопрос (и расписание, если включено) и открывает чат. " +
                "Nerd AI: копирует вопрос и открывает приложение (нужно установить отдельно). " +
                "Вставь сообщение и отправь. Не пиши личное: это сторонние сервисы.",
            fontSize = 11.sp,
            color = Color.White.copy(alpha = 0.6f),
            modifier = Modifier.padding(start = 16.dp, top = 4.dp, end = 16.dp, bottom = 8.dp)
        )
    }
}

// ───────────────────────── Приветствие при запуске ─────────────────────────

/**
 * Приветствие на плашке из жидкого стекла. За ней приложение размыто.
 * Слово «пишется» слева направо. Нажми, чтобы пропустить.
 */
@Composable
fun GreetingOverlay(
    top: Color,
    bottom: Color,
    modifier: Modifier = Modifier,
    onFade: () -> Unit = {},
    onDone: () -> Unit
) {
    val ctx = LocalContext.current
    // рукописный шрифт подкладывается при сборке; если его нет, используется курсив
    val family = remember {
        try {
            FontFamily(Typeface.createFromAsset(ctx.assets, "fonts/hello.ttf"))
        } catch (e: Exception) {
            null
        }
    }
    val reveal = remember { Animatable(0f) }
    val fade = remember { Animatable(1f) }
    val done by rememberUpdatedState(onDone)
    val fading by rememberUpdatedState(onFade)
    val g = LocalGlass.current

    LaunchedEffect(Unit) {
        reveal.animateTo(1f, tween(1300, easing = LinearOutSlowInEasing))
        delay(700)
        fading()
        fade.animateTo(0f, tween(500))
        done()
    }

    Box(
        modifier.fillMaxSize()
            .graphicsLayer { alpha = fade.value }
            .background(Brush.verticalGradient(listOf(top.copy(alpha = 0.38f), bottom.copy(alpha = 0.38f))))
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { done() },
        contentAlignment = Alignment.Center
    ) {
        Box(
            Modifier
                .padding(20.dp)
                .glass(RoundedCornerShape(40.dp), GlassStyle(true, 0.34f, g.tint, g.base))
                .padding(horizontal = 24.dp, vertical = 30.dp)
        ) {
            Text(
                "Здравствуйте",
                maxLines = 1,
                softWrap = false,
                style = TextStyle(
                    brush = Brush.linearGradient(
                        listOf(Color(0xFFFFB347), Color(0xFFFF6B6B), Color(0xFFB57BFF), Color(0xFF4FC3F7))
                    ),
                    fontSize = 38.sp,
                    fontFamily = family ?: FontFamily.Serif,
                    fontStyle = if (family == null) FontStyle.Italic else FontStyle.Normal
                ),
                modifier = Modifier.drawWithContent {
                    clipRect(right = size.width * reveal.value) { this@drawWithContent.drawContent() }
                }
            )
        }
    }
}
