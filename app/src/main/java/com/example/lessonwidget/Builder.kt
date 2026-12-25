package com.example.lessonwidget

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt

/**
 * Герой ходит за вещами и приносит их. По очереди: со склада слева
 * и из-за правого края экрана (тогда он пропадает и возвращается с грузом).
 */
@Composable
fun BuilderHero(active: Boolean, showPile: Boolean, modifier: Modifier = Modifier) {
    var t by remember { mutableFloatStateOf(0f) }
    LaunchedEffect(active) {
        var last = 0L
        while (active) {
            withFrameMillis { now ->
                if (last != 0L) t += (now - last).coerceAtMost(100L) / 1000f
                last = now
            }
        }
    }
    BoxWithConstraints(modifier.fillMaxWidth().height(120.dp).clipToBounds()) {
        val density = LocalDensity.current
        val width = constraints.maxWidth.toFloat()
        val hero = with(density) { 100.dp.toPx() }
        val work = (width - hero) / 2f

        val cycle = (t / 8f).toInt()
        val u = (t % 8f) / 8f
        val outside = cycle % 2 == 1
        val source = if (outside) width + hero * 0.3f else 0f

        val going = u < 0.4f
        val back = u >= 0.5f && u < 0.9f
        val x = when {
            going -> work + (source - work) * (u / 0.4f)
            u < 0.5f -> source
            back -> source + (work - source) * ((u - 0.5f) / 0.4f)
            else -> work
        }
        val walking = active && (going || back)
        val right = if (going) source > work else work > source
        val carrying = u >= 0.5f && u < 0.95f

        if (showPile) {
            Canvas(Modifier.fillMaxSize()) {
                val s = hero / 100f
                for (i in 0 until 3) {
                    drawRect(Color(0xFFC0673A), Offset((8f + i * 14f) * s, 108f * s), Size(12f * s, 8f * s))
                }
                drawRect(Color(0xFFB98A55), Offset(10f * s, 101f * s), Size(36f * s, 6f * s))
            }
        }
        Canvas(Modifier.size(100.dp, 120.dp).offset { IntOffset(x.roundToInt(), 0) }) {
            val mood = if (active && u >= 0.9f) "happy" else "idle"
            drawDressed(MascotPrefs.id, MascotPrefs.outfit(), Wear.crown, Wear.tie) { dressed ->
                drawMascot(MascotPrefs.id, t * 9f, walking, t, right, mood, dressed, 0)
            }
            if (carrying) drawLoad(cycle % 4)
        }
    }
}

/** Груз в руках: кирпичи, доски, окно или черепица. */
private fun DrawScope.drawLoad(kind: Int) {
    scale(size.width / 100f, size.width / 100f, pivot = Offset.Zero) {
        when (kind) {
            0 -> for (i in 0 until 3) {
                drawRect(Color(0xFFC0673A), Offset(32f, 62f + i * 8f), Size(36f, 7f))
            }
            1 -> for (i in 0 until 3) {
                drawRect(Color(0xFFB98A55), Offset(18f, 66f + i * 6f), Size(64f, 4.5f))
            }
            2 -> {
                drawRect(Color.White, Offset(34f, 58f), Size(32f, 30f))
                drawRect(Color(0xFF6EC1FF), Offset(37f, 61f), Size(26f, 24f))
                drawLine(Color.White, Offset(50f, 61f), Offset(50f, 85f), 3f)
            }
            else -> {
                drawRect(Color(0xFF8D5A3A), Offset(30f, 64f), Size(40f, 20f))
                for (i in 0 until 4) drawCircle(Color(0xFFC0473A), 6f, Offset(35f + i * 10f, 64f))
            }
        }
    }
}
