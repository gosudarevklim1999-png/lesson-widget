package com.example.lessonwidget

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.offset
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

enum class Motion { ORBIT, RISE, BOUNCE, SWING }

/** Тема вопроса: по началу слов выбирается анимация вокруг аватара. */
enum class Topic(val icons: List<String>, val motion: Motion, val stems: List<String>) {
    MATH(listOf("➕", "📐", "➗"), Motion.ORBIT,
        listOf("матем", "дроб", "уравнен", "умнож", "делен", "раздел", "пример", "задач", "процент", "числ", "геометр", "площад")),
    SPACE(listOf("🪐", "🚀", "⭐"), Motion.ORBIT,
        listOf("космос", "космическ", "планет", "звезд", "луна", "луне", "луну", "марс", "солнц", "галакт", "ракет")),
    ANIMALS(listOf("🐶", "🐱", "🦖"), Motion.BOUNCE,
        listOf("животн", "собак", "щен", "кошк", "котик", "котен", "динозавр", "птиц", "рыб", "тигр", "медвед")),
    SPORT(listOf("⚽", "🏀", "🏒"), Motion.BOUNCE,
        listOf("спорт", "футбол", "хокке", "баскет", "бегать", "трениров", "физкульт", "физр")),
    MUSIC(listOf("🎵", "🎶", "🎸"), Motion.RISE,
        listOf("музык", "песн", "петь", "спой", "гитар")),
    FUN(listOf("😄", "🎉", "🤪"), Motion.SWING,
        listOf("шутк", "пошути", "анекдот", "смешн", "загадк", "игра", "поигра")),
    BOOKS(listOf("📚", "✏️", "💡"), Motion.SWING,
        listOf("русск", "литерат", "стих", "книг", "правил", "сочинен", "англ", "истори", "биолог", "географ")),
    CARE(listOf("💙", "🤗", "✨"), Motion.RISE,
        listOf("грустн", "скучно", "обидел", "плохо", "устал", "боюсь", "страшно"));

    companion object {
        fun detect(question: String): Topic? {
            val words = question.lowercase().replace('ё', 'е').split(Regex("[^а-яa-z]+"))
            return entries.firstOrNull { t -> words.any { w -> t.stems.any { w.startsWith(it) } } }
        }
    }
}

/** Значки вокруг аватара. Ставится в Box размером с аватара. */
@Composable
fun TopicEffect(topic: Topic) {
    val loop = rememberInfiniteTransition(label = "topic")
    val p by loop.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(2400, easing = LinearEasing), RepeatMode.Restart),
        label = "p"
    )
    topic.icons.forEachIndexed { i, icon ->
        val f = (p + i / 3f) % 1f
        val a = f * 6.2832f
        val x: Float
        val y: Float
        when (topic.motion) {
            Motion.ORBIT -> { x = cos(a) * 46f; y = sin(a) * 22f }
            Motion.RISE -> { x = (i - 1) * 40f + sin(a * 2) * 6f; y = 24f - f * 56f }
            Motion.BOUNCE -> { x = (i - 1) * 46f; y = 20f - abs(sin(a * 2)) * 34f }
            Motion.SWING -> { x = (i - 1) * 42f + sin(a) * 8f; y = -10f + cos(a * 2) * 10f }
        }
        Box(Modifier.offset(x.dp, y.dp), contentAlignment = Alignment.Center) {
            Text(icon, fontSize = 18.sp)
        }
    }
}

