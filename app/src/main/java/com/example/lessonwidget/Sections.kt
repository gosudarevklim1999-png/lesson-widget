package com.example.lessonwidget

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

/** Две части одной вкладки с переключателем сверху. */
@Composable
private fun Switcher(first: String, second: String, selected: Int, onSelect: (Int) -> Unit) {
    Row(Modifier.padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        listOf(first, second).forEachIndexed { i, name ->
            FilterChip(selected = selected == i, onClick = { onSelect(i) }, label = { Text(name) })
        }
    }
}

@Composable
fun StudyScreen(store: ScheduleStore, lessons: List<Lesson>, start: Int) {
    var part by rememberSaveable { mutableIntStateOf(start) }
    var books by remember { mutableStateOf(false) }
    var focus by remember { mutableStateOf(false) }
    if (books) TextbookDialog { books = false }
    if (focus) FocusDialog { focus = false }

    Column(Modifier.fillMaxSize()) {
        Row(Modifier.padding(horizontal = 16.dp, vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = { books = true }) { Text("📚 Учебники") }
            OutlinedButton(onClick = { focus = true }) { Text("⏱ Фокус") }
        }
        Switcher("Оценки", "Домашка", part) { part = it }
        Box(Modifier.weight(1f)) {
            if (part == 0) GradesScreen(store, lessons) else HomeworkScreen(lessons)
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
