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
                    .clip(RoundedCornerShape(20.dp))
                    .background(if (on) MaterialTheme.colorScheme.primary else CardFill)
                    .clickable { onSelect(i) },
                contentAlignment = Alignment.Center
            ) {
                Text(
                    name, fontSize = 18.sp, fontWeight = FontWeight.Bold,
                    color = if (on) MaterialTheme.colorScheme.onPrimary else Ink
                )
            }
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
    var subjects by remember { mutableStateOf(false) }
    if (subjects) SubjectsDialog("") { subjects = false }
    if (materials) MaterialsDialog(lessons) { materials = false }
    if (exams) ExamsDialog(lessons) { exams = false }
    if (teachers) TeachersDialog(lessons) { teachers = false }
    if (books) TextbookDialog { books = false }
    if (focus) FocusDialog { focus = false }

    if (page == -1) {
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text("Учёба", fontSize = 28.sp, fontWeight = FontWeight.Bold)
            val context = androidx.compose.ui.platform.LocalContext.current
            val grades = store.grades().values.flatten()
            val weight = grades.sumOf { it.weight }
            val average = if (weight == 0) "—" else String.format("%.2f", grades.sumOf { it.value * it.weight }.toDouble() / weight)
            val debts = HomeworkStore(context).load().count { !it.done }
            val exam = Exams.load(context).firstOrNull()
            Stats(
                listOf(
                    average to "средний балл",
                    "$debts" to "долгов",
                    (exam?.let { java.time.temporal.ChronoUnit.DAYS.between(java.time.LocalDate.now(), it.date).let { d -> if (d == 0L) "сегодня" else d.toString() } } ?: "—") to
                        (if (exam?.date == java.time.LocalDate.now()) "контрольная" else "дней до КР")
                )
            )
            Tiles(
                listOf(
                    Tile("🗂", "Предметы", "Учитель, оценки, домашка", 0xFFD96C9E) { subjects = true },
                    Tile("⭐", "Оценки", "Средний: $average", 0xFFD99A2B) { page = 0 },
                    Tile("📝", "Домашка", if (debts == 0) "Всё сделано" else "Не сделано: $debts", 0xFF3D7BD9) { page = 1 },
                    Tile("📖", "Разборы", "Объяснения и тесты", 0xFF7B5BD6) { materials = true },
                    Tile("📚", "Учебники", "Свои PDF и вопросы", 0xFF2E9E6B) { books = true },
                    Tile("🎯", "Контрольные", exam?.let { Exams.line(it) } ?: "Не запланированы", 0xFFD9534F) { exams = true },
                    Tile("👩‍🏫", "Учителя", "Советы перед уроком", 0xFF2A9DAE) { teachers = true },
                    Tile("⏰", "Фокус", "Делать уроки без отвлечений", 0xFF5C6B8A) { focus = true }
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
                                removeAllGrades(context)
                                reload++
                            }
                            confirm = !confirm
                        }) { Text(if (confirm) "Удалить ВСЕ оценки?" else "🧹 Очистить") }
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
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text("Ещё", fontSize = 28.sp, fontWeight = FontWeight.Bold)
            val context = androidx.compose.ui.platform.LocalContext.current
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("🌙 Тёмная", "☀️ Светлая", "🕖 Авто").forEachIndexed { i, name ->
                    FilterChip(ThemeMode.mode == i, { ThemeMode.set(context, i) }, label = { Text(name) })
                }
            }
            Tiles(
                listOf(
                    Tile("🙂", "Аватар", "Наряды и комната", 0xFFD96C9E) { page = 1 },
                    Tile("🎨", "Оформление", "Цвета и виджеты", 0xFF7B5BD6) { page = 2 },
                    Tile("⚙️", "Настройки", "Помощник, уведомления, копия", 0xFF5C6B8A) { page = 3 },
                    Tile("🎓", "Обучение", "Что где лежит", 0xFF2E9E6B) { tour = true }
                )
            )
            Spacer(Modifier.height(120.dp))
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
