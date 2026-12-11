package com.example.lessonwidget

import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Widgets
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.time.LocalDate
import java.time.LocalTime
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

// ───────────────────────── Цвета и темы ─────────────────────────

private fun toHex(c: Int) = "%06X".format(c and 0xFFFFFF)

private fun hsvOf(c: Int): Triple<Float, Float, Float> {
    val a = FloatArray(3)
    android.graphics.Color.colorToHSV(c, a)
    return Triple(a[0], a[1], a[2])
}

private fun colorOf(h: Triple<Float, Float, Float>): Int =
    android.graphics.Color.HSVToColor(floatArrayOf(h.first, h.second, h.third))

/** Цвет акцента для интерфейса: слишком тёмные цвета чуть осветляем, чтобы были видны на тёмном фоне. */
private fun uiAccent(c: Int): Color {
    val h = hsvOf(c)
    return Color(colorOf(Triple(h.first, h.second, maxOf(h.third, 0.65f))))
}

/** Фон «под цвет»: тёмный градиент того же оттенка, что и акцент. */
private fun autoBg(c: Int): Pair<Color, Color> {
    val h = hsvOf(c)
    val s = minOf(h.second, 0.85f)
    return Color(colorOf(Triple(h.first, s * 0.9f, 0.13f))) to
        Color(colorOf(Triple(h.first, s * 0.8f, 0.36f)))
}

class BgTheme(val name: String, val top: Color, val bottom: Color, val auto: Boolean = false)

val BG_THEMES = listOf(
    BgTheme("Ночной космос", Color(0xFF0B1A2B), Color(0xFF16405E)),
    BgTheme("Холодный океан", Color(0xFF062A36), Color(0xFF0F6E82)),
    BgTheme("Фиолетовый сумрак", Color(0xFF1B1038), Color(0xFF4A2A7A)),
    BgTheme("Тёмный лес", Color(0xFF0B2216), Color(0xFF1F5A3A)),
    BgTheme("Рассвет", Color(0xFF2A1230), Color(0xFF8A3B4F)),
    BgTheme("Графит", Color(0xFF101114), Color(0xFF2B2D33)),
    BgTheme("Под мой цвет", Color.Black, Color.Black, auto = true)
)

private val PRESETS = listOf(
    0xFFD49A35, 0xFFF2B134, 0xFFE8743B, 0xFFD64545, 0xFFE0607E, 0xFFB5476B,
    0xFF8E6CEF, 0xFF5B6CFF, 0xFF3FA7D6, 0xFF2BB3B3, 0xFF4CAF7A, 0xFF9CCC4A,
    0xFF607D8B, 0xFF8D6E63, 0xFF1F2A44, 0xFFF5F0E6, 0xFFFFFFFF, 0xFF202124
)

@Composable
fun LessonTheme(accent: Color, content: @Composable () -> Unit) {
    val base = Color(0xFF12283D)
    MaterialTheme(
        colorScheme = darkColorScheme(
            primary = accent,
            onPrimary = if (accent.luminance() > 0.5f) Color(0xFF111111) else Color.White,
            secondary = accent,
            secondaryContainer = lerp(base, accent, 0.45f),
            onSecondaryContainer = Color.White,
            background = Color(0xFF0B1A2B),
            surface = base,
            onSurface = Color.White
        ),
        content = content
    )
}

// ───────────────────────── Жидкое стекло ─────────────────────────

class GlassStyle(val liquid: Boolean, val alpha: Float, val tint: Color)

val LocalGlass = compositionLocalOf { GlassStyle(true, 0.28f, Color(0xFFBFD7EA)) }

/** Блик сверху и светлая кромка — как у стеклянной плашки. Цвета берутся из tint. */
private fun Modifier.sheen(shape: Shape, tint: Color = Color.White): Modifier {
    val light = lerp(tint, Color.White, 0.5f)
    return this
        .drawBehind {
            drawRect(
                brush = Brush.verticalGradient(
                    listOf(light.copy(alpha = 0.30f), Color.Transparent),
                    startY = 0f,
                    endY = size.height * 0.5f
                ),
                size = Size(size.width, size.height * 0.5f)
            )
        }
        .border(
            1.2.dp,
            Brush.linearGradient(
                listOf(
                    light.copy(alpha = 0.80f),
                    tint.copy(alpha = 0.10f),
                    light.copy(alpha = 0.45f)
                )
            ),
            shape
        )
}

