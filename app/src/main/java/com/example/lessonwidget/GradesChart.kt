package com.example.lessonwidget

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private fun gradeColor(v: Float): Color = when {
    v >= 4.5f -> Color(0xFF4CD964)
    v >= 3.5f -> Color(0xFF9BE15D)
    v >= 2.5f -> Color(0xFFFFC145)
    else -> Color(0xFFFF5A5F)
}

private fun trendText(list: List<Grade>): String {
    if (list.size < 4) return "Оценок пока мало, чтобы судить о динамике."
    val last = GradeMath.avg(list.takeLast(3)) ?: return ""
    val before = GradeMath.avg(list.dropLast(3)) ?: return ""
    val diff = last - before
    return when {
        diff > 0.3 -> "📈 Растёт: последние оценки выше прежних."
        diff < -0.3 -> "📉 Просело: последние оценки ниже прежних."
        else -> "➡️ Держится ровно."
    }
}

/** Вкладка «График» на экране оценок. */
@Composable
fun GradesChartView(store: ScheduleStore, all: Map<String, List<Grade>>, subjects: List<String>) {
    var sel by remember { mutableStateOf<String?>(null) }
    val withGrades = subjects.filter { (all[it] ?: emptyList()).isNotEmpty() }

    if (withGrades.isEmpty()) {
        Text(
            "Оценок пока нет, поэтому графика не будет. Они появятся из уведомлений «Моей школы» " +
                "или после импорта файла.",
            color = Color.White.copy(alpha = 0.7f)
        )
        return
    }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(selected = sel == null, onClick = { sel = null }, label = { Text("Все предметы") })
            withGrades.forEach { s ->
                FilterChip(
                    selected = sel == s,
                    onClick = { sel = s },
                    label = { Text(store.emojiFor(s) + " " + s) }
                )
            }
        }

        val current = sel
        if (current == null) {
            val rows = withGrades.mapNotNull { s -> GradeMath.avg(all[s] ?: emptyList())?.let { s to it } }
                .sortedByDescending { it.second }
            GlassCard {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Средний балл по предметам", fontWeight = FontWeight.Bold)
                    rows.forEach { (s, avg) ->
                        Column {
                            Row {
                                Text(s, Modifier.weight(1f), fontSize = 13.sp)
                                Text(GradeMath.text(avg), fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                            }
                            Box(
                                Modifier.fillMaxWidth().height(10.dp).clip(RoundedCornerShape(5.dp))
                                    .background(Color.White.copy(alpha = 0.12f))
                            ) {
                                Box(
                                    Modifier.fillMaxWidth(((avg - 2.0) / 3.0).toFloat().coerceIn(0.04f, 1f))
                                        .fillMaxHeight()
                                        .clip(RoundedCornerShape(5.dp))
                                        .background(gradeColor(avg.toFloat()))
                                )
                            }
                        }
                    }
                }
            }
            val timed = all.values.flatten().filter { it.time > 0 }.sortedBy { it.time }
            if (timed.size >= 3) {
                GlassCard {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Как менялся средний балл", fontWeight = FontWeight.Bold)
                        GradeLine(timed)
                        Text(trendText(timed), fontSize = 12.sp, color = Color.White.copy(alpha = 0.8f))
                    }
                }
            }
            WeekShareButton(store)
        } else {
            val list = all[current] ?: emptyList()
            GlassCard {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(store.emojiFor(current) + " " + current, fontWeight = FontWeight.Bold)
                    GradeLine(list)
                    GradeMath.avg(list)?.let {
                        Text(
                            "Оценок: ${list.size}, средний балл: ${GradeMath.text(it)}",
                            fontSize = 13.sp
                        )
                    }
                    Text(trendText(list), fontSize = 12.sp, color = Color.White.copy(alpha = 0.8f))
                }
            }
        }
    }
}

/** Точки — оценки, белая линия — как менялся средний балл. */
@Composable
private fun GradeLine(list: List<Grade>) {
    val n = list.size
    val running = remember(list) {
        var s = 0.0
        var w = 0
        list.map {
            s += it.value * it.weight
            w += it.weight
            (s / w).toFloat()
        }
    }
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Canvas(Modifier.fillMaxWidth().height(190.dp)) {
            if (n == 0) return@Canvas
            val padL = 26.dp.toPx()
            val padR = 10.dp.toPx()
            val padT = 10.dp.toPx()
            val padB = 10.dp.toPx()
            val w = size.width - padL - padR
            val h = size.height - padT - padB
            fun y(v: Float) = padT + h * (1f - (v - 2f) / 3f)
            fun x(i: Int) = if (n <= 1) padL + w / 2f else padL + w * i / (n - 1f)

            val paint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
                color = 0xB3FFFFFF.toInt()
                textSize = 11.dp.toPx()
                textAlign = android.graphics.Paint.Align.RIGHT
            }
            for (g in 2..5) {
                val gy = y(g.toFloat())
                drawLine(Color.White.copy(alpha = 0.14f), Offset(padL, gy), Offset(padL + w, gy), strokeWidth = 1.dp.toPx())
                drawContext.canvas.nativeCanvas.drawText(g.toString(), padL - 6.dp.toPx(), gy + 4.dp.toPx(), paint)
            }
            if (n >= 2) {
                val path = Path().apply {
                    moveTo(x(0), y(running[0]))
                    for (i in 1 until n) lineTo(x(i), y(running[i]))
                }
                drawPath(
                    path, Color.White.copy(alpha = 0.9f),
                    style = Stroke(width = 2.5.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
                )
            }
            for (i in 0 until n) {
                val v = list[i].value.toFloat()
                drawCircle(gradeColor(v), 5.dp.toPx(), Offset(x(i), y(v)))
            }
            drawCircle(Color.White, 4.dp.toPx(), Offset(x(n - 1), y(running[n - 1])))
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("● оценки", fontSize = 11.sp, color = Color(0xFF9BE15D))
            Text("━ средний балл сейчас ${GradeMath.text(running.last().toDouble())}", fontSize = 11.sp, color = Color.White.copy(alpha = 0.85f))
        }
    }
}
