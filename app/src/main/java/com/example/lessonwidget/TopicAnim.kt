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