/** Стекло подкрашено под цвет фона. */
fun Modifier.glass(shape: Shape, g: GlassStyle): Modifier {
    val a = g.alpha
    if (!g.liquid) return this.clip(shape).background(g.tint.copy(alpha = a * 0.6f))
    return this
        .clip(shape)
        .background(
            Brush.linearGradient(
                listOf(
                    g.tint.copy(alpha = (a * 1.5f).coerceAtMost(0.85f)),
                    g.tint.copy(alpha = a * 0.5f),
                    g.tint.copy(alpha = a * 0.8f)
                )
            )
        )
        .sheen(shape, g.tint)
}

@Composable
fun GlassCard(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    Box(
        modifier
            .fillMaxWidth()
            .glass(RoundedCornerShape(22.dp), LocalGlass.current)
            .padding(14.dp)
    ) { content() }
}

// ───────────────────────── Снег ─────────────────────────

private class Flake(
    val x: Float, val phase: Float, val speed: Int, val sizeDp: Float,
    val rot0: Float, val rotDir: Int, val swayDp: Float, val alpha: Float
)

private val FLAKES: List<Flake> = run {
    val r = Random(7)
    List(40) {
        val size = 3f + r.nextFloat() * 13f
        Flake(
            x = r.nextFloat(),
            phase = r.nextFloat(),
            speed = if (size > 10f) 3 else if (size > 6f) 2 else 1,
            sizeDp = size,
            rot0 = r.nextFloat() * 360f,
            rotDir = if (r.nextBoolean()) 1 else -1,
            swayDp = 6f + r.nextFloat() * 18f,
            alpha = 0.35f + r.nextFloat() * 0.45f
        )
    }
}

/** Шестилучевая снежинка с веточками. */
private fun DrawScope.drawFlake(cx: Float, cy: Float, r: Float, rotDeg: Float, alpha: Float) {
    val c = Color.White.copy(alpha = alpha)
    val sw = (r * 0.12f).coerceAtLeast(1.2f)
    val rad = Math.PI.toFloat() / 180f
    for (k in 0 until 6) {
        val a = (rotDeg + k * 60f) * rad
        val dx = cos(a)
        val dy = sin(a)
        drawLine(c, Offset(cx, cy), Offset(cx + dx * r, cy + dy * r), strokeWidth = sw, cap = StrokeCap.Round)
        for ((pos, len) in listOf(0.62f to 0.30f, 0.38f to 0.18f)) {
            val px = cx + dx * r * pos
            val py = cy + dy * r * pos
            for (s in listOf(-1f, 1f)) {
                val b = a + s * 50f * rad
                drawLine(
                    c, Offset(px, py),
                    Offset(px + cos(b) * r * len, py + sin(b) * r * len),
                    strokeWidth = sw * 0.8f, cap = StrokeCap.Round
                )
            }
        }
    }
}

@Composable
fun SnowOverlay() {
    val t by rememberInfiniteTransition(label = "snow").animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(durationMillis = 24000, easing = LinearEasing)),
        label = "t"
    )
    Canvas(Modifier.fillMaxSize()) {
        val w = size.width
        val h = size.height
        for (f in FLAKES) {
            val r = f.sizeDp.dp.toPx()
            val y = ((f.phase + t * f.speed) % 1f) * (h + 2 * r) - r
            val x = f.x * w +
                sin(2.0 * Math.PI * (t * f.speed + f.phase)).toFloat() * f.swayDp.dp.toPx()
            if (f.sizeDp < 6f) {
                drawCircle(Color.White.copy(alpha = f.alpha), radius = r * 0.5f, center = Offset(x, y))
            } else {
                drawFlake(x, y, r, f.rot0 + 360f * t * f.rotDir, f.alpha)
            }
        }
    }
}

// ───────────────────────── Корень ─────────────────────────

