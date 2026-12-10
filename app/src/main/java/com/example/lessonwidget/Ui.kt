package com.example.lessonwidget

import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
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
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Widgets
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.time.LocalDate

private val NightTop = Color(0xFF0B1A2B)
private val NightBottom = Color(0xFF16405E)

@Composable
fun LessonTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = darkColorScheme(
            primary = Color(0xFF7FD1E8),
            onPrimary = Color(0xFF05222E),
            background = NightTop,
            surface = Color(0xFF12283D),
            onSurface = Color.White
        ),
        content = content
    )
}

@Composable
fun GlassCard(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    Box(
        modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(Color.White.copy(alpha = 0.10f))
            .padding(14.dp)
    ) { content() }
}

@Composable
fun AppRoot() {
    val ctx = LocalContext.current
    val store = remember { ScheduleStore(ctx) }
    var lessons by remember { mutableStateOf(store.loadLessons()) }
    var tab by remember { mutableIntStateOf(0) }

    fun commit(new: List<Lesson>) {
        lessons = new
        store.saveLessons(new)
        LessonWidgetProvider.refreshAll(ctx)
    }

    val tabs = listOf(
        "Расписание" to Icons.Default.DateRange,
        "Виджет" to Icons.Default.Widgets,
        "Настройки" to Icons.Default.Settings
    )

    Scaffold(
        modifier = Modifier.background(Brush.verticalGradient(listOf(NightTop, NightBottom))),
        containerColor = Color.Transparent,
        bottomBar = {
            NavigationBar(containerColor = Color.White.copy(alpha = 0.08f)) {
                tabs.forEachIndexed { i, (title, icon) ->
                    NavigationBarItem(
                        selected = tab == i,
                        onClick = { tab = i },
                        icon = { Icon(icon, contentDescription = title) },
                        label = { Text(title) }
                    )
                }
            }
        }
    ) { padding ->
        Box(Modifier.padding(padding).fillMaxSize()) {
            when (tab) {
                0 -> ScheduleScreen(lessons) { commit(it) }
                1 -> WidgetScreen(store)
                else -> SettingsScreen(store) {
                    lessons = store.loadLessons()
                    LessonWidgetProvider.refreshAll(ctx)
                }
            }
        }
    }
}

@Composable
fun ScheduleScreen(lessons: List<Lesson>, onChange: (List<Lesson>) -> Unit) {
    var day by remember { mutableIntStateOf(LocalDate.now().dayOfWeek.value) }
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
            items(todays, key = { it.id }) { l ->
                GlassCard {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(l.subject, fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
                            Text("${fmt(l.startMin)} — ${fmt(l.endMin)}", color = Color.White.copy(alpha = 0.7f))
                        }
                        IconButton(onClick = { onChange(lessons - l) }) {
                            Icon(Icons.Default.Close, contentDescription = "Удалить")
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
            onAdd = { subject, s, e ->
                onChange(lessons + Lesson(System.currentTimeMillis(), day, subject, s, e))
                showAdd = false
            }
        )
    }
}

@Composable
fun AddLessonDialog(onDismiss: () -> Unit, onAdd: (String, Int, Int) -> Unit) {
    var subject by remember { mutableStateOf("") }
    var start by remember { mutableStateOf("08:30") }
    var end by remember { mutableStateOf("09:15") }
    val s = parseTime(start)
    val e = parseTime(end)
    val valid = subject.isNotBlank() && s != null && e != null && e > s

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Новый урок") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(subject, { subject = it }, label = { Text("Предмет") }, singleLine = true)
                OutlinedTextField(start, { start = it }, label = { Text("Начало (ЧЧ:ММ)") },
                    singleLine = true, isError = s == null)
                OutlinedTextField(end, { end = it }, label = { Text("Конец (ЧЧ:ММ)") },
                    singleLine = true, isError = e == null || (s != null && e <= s))
            }
        },
        confirmButton = {
            TextButton(enabled = valid, onClick = { onAdd(subject.trim(), s!!, e!!) }) { Text("Добавить") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Отмена") } }
    )
}

private fun toHex(c: Int) = "%06X".format(c and 0xFFFFFF)

@Composable
fun WidgetScreen(store: ScheduleStore) {
    val ctx = LocalContext.current
    var color by remember { mutableIntStateOf(store.widgetColor) }
    var glass by remember { mutableFloatStateOf(store.glass / 100f) }
    var hex by remember { mutableStateOf(toHex(store.widgetColor)) }
    val presets = listOf(0xFFD49A35, 0xFF3FA7D6, 0xFF8E6CEF, 0xFF4CAF7A, 0xFFE0607E, 0xFF607D8B)

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Text("Твой виджет", fontSize = 26.sp, fontWeight = FontWeight.Bold)

        Box(
            Modifier.fillMaxWidth()
                .clip(RoundedCornerShape(22.dp))
                .background(Color(color).copy(alpha = glass))
                .padding(18.dp)
        ) {
            val dark = androidx.core.graphics.ColorUtils.calculateLuminance(color) > 0.5
            val tc = if (dark) Color(0xFF1B1B1B) else Color.White
            Column {
                Text("СЛЕДУЮЩИЙ УРОК", color = tc, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                Text("Математика", color = tc, fontSize = 24.sp, fontWeight = FontWeight.Bold)
                Text("08:30 — 09:15", color = tc, fontSize = 16.sp)
            }
        }

        Text("Цвет")
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            presets.forEach { p ->
                Box(
                    Modifier.size(38.dp).clip(CircleShape).background(Color(p))
                        .clickable { color = p.toInt(); hex = toHex(p.toInt()) }
                )
            }
        }
        OutlinedTextField(
            value = hex,
            onValueChange = { v ->
                val clean = v.uppercase().filter { it in "0123456789ABCDEF" }.take(6)
                hex = clean
                if (clean.length == 6) color = (0xFF000000 or clean.toLong(16)).toInt()
            },
            label = { Text("HEX-цвет") },
            singleLine = true
        )

        Text("Плотность фона: ${(glass * 100).toInt()}%")
        Slider(value = glass, onValueChange = { glass = it }, valueRange = 0.3f..1f)

        Button(
            onClick = {
                store.widgetColor = color
                store.glass = (glass * 100).toInt()
                LessonWidgetProvider.refreshAll(ctx)
                Toast.makeText(ctx, "Сохранено", Toast.LENGTH_SHORT).show()
            },
            modifier = Modifier.fillMaxWidth()
        ) { Text("Применить") }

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
}

@Composable
fun SettingsScreen(store: ScheduleStore, onImported: () -> Unit) {
    val ctx = LocalContext.current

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
            if (text != null && store.importJson(text)) {
                onImported()
                Toast.makeText(ctx, "Расписание загружено", Toast.LENGTH_SHORT).show()
            } else {
                Toast.makeText(ctx, "Не удалось прочитать файл", Toast.LENGTH_LONG).show()
            }
        }
    }

    Column(Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Text("Настройки", fontSize = 26.sp, fontWeight = FontWeight.Bold)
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
            Text("Lesson Widget 1.0 — открытый проект. Исходный код лежит на GitHub.",
                color = Color.White.copy(alpha = 0.7f))
        }
    }
}
