package com.example.lessonwidget

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke

/** Питомец из яйца. Растёт от всех заработанных монет, потраченные тоже считаются. */
object Pet {
    private val steps = listOf(0, 30, 80, 200, 400)
    private val names = listOf("Яйцо", "Яйцо треснуло", "Дракончик-малыш", "Дракончик подрос", "Большой дракон")

    fun warmth(balance: Int, owned: Set<String>) =
        balance + Coins.items.filter { it.id in owned }.sumOf { it.price }

    fun stage(warmth: Int) = steps.indexOfLast { warmth >= it }.coerceAtLeast(0)

    fun status(warmth: Int): String {
        val s = stage(warmth)
        return if (s == steps.lastIndex) "🐉 ${names[s]}"
        else "🐣 ${names[s]} · тепло $warmth из ${steps[s + 1]}"
    }
}

/** Рисует питомца: (x, y) — точка на полу под ним. */
internal fun DrawScope.drawPet(stage: Int, x: Float, y: Float) {
    val u = size.height / 100f
    if (stage < 2) {
        drawOval(Color(0xFFFFF4D6), Offset(x - 9 * u, y - 24 * u), Size(18 * u, 24 * u))
        drawCircle(Color(0xFF7BC67E), 2.5f * u, Offset(x - 3 * u, y - 15 * u))
        drawCircle(Color(0xFF7BC67E), 2f * u, Offset(x + 4 * u, y - 7 * u))
        if (stage == 1) {
            val crack = Path().apply {
                moveTo(x - 9 * u, y - 13 * u)
                lineTo(x - 4 * u, y - 17 * u)
                lineTo(x, y - 12 * u)
                lineTo(x + 4 * u, y - 17 * u)
                lineTo(x + 9 * u, y - 13 * u)
            }
            drawPath(crack, Color(0xFF6D4C41), style = Stroke(u))
        }
        return
    }
    val k = u * (1f + (stage - 2) * 0.3f)
    val green = if (stage == 4) Color(0xFF2E8B57) else Color(0xFF5CC46A)
    fun triangle(ax: Float, ay: Float, bx: Float, by: Float, cx: Float, cy: Float, color: Color) {
        val p = Path().apply {
            moveTo(x + ax * k, y + ay * k)
            lineTo(x + bx * k, y + by * k)
            lineTo(x + cx * k, y + cy * k)
            close()
        }
        drawPath(p, color)
    }
    triangle(4f, -6f, 19f, -3f, 6f, 0f, green)
    if (stage >= 3) {
        triangle(-5f, -13f, -20f, -26f, -13f, -6f, Color(0xFFF4A261))
        triangle(5f, -13f, 20f, -26f, 13f, -6f, Color(0xFFF4A261))
    }
    drawOval(green, Offset(x - 8 * k, y - 18 * k), Size(16 * k, 18 * k))
    drawOval(Color(0xFFFFE9A8), Offset(x - 5 * k, y - 12 * k), Size(10 * k, 11 * k))
    triangle(-7f, -28f, -6f, -37f, -2f, -30f, Color(0xFFFFD54F))
    triangle(7f, -28f, 6f, -37f, 2f, -30f, Color(0xFFFFD54F))
    drawCircle(green, 9 * k, Offset(x, y - 23 * k))
    listOf(-3.5f, 3.5f).forEach { dx ->
        drawCircle(Color.White, 2.6f * k, Offset(x + dx * k, y - 25 * k))
        drawCircle(Color.Black, 1.4f * k, Offset(x + dx * k, y - 25 * k))
    }
}
