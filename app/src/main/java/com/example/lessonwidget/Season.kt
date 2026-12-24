package com.example.lessonwidget

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.unit.dp
import java.time.LocalDate
import kotlin.math.sin
import kotlin.random.Random

/** Время года и праздники. Определяются по дате сами. */
enum class Season { WINTER, SPRING, SUMMER, AUTUMN, NEW_YEAR, HALLOWEEN }

object Seasons {
    private var key = -1
    private var cached = Season.WINTER

    /** Текущий сезон. Пересчитывается раз в час. */
    fun current(): Season {
        val k = (System.currentTimeMillis() / 3_600_000L).toInt()
        if (k != key) {
            key = k
            cached = compute(LocalDate.now())
        }
        return cached
    }

    fun compute(d: LocalDate): Season {
        val m = d.monthValue
        val day = d.dayOfMonth
        return when {
            (m == 12 && day >= 20) || (m == 1 && day <= 10) -> Season.NEW_YEAR
            (m == 10 && day >= 25) || (m == 11 && day == 1) -> Season.HALLOWEEN
            m == 12 || m == 1 || m == 2 -> Season.WINTER
            m in 3..5 -> Season.SPRING
            m in 6..8 -> Season.SUMMER
            else -> Season.AUTUMN
        }
    }

    fun winterLike(): Boolean = current().let { it == Season.WINTER || it == Season.NEW_YEAR }
}

private class Particle(
    val x: Float, val phase: Float, val speed: Int, val sizeDp: Float,
    val rot0: Float, val rotDir: Int, val swayDp: Float, val alpha: Float, val tone: Int
)

private val PARTICLES: List<Particle> = run {
    val r = Random(11)
    List(34) {
        val size = 4f + r.nextFloat() * 9f
        Particle(
            x = r.nextFloat(),
            phase = r.nextFloat(),
            speed = if (size > 9f) 3 else if (size > 6f) 2 else 1,
            sizeDp = size,
            rot0 = r.nextFloat() * 360f,
            rotDir = if (r.nextBoolean()) 1 else -1,
            swayDp = 8f + r.nextFloat() * 18f,
            alpha = 0.45f + r.nextFloat() * 0.45f,
            tone = r.nextInt(4)
        )
    }
}

private val AUTUMN_COLORS = listOf(Color(0xFFE8793A), Color(0xFFD9453B), Color(0xFFC99A2E), Color(0xFF8C5A2B))
private val SPRING_COLORS = listOf(Color(0xFFF7B6D2), Color(0xFFFFFFFF), Color(0xFFF9D6E6), Color(0xFFCDEBA8))
private val HALLOWEEN_COLORS = listOf(Color(0xFFFF8A2B), Color(0xFF8E5BD6), Color(0xFFFF8A2B), Color(0xFF2B1B3D))

/** Фон приложения: зимой падает снег, в другие сезоны листья, лепестки, светлячки или летучие мыши. */
@Composable
fun SeasonOverlay(modifier: Modifier = Modifier) {
    val season = remember { Seasons.current() }
    if (season == Season.WINTER || season == Season.NEW_YEAR) {
        SnowOverlay(modifier)
        return
    }
    val t by rememberInfiniteTransition(label = "season").animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(durationMillis = 26000, easing = LinearEasing)),
        label = "t"
    )
    Canvas(modifier.fillMaxSize()) {
        val w = size.width
        val h = size.height
        for (p in PARTICLES) {
            val r = p.sizeDp.dp.toPx()
            val prog = (p.phase + t * p.speed) % 1f
            val x = p.x * w + sin(2.0 * Math.PI * (t * p.speed + p.phase)).toFloat() * p.swayDp.dp.toPx()
            val c: Offset
            when (season) {
                Season.SUMMER -> {
                    // светлячки поднимаются вверх
                    c = Offset(x, h - prog * (h + 2 * r) + r)
                    val glow = Color(0xFFFFE680)
                    val pulse = 0.5f + 0.5f * sin(2.0 * Math.PI * (t * 6f + p.phase)).toFloat()
                    drawCircle(glow.copy(alpha = p.alpha * 0.25f * pulse), r * 1.6f, c)
                    drawCircle(glow.copy(alpha = p.alpha * (0.5f + 0.5f * pulse)), r * 0.45f, c)
                }
                Season.AUTUMN -> {
                    c = Offset(x, prog * (h + 2 * r) - r)
                    val col = AUTUMN_COLORS[p.tone].copy(alpha = p.alpha)
                    rotate(p.rot0 + 360f * t * p.rotDir, pivot = c) {
                        drawOval(col, Offset(c.x - r * 0.55f, c.y - r), Size(r * 1.1f, r * 2f))
                        drawLine(col, Offset(c.x, c.y + r * 0.6f), Offset(c.x, c.y + r * 1.3f), strokeWidth = 1.5f, cap = StrokeCap.Round)
                    }
                }
                Season.SPRING -> {
                    c = Offset(x, prog * (h + 2 * r) - r)
                    val col = SPRING_COLORS[p.tone].copy(alpha = p.alpha)
                    rotate(p.rot0 + 240f * t * p.rotDir, pivot = c) {
                        drawOval(col, Offset(c.x - r * 0.45f, c.y - r * 0.8f), Size(r * 0.9f, r * 1.6f))
                    }
                }
                else -> {
                    // Хеллоуин: летучие мыши и тыквенные огоньки
                    c = Offset(x, prog * (h + 2 * r) - r)
                    if (p.tone == 0 || p.tone == 3) {
                        val bat = Path().apply {
                            moveTo(c.x - r * 1.3f, c.y)
                            quadraticBezierTo(c.x - r * 0.6f, c.y - r * 1.0f, c.x, c.y - r * 0.2f)
                            quadraticBezierTo(c.x + r * 0.6f, c.y - r * 1.0f, c.x + r * 1.3f, c.y)
                            quadraticBezierTo(c.x + r * 0.6f, c.y + r * 0.2f, c.x, c.y + r * 0.6f)
                            quadraticBezierTo(c.x - r * 0.6f, c.y + r * 0.2f, c.x - r * 1.3f, c.y)
                            close()
                        }
                        drawPath(bat, Color(0xFF2B1B3D).copy(alpha = p.alpha))
                    } else {
                        drawCircle(HALLOWEEN_COLORS[p.tone].copy(alpha = p.alpha * 0.8f), r * 0.55f, c)
                    }
                }
            }
        }
    }
}