@Composable
fun AppRoot() {
    val ctx = LocalContext.current
    val store = remember { ScheduleStore(ctx) }
    var lessons by remember { mutableStateOf(store.loadLessons()) }
    var tab by remember { mutableIntStateOf(0) }
    var bg by remember { mutableIntStateOf(store.bgTheme.coerceIn(0, BG_THEMES.lastIndex)) }
    var snow by remember { mutableStateOf(store.snow) }
    var accent by remember { mutableIntStateOf(store.widgetColor) }
    var liquid by remember { mutableStateOf(store.liquid) }
    var glassUi by remember { mutableFloatStateOf(store.glassUi / 100f) }

    fun commit(new: List<Lesson>) {
        lessons = new
        store.saveLessons(new)
        LessonWidgetProvider.refreshAll(ctx)
    }

    val accentColor = uiAccent(accent)
    val tabs = listOf(
        "Расписание" to Icons.Default.DateRange,
        "Виджет" to Icons.Default.Widgets,
        "Цвета" to Icons.Default.Palette,
        "Настройки" to Icons.Default.Settings
    )
    val theme = BG_THEMES[bg]
    val (top, bottom) = if (theme.auto) autoBg(accent) else theme.top to theme.bottom
    val glassStyle = GlassStyle(liquid, glassUi, lerp(bottom, Color.White, 0.5f))

    LessonTheme(accentColor) {
        CompositionLocalProvider(LocalGlass provides glassStyle) {
            Box(
                Modifier.fillMaxSize()
                    .background(Brush.verticalGradient(listOf(top, bottom)))
            ) {
                if (snow) SnowOverlay()
                Scaffold(
                    containerColor = Color.Transparent,
                    contentColor = Color.White,
                    bottomBar = {
                        NavigationBar(
                            modifier = Modifier.glass(
                                RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp), glassStyle
                            ),
                            containerColor = Color.Transparent
                        ) {
                            tabs.forEachIndexed { i, (title, icon) ->
                                NavigationBarItem(
                                    selected = tab == i,
                                    onClick = { tab = i },
                                    icon = { Icon(icon, contentDescription = title) },
                                    label = { Text(title, fontSize = 11.sp) }
                                )
                            }
                        }
                    }
                ) { padding ->
                    Box(Modifier.padding(padding).fillMaxSize()) {
                        when (tab) {
                            0 -> ScheduleScreen(
                                lessons = lessons,
                                colors = remember(lessons) { store.subjectColors() },
                                accent = accent
                            ) { commit(it) }
                            1 -> WidgetScreen(store, lessons, accent)
                            2 -> ColorsScreen(accent) { c, commitIt ->
                                accent = c
                                store.widgetColor = c
                                if (commitIt) LessonWidgetProvider.refreshAll(ctx)
                            }
                            else -> SettingsScreen(
                                store = store,
                                accent = accent,
                                bg = bg,
                                onBg = { bg = it; store.bgTheme = it },
                                snow = snow,
                                onSnow = { snow = it; store.snow = it },
                                liquid = liquid,
                                onLiquid = {
                                    liquid = it
                                    store.liquid = it
                                    LessonWidgetProvider.refreshAll(ctx)
                                },
                                glassUi = glassUi,
                                onGlassUi = { glassUi = it; store.glassUi = (it * 100).toInt() },
                                onImported = {
                                    lessons = store.loadLessons()
                                    LessonWidgetProvider.refreshAll(ctx)
                                }
                            )
                        }
                    }
                }
            }
        }
    }
}

// ───────────────────────── Расписание ─────────────────────────

@Composable
fun ScheduleScreen(
    lessons: List<Lesson>,
    colors: Map<String, Int>,
    accent: Int,
    onChange: (List<Lesson>) -> Unit
) {
    var day by remember { mutableIntStateOf(minOf(LocalDate.now().dayOfWeek.value, 7)) }
    var showAdd by remember { mutableStateOf(false) }
    val todays = lessons.filter { it.day == day }.sortedBy { it.startMin }

    Column(Modifier.fillMaxSize()) {
        Text("Моё расписание", fontSize = 26.sp, fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(start = 16.dp, top = 16.dp))
        ScrollableTabRow(
            selectedTabIndex = day - 1,
            containerColor = Color.Transparent,
            edgePadding = 8.dp
        ) {
            DAYS.forEachIndexed { i, name ->
                Tab(selected = day == i + 1, onClick = { day = i + 1 }, text = { Text(name) })
            }
        }
        LazyColumn(
            modifier = Modifier.weight(1f),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            if (todays.isEmpty()) item { Text("В этот день уроков нет", color = Color.White.copy(alpha = 0.7f)) }
            todays.forEachIndexed { idx, l ->
                if (idx > 0) {
                    val prev = todays[idx - 1]
                    val gap = l.startMin - prev.endMin
                    if (gap > 0) item(key = "break${l.id}") { BreakRow(gap, prev.endMin, l.startMin) }
                }
                item(key = l.id) {
                GlassCard {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            Modifier.width(5.dp).height(42.dp)
                                .clip(RoundedCornerShape(3.dp))
                                .background(Color(colors[l.subject] ?: accent))
                        )
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(l.subject, fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
                            Text(lessonTime(l), color = Color.White.copy(alpha = 0.7f))
                        }
                        IconButton(onClick = { onChange(lessons - l) }) {
                            Icon(Icons.Default.Close, contentDescription = "Удалить")
                        }
                    }
                }
                }
            }
        }
        Button(
            onClick = { showAdd = true },
            modifier = Modifier.fillMaxWidth().padding(16.dp)
        ) { Text("Добавить урок") }
    }

    if (showAdd) {
        AddLessonDialog(
            onDismiss = { showAdd = false },
            onAdd = { subject, s, e, room ->
                onChange(lessons + Lesson(System.currentTimeMillis(), day, subject, s, e, room))
                showAdd = false
            }
        )
    }
}

