package com.example.lessonwidget

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

/** Крупный переключатель двух частей вкладки: он же заголовок. */
@Composable
private fun Switcher(first: String, second: String, selected: Int, onSelect: (Int) -> Unit) {
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        listOf(first, second).forEachIndexed { i, name ->
            val on = selected == i
            Box(
                Modifier.weight(1f).heightIn(min = 60.dp)
                    .clip(RoundedCornerShape(18.dp))
                    .background(if (on) MaterialTheme.colorScheme.primary else Color.Black.copy(alpha = 0.45f))
                    .clickable { onSelect(i) },
                contentAlignment = Alignment.Center
            ) {
                Text(
                    name, fontSize = 22.sp, fontWeight = FontWeight.Bold,
                    color = if (on) MaterialTheme.colorScheme.onPrimary else Color.White
                )
            }
        }
    }
}

@Composable
fun StudyScreen(store: ScheduleStore, lessons: List<Lesson>, start: Int) {
    var part by rememberSaveable { mutableIntStateOf(start) }
    var books by remember { mutableStateOf(false) }
    var focus by remember { mutableStateOf(false) }
    var teachers by remember { mutableStateOf(false) }
    var exams by remember { mutableStateOf(false) }
    var materials by remember { mutableStateOf(false) }
    if (materials) MaterialsDialog(lessons) { materials = false }
    if (exams) ExamsDialog(lessons) { exams = false }
    if (teachers) TeachersDialog(lessons) { teachers = false }
    if (books) TextbookDialog { books = false }
    if (focus) FocusDialog { focus = false }

    Column(Modifier.fillMaxSize()) {
        Switcher("Оценки", "Домашка", part) { part = it }
        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            FilledTonalButton(onClick = { books = true }, modifier = Modifier.weight(1f).heightIn(min = 48.dp)) {
                Text("📚 Учебники", fontSize = 16.sp)
            }
            FilledTonalButton(onClick = { focus = true }, modifier = Modifier.weight(1f).heightIn(min = 48.dp)) {
                Text("⏱ Фокус", fontSize = 16.sp)
            }
        }
        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            FilledTonalButton(onClick = { teachers = true }, modifier = Modifier.weight(1f)) {
                Text("👩‍🏫 Учителя", fontSize = 16.sp)
            }
            FilledTonalButton(onClick = { exams = true }, modifier = Modifier.weight(1f)) {
                Text("📝 КР", fontSize = 16.sp)
            }
        }
        FilledTonalButton(
            onClick = { materials = true },
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp)
        ) { Text("📖 Разборы и тренировки", fontSize = 16.sp) }
        Box(Modifier.weight(1f)) {
            if (part == 0) {
                var diary by remember { mutableStateOf(false) }
                var reload by remember { mutableIntStateOf(0) }
                if (diary) DiaryDialog {
                    diary = false
                    reload++
                }
                Column {
                    Button(
                        onClick = { diary = true },
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp)
                    ) { Text("📥 Оценки из дневника") }
                    var confirm by remember { mutableStateOf(false) }
                    val context = androidx.compose.ui.platform.LocalContext.current
                    TextButton(
                        onClick = {
                            if (confirm) {
                                removeDiaryGrades(context)
                                reload++
                            }
                            confirm = !confirm
                        },
                        modifier = Modifier.padding(horizontal = 16.dp)
                    ) { Text(if (confirm) "Точно? Потом загрузите оценки заново" else "🧹 Убрать загруженные из дневника") }
                    // после загрузки экран перечитывает оценки
                    Box(Modifier.weight(1f)) { key(reload) { GradesScreen(store, lessons) } }
                }
            } else {
                HomeworkScreen(lessons)
            }
        }
    }
}

@Composable
fun DesignScreen(store: ScheduleStore, lessons: List<Lesson>, accent: Int, onAccent: (Int, Boolean) -> Unit) {
    var part by rememberSaveable { mutableIntStateOf(0) }
    Column(Modifier.fillMaxSize()) {
        Switcher("Виджет", "Цвета", part) { part = it }
        Box(Modifier.weight(1f)) {
            if (part == 0) WidgetScreen(store, lessons, accent) else ColorsScreen(accent, onAccent)
        }
    }
}

@Composable
fun AvatarScreen() {
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        GlassCard { StreakCard() }
        GlassCard { MascotCard() }
        GlassCard { GamesCard() }
        Spacer(Modifier.height(120.dp))
    }
}

/** Замены, каникулы, кружки, рюкзак и дни рождения в одном окне. */
@Composable
fun MoreDialog(onClose: () -> Unit) {
    AlertDialog(
        onDismissRequest = onClose,
        text = { Column(Modifier.verticalScroll(rememberScrollState())) { ScheduleExtrasCard() } },
        confirmButton = { TextButton(onClick = onClose) { Text("Закрыть") } }
    )
}
