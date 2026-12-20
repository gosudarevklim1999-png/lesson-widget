package com.example.lessonwidget

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import java.time.LocalDateTime

/** Какая часть текущего урока уже прошла (0..1). Если сейчас не урок, возвращает null. */
fun currentProgress(lessons: List<Lesson>, now: LocalDateTime): Float? {
    val nowMin = now.hour * 60 + now.minute
    val cur = ScheduleLogic.compute(lessons, now.dayOfWeek.value, nowMin).current ?: return null
    val total = (cur.endMin - cur.startMin).coerceAtLeast(1)
    return ((nowMin + now.second / 60f - cur.startMin) / total).coerceIn(0f, 1f)
}

/** Тонкая закруглённая полоска прогресса для виджета (картинкой, чтобы работал любой цвет). */
fun progressBitmap(fill: Float, trackColor: Int, barColor: Int): Bitmap {
    val w = 240
    val h = 10
    val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
    val c = Canvas(bmp)
    val p = Paint(Paint.ANTI_ALIAS_FLAG)
    p.color = trackColor
    c.drawRoundRect(0f, 0f, w.toFloat(), h.toFloat(), h / 2f, h / 2f, p)
    val fw = (w * fill.coerceIn(0f, 1f)).coerceAtLeast(h.toFloat())
    p.color = barColor
    c.drawRoundRect(0f, 0f, fw, h.toFloat(), h / 2f, h / 2f, p)
    return bmp
}
