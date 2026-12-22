package com.example.lessonwidget

import android.content.Context
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import kotlin.math.ceil
import kotlin.math.hypot
import kotlin.random.Random
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** Рекорды мини-игр. Общие для устройства. */
object GameScores {
    private fun prefs(ctx: Context) =
        ctx.applicationContext.getSharedPreferences("mascot_games", Context.MODE_PRIVATE)

    fun best(ctx: Context, game: String): Int = prefs(ctx).getInt(game, 0)

    fun setBest(ctx: Context, game: String, value: Int) {
        prefs(ctx).edit().putInt(game, value).apply()
    }
}

/** Карточка в настройках: кнопки игр и рекорды. */
@Composable
fun GamesCard() {
    val ctx = LocalContext.current
    var open by remember { mutableIntStateOf(0) } // 0 нет, 1 снежинки, 2 повтори за мной
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("Игры с аватаром", fontWeight = FontWeight.SemiBold)
        Text(
            "Дважды нажми на аватара, чтобы погладить его. А здесь можно поиграть.",
            fontSize = 12.sp, color = Color.White.copy(alpha = 0.7f)
        )
        OutlinedButton(onClick = { open = 1 }, modifier = Modifier.fillMaxWidth()) {
            Text("Поймай снежинки · рекорд ${GameScores.best(ctx, "catch")}")
        }
        OutlinedButton(onClick = { open = 2 }, modifier = Modifier.fillMaxWidth()) {
            Text("Повтори за мной · рекорд ${GameScores.best(ctx, "simon")}")
        }
    }
    if (open == 1) GameDialog(onClose = { open = 0 }) { CatchGame { open = 0 } }
    if (open == 2) GameDialog(onClose = { open = 0 }) { SimonGame { open = 0 } }
}

@Composable
private fun GameDialog(onClose: () -> Unit, content: @Composable () -> Unit) {
    Dialog(onDismissRequest = onClose, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(modifier = Modifier.fillMaxSize(), color = Color(0xFF0B1E2B), contentColor = Color.White) {
            content()
        }
    }
}

/** Аватар, который живёт в игре и реагирует на успехи и промахи. */
@Composable
private fun AvatarView(mood: String, modifier: Modifier) {
    var t by remember { mutableFloatStateOf(0f) }
    LaunchedEffect(Unit) {
        var last = 0L
        while (true) {
            withFrameNanos { now ->
                if (last != 0L) t += ((now - last) / 1_000_000_000f).coerceAtMost(0.05f)
                last = now
            }
        }
    }
    Canvas(modifier) {
        drawMascot(MascotPrefs.id, t * 2f, false, t, true, mood, MascotPrefs.outfit(), 0)
    }
}

// ───────────────────────── Игра 1: поймай снежинки ─────────────────────────

private data class Item(val id: Int, val x: Float, val y: Float, val v: Float, val kind: Int)

private fun DrawScope.drawFlake(c: Offset, r: Float, color: Color) {
    for (k in 0 until 3) {
        rotate(k * 60f, pivot = c) {
            drawLine(color, Offset(c.x, c.y - r), Offset(c.x, c.y + r), strokeWidth = r * 0.16f, cap = StrokeCap.Round)
        }
    }
    drawCircle(color, r * 0.18f, c)
}

private fun DrawScope.drawGoldStar(c: Offset, r: Float) {
    val s = r * 1.1f
    val star = Path().apply {
        moveTo(c.x, c.y - s)
        lineTo(c.x + s * 0.3f, c.y - s * 0.3f)
        lineTo(c.x + s, c.y)
        lineTo(c.x + s * 0.3f, c.y + s * 0.3f)
        lineTo(c.x, c.y + s)
        lineTo(c.x - s * 0.3f, c.y + s * 0.3f)
        lineTo(c.x - s, c.y)
        lineTo(c.x - s * 0.3f, c.y - s * 0.3f)
        close()
    }
    drawPath(star, Color(0xFFFFD34D))
}