private fun minutesWord(n: Int): String = when {
    n % 100 in 11..14 -> "минут"
    n % 10 == 1 -> "минуту"
    n % 10 in 2..4 -> "минуты"
    else -> "минут"
}

/** Строка между уроками: сколько длится перемена. */
@Composable
fun BreakRow(gap: Int, from: Int, to: Int) {
    val title = if (gap <= 30) "Перемена" else "Перерыв"
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(Icons.Default.Schedule, contentDescription = null,
            modifier = Modifier.size(18.dp), tint = Color.White.copy(alpha = 0.7f))
        Spacer(Modifier.width(8.dp))
        Text("$title $gap ${minutesWord(gap)}", Modifier.weight(1f),
            fontSize = 14.sp, color = Color.White.copy(alpha = 0.75f))
        Text("${fmt(from)}–${fmt(to)}", fontSize = 14.sp, color = Color.White.copy(alpha = 0.75f))
    }
}

@Composable
fun AddLessonDialog(onDismiss: () -> Unit, onAdd: (String, Int, Int, String) -> Unit) {
    var subject by remember { mutableStateOf("") }
    var start by remember { mutableStateOf("08:00") }
    var end by remember { mutableStateOf("08:40") }
    var room by remember { mutableStateOf("") }
    val s = parseTime(start)
    val e = parseTime(end)
    val valid = subject.isNotBlank() && s != null && e != null && e > s

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Новый урок") },
        text = {
            Column(
                Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(subject, { subject = it }, label = { Text("Предмет") }, singleLine = true)
                OutlinedTextField(start, { start = it }, label = { Text("Начало (ЧЧ:ММ)") },
                    singleLine = true, isError = s == null)
                OutlinedTextField(end, { end = it }, label = { Text("Конец (ЧЧ:ММ)") },
                    singleLine = true, isError = e == null || (s != null && e <= s))
                OutlinedTextField(room, { room = it }, label = { Text("Кабинет (необязательно)") },
                    singleLine = true)
            }
        },
        confirmButton = {
            TextButton(enabled = valid, onClick = { onAdd(subject.trim(), s!!, e!!, room.trim()) }) {
                Text("Добавить")
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Отмена") } }
    )
}

// ───────────────────────── Виджет ─────────────────────────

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
fun WidgetScreen(store: ScheduleStore, lessons: List<Lesson>, accent: Int) {
    val ctx = LocalContext.current
    var perSubject by remember { mutableStateOf(store.perSubject) }
    var colors by remember { mutableStateOf(store.subjectColors()) }
    var glass by remember { mutableFloatStateOf(store.glass / 100f) }
    var editing by remember { mutableStateOf<String?>(null) }
    val liquid = LocalGlass.current.liquid
    val subjects = remember(lessons) { lessons.map { it.subject }.distinct() }
    val baseHue = hsvOf(accent).first

    fun refresh() = LessonWidgetProvider.refreshAll(ctx)

    // что сейчас показал бы виджет
    val now = LocalTime.now()
    val st = ScheduleLogic.compute(lessons, LocalDate.now().dayOfWeek.value, now.hour * 60 + now.minute)
    val shown = st.current ?: st.next
    val pColor = if (perSubject && shown != null) colors[shown.subject] ?: accent else accent
    val dark = androidx.core.graphics.ColorUtils.calculateLuminance(pColor) > 0.5
    val tc = if (dark) Color(0xFF1B1B1B) else Color.White
    val shape = RoundedCornerShape(22.dp)

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text("Твой виджет", fontSize = 26.sp, fontWeight = FontWeight.Bold)

        Box(
            Modifier.fillMaxWidth()
                .clip(shape)
                .background(Color(pColor).copy(alpha = glass))
                .then(if (liquid) Modifier.sheen(shape) else Modifier)
                .padding(18.dp)
        ) {
            Column {
                Text(if (st.current != null) "СЕЙЧАС" else "СЛЕДУЮЩИЙ УРОК",
                    color = tc, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                Text(shown?.subject ?: "Математика", color = tc, fontSize = 24.sp, fontWeight = FontWeight.Bold)
                Text(shown?.let { lessonTime(it) } ?: "08:00 — 08:40 · каб. 307", color = tc, fontSize = 16.sp)
            }
        }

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

        Text("Цвета предметов", fontWeight = FontWeight.SemiBold)
        Text("Нажми на предмет, чтобы выбрать цвет вручную.",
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
                        Text(sbj)
                    }
                }
            }
        }

        Text("Плотность фона: ${(glass * 100).toInt()}%")
        Slider(
            value = glass,
            onValueChange = { glass = it },
            onValueChangeFinished = {
                store.glass = (glass * 100).toInt()
                refresh()
            },
            valueRange = 0.3f..1f
        )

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
    }

    editing?.let { sbj ->
        AlertDialog(
            onDismissRequest = { editing = null },
            title = { Text(sbj) },
            text = {
                ColorGrid(selected = colors[sbj], size = 32.dp, gap = 6.dp) { c ->
                    store.setSubjectColor(sbj, c)
                    colors = store.subjectColors()
                    refresh()
                    editing = null
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    store.clearSubjectColor(sbj, lessons)
                    colors = store.subjectColors()
                    refresh()
                    editing = null
                }) { Text("Авто") }
            },
            dismissButton = { TextButton(onClick = { editing = null }) { Text("Закрыть") } }
        )
    }
}

