package com.example.lessonwidget

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import java.io.File
import java.time.LocalDateTime
import java.time.ZoneId

private val MONTHS_SHORT = listOf("янв", "фев", "мар", "апр", "мая", "июн", "июл", "авг", "сен", "окт", "ноя", "дек")

private fun levelColor(v: Double): Int = when {
    v >= 4.5 -> 0xFF4CD964.toInt()
    v >= 3.5 -> 0xFF9BE15D.toInt()
    v >= 2.5 -> 0xFFFFC145.toInt()
    else -> 0xFFFF5A5F.toInt()
}

/** Картинка «Итоги недели»: средний балл, сколько каких оценок, лучший предмет, аватар. */
fun buildWeekCard(ctx: Context): Bitmap {
    val store = ScheduleStore(ctx)
    val all = store.grades()
    val now = LocalDateTime.now()
    val weekAgo = now.minusDays(7).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()

    var period: List<Pair<String, Grade>> =
        all.flatMap { (s, l) -> l.filter { it.time >= weekAgo }.map { s to it } }
    if (period.isEmpty()) {
        // у старых оценок нет времени: берём последние пять
        period = all.flatMap { (s, l) -> l.map { s to it } }.sortedBy { it.second.time }.takeLast(5)
    }
    val avg = GradeMath.avg(period.map { it.second })
    val counts = (5 downTo 2).map { v -> period.count { it.second.value == v } }
    val best = period.groupBy({ it.first }, { it.second })
        .mapNotNull { (s, l) -> GradeMath.avg(l)?.let { s to it } }
        .maxByOrNull { it.second }

    val w = 1080
    val h = 1350
    val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
    val c = Canvas(bmp)

    val bg = Paint()
    bg.shader = LinearGradient(0f, 0f, 0f, h.toFloat(), 0xFF0F2A3D.toInt(), 0xFF1F5A70.toInt(), Shader.TileMode.CLAMP)
    c.drawRect(0f, 0f, w.toFloat(), h.toFloat(), bg)

    fun text(s: String, size: Float, color: Int, y: Float, bold: Boolean = false) {
        val p = Paint(Paint.ANTI_ALIAS_FLAG)
        p.color = color
        p.textSize = size
        p.textAlign = Paint.Align.CENTER
        p.typeface = if (bold) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
        c.drawText(s, w / 2f, y, p)
    }

    val start = now.minusDays(6)
    text("Итоги недели", 78f, 0xFFFFFFFF.toInt(), 130f, true)
    text(
        "${start.dayOfMonth} ${MONTHS_SHORT[start.monthValue - 1]} – ${now.dayOfMonth} ${MONTHS_SHORT[now.monthValue - 1]}",
        40f, 0xB3FFFFFF.toInt(), 190f
    )

    if (avg == null) {
        text("Оценок за неделю пока нет", 54f, 0xFFFFFFFF.toInt(), 520f, true)
        text("Они появятся, когда придут уведомления из школы", 36f, 0xB3FFFFFF.toInt(), 590f)
    } else {
        text(GradeMath.text(avg), 230f, levelColor(avg), 450f, true)
        text("средний балл", 42f, 0xCCFFFFFF.toInt(), 510f)

        val labels = listOf("пятёрок", "четвёрок", "троек", "двоек")
        val colors = listOf(0xFF4CD964.toInt(), 0xFF9BE15D.toInt(), 0xFFFFC145.toInt(), 0xFFFF5A5F.toInt())
        val boxW = 220f
        val gap = 24f
        val left0 = (w - (4 * boxW + 3 * gap)) / 2f
        for (i in 0..3) {
            val l = left0 + i * (boxW + gap)
            val box = Paint(Paint.ANTI_ALIAS_FLAG)
            box.color = 0x22FFFFFF
            c.drawRoundRect(RectF(l, 590f, l + boxW, 790f), 36f, 36f, box)
            val num = Paint(Paint.ANTI_ALIAS_FLAG)
            num.color = colors[i]
            num.textSize = 96f
            num.textAlign = Paint.Align.CENTER
            num.typeface = Typeface.DEFAULT_BOLD
            c.drawText(counts[i].toString(), l + boxW / 2f, 700f, num)
            val lab = Paint(Paint.ANTI_ALIAS_FLAG)
            lab.color = 0xCCFFFFFF.toInt()
            lab.textSize = 34f
            lab.textAlign = Paint.Align.CENTER
            c.drawText(labels[i], l + boxW / 2f, 755f, lab)
        }
        if (best != null) {
            text("Лучший предмет: ${best.first} (${GradeMath.text(best.second)})", 42f, 0xFFFFFFFF.toInt(), 860f)
        }
        val message = when {
            avg >= 4.6 -> "Отличная неделя!"
            avg >= 4.0 -> "Хорошая неделя!"
            avg >= 3.5 -> "Неплохо, можно ещё лучше"
            else -> "Ничего, на следующей неделе подтянем!"
        }
        text(message, 50f, 0xFFFFE680.toInt(), 930f, true)
    }

    // аватар внизу
    val mascot = widgetMascotBitmap(ctx, store.loadLessonsEffective(), now, 330)
    c.drawBitmap(mascot, (w - mascot.width) / 2f, 960f, null)
    text("Lesson Widget", 30f, 0x80FFFFFF.toInt(), 1315f)
    return bmp
}

/** Сохраняет картинку и открывает «Поделиться». */
fun shareWeek(ctx: Context, bmp: Bitmap) {
    val dir = File(ctx.cacheDir, "updates").apply { mkdirs() }
    val file = File(dir, "week.png")
    file.outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
    val uri = FileProvider.getUriForFile(ctx, "${ctx.packageName}.fileprovider", file)
    val send = Intent(Intent.ACTION_SEND)
        .setType("image/png")
        .putExtra(Intent.EXTRA_STREAM, uri)
        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    ctx.startActivity(Intent.createChooser(send, "Поделиться итогами недели").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
}

/** Блок на вкладке «График»: показать итоги недели и отправить картинкой. */
@Composable
fun WeekShareButton(store: ScheduleStore) {
    val ctx = LocalContext.current
    var bmp by remember { mutableStateOf<Bitmap?>(null) }
    var preview by remember { mutableStateOf<ImageBitmap?>(null) }
    GlassCard {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("Итоги недели", fontWeight = FontWeight.Bold)
            Text(
                "Красивая картинка со средним баллом и оценками за неделю. Её можно отправить родителям.",
                fontSize = 12.sp, color = Color.White.copy(alpha = 0.75f)
            )
            val ready = preview
            if (ready != null) {
                Image(bitmap = ready, contentDescription = "Итоги недели", modifier = Modifier.fillMaxWidth())
            }
            Button(
                onClick = {
                    val b = buildWeekCard(ctx)
                    bmp = b
                    preview = b.asImageBitmap()
                },
                modifier = Modifier.fillMaxWidth()
            ) { Text(if (ready == null) "Показать итоги" else "Обновить") }
            val b = bmp
            if (b != null) {
                Button(onClick = { shareWeek(ctx, b) }, modifier = Modifier.fillMaxWidth()) { Text("Поделиться") }
            }
        }
    }
}
