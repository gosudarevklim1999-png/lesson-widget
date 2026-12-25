package com.example.lessonwidget

import android.content.Context
import android.os.PowerManager
import android.os.SystemClock
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import java.time.LocalDate
import kotlinx.coroutines.delay

@Composable
fun FocusDialog(onClose: () -> Unit) {
    val ctx = LocalContext.current
    val owner = LocalLifecycleOwner.current
    var total by remember { mutableStateOf(0L) }      // 0 — стройка не начата
    var saved by remember { mutableStateOf(0L) }      // уже отработано
    var since by remember { mutableStateOf(0L) }      // 0 — пауза
    var now by remember { mutableStateOf(SystemClock.elapsedRealtime()) }
    var note by remember { mutableStateOf("") }

    val worked = saved + if (since > 0L) now - since else 0L
    val progress = if (total > 0L) (worked.toFloat() / total).coerceIn(0f, 1f) else 0f
    val done = total > 0L && progress >= 1f
    val running = total > 0L && !done

    // вышел в другое приложение: стройка встаёт. Выключенный экран не считается.
    DisposableEffect(owner) {
        val observer = LifecycleEventObserver { _, event ->
            val power = ctx.getSystemService(Context.POWER_SERVICE) as PowerManager
            val time = SystemClock.elapsedRealtime()
            if (event == Lifecycle.Event.ON_STOP && since > 0L && power.isInteractive && saved + time - since < total) {
                saved += time - since
                since = 0L
            }
            if (event == Lifecycle.Event.ON_START && total > 0L && since == 0L) {
                since = time
                now = time
                note = "Стройка стояла, пока тебя не было."
            }
        }
        owner.lifecycle.addObserver(observer)
        onDispose { owner.lifecycle.removeObserver(observer) }
    }

    LaunchedEffect(running) {
        while (running) {
            now = SystemClock.elapsedRealtime()
            delay(500)
        }
    }

    // монеты: не больше трёх домиков в день
    LaunchedEffect(done) {
        if (done) {
            val before = Coins.balance(ctx)
            val amount = (total / 120_000L).toInt()
            var n = 1
            while (n <= 3 && Coins.balance(ctx) == before) {
                Coins.reward(ctx, "f:${LocalDate.now()}:$n", amount)
                n++
            }
            note = if (Coins.balance(ctx) > before) "Домик готов! +$amount монет."
            else "Домик готов! Монеты за сегодня уже получены."
        }
    }

    Dialog(
        onDismissRequest = { if (!running) onClose() },
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Column(
            Modifier.fillMaxSize().background(Color(0xFF101C2E)).systemBarsPadding().padding(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text("Фокус-таймер", color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.SemiBold)
            Canvas(Modifier.fillMaxWidth().height(260.dp)) { drawHouse(progress) }
            Canvas(Modifier.size(100.dp, 120.dp)) {
                drawMascot(MascotPrefs.id, 0f, false, 1f, true, "happy", MascotPrefs.outfit())
            }
            if (total == 0L) {
                Text("Сколько будем делать уроки?", color = Color.White)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(10, 20, 30).forEach { minutes ->
                        Button(onClick = {
                            MascotPrefs.load(ctx)
                            now = SystemClock.elapsedRealtime()
                            since = now
                            total = minutes * 60_000L
                        }) { Text("$minutes мин") }
                    }
                }
            } else if (!done) {
                val left = ((total - worked) / 1000L).coerceAtLeast(0L)
                Text("%d:%02d".format(left / 60, left % 60), color = Color.White, fontSize = 44.sp)
            }
            if (note.isNotEmpty()) Text(note, color = Color.White)
            TextButton(onClick = onClose) { Text(if (running) "Бросить стройку" else "Закрыть") }
        }
    }
}

/** Домик растёт по мере работы: фундамент, стены, крыша, дверь, окно, труба. */
private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawHouse(p: Float) {
    val w = size.width
    val h = size.height
    drawRect(Color(0xFF3E7D4A), Offset(0f, h * 0.92f), Size(w, h * 0.08f))
    if (p > 0f) drawRect(Color(0xFF8D8D93), Offset(w * 0.2f, h * 0.86f), Size(w * 0.6f, h * 0.06f))
    val wall = ((p - 0.05f) / 0.5f).coerceIn(0f, 1f) * h * 0.4f
    drawRect(Color(0xFFD9A066), Offset(w * 0.22f, h * 0.86f - wall), Size(w * 0.56f, wall))
    if (p >= 0.65f) {
        val roof = Path().apply {
            moveTo(w * 0.16f, h * 0.46f)
            lineTo(w * 0.5f, h * 0.16f)
            lineTo(w * 0.84f, h * 0.46f)
            close()
        }
        drawPath(roof, Color(0xFFC0473A))
    }
    if (p >= 0.75f) drawRect(Color(0xFF6D4426), Offset(w * 0.44f, h * 0.66f), Size(w * 0.12f, h * 0.2f))
    if (p >= 0.85f) {
        drawRect(Color(0xFFFFE38A), Offset(w * 0.27f, h * 0.55f), Size(w * 0.12f, h * 0.12f))
        drawRect(Color(0xFFFFE38A), Offset(w * 0.61f, h * 0.55f), Size(w * 0.12f, h * 0.12f))
    }
    if (p >= 1f) {
        drawRect(Color(0xFF8D4A2F), Offset(w * 0.66f, h * 0.18f), Size(w * 0.07f, h * 0.17f))
        for (i in 1..3) {
            drawCircle(Color.White.copy(alpha = 0.6f), h * 0.02f * i, Offset(w * (0.69f + 0.04f * i), h * (0.18f - 0.045f * i)))
        }
    }
}