// ───────────────────────── Цвета приложения ─────────────────────────

@Composable
fun ColorsScreen(accent: Int, onAccent: (Int, Boolean) -> Unit) {
    var hsv by remember { mutableStateOf(hsvOf(accent)) }
    var hex by remember { mutableStateOf(toHex(accent)) }
    val color = colorOf(hsv)

    fun pick(c: Int) {
        hsv = hsvOf(c)
        hex = toHex(c)
        onAccent(c, true)
    }

    fun slide(h: Triple<Float, Float, Float>) {
        hsv = h
        hex = toHex(colorOf(h))
        onAccent(colorOf(h), false)
    }

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text("Цвета", fontSize = 26.sp, fontWeight = FontWeight.Bold)
        Text(
            "Главный цвет красит кнопки, вкладки, переключатели и сам виджет " +
                "(если не включён свой цвет для каждого урока).",
            color = Color.White.copy(alpha = 0.7f)
        )

        GlassCard {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Так это выглядит", fontWeight = FontWeight.SemiBold)
                Row(
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Button(onClick = {}) { Text("Кнопка") }
                    OutlinedButton(onClick = {}) { Text("Кнопка") }
                    Switch(checked = true, onCheckedChange = {})
                }
            }
        }

        Text("Готовые цвета")
        ColorGrid(selected = color) { pick(it) }

        Text("Свой цвет")
        Text("Оттенок", fontSize = 12.sp, color = Color.White.copy(alpha = 0.7f))
        Slider(
            value = hsv.first,
            onValueChange = { slide(hsv.copy(first = it)) },
            onValueChangeFinished = { onAccent(colorOf(hsv), true) },
            valueRange = 0f..360f
        )
        Text("Насыщенность", fontSize = 12.sp, color = Color.White.copy(alpha = 0.7f))
        Slider(
            value = hsv.second,
            onValueChange = { slide(hsv.copy(second = it)) },
            onValueChangeFinished = { onAccent(colorOf(hsv), true) },
            valueRange = 0f..1f
        )
        Text("Яркость", fontSize = 12.sp, color = Color.White.copy(alpha = 0.7f))
        Slider(
            value = hsv.third,
            onValueChange = { slide(hsv.copy(third = it)) },
            onValueChangeFinished = { onAccent(colorOf(hsv), true) },
            valueRange = 0.1f..1f
        )

        OutlinedTextField(
            value = hex,
            onValueChange = { v ->
                val clean = v.uppercase().filter { it in "0123456789ABCDEF" }.take(6)
                hex = clean
                if (clean.length == 6) pick((0xFF000000 or clean.toLong(16)).toInt())
            },
            label = { Text("HEX-цвет") },
            singleLine = true
        )
    }
}

// ───────────────────────── Настройки ─────────────────────────

