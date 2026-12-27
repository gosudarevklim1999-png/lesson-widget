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

/** Крупные плитки по две в ряд. */
@Composable
private fun Tiles(tiles: List<Pair<String, () -> Unit>>) {
    tiles.chunked(2).forEach { pair ->
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            pair.forEach { (name, open) ->
                Box(
                    Modifier.weight(1f).heightIn(min = 92.dp)
                        .clip(RoundedCornerShape(20.dp))
                        .background(Color.Black.copy(alpha = 0.5f))
                        .clickable { open() }
                        .padding(8.dp),
                    contentAlignment = Alignment.Center
                ) { Text(name, fontSize = 19.sp, fontWeight = FontWeight.Bold, color = Color.White) }
            }
            if (pair.size == 1) Spacer(Modifier.weight(1f))
        }
    }
}

@Composable
private fun Back(title: String, onBack: () -> Unit) {
    androidx.activity.compose.BackHandler { onBack() }
    TextButton(onClick = onBack, modifier = Modifier.padding(horizontal = 8.dp)) {
        Text("← $title", fontSize = 18.sp)
    }
}

@Composable
fun StudyScreen(store: ScheduleStore, lessons: List<Lesson>, start: Int) {
    // -1 это плитки, 0 оценки, 1 домашка
    var page by rememberSaveable { mutableIntStateOf(if (start == 1) 1 else -1) }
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

    if (page == -1) {
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text("Учёба", fontSize = 30.sp, fontWeight = FontWeight.Bold)
            Tiles(
                listOf(
                    "⭐ Оценки" to { page = 0 },
                    "📝 Домашка" to { page = 1 },
                    "📖 Разборы" to { materials = true },
                    "📚 Учебники" to { books = true },
                    "🎯 Контрольные" to { exams = true },
                    "👩‍🏫 Учителя" to { teachers = true },
                    "⏱ Фокус" to { focus = true }
                )
            )
            Spacer(Modifier.height(120.dp))
        }
        return
    }

    Column(Modifier.fillMaxSize()) {
        Back("Учёба") { page = -1 }
        Box(Modifier.weight(1f)) {
            if (page == 0) {
                var diary by remember { mutableStateOf(false) }
                var reload by remember { mutableIntStateOf(0) }
                if (diary) DiaryDialog {
                    diary = false
                    reload++
                }
                Column {
                    var confirm by remember { mutableStateOf(false) }
                    val context = androidx.compose.ui.platform.LocalContext.current
                    Row(Modifier.padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(onClick = { diary = true }) { Text("📥 Из дневника") }
                        TextButton(onClick = {
                            if (confirm) {
                                removeDiaryGrades(context)
                                reload++
                            }
                            confirm = !confirm
                        }) { Text(if (confirm) "Точно убрать?" else "🧹 Убрать") }
                    }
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
fun MoreScreen(
    store: ScheduleStore, lessons: List<Lesson>, accent: Int, onAccent: (Int, Boolean) -> Unit,
    settings: @Composable () -> Unit
) {
    var page by rememberSaveable { mutableIntStateOf(0) }
    var tour by remember { mutableStateOf(false) }
    if (tour) TourDialog { tour = false }

    if (page == 0) {
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text("Ещё", fontSize = 30.sp, fontWeight = FontWeight.Bold)
            Tiles(
                listOf(
                    "🙂 Аватар" to { page = 1 },
                    "🎨 Оформление" to { page = 2 },
                    "⚙️ Настройки" to { page = 3 },
                    "🎓 Обучение" to { tour = true }
                )
            )
        }
        return
    }

    Column(Modifier.fillMaxSize()) {
        Back("Ещё") { page = 0 }
        Box(Modifier.weight(1f)) {
            when (page) {
                1 -> AvatarScreen()
                2 -> DesignScreen(store, lessons, accent, onAccent)
                else -> settings()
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
