package com.example.lessonwidget

import android.appwidget.AppWidgetManager
import android.content.ComponentName
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.height
import androidx.compose.material3.FilterChip
import androidx.compose.material3.TextButton
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.key

import android.graphics.Bitmap
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.time.LocalDate
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.time.LocalDateTime
import java.time.LocalTime

@Composable
fun ColorGrid(selected: Int?, size: Dp = 40.dp, gap: Dp = 10.dp, onPick: (Int) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(gap)) {
        PRESETS.chunked(6).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(gap)) {
                row.forEach { p ->
                    val c = p.toInt()
                    Box(
                        Modifier.size(size).clip(CircleShape).background(Color(c))
                            .then(if (selected == c) Modifier.border(3.dp, Color.White, CircleShape) else Modifier)
                            .clickable { onPick(c) }
                    )
                }
            }
        }
    }
}

@Composable
fun EmojiGrid(selected: String?, onPick: (String) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Emojis.PICK.chunked(6).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                row.forEach { e ->
                    Box(
                        Modifier.size(32.dp).clip(RoundedCornerShape(8.dp))
                            .background(if (e == selected) Color.White.copy(alpha = 0.25f) else Color.Transparent)
                            .clickable { onPick(e) },
                        contentAlignment = Alignment.Center
                    ) { Text(e, fontSize = 18.sp) }
                }
            }
        }
    }
}

@Composable
private fun SwitchRow(title: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(title, Modifier.weight(1f))
        Switch(checked = checked, onCheckedChange = onChange)
    }
}

/** Вкладка «Виджет»: сверху выбор, для какого виджета меняем настройки. */
@Composable
fun WidgetScreen(store: ScheduleStore, lessons: List<Lesson>, accent: Int) {
    val ctx = LocalContext.current
    val ids = remember {
        AppWidgetManager.getInstance(ctx)
            .getAppWidgetIds(ComponentName(ctx, LessonWidgetProvider::class.java)).sorted()
    }
    var scope by remember { mutableIntStateOf(0) }
    var reset by remember { mutableIntStateOf(0) }
    store.widgetScope = scope
    DisposableEffect(Unit) { onDispose { store.widgetScope = 0 } }

    Column(Modifier.fillMaxSize()) {
        if (ids.size > 1) {
            Row(
                Modifier.fillMaxWidth().horizontalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                FilterChip(selected = scope == 0, onClick = { scope = 0 }, label = { Text("Все виджеты") })
                ids.forEachIndexed { i, id ->
                    FilterChip(selected = scope == id, onClick = { scope = id }, label = { Text("Виджет ${i + 1}") })
                }
                if (scope != 0) {
                    TextButton(onClick = {
                        store.clearWidgetOverrides(scope)
                        reset += 1
                        LessonWidgetProvider.refreshAll(ctx)
                    }) { Text("Как у всех") }
                }
            }
        }
        Box(Modifier.weight(1f)) {
            key(scope, reset) { WidgetBody(store, lessons, accent) }
        }
    }
}