@Composable
fun SettingsScreen(
    store: ScheduleStore,
    accent: Int,
    bg: Int,
    onBg: (Int) -> Unit,
    snow: Boolean,
    onSnow: (Boolean) -> Unit,
    liquid: Boolean,
    onLiquid: (Boolean) -> Unit,
    glassUi: Float,
    onGlassUi: (Float) -> Unit,
    onImported: () -> Unit
) {
    val ctx = LocalContext.current
    var confirmReset by remember { mutableStateOf(false) }

    val exportLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        if (uri != null) {
            ctx.contentResolver.openOutputStream(uri)?.use { it.write(store.exportJson().toByteArray()) }
            Toast.makeText(ctx, "Файл сохранён", Toast.LENGTH_SHORT).show()
        }
    }
    val importLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            val text = ctx.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
            if (text == null) {
                Toast.makeText(ctx, "Не удалось прочитать файл", Toast.LENGTH_LONG).show()
            } else {
                when (val result = store.importJson(text)) {
                    ImportResult.Success -> {
                        onImported()
                        Toast.makeText(ctx, "Расписание загружено", Toast.LENGTH_SHORT).show()
                    }
                    is ImportResult.Failure -> {
                        Toast.makeText(ctx, "Импорт не выполнен: ${result.message}", Toast.LENGTH_LONG).show()
                    }
                }
            }
        }
    }

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Text("Настройки", fontSize = 26.sp, fontWeight = FontWeight.Bold)

        GlassCard {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Оформление", fontWeight = FontWeight.SemiBold)
                Text("Фон: ${BG_THEMES[bg].name}", color = Color.White.copy(alpha = 0.7f))
                BG_THEMES.withIndex().chunked(4).forEach { row ->
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        row.forEach { (i, t) ->
                            val (top, bottom) = if (t.auto) autoBg(accent) else t.top to t.bottom
                            Box(
                                Modifier.size(44.dp).clip(CircleShape)
                                    .background(Brush.verticalGradient(listOf(top, bottom)))
                                    .then(
                                        if (i == bg) Modifier.border(3.dp, Color.White, CircleShape)
                                        else Modifier.border(1.dp, Color.White.copy(alpha = 0.3f), CircleShape)
                                    )
                                    .clickable { onBg(i) }
                            )
                        }
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Падающий снег", Modifier.weight(1f))
                    Switch(checked = snow, onCheckedChange = onSnow)
                }
            }
        }

        GlassCard {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("Жидкое стекло", fontWeight = FontWeight.SemiBold)
                        Text("Стеклянные плашки с бликом, в приложении и на виджете",
                            fontSize = 12.sp, color = Color.White.copy(alpha = 0.7f))
                    }
                    Switch(checked = liquid, onCheckedChange = onLiquid)
                }
                Text("Прозрачность стекла: ${(glassUi * 100).toInt()}%")
                Slider(value = glassUi, onValueChange = onGlassUi, valueRange = 0.1f..0.6f)
            }
        }

        GlassCard {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Расписание", fontWeight = FontWeight.SemiBold)
                Button(onClick = { confirmReset = true }, modifier = Modifier.fillMaxWidth()) {
                    Text("Заполнить расписанием 6М")
                }
            }
        }

        GlassCard {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Резервная копия", fontWeight = FontWeight.SemiBold)
                Text("Сохрани расписание и оформление в JSON-файл или загрузи его обратно.",
                    color = Color.White.copy(alpha = 0.7f))
                Button(onClick = { exportLauncher.launch("lessonwidget-backup.json") },
                    modifier = Modifier.fillMaxWidth()) { Text("Экспорт") }
                OutlinedButton(onClick = { importLauncher.launch(arrayOf("application/json")) },
                    modifier = Modifier.fillMaxWidth()) { Text("Импорт") }
            }
        }

        GlassCard {
            Text("Lesson Widget 1.3 — открытый проект. Исходный код лежит на GitHub.",
                color = Color.White.copy(alpha = 0.7f))
        }
    }

    if (confirmReset) {
        AlertDialog(
            onDismissRequest = { confirmReset = false },
            title = { Text("Заполнить расписанием 6М?") },
            text = { Text("Текущее расписание будет заменено.") },
            confirmButton = {
                TextButton(onClick = {
                    store.saveLessons(DefaultSchedule.lessons())
                    confirmReset = false
                    onImported()
                }) { Text("Заполнить") }
            },
            dismissButton = { TextButton(onClick = { confirmReset = false }) { Text("Отмена") } }
        )
    }
}