/** Костюм по теме. Рисуется поверх героя в его координатах 100×120. */
internal fun DrawScope.drawCostume(topic: Topic, id: String) {
    // верх головы, ширина головы, высота глаз, шея
    val top: Float
    val w: Float
    val eye: Float
    val neck: Float
    when (id) {
        "robot" -> { top = 22f; w = 40f; eye = 37f; neck = 52f }
        "cat", "fox", "penguin" -> { top = 18f; w = 38f; eye = if (id == "penguin") 36f else 38f; neck = 50f }
        else -> { top = 15f; w = 28f; eye = 27f; neck = 51f }
    }
    fun shape(color: Color, pts: List<Offset>) {
        val path = Path().apply {
            moveTo(pts[0].x, pts[0].y)
            for (i in 1 until pts.size) lineTo(pts[i].x, pts[i].y)
            close()
        }
        drawPath(path, color)
    }
    val dark = Color(0xFF25324A)
    val red = Color(0xFFE5533D)
    scale(size.width / 100f, size.width / 100f, pivot = Offset.Zero) {
        when (topic) {
            Topic.SPACE -> {
                val c = Offset(50f, eye + 1f)
                drawCircle(Color(0x446EC6FF), w * 0.8f, c)
                drawCircle(Color(0xFFE8EEF5), w * 0.8f, c, style = Stroke(3f))
                drawCircle(red, 3f, Offset(50f, c.y - w * 0.8f))
            }
            Topic.MATH -> {
                drawRect(dark, Offset(50f - w * 0.3f, top - 2f), Size(w * 0.6f, 8f))
                shape(dark, listOf(Offset(50f - w * 0.65f, top - 3f), Offset(50f, top - 11f),
                    Offset(50f + w * 0.65f, top - 3f), Offset(50f, top + 4f)))
                drawLine(Color(0xFFFFD54F), Offset(50f, top - 3f), Offset(50f + w * 0.55f, top + 10f), 1.6f)
            }
            Topic.SPORT -> {
                drawRect(red, Offset(50f - w * 0.5f, eye - 13f), Size(w, 5f))
                drawCircle(Color.White, 10f, Offset(80f, 106f))
                drawCircle(dark, 10f, Offset(80f, 106f), style = Stroke(1.5f))
                drawCircle(dark, 3.5f, Offset(80f, 106f))
            }
            Topic.MUSIC -> {
                drawArc(dark, 180f, 180f, false, Offset(50f - w * 0.62f, top - 4f),
                    Size(w * 1.24f, (eye - top + 4f) * 2f), style = Stroke(3.5f))
                listOf(-1f, 1f).forEach { s ->
                    drawOval(red, Offset(50f + s * w * 0.62f - 5f, eye - 8f), Size(10f, 16f))
                }
            }
            Topic.FUN -> {
                shape(Color(0xFF9B5DE5), listOf(Offset(50f - w * 0.3f, top + 3f), Offset(50f, top - 15f),
                    Offset(50f + w * 0.3f, top + 3f)))
                drawCircle(Color(0xFFFFD54F), 3.5f, Offset(50f, top - 15f))
            }
            Topic.ANIMALS -> {
                drawOval(Color(0xFFB08D57), Offset(50f - w * 0.7f, top), Size(w * 1.4f, 9f))
                drawArc(Color(0xFFC7A46B), 180f, 180f, true, Offset(50f - w * 0.4f, top - 9f), Size(w * 0.8f, 26f))
            }
            Topic.BOOKS -> {
                val y = neck + 18f
                shape(Color.White, listOf(Offset(28f, y), Offset(50f, y + 5f), Offset(50f, y + 22f), Offset(28f, y + 17f)))
                shape(Color(0xFFF1F1F1), listOf(Offset(72f, y), Offset(50f, y + 5f), Offset(50f, y + 22f), Offset(72f, y + 17f)))
                drawLine(Color(0xFF3D7EDB), Offset(50f, y + 5f), Offset(50f, y + 22f), 2f)
            }
            Topic.CARE -> {
                val y = neck + 14f
                drawCircle(red, 6f, Offset(45f, y))
                drawCircle(red, 6f, Offset(55f, y))
                shape(red, listOf(Offset(39.5f, y + 2.5f), Offset(60.5f, y + 2.5f), Offset(50f, y + 15f)))
            }
        }
    }
}