@Composable
private fun WidgetBody(store: ScheduleStore, lessons: List<Lesson>, accent: Int) {
    val ctx = LocalContext.current
    var perSubject by remember { mutableStateOf(store.perSubject) }
    var colors by remember { mutableStateOf(store.subjectColors()) }
    var emojis by remember { mutableStateOf(store.subjectEmojis()) }
    var glass by remember { mutableFloatStateOf(store.glass / 100f) }
    var style by remember { mutableIntStateOf(store.wStyle) }
    var layout by remember { mutableIntStateOf(store.wLayout) }
    var corner by remember { mutableFloatStateOf(store.wCorner.toFloat()) }
    var textScale by remember { mutableFloatStateOf(store.wTextScale / 100f) }
    var nextPos by remember { mutableIntStateOf(store.wNextPos) }
    var showRoom by remember { mutableStateOf(store.wShowRoom) }
    var showCountdown by remember { mutableStateOf(store.wShowCountdown) }
    var showNext by remember { mutableStateOf(store.wShowNext) }
    var showEmoji by remember { mutableStateOf(store.wShowEmoji) }
    var showFlakes by remember { mutableStateOf(store.wShowFlakes) }
    var showProgress by remember { mutableStateOf(store.wShowProgress) }
    var showMascot by remember { mutableStateOf(store.wShowMascot) }
    var photoVersion by remember { mutableIntStateOf(0) }
    var editing by remember { mutableStateOf<String?>(null) }
    val hasPhoto = remember(photoVersion) { store.hasPhoto() }
    val subjects = remember(lessons) { (lessons.map { it.subject } + store.loadClubs().map { it.name }).distinct() }
    val baseHue = hsvOf(accent).first

    fun refresh() = LessonWidgetProvider.refreshAll(ctx)
    fun emojiOf(s: String): String = emojis[s] ?: Emojis.auto(s)

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) {
            if (store.savePhoto(uri)) {
                store.wStyle = WidgetBg.PHOTO
                style = WidgetBg.PHOTO
                photoVersion += 1
                refresh()
            } else {
                Toast.makeText(ctx, "Не удалось открыть фото", Toast.LENGTH_LONG).show()
            }
        }
    }

    // что сейчас показал бы виджет
    val now = LocalTime.now()
    val data = ScheduleLogic.widgetData(lessons, LocalDate.now().dayOfWeek.value, now.hour * 60 + now.minute)
    val big = data.big
    val pColor = if (perSubject && big != null) colors[big.subject] ?: accent else accent
    val effStyle = if (style == WidgetBg.PHOTO && !hasPhoto) WidgetBg.GLASS else style
    val textInt = WidgetBg.textColor(effStyle, pColor)
    val tc = Color(textInt)
    val lc = Color(WidgetBg.labelColor(effStyle, pColor, textInt))
    // картинка фона рисуется в фоне и с небольшой задержкой, чтобы ползунки не тормозили
    var bmp by remember { mutableStateOf<Bitmap?>(null) }
    LaunchedEffect(style, corner, glass, pColor, photoVersion) {
        delay(50)
        bmp = withContext(Dispatchers.Default) { WidgetBg.render(ctx, store, pColor, 300, 140) }
    }

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text("Твой виджет", fontSize = 26.sp, fontWeight = FontWeight.Bold)

        // предварительный просмотр
        Box(Modifier.fillMaxWidth().aspectRatio(300f / 140f)) {
            bmp?.let {
                Image(
                    bitmap = it.asImageBitmap(),
                    contentDescription = null,
                    contentScale = ContentScale.FillBounds,
                    modifier = Modifier.fillMaxSize()
                )
            }
            if (layout == 0) {
                val cc = Cards.build(store, lessons, LocalDateTime.now())
                Row(Modifier.fillMaxSize().padding(10.dp)) {
                    Column(
                        Modifier.weight(1.62f).padding(start = 6.dp, end = 8.dp),
                        verticalArrangement = Arrangement.Center
                    ) {
                        Text(cc.label, color = lc, fontSize = (11 * textScale).sp,
                            fontWeight = FontWeight.Bold, maxLines = 1)
                        Text(cc.date, color = tc.copy(alpha = 0.7f), fontSize = (10 * textScale).sp, maxLines = 1)
                        Row(Modifier.padding(top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                            if (showEmoji) {
                                Box(
                                    Modifier.size(34.dp).clip(RoundedCornerShape(10.dp))
                                        .background(tc.copy(alpha = 0.18f)),
                                    contentAlignment = Alignment.Center
                                ) { Text(cc.emoji, fontSize = 18.sp) }
                                Spacer(Modifier.width(8.dp))
                            }
                            Column {
                                Text(cc.subject, color = tc, fontSize = (14 * textScale).sp,
                                    fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(cc.sub, color = tc.copy(alpha = 0.7f), fontSize = (10 * textScale).sp, maxLines = 1)
                            }
                        }
                        Text(cc.time, color = tc, fontSize = (20 * textScale).sp,
                            fontWeight = FontWeight.Bold, maxLines = 1)
                        if (showProgress) {
                            currentProgress(lessons, LocalDateTime.now())?.let { pr ->
                                Box(
                                    Modifier.padding(top = 3.dp).fillMaxWidth().height(4.dp)
                                        .clip(RoundedCornerShape(2.dp))
                                        .background(tc.copy(alpha = 0.25f))
                                ) {
                                    Box(Modifier.fillMaxWidth(pr).fillMaxHeight().background(lc))
                                }
                            }
                        }
                        if (cc.pill.isNotEmpty()) {
                            Box(
                                Modifier.padding(top = 4.dp)
                                    .border(1.dp, lc, RoundedCornerShape(14.dp))
                                    .padding(horizontal = 10.dp, vertical = 2.dp)
                            ) {
                                Text(cc.pill, color = lc, fontSize = (10 * textScale).sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                    if (nextPos != 2) {
                        Box(
                            Modifier.weight(1f).fillMaxHeight()
                                .clip(RoundedCornerShape(16.dp))
                                .background(tc.copy(alpha = 0.16f))
                                .padding(10.dp)
                        ) {
                            Column(verticalArrangement = Arrangement.Center, modifier = Modifier.fillMaxHeight()) {
                                Text("● СЕЙЧАС", color = lc, fontSize = (9 * textScale).sp,
                                    fontWeight = FontWeight.Bold, maxLines = 1)
                                Text(cc.nowSubject, color = tc, fontSize = (12 * textScale).sp,
                                    fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(cc.nowSub, color = tc.copy(alpha = 0.7f), fontSize = (9 * textScale).sp, maxLines = 1)
                                val f = cc.following.firstOrNull()
                                if (f != null) {
                                    Spacer(Modifier.height(4.dp))
                                    Box(Modifier.fillMaxWidth().height(1.dp).background(tc.copy(alpha = 0.3f)))
                                    Spacer(Modifier.height(4.dp))
                                    Text("ДАЛЬШЕ", color = lc, fontSize = (10 * textScale).sp,
                                        fontWeight = FontWeight.Bold, maxLines = 1)
                                    Text(f.first, color = tc, fontSize = (12 * textScale).sp,
                                        fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text(f.second, color = tc.copy(alpha = 0.7f), fontSize = (9 * textScale).sp, maxLines = 1)
                                }
                            }
                        }
                    }
                }
            } else Row(Modifier.fillMaxSize().padding(14.dp)) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.Center) {
                    Text(
                        if (data.cur != null) "СЕЙЧАС" else "СЛЕДУЮЩИЙ УРОК",
                        color = lc, fontSize = (11 * textScale).sp, fontWeight = FontWeight.Bold, maxLines = 1
                    )
                    Text(
                        (if (showEmoji && big != null) emojiOf(big.subject) + " " else "") +
                            (big?.subject ?: "Математика"),
                        color = tc, fontSize = (22 * textScale).sp, fontWeight = FontWeight.Bold,
                        maxLines = 1, overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        big?.let { if (showRoom) lessonTime(it) else "${fmt(it.startMin)} — ${fmt(it.endMin)}" }
                            ?: "08:00 — 08:40 · каб. 307",
                        color = tc, fontSize = (15 * textScale).sp, maxLines = 1
                    )
                    if (showNext && data.nextLine != null) {
                        val nl = data.nextLine
                        Text(
                            "Дальше: " + (if (showEmoji) emojiOf(nl.subject) + " " else "") +
                                nl.subject + " · " + fmt(nl.startMin),
                            color = tc, fontSize = (12 * textScale).sp, maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                if (nextPos == 0 && data.list.isNotEmpty()) {
                    Column(Modifier.weight(0.8f), verticalArrangement = Arrangement.Center) {
                        Text("ДАЛЬШЕ", color = lc, fontSize = (10 * textScale).sp,
                            fontWeight = FontWeight.Bold, maxLines = 1)
                        data.list.take(3).forEach {
                            Text(
                                fmt(it.startMin) + "  " + (if (showEmoji) emojiOf(it.subject) + " " else "") + it.subject,
                                color = tc, fontSize = (12 * textScale).sp, maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }
        Text("Растяни виджет на рабочем столе — он подстроится под размер.",
            fontSize = 12.sp, color = Color.White.copy(alpha = 0.7f))

        // вид виджета
        GlassCard {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Вид виджета", fontWeight = FontWeight.SemiBold)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("Карточки", "Классика").forEachIndexed { i, name ->
                        FilterChip(
                            selected = layout == i,
                            onClick = { layout = i; store.wLayout = i; refresh() },
                            label = { Text(name) }
                        )
                    }
                }
                Text("«Карточки» — как в школьном приложении: слева крупный урок, справа панель «Сейчас» и «Дальше».",
                    fontSize = 12.sp, color = Color.White.copy(alpha = 0.7f))
            }
        }

        // стиль фона
        GlassCard {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Фон виджета", fontWeight = FontWeight.SemiBold)
                WidgetBg.NAMES.withIndex().chunked(3).forEach { row ->
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        row.forEach { (i, name) ->
                            FilterChip(
                                selected = style == i,
                                onClick = {
                                    if (i == WidgetBg.PHOTO && !hasPhoto) {
                                        picker.launch("image/*")
                                    } else {
                                        style = i
                                        store.wStyle = i
                                        refresh()
                                    }
                                },
                                label = { Text(name) }
                            )
                        }
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = { picker.launch("image/*") }) { Text("Своё фото") }
                    if (hasPhoto) {
                        OutlinedButton(onClick = {
                            store.clearPhoto()
                            if (style == WidgetBg.PHOTO) {
                                style = WidgetBg.GLASS
                                store.wStyle = WidgetBg.GLASS
                            }
                            photoVersion += 1
                            refresh()
                        }) { Text("Убрать фото") }
                    }
                }
                Text("Закругление: ${corner.toInt()} dp")
                Slider(
                    value = corner,
                    onValueChange = { corner = it; store.wCorner = it.toInt() },
                    onValueChangeFinished = { refresh() },
                    valueRange = 0f..40f
                )
                Text("Плотность фона: ${(glass * 100).toInt()}%")
                Slider(
                    value = glass,
                    onValueChange = { glass = it; store.glass = (it * 100).toInt() },
                    onValueChangeFinished = { refresh() },
                    valueRange = 0.3f..1f
                )
            }
        }

        // текст и элементы
        GlassCard {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Текст и элементы", fontWeight = FontWeight.SemiBold)
                Text("Размер текста: ${(textScale * 100).toInt()}%")
                Slider(
                    value = textScale,
                    onValueChange = { textScale = it; store.wTextScale = (it * 100).toInt() },
                    onValueChangeFinished = { refresh() },
                    valueRange = 0.7f..1.5f
                )
                Text("Блок «Дальше» (в «Карточках» «Скрыть» убирает правую панель)")
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("Справа", "Снизу", "Скрыть").forEachIndexed { i, name ->
                        FilterChip(
                            selected = nextPos == i,
                            onClick = { nextPos = i; store.wNextPos = i; refresh() },
                            label = { Text(name) }
                        )
                    }
                }
                SwitchRow("Следующий урок внизу слева", showNext) { showNext = it; store.wShowNext = it; refresh() }
                SwitchRow("Кабинет", showRoom) { showRoom = it; store.wShowRoom = it; refresh() }
                SwitchRow("Сколько осталось", showCountdown) { showCountdown = it; store.wShowCountdown = it; refresh() }
                SwitchRow("Смайлики", showEmoji) { showEmoji = it; store.wShowEmoji = it; refresh() }
                SwitchRow("Снежинки", showFlakes) { showFlakes = it; store.wShowFlakes = it; refresh() }
                SwitchRow("Полоска прогресса урока", showProgress) { showProgress = it; store.wShowProgress = it; refresh() }
                SwitchRow("Аватар в углу виджета", showMascot) { showMascot = it; store.wShowMascot = it; refresh() }
            }
        }

        // цвета уроков
        GlassCard {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Свой цвет для каждого урока", fontWeight = FontWeight.SemiBold)
                    Text("Виджет меняет цвет в зависимости от предмета",
                        fontSize = 12.sp, color = Color.White.copy(alpha = 0.7f))
                }
                Switch(checked = perSubject, onCheckedChange = {
                    perSubject = it
                    store.perSubject = it
                    refresh()
                })
            }
        }

        Text("Автоподборка цветов", fontWeight = FontWeight.SemiBold)
        Text("Нажми на набор, и каждому предмету подберётся свой цвет.",
            fontSize = 12.sp, color = Color.White.copy(alpha = 0.7f))
        AutoPalettes.ALL.forEachIndexed { idx, p ->
            GlassCard(Modifier.clickable {
                store.applyPalette(idx, lessons)
                colors = store.subjectColors()
                perSubject = true
                store.perSubject = true
                refresh()
                Toast.makeText(ctx, "Набор «${p.name}» применён", Toast.LENGTH_SHORT).show()
            }) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(p.name, fontWeight = FontWeight.SemiBold)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        for (i in 0 until 8) {
                            Box(Modifier.size(26.dp).clip(CircleShape).background(Color(p.gen(i, baseHue))))
                        }
                    }
                }
            }
        }

        Text("Цвета и смайлики предметов", fontWeight = FontWeight.SemiBold)
        Text("Нажми на предмет, чтобы выбрать цвет и смайлик вручную.",
            fontSize = 12.sp, color = Color.White.copy(alpha = 0.7f))
        GlassCard {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                subjects.forEach { sbj ->
                    Row(
                        Modifier.fillMaxWidth().clickable { editing = sbj },
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(Modifier.size(28.dp).clip(CircleShape).background(Color(colors[sbj] ?: accent)))
                        Spacer(Modifier.width(12.dp))
                        Text(emojiOf(sbj) + "  " + sbj)
                    }
                }
            }
        }

        OutlinedButton(
            onClick = {
                val m = AppWidgetManager.getInstance(ctx)
                if (m.isRequestPinAppWidgetSupported) {
                    m.requestPinAppWidget(ComponentName(ctx, LessonWidgetProvider::class.java), null, null)
                } else {
                    Toast.makeText(ctx, "Зажми пустое место на рабочем столе → «Виджеты»", Toast.LENGTH_LONG).show()
                }
            },
            modifier = Modifier.fillMaxWidth()
        ) { Text("Добавить на рабочий экран") }
        Spacer(Modifier.height(80.dp))
    }

    editing?.let { sbj ->
        AlertDialog(
            onDismissRequest = { editing = null },
            title = { Text(emojiOf(sbj) + "  " + sbj) },
            text = {
                Column(
                    Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text("Цвет", fontSize = 12.sp)
                    ColorGrid(selected = colors[sbj], size = 32.dp, gap = 6.dp) { c ->
                        store.setSubjectColor(sbj, c)
                        perSubject = true
                        store.perSubject = true
                        colors = store.subjectColors()
                        refresh()
                    }
                    Text("Смайлик", fontSize = 12.sp)
                    var own by remember(sbj) { mutableStateOf("") }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        androidx.compose.material3.OutlinedTextField(
                            value = own, onValueChange = { own = it.take(16) },
                            label = { Text("Свой смайлик с клавиатуры") },
                            singleLine = true, modifier = Modifier.weight(1f)
                        )
                        TextButton(enabled = own.isNotBlank(), onClick = {
                            store.setSubjectEmoji(sbj, own.trim())
                            emojis = store.subjectEmojis()
                            own = ""
                            refresh()
                        }) { Text("OK") }
                    }
                    EmojiGrid(selected = emojis[sbj]) { e ->
                        store.setSubjectEmoji(sbj, e)
                        emojis = store.subjectEmojis()
                        refresh()
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    store.clearSubjectColor(sbj, lessons)
                    store.clearSubjectEmoji(sbj)
                    colors = store.subjectColors()
                    emojis = store.subjectEmojis()
                    refresh()
                    editing = null
                }) { Text("Авто") }
            },
            dismissButton = { TextButton(onClick = { editing = null }) { Text("Закрыть") } }
        )
    }
}