@Composable
private fun CatchGame(onClose: () -> Unit) {
    val ctx = LocalContext.current
    val dens = LocalDensity.current
    var phase by remember { mutableIntStateOf(0) } // 0 старт, 1 игра, 2 конец
    var score by remember { mutableIntStateOf(0) }
    var timeLeft by remember { mutableFloatStateOf(30f) }
    var elapsed by remember { mutableFloatStateOf(0f) }
    var items by remember { mutableStateOf(listOf<Item>()) }
    var mood by remember { mutableStateOf("idle") }
    var moodUntil by remember { mutableFloatStateOf(0f) }
    var best by remember { mutableIntStateOf(GameScores.best(ctx, "catch")) }
    var area by remember { mutableStateOf(IntSize.Zero) }
    var nextId by remember { mutableIntStateOf(0) }

    fun start() {
        score = 0
        timeLeft = 30f
        elapsed = 0f
        moodUntil = 0f
        items = emptyList()
        mood = "idle"
        phase = 1
    }

    LaunchedEffect(phase) {
        if (phase != 1) return@LaunchedEffect
        var last = 0L
        var spawn = 0.3f
        while (phase == 1) {
            withFrameNanos { now ->
                val dt = if (last == 0L) 0f else ((now - last) / 1_000_000_000f).coerceAtMost(0.05f)
                last = now
                elapsed += dt
                timeLeft -= dt
                spawn -= dt
                val w = area.width.toFloat()
                val h = area.height.toFloat()
                if (spawn <= 0f && w > 0f) {
                    spawn = (0.6f - elapsed * 0.012f).coerceAtLeast(0.28f)
                    val pad = with(dens) { 40.dp.toPx() }
                    val roll = Random.nextFloat()
                    val kind = if (roll < 0.72f) 0 else if (roll < 0.84f) 1 else 2
                    val speed = with(dens) { 150.dp.toPx() } * (1f + elapsed / 40f) * (0.8f + Random.nextFloat() * 0.6f)
                    items = items + Item(nextId, pad + Random.nextFloat() * (w - 2 * pad), -pad, speed, kind)
                    nextId += 1
                }
                items = items.map { it.copy(y = it.y + it.v * dt) }.filter { it.y < h + 80f }
                if (elapsed > moodUntil) mood = "idle"
                if (timeLeft <= 0f) {
                    timeLeft = 0f
                    phase = 2
                    if (score > best) {
                        best = score
                        GameScores.setBest(ctx, "catch", score)
                    }
                    mood = if (score >= 25) "happy" else "idle"
                }
            }
        }
    }

    Box(
        Modifier.fillMaxSize()
            .onSizeChanged { area = it }
            .pointerInput(Unit) {
                detectTapGestures { tap ->
                    if (phase != 1) return@detectTapGestures
                    val reach = 46.dp.toPx()
                    val hit = items.minByOrNull { hypot(it.x - tap.x, it.y - tap.y) } ?: return@detectTapGestures
                    if (hypot(hit.x - tap.x, hit.y - tap.y) > reach) return@detectTapGestures
                    items = items.filter { it.id != hit.id }
                    when (hit.kind) {
                        0 -> {
                            score += 1
                            mood = "happy"
                        }
                        1 -> {
                            score += 5
                            mood = "happy"
                        }
                        else -> {
                            score = (score - 2).coerceAtLeast(0)
                            mood = "sad"
                        }
                    }
                    moodUntil = elapsed + 0.8f
                }
            }
    ) {
        Canvas(Modifier.fillMaxSize()) {
            val r = 20.dp.toPx()
            items.forEach { item ->
                val c = Offset(item.x, item.y)
                when (item.kind) {
                    0 -> drawFlake(c, r, Color.White)
                    1 -> drawGoldStar(c, r)
                    else -> {
                        drawCircle(Color(0xFF2B2B2F), r * 0.8f, c)
                        drawCircle(Color(0xFF6B6B73), r * 0.8f, c, style = Stroke(width = r * 0.12f))
                    }
                }
            }
        }

        Row(Modifier.fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Счёт: $score", fontSize = 22.sp, fontWeight = FontWeight.Bold)
                Text("Рекорд: $best", fontSize = 12.sp, color = Color.White.copy(alpha = 0.7f))
            }
            Text("${ceil(timeLeft).toInt()} с", fontSize = 20.sp, fontWeight = FontWeight.SemiBold)
            TextButton(onClick = onClose) { Text("Закрыть") }
        }

        AvatarView(
            mood,
            Modifier.align(Alignment.BottomCenter).padding(bottom = 16.dp).size(84.dp, 101.dp)
        )

        if (phase != 1) {
            Column(
                Modifier.align(Alignment.Center).padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    if (phase == 0) "Поймай снежинки!" else "Время вышло!",
                    fontSize = 26.sp, fontWeight = FontWeight.Bold
                )
                Text(
                    if (phase == 0)
                        "Нажимай на снежинки (+1) и золотые звёздочки (+5). Чёрные угольки отнимают 2 очка. Играем 30 секунд."
                    else
                        "Ты набрал $score. " + if (score > 0 && score >= best) "Это рекорд!" else "Рекорд: $best.",
                    textAlign = TextAlign.Center
                )
                Button(onClick = { start() }) { Text(if (phase == 0) "Играть" else "Ещё раз") }
            }
        }
    }
}

