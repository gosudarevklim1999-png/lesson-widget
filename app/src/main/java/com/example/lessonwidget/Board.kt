package com.example.lessonwidget

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties

/** Делит объяснение на куски, которые помещаются на доску. */
private fun pages(text: String): List<String> {
    val out = mutableListOf<String>()
    var page = ""
    text.replace("РЕШЕНИЕ:", "\nРешение:").split(Regex("(?<=[.!?])\\s+|\n+")).forEach { part ->
        if (part.isBlank()) return@forEach
        if (page.isNotEmpty() && page.length + part.length > 220) {
            out.add(page)
            page = ""
        }
        page = if (page.isEmpty()) part.trim() else "$page ${part.trim()}"
    }
    if (page.isNotEmpty()) out.add(page)
    return out.ifEmpty { listOf(text) }
}

/** Герой в роли учителя: доска, указка и объяснение по частям. */
@Composable
fun BoardDialog(title: String, text: String, onClose: () -> Unit) {
    val ctx = LocalContext.current
    remember { MascotPrefs.load(ctx) }
    val parts = remember(text) { pages(text) }
    var page by remember(text) { mutableIntStateOf(0) }
    var shown by remember { mutableIntStateOf(0) }
    var time by remember { mutableFloatStateOf(0f) }
    var aloud by remember { mutableStateOf(MascotAi.speakAnswers(ctx)) }
    val speaker = remember { Speaker(ctx) }
    DisposableEffect(Unit) { onDispose { speaker.shutdown() } }

    LaunchedEffect(Unit) {
        var start = 0L
        while (true) {
            withFrameNanos {
                if (start == 0L) start = it
                time = (it - start) / 1_000_000_000f
            }
        }
    }
    // текст появляется постепенно, как будто пишут мелом
    LaunchedEffect(page, text) {
        shown = 0
        while (shown < parts[page].length) {
            kotlinx.coroutines.delay(30)
            shown++
        }
    }
    LaunchedEffect(page, aloud) {
        speaker.stop()
        if (aloud) speaker.speak(parts[page])
    }
    val writing = shown < parts[page].length

    Dialog(onDismissRequest = onClose, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(Modifier.fillMaxSize(), color = Paper, contentColor = Ink) {
            Column(Modifier.systemBarsPadding().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("👨‍🏫 У доски", Modifier.weight(1f), fontSize = 28.sp, fontWeight = FontWeight.Bold)
                    TextButton(onClick = { aloud = !aloud }) { Text(if (aloud) "🔊" else "🔇", fontSize = 18.sp) }
                    TextButton(onClick = onClose) { Text("✕", fontSize = 18.sp) }
                }
                Column(
                    Modifier.fillMaxWidth().weight(1f)
                        .clip(RoundedCornerShape(16.dp))
                        .background(Color(0xFF1F4D3A))
                        .border(8.dp, Color(0xFF8B5A2B), RoundedCornerShape(16.dp))
                        .padding(22.dp)
                        .verticalScroll(rememberScrollState())
                ) {
                    Text(title, color = Color(0xFFFFE08A), fontSize = 18.sp, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.height(10.dp))
                    Text(parts[page].take(shown), color = Color(0xFFF4F4EC), fontSize = 18.sp, lineHeight = 28.sp)
                }
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Bottom) {
                    Canvas(Modifier.size(150.dp)) {
                        drawMascot(
                            MascotPrefs.id, time * 4f, false, time, true, if (writing) "happy" else "idle",
                            Outfit(glasses = true)
                        )
                        // указка тянется к доске и двигается, пока он объясняет
                        val swing = if (writing) kotlin.math.sin(time * 5f) * 0.09f else 0f
                        val hand = Offset(size.width * 0.74f, size.height * 0.62f)
                        val tip = Offset(size.width * (1.05f + swing), size.height * (0.02f - swing))
                        drawLine(Color(0xFFC8955A), hand, tip, strokeWidth = 4.dp.toPx(), cap = StrokeCap.Round)
                        drawCircle(Color(0xFFD9534F), 4.dp.toPx(), tip)
                    }
                    Column(Modifier.weight(1f), horizontalAlignment = Alignment.End) {
                        Text("${page + 1} из ${parts.size}")
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(onClick = { page-- }, enabled = page > 0) { Text("←") }
                            Button(onClick = {
                                if (writing) shown = parts[page].length
                                else if (page < parts.lastIndex) page++
                                else onClose()
                            }) { Text(if (!writing && page == parts.lastIndex) "Понятно" else "Дальше") }
                        }
                    }
                }
            }
        }
    }
}