// ───────────────────────── Игра 2: повтори за мной ─────────────────────────

@Composable
private fun SimonPad(color: Color, lit: Boolean, modifier: Modifier, onTap: () -> Unit) {
    Box(
        modifier.aspectRatio(1f).clip(RoundedCornerShape(24.dp))
            .background(color.copy(alpha = if (lit) 1f else 0.35f))
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { onTap() }
    )
}

@Composable
private fun SimonGame(onClose: () -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var state by remember { mutableIntStateOf(0) } // 0 старт, 1 игра, 2 конец
    var seq by remember { mutableStateOf(listOf<Int>()) }
    var showing by remember { mutableStateOf(false) }
    var lit by remember { mutableIntStateOf(-1) }
    var input by remember { mutableIntStateOf(0) }
    var mood by remember { mutableStateOf("idle") }
    var best by remember { mutableIntStateOf(GameScores.best(ctx, "simon")) }
    val colors = listOf(Color(0xFF4CD964), Color(0xFFFF5A5F), Color(0xFFFFC145), Color(0xFF3DA9FC))

    // показываем последовательность
    LaunchedEffect(seq, showing) {
        if (state == 1 && showing) {
            delay(600)
            for (p in seq) {
                lit = p
                delay(450)
                lit = -1
                delay(200)
            }
            showing = false
            mood = "idle"
        }
    }

    fun start() {
        seq = listOf(Random.nextInt(4))
        input = 0
        state = 1
        showing = true
        mood = "idle"
    }

    fun tap(pad: Int) {
        if (state != 1 || showing) return
        scope.launch {
            lit = pad
            delay(160)
            lit = -1
        }
        if (pad == seq[input]) {
            input += 1
            if (input == seq.size) {
                mood = "happy"
                input = 0
                seq = seq + Random.nextInt(4)
                showing = true
            }
        } else {
            val result = seq.size - 1
            if (result > best) {
                best = result
                GameScores.setBest(ctx, "simon", result)
            }
            state = 2
            mood = "sad"
        }
    }

    Column(
        Modifier.fillMaxSize().padding(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Раунд: ${if (state == 0) 0 else seq.size}", fontSize = 22.sp, fontWeight = FontWeight.Bold)
                Text("Рекорд: $best", fontSize = 12.sp, color = Color.White.copy(alpha = 0.7f))
            }
            TextButton(onClick = onClose) { Text("Закрыть") }
        }

        AvatarView(mood, Modifier.size(110.dp, 132.dp))

        Text(
            when {
                state == 0 -> "Запомни, какие кнопки загорятся, и повтори по порядку. С каждым раундом их больше."
                state == 2 -> "Ошибка! Ты прошёл раундов: ${seq.size - 1}."
                showing -> "Смотри внимательно…"
                else -> "Теперь повтори!"
            },
            textAlign = TextAlign.Center
        )

        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            SimonPad(colors[0], lit == 0, Modifier.weight(1f)) { tap(0) }
            SimonPad(colors[1], lit == 1, Modifier.weight(1f)) { tap(1) }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            SimonPad(colors[2], lit == 2, Modifier.weight(1f)) { tap(2) }
            SimonPad(colors[3], lit == 3, Modifier.weight(1f)) { tap(3) }
        }

        if (state != 1) {
            Button(onClick = { start() }) { Text(if (state == 0) "Играть" else "Ещё раз") }
        }
    }
}
