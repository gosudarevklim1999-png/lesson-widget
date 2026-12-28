package com.example.lessonwidget

import android.content.Context
import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Intent
import android.graphics.Bitmap
import android.speech.RecognizerIntent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.heightIn
import androidx.compose.runtime.DisposableEffect
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.time.LocalDateTime
import java.time.LocalTime
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.random.Random
import kotlinx.coroutines.delay
import androidx.compose.ui.graphics.Canvas as GfxCanvas

/** Все герои. Чтобы добавить нового, дорисуй его в drawMascot и добавь сюда пару «код to имя». */
val MASCOTS = listOf(
    "snowman" to "Снеговик", "robot" to "Робот",
    "cat" to "Котик", "penguin" to "Пингвин", "fox" to "Лиса"
)

/** Прячет головной убор, пока надет костюм по теме. */
internal object HeadGear {
    var hidden = false
}

/** Наряды аватара. */
data class Outfit(val hat: Boolean = false, val glasses: Boolean = false, val backpack: Boolean = false)

/** Настройки аватара. Общие для устройства. */
object MascotPrefs {
    private const val FILE = "mascot_state"
    private var loaded = false

    var enabled by mutableStateOf(true)
        private set
    var id by mutableStateOf("snowman")
        private set
    var hat by mutableStateOf(false)
        private set
    var glasses by mutableStateOf(false)
        private set
    var backpack by mutableStateOf(false)
        private set
    var sleepAtNight by mutableStateOf(true)
        private set
    var reactions by mutableStateOf(true)
        private set
    var seasonal by mutableStateOf(true)
        private set

    fun outfit() = Outfit(hat, glasses, backpack)

    private fun prefs(ctx: Context) =
        ctx.applicationContext.getSharedPreferences(FILE, Context.MODE_PRIVATE)

    fun load(ctx: Context) {
        if (loaded) return
        val p = prefs(ctx)
        enabled = p.getBoolean("enabled", true)
        id = p.getString("id", "snowman")?.takeIf { code -> MASCOTS.any { it.first == code } } ?: "snowman"
        hat = p.getBoolean("hat", false)
        glasses = p.getBoolean("glasses", false)
        backpack = p.getBoolean("backpack", false)
        sleepAtNight = p.getBoolean("sleep", true)
        reactions = p.getBoolean("reactions", true)
        seasonal = p.getBoolean("seasonal", true)
        loaded = true
    }

    fun setEnabled(ctx: Context, value: Boolean) {
        enabled = value
        prefs(ctx).edit().putBoolean("enabled", value).apply()
    }

    fun setId(ctx: Context, value: String) {
        id = value
        prefs(ctx).edit().putString("id", value).apply()
    }

    /** Один переключатель на всё остальное: hat, glasses, backpack, sleep, reactions. */
    fun setFlag(ctx: Context, key: String, value: Boolean) {
        when (key) {
            "hat" -> hat = value
            "glasses" -> glasses = value
            "backpack" -> backpack = value
            "sleep" -> sleepAtNight = value
            "reactions" -> reactions = value
            "seasonal" -> seasonal = value
        }
        prefs(ctx).edit().putBoolean(key, value).apply()
    }
}

/** Реакция аватара на новую оценку. */
data class MascotReaction(val kind: String, val text: String, val id: Long)

object MascotEvents {
    private const val FILE = "mascot_state"

    var pending by mutableStateOf<MascotReaction?>(null)
        private set

    private fun prefs(ctx: Context) =
        ctx.applicationContext.getSharedPreferences(FILE, Context.MODE_PRIVATE)

    /** kind: happy или sad. Вызывается, когда пришла новая оценка. */
    fun post(ctx: Context, kind: String, text: String) {
        val r = MascotReaction(kind, text, System.currentTimeMillis())
        prefs(ctx).edit()
            .putString("react_kind", kind).putString("react_text", text)
            .putLong("react_ts", r.id).putBoolean("react_seen", false).apply()
        pending = r
    }

    /** Оценка пришла, пока приложение было закрыто: показываем при открытии, если прошло меньше 6 часов. */
    fun restore(ctx: Context) {
        val p = prefs(ctx)
        if (pending != null || p.getBoolean("react_seen", true)) return
        val ts = p.getLong("react_ts", 0L)
        if (System.currentTimeMillis() - ts > 6 * 3_600_000L) {
            p.edit().putBoolean("react_seen", true).apply()
            return
        }
        pending = MascotReaction(
            p.getString("react_kind", "happy") ?: "happy",
            p.getString("react_text", "") ?: "",
            ts
        )
    }

    fun markSeen(ctx: Context) {
        prefs(ctx).edit().putBoolean("react_seen", true).apply()
        pending = null
    }

    fun textFor(value: Int, subject: String): String = when (value) {
        5 -> "Ура! Пятёрка по предмету «$subject»!"
        4 -> "Четвёрка по предмету «$subject». Отлично!"
        3 -> "Тройка по предмету «$subject». Ничего, в следующий раз получится!"
        else -> "Двойка по предмету «$subject». Не переживай, вместе разберёмся!"
    }
}

private fun isNightNow(): Boolean {
    val h = LocalTime.now().hour
    return h >= 22 || h < 7
}

private fun statusText(lessons: List<Lesson>): String {
    if (lessons.isEmpty()) return "Расписание пока пустое. Добавь уроки на вкладке «Расписание»."
    val now = LocalDateTime.now()
    val nowMin = now.hour * 60 + now.minute
    val st = ScheduleLogic.compute(lessons, now.dayOfWeek.value, nowMin)
    val cur = st.current
    val nxt = st.next
    return when {
        cur != null -> "Сейчас ${cur.subject}, до ${fmt(cur.endMin)}."
        nxt != null && st.nextDayOffset == 0 -> "Дальше ${nxt.subject} в ${fmt(nxt.startMin)}."
        nxt != null && st.nextDayOffset == 1 ->
            "Уроки на сегодня закончились. Завтра ${nxt.subject} в ${fmt(nxt.startMin)}."
        nxt != null -> "Ближайший урок: ${DAYS[nxt.day - 1]}, ${nxt.subject} в ${fmt(nxt.startMin)}."
        else -> "Уроков больше нет."
    }
}

/**
 * Аватар-помощник гуляет вдоль нижней панели.
 * Нажатие: говорит, какой сейчас урок; второе нажатие открывает помощника.
 * Его можно взять пальцем и перенести: отпустишь, и он упадёт обратно на землю.
 * Ночью спит, на новую оценку радуется или грустит.
 */
@Composable
fun MascotLayer(lessons: List<Lesson>, barHeightPx: Int, liquid: Boolean, onHelper: () -> Unit) {
    val ctx = LocalContext.current
    val density = LocalDensity.current
    val id = MascotPrefs.id
    val lessonsNow by rememberUpdatedState(lessons)
    var feeling by remember { mutableStateOf("") }
    LaunchedEffect(Unit) {
        while (true) {
            feeling = Streak.feeling(ctx, lessonsNow, java.time.LocalDateTime.now())
            kotlinx.coroutines.delay(30_000)
        }
    }
    // перед контрольной герой надевает очки
    val outfit = Outfit(MascotPrefs.hat, MascotPrefs.glasses || feeling == "test", MascotPrefs.backpack)
    val onHelperNow by rememberUpdatedState(onHelper)

    var bubble by remember { mutableStateOf<String?>(null) }
    var x by remember { mutableFloatStateOf(0f) }
    var phase by remember { mutableFloatStateOf(0f) }
    var tSec by remember { mutableFloatStateOf(0f) }
    var jumpT by remember { mutableFloatStateOf(1f) }
    var dragY by remember { mutableFloatStateOf(0f) }
    var dragging by remember { mutableStateOf(false) }
    var walking by remember { mutableStateOf(false) }
    var facingRight by remember { mutableStateOf(true) }
    var mood by remember { mutableStateOf("idle") }
    var bubbleHint by remember { mutableStateOf(true) }
    var petUntil by remember { mutableFloatStateOf(-1f) }
    var petStart by remember { mutableFloatStateOf(-10f) }
    var baseline by remember { mutableIntStateOf(0) }
    var thinking by remember { mutableStateOf(false) }
    var listening by remember { mutableStateOf(false) }
    var showInput by remember { mutableStateOf(false) }
    val wearContext = LocalContext.current
    remember { Wear.load(wearContext) }
    var topic by remember { mutableStateOf<Topic?>(null) }
    LaunchedEffect(bubble) {
        if (bubble == null) {
            topic = null
            if (thinking) {
                MascotAi.cancel()
                thinking = false
            }
        }
    }
    val speaker = remember { Speaker(ctx) }
    DisposableEffect(Unit) { onDispose { speaker.shutdown() } }

    // вопрос аватару: текст уходит в DeepSeek, ответ приходит в облачко
    val askQuestion: (String) -> Unit = { q ->
        thinking = true
        topic = Topic.detect(q)
        ChatLog.add(ctx, true, q)
        bubbleHint = false
        bubble = "Думаю…"
        MascotAi.ask(ctx, q, ScheduleStore(ctx).loadLessonsEffective(), MASCOTS.firstOrNull { it.first == id }?.second ?: "Помощник") { result ->
            thinking = false
            jumpT = 0f
            result.onSuccess { answer ->
                ChatLog.add(ctx, false, answer)
                bubble = answer
                if (MascotAi.speakAnswers(ctx)) speaker.speak(answer)
            }.onFailure { e ->
                bubble = e.message ?: "Не получилось ответить."
            }
        }
    }
    val recognizer = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { res ->
        listening = false
        val said = res.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)?.firstOrNull()
        if (res.resultCode == Activity.RESULT_OK && !said.isNullOrBlank()) askQuestion(said) else bubble = null
    }
    val startVoice: () -> Unit = {
        speaker.stop()
        MascotAi.cancel()
        thinking = false
        topic = null
        jumpT = 0f
        bubbleHint = false
        if (!MascotAi.hasKey(ctx)) {
            bubble = "Чтобы я отвечал на вопросы, добавь ключ DeepSeek в настройках аватара."
        } else {
            bubble = "Слушаю…"
            listening = true
            val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
                .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                .putExtra(RecognizerIntent.EXTRA_LANGUAGE, "ru-RU")
                .putExtra(RecognizerIntent.EXTRA_PROMPT, "Задай вопрос")
            try {
                recognizer.launch(intent)
            } catch (e: ActivityNotFoundException) {
                listening = false
                bubble = null
                showInput = true
            }
        }
    }

    val mw = 56.dp
    val mh = 67.dp

    BoxWithConstraints(
        Modifier.fillMaxSize().padding(bottom = with(density) { barHeightPx.toDp() })
    ) {
        val widthPx = with(density) { maxWidth.toPx() }
        val mwPx = with(density) { mw.toPx() }
        val mhPx = with(density) { mh.toPx() }
        val lim by rememberUpdatedState((widthPx - mwPx).coerceAtLeast(0f))
        val maxUpPx = (with(density) { maxHeight.toPx() } - mhPx).coerceAtLeast(0f)
        val bubbleOn by rememberUpdatedState(bubble != null)
        val speed = with(density) { 40.dp.toPx() }
        val sink = with(density) { (if (liquid) 6.dp else 3.dp).toPx() }
        val lift = with(density) { 22.dp.toPx() }

        LaunchedEffect(Unit) { MascotEvents.restore(ctx) }

        // день рождения: аватар напоминает и подсказывает поздравление
        LaunchedEffect(Unit) {
            val greeting = Birthdays.greetingForToday(ctx)
            if (greeting != null) {
                delay(2500)
                bubbleHint = false
                jumpT = 0f
                bubble = greeting
            }
        }

        LaunchedEffect(Unit) {
            var last = 0L
            var walkingNow = false
            var timer = 1.0f
            var target = 0f
            var dir = 1f
            var asleep = false
            var lastCheck = -10f
            var lastBase = -100f
            var reactUntil = 0f
            var reactMood = "idle"
            var fallV = 0f
            x = lim * 0.3f
            while (true) {
                withFrameNanos { now ->
                    val dt = if (last == 0L) 0f else ((now - last) / 1_000_000_000f).coerceAtMost(0.05f)
                    last = now
                    tSec += dt
                    if (jumpT < 1f) jumpT = (jumpT + dt / 0.45f).coerceAtMost(1f)
                    if (x > lim) x = lim

                    // раз в полминуты: настроение от среднего балла
                    if (tSec - lastBase >= 30f) {
                        lastBase = tSec
                        baseline = MascotMood.level(ctx)
                    }

                    // раз в секунду: ночь или утро
                    if (tSec - lastCheck >= 1f) {
                        lastCheck = tSec
                        val sleepNow = MascotPrefs.sleepAtNight && isNightNow()
                        if (sleepNow && !asleep) {
                            asleep = true
                            walkingNow = false
                            walking = false
                        } else if (!sleepNow && asleep) {
                            asleep = false
                            jumpT = 0f
                            bubble = "Доброе утро! " + statusText(ScheduleStore(ctx).loadLessonsEffective())
                        }
                    }

                    // новая оценка
                    val r = MascotEvents.pending
                    if (r != null) {
                        if (MascotPrefs.reactions && !asleep) {
                            reactMood = r.kind
                            reactUntil = tSec + 6f
                            jumpT = 0f
                            bubbleHint = false
                            bubble = r.text
                        }
                        MascotEvents.markSeen(ctx)
                    }
                    val reacting = tSec < reactUntil
                    val petting = tSec < petUntil
                    mood = when {
                        asleep -> "sleep"
                        reacting -> reactMood
                        petting -> "happy"
                        feeling == "pe" -> "happy"
                        else -> "idle"
                    }

                    // его несут пальцем или он падает
                    if (dragging) {
                        walking = true
                        phase += dt * 14f
                        fallV = 0f
                        return@withFrameNanos
                    }
                    if (dragY > 0f) {
                        walking = false
                        fallV += 2600f * dt
                        dragY -= fallV * dt
                        if (dragY <= 0f) {
                            dragY = 0f
                            fallV = 0f
                            jumpT = 0f
                        }
                        return@withFrameNanos
                    }

                    if (asleep || reacting || petting || bubbleOn) {
                        walking = false
                        walkingNow = false
                        return@withFrameNanos
                    }

                    // прогулка: стоит, потом идёт в случайную сторону, у краёв разворачивается
                    if (!walkingNow) {
                        walking = false
                        timer -= dt
                        if (timer <= 0f) {
                            dir = when {
                                x < lim * 0.15f -> 1f
                                x > lim * 0.85f -> -1f
                                else -> if (Random.nextBoolean()) 1f else -1f
                            }
                            val dist = 120f + Random.nextFloat() * 300f
                            target = (x + dir * dist).coerceIn(0f, lim)
                            facingRight = dir > 0f
                            walkingNow = true
                            walking = true
                        }
                    } else {
                        x += dir * speed * dt
                        phase += dt * 9f
                        if ((dir > 0f && x >= target) || (dir < 0f && x <= target)) {
                            x = target
                            walkingNow = false
                            walking = false
                            timer = 1.5f + Random.nextFloat() * 2.5f
                        }
                    }
                }
            }
        }

        // Пузырь прячется сам через несколько секунд
        LaunchedEffect(bubble, thinking, listening) {
            val text = bubble
            if (text != null && !thinking && !listening) {
                delay(if (bubbleHint) 5000L else maxOf(10_000L, text.length * 120L))
                // не прятать, пока голос ещё говорит
                if (speaker.isSpeaking()) {
                    while (speaker.isSpeaking()) delay(500)
                    delay(3000)
                }
                bubble = null
            }
        }

        Box(
            Modifier.align(Alignment.BottomStart)
                .offset {
                    val up = if (jumpT < 1f) sin(kotlin.math.PI.toFloat() * jumpT) * lift else 0f
                    IntOffset(x.roundToInt(), (sink - up - dragY).roundToInt())
                }
                .size(mw, mh)
                .pointerInput(Unit) {
                    detectTapGestures(
                        onLongPress = { startVoice() },
                        onDoubleTap = {
                            if (mood == "sleep") {
                                jumpT = 0f
                                bubbleHint = false
                                bubble = "Хр-р… Он спит. Не буди!"
                            } else {
                                petStart = tSec
                                petUntil = tSec + 2.5f
                                jumpT = 0f
                            }
                        },
                        onTap = {
                            when {
                                mood == "sleep" -> {
                                    jumpT = 0f
                                    bubbleHint = false
                                    bubble = "Тсс… я сплю. Доброй ночи!"
                                }
                                bubble != null && bubbleHint -> {
                                    bubble = null
                                    onHelperNow()
                                }
                                bubble != null -> {
                                    bubble = null
                                    speaker.stop()
                                }
                                else -> {
                                    jumpT = 0f
                                    bubbleHint = true
                                    bubble = statusText(ScheduleStore(ctx).loadLessonsEffective()) + MascotMood.comment(ctx)
                                }
                            }
                        }
                    )
                }
                .pointerInput(Unit) {
                    detectDragGestures(
                        onDragStart = {
                            dragging = true
                            if (!thinking) bubble = null
                        },
                        onDragEnd = { dragging = false },
                        onDragCancel = { dragging = false }
                    ) { change, amount ->
                        change.consume()
                        x = (x + amount.x).coerceIn(0f, lim)
                        dragY = (dragY - amount.y).coerceIn(0f, maxUpPx)
                        if (abs(amount.x) > 0.5f) facingRight = amount.x > 0f
                    }
                }
        ) {
            Canvas(
                Modifier.fillMaxSize().graphicsLayer {
                    // живые движения поверх обычной походки
                    transformOrigin = androidx.compose.ui.graphics.TransformOrigin(0.5f, 1f)
                    val t = tSec
                    val pi = kotlin.math.PI.toFloat()
                    fun wave(speed: Float) = kotlin.math.sin(t * speed)
                    when {
                        walking || dragging -> rotationZ = wave(9f) * 3f
                        mood == "sleep" -> scaleY = 1f + wave(1.3f) * 0.035f
                        thinking -> rotationZ = wave(3f) * 8f
                        mood == "happy" -> {
                            translationY = -abs(wave(7f)) * 12.dp.toPx()
                            rotationZ = wave(3.5f) * 6f
                        }
                        bubble != null -> {
                            // кивает, пока говорит
                            translationY = -abs(wave(6f)) * 4.dp.toPx()
                            rotationZ = wave(3f) * 3f
                        }
                        else -> {
                            // дышит, а раз в 7 секунд делает один из пяти трюков
                            scaleY = 1f + wave(2.2f) * 0.025f
                            val part = (t % 7f) / 1.2f
                            if (part < 1f) when ((t / 7f).toInt() % 5) {
                                0 -> rotationY = 360f * part
                                1 -> rotationZ = kotlin.math.sin(part * pi * 6f) * 11f
                                2 -> translationY = -abs(kotlin.math.sin(part * pi * 2f)) * 18.dp.toPx()
                                3 -> rotationZ = kotlin.math.sin(part * pi) * 22f
                                else -> {
                                    scaleX = 1f + kotlin.math.sin(part * pi * 2f) * 0.12f
                                    scaleY = 1f - kotlin.math.sin(part * pi * 2f) * 0.12f
                                }
                            }
                        }
                    }
                }
            ) {
                // костюм на голову заменяет свою и сезонную шапку
                val covers = bubble != null && topic in listOf(
                    Topic.SPACE, Topic.MATH, Topic.SPORT, Topic.MUSIC, Topic.FUN, Topic.ANIMALS
                )
                HeadGear.hidden = covers
                val worn = if (covers) outfit.copy(hat = false) else outfit
                drawDressed(id, worn, Wear.crown && !covers, Wear.tie) { dressed ->
                    drawMascot(id, phase, walking || dragging, tSec, facingRight, mood, dressed, baseline)
                }
                HeadGear.hidden = false
                val petAge = tSec - petStart
                if (petAge in 0f..2.5f) drawHearts(petAge)
                val costume = topic
                if (costume != null && bubble != null) drawCostume(costume, id)
            }
        }

        val shownTopic = topic
        if (shownTopic != null && bubble != null) {
            Box(
                Modifier.align(Alignment.BottomStart)
                    .offset { IntOffset(x.roundToInt(), (sink - dragY).roundToInt()) }
                    .size(mw, mh),
                contentAlignment = Alignment.Center
            ) { TopicEffect(shownTopic) }
        }

        val b = bubble
        if (b != null) {
            val bw = minOf(230.dp, maxWidth - 16.dp)
            Box(
                Modifier.align(Alignment.BottomStart)
                    .offset {
                        val bwPx = bw.roundToPx()
                        val pad = 8.dp.roundToPx().toFloat()
                        val cx = x + mwPx / 2f
                        val bx = (cx - bwPx / 2f).coerceIn(pad, (widthPx - bwPx - pad).coerceAtLeast(pad))
                        IntOffset(bx.roundToInt(), (sink - dragY - mh.toPx() - 6.dp.toPx()).roundToInt())
                    }
                    .width(bw)
                    .clip(RoundedCornerShape(14.dp))
                    .background(Color.White.copy(alpha = 0.94f))
                    .pointerInput(Unit) {
                        detectTapGestures(onTap = {
                            if (!thinking && !listening) {
                                bubble = null
                                speaker.stop()
                            }
                        })
                    }
                    .padding(horizontal = 12.dp, vertical = 8.dp)
            ) {
                Column(Modifier.heightIn(max = 220.dp).verticalScroll(rememberScrollState())) {
                    Text(b, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = Color(0xFF12283D))
                    if (bubbleHint) {
                        Text(
                            "Нажми на меня ещё раз — открою помощника",
                            fontSize = 11.sp, color = Color(0xFF5A6B7B)
                        )
                    } else if (!thinking && !listening && b.length > 40) {
                        Text(
                            "Нажми на облачко, чтобы закрыть. Зажми меня, чтобы спросить ещё.",
                            fontSize = 11.sp, color = Color(0xFF5A6B7B)
                        )
                    }
                }
            }
        }
    }

    if (showInput) {
        AskDialog(
            onAsk = { q ->
                showInput = false
                askQuestion(q)
            },
            onDismiss = { showInput = false }
        )
    }
}

/** Карточка в настройках: включить аватара, выбрать героя, одеть и настроить поведение. */
@Composable
fun MascotCard() {
    val ctx = LocalContext.current
    MascotPrefs.load(ctx)

    @Composable
    fun Option(title: String, checked: Boolean, key: String) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(title, Modifier.weight(1f))
            Switch(checked = checked, onCheckedChange = { MascotPrefs.setFlag(ctx, key, it) })
        }
    }

    var showRoom by remember { mutableStateOf(false) }
    if (showRoom) RoomDialog { showRoom = false }
    var showChat by remember { mutableStateOf(false) }
    if (showChat) ChatDialog { showChat = false }

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        androidx.compose.material3.Button(onClick = { showChat = true }) { Text("💬 Чат с аватаром") }
        androidx.compose.material3.Button(onClick = { showRoom = true }) { Text("🏠 Комната и магазин") }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Помощник-аватар", fontWeight = FontWeight.SemiBold)
                Text(
                    "Гуляет внизу экрана. Нажми на него: он скажет, какой сейчас урок, " +
                        "а второе нажатие откроет помощника. Его можно взять пальцем и перенести.",
                    fontSize = 12.sp, color = Color.White.copy(alpha = 0.7f)
                )
            }
            Switch(
                checked = MascotPrefs.enabled,
                onCheckedChange = { MascotPrefs.setEnabled(ctx, it) }
            )
        }
        if (MascotPrefs.enabled) {
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                MASCOTS.forEach { (code, name) ->
                    FilterChip(
                        selected = MascotPrefs.id == code,
                        onClick = { MascotPrefs.setId(ctx, code) },
                        label = { Text(name) }
                    )
                }
            }
            Text("Наряды", fontSize = 12.sp, color = Color.White.copy(alpha = 0.7f))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(
                    selected = MascotPrefs.hat,
                    onClick = { MascotPrefs.setFlag(ctx, "hat", !MascotPrefs.hat) },
                    label = { Text("Шапочка") }
                )
                FilterChip(
                    selected = MascotPrefs.glasses,
                    onClick = { MascotPrefs.setFlag(ctx, "glasses", !MascotPrefs.glasses) },
                    label = { Text("Очки") }
                )
                FilterChip(
                    selected = MascotPrefs.backpack,
                    onClick = { MascotPrefs.setFlag(ctx, "backpack", !MascotPrefs.backpack) },
                    label = { Text("Рюкзак") }
                )
            }
            Option("Спит ночью (с 22:00 до 7:00)", MascotPrefs.sleepAtNight, "sleep")
            Option("Радуется и грустит от оценок", MascotPrefs.reactions, "reactions")
            Option("Сезонные и праздничные наряды", MascotPrefs.seasonal, "seasonal")
        }
    }
}

/**
 * Картинка героя для виджета. Поза зависит от времени:
 * ночью спит, на уроке стоит, на перемене идёт, когда уроки закончились, радуется.
 */
fun widgetMascotBitmap(ctx: Context, lessons: List<Lesson>, now: LocalDateTime, widthPx: Int): Bitmap {
    MascotPrefs.load(ctx)
    val nowMin = now.hour * 60 + now.minute
    val st = ScheduleLogic.compute(lessons, now.dayOfWeek.value, nowMin)
    val today = lessons.filter { it.day == now.dayOfWeek.value }
    val night = MascotPrefs.sleepAtNight && (now.hour >= 22 || now.hour < 7)
    val pose = when {
        night -> "sleep"
        st.current != null -> "idle"
        today.isEmpty() -> "idle"
        nowMin >= today.maxOf { it.endMin } -> "happy"
        nowMin < today.minOf { it.startMin } -> "idle"
        else -> "walk"
    }
    val w = widthPx
    val h = (widthPx * 1.2f).roundToInt()
    val img = ImageBitmap(w, h)
    val canvas = GfxCanvas(img)
    CanvasDrawScope().draw(Density(1f), LayoutDirection.Ltr, canvas, Size(w.toFloat(), h.toFloat())) {
        drawMascot(
            MascotPrefs.id, 0.9f, pose == "walk", 0.3f, true,
            if (pose == "walk") "idle" else pose, MascotPrefs.outfit(), MascotMood.level(ctx)
        )
    }
    return img.asAndroidBitmap()
}

// ───────────────────────── Рисование героев ─────────────────────────
// Всё рисуется в условных координатах 100 × 120, дальше масштабируется под размер.

internal fun DrawScope.drawMascot(
    id: String, phase: Float, walking: Boolean, t: Float, facingRight: Boolean,
    mood: String, outfit: Outfit, baseline: Int = 0
) {
    val k = size.width / 100f
    val blink = mood == "sleep" || (t % 3.4f) < 0.13f
    scale(k, k, pivot = Offset.Zero) {
        scale(if (facingRight) 1f else -1f, 1f, pivot = Offset(50f, 0f)) {
            when (id) {
                "robot" -> drawRobot(phase, walking, t, blink, mood, outfit, baseline)
                "cat", "fox", "penguin" -> drawCritter(id, phase, walking, t, blink, mood, outfit, baseline)
                else -> drawSnowman(phase, walking, t, blink, mood, outfit, baseline)
            }
        }
    }
}

/** Плавающие «Z» над спящим героем. */
private fun DrawScope.drawZzz(t: Float, x0: Float, y0: Float) {
    for (i in 0..1) {
        val p = (t * 0.6f + i * 0.5f) % 1f
        val s = 5f + 4f * i
        val x = x0 + p * 12f
        val y = y0 - p * 14f
        val path = Path().apply {
            moveTo(x, y)
            lineTo(x + s, y)
            lineTo(x, y + s)
            lineTo(x + s, y + s)
        }
        drawPath(
            path, Color.White.copy(alpha = 1f - p),
            style = Stroke(width = 1.8f, cap = StrokeCap.Round, join = StrokeJoin.Round)
        )
    }
}

private fun seasonOrNull(): Season? = if (MascotPrefs.seasonal) Seasons.current() else null

/** Сезонные и праздничные наряды: колпак, шляпа ведьмы, веночек, очки от солнца, листик. */
private fun DrawScope.drawSeasonGear(
    season: Season?, cx: Float, top: Float, w: Float,
    eyeCx: Float, eyeY: Float, eyeDx: Float, hatOk: Boolean, glassesOk: Boolean
) {
    if (season == null) return
    @Suppress("NAME_SHADOWING")
    val hatOk = hatOk && !HeadGear.hidden
    when (season) {
        Season.NEW_YEAR -> if (hatOk) {
            val peakX = cx + w * 0.3f
            val peakY = top - w * 0.55f
            drawPath(
                Path().apply {
                    moveTo(cx - w / 2f, top + 6f)
                    lineTo(cx + w / 2f, top + 6f)
                    lineTo(peakX, peakY)
                    close()
                },
                Color(0xFFD9453B)
            )
            drawRoundRect(Color.White, Offset(cx - w / 2f - 1f, top + 3f), Size(w + 2f, 7f), CornerRadius(3.5f))
            drawCircle(Color.White, 4f, Offset(peakX, peakY))
        }
        Season.HALLOWEEN -> if (hatOk) {
            val purple = Color(0xFF3B2A5A)
            drawOval(purple, Offset(cx - w * 0.7f, top), Size(w * 1.4f, 8f))
            drawPath(
                Path().apply {
                    moveTo(cx - w * 0.38f, top + 4f)
                    lineTo(cx + w * 0.38f, top + 4f)
                    lineTo(cx + w * 0.12f, top - w * 0.85f)
                    close()
                },
                purple
            )
            drawRect(Color(0xFFFF8A2B), Offset(cx - w * 0.36f, top - 2f), Size(w * 0.72f, 5f))
        }
        Season.SPRING -> if (hatOk) {
            val colors = listOf(Color(0xFFF7B6D2), Color(0xFFFFD34D), Color(0xFFB8E986))
            for (i in -2..2) {
                val fx = cx + i * w * 0.2f
                val fy = top + 4f + abs(i) * 2.5f
                val petal = colors[(i + 2) % 3]
                drawCircle(petal, 2.6f, Offset(fx - 2f, fy))
                drawCircle(petal, 2.6f, Offset(fx + 2f, fy))
                drawCircle(petal, 2.6f, Offset(fx, fy - 2f))
                drawCircle(petal, 2.6f, Offset(fx, fy + 2f))
                drawCircle(Color(0xFFFFE680), 1.7f, Offset(fx, fy))
            }
        }
        Season.SUMMER -> if (glassesOk) {
            val lens = Color(0xFF1A1A22)
            drawRoundRect(lens, Offset(eyeCx - eyeDx - 6.5f, eyeY - 4.5f), Size(13f, 9f), CornerRadius(3.5f))
            drawRoundRect(lens, Offset(eyeCx + eyeDx - 6.5f, eyeY - 4.5f), Size(13f, 9f), CornerRadius(3.5f))
            drawLine(lens, Offset(eyeCx - eyeDx + 6.5f, eyeY - 1.5f), Offset(eyeCx + eyeDx - 6.5f, eyeY - 1.5f), strokeWidth = 1.6f)
            drawLine(
                Color.White.copy(alpha = 0.5f), Offset(eyeCx - eyeDx - 4f, eyeY - 2.5f),
                Offset(eyeCx - eyeDx - 1f, eyeY - 2.5f), strokeWidth = 1f, cap = StrokeCap.Round
            )
        }
        Season.AUTUMN -> if (hatOk) {
            val lx = cx - w * 0.25f
            rotate(-25f, pivot = Offset(lx, top + 4f)) {
                drawOval(Color(0xFFE8793A), Offset(lx - 4f, top - 3f), Size(8f, 14f))
                drawLine(Color(0xFF8C5A2B), Offset(lx, top + 11f), Offset(lx, top + 15f), strokeWidth = 1.2f)
            }
        }
        Season.WINTER -> {}
    }
}

/** Сердечки над головой, когда аватара гладят. */
private fun DrawScope.drawHearts(age: Float) {
    for (i in 0..2) {
        val p = (age * 0.7f + i * 0.33f) % 1f
        val x = size.width * (0.28f + 0.22f * i)
        val y = size.height * 0.12f - p * size.height * 0.45f
        val s = size.width * (0.07f + 0.015f * i)
        val color = Color(0xFFFF6B8A).copy(alpha = 1f - p)
        drawCircle(color, s * 0.55f, Offset(x - s * 0.5f, y))
        drawCircle(color, s * 0.55f, Offset(x + s * 0.5f, y))
        val tip = Path().apply {
            moveTo(x - s * 1.0f, y + s * 0.2f)
            lineTo(x + s * 1.0f, y + s * 0.2f)
            lineTo(x, y + s * 1.4f)
            close()
        }
        drawPath(tip, color)
    }
}

/** Котик, пингвин и лиса: общий скелет, разные уши, хвост, мордочка и цвета. */
private fun DrawScope.drawCritter(
    kind: String, phase: Float, walking: Boolean, t: Float, blink: Boolean,
    mood: String, outfit: Outfit, baseline: Int
) {
    val happy = mood == "happy"
    val sad = mood == "sad"
    val sleep = mood == "sleep"
    val high = baseline > 0 && mood == "idle"
    val low = baseline < 0 && mood == "idle"
    val cat = kind == "cat"
    val fox = kind == "fox"
    val penguin = kind == "penguin"

    val body = when {
        cat -> Color(0xFF8E9AAF)
        fox -> Color(0xFFE8793A)
        else -> Color(0xFF263544)
    }
    val belly = when {
        cat -> Color(0xFFF1F3F8)
        fox -> Color(0xFFFFF1DC)
        else -> Color(0xFFF4F7FA)
    }
    val limb = if (penguin) Color(0xFF1C2833) else body
    val foot = if (penguin) Color(0xFFFF9F1C) else body
    val ink = Color(0xFF1E2A36)
    val pink = Color(0xFFF4A6B8)
    val orange = Color(0xFFE8743B)

    val hop = when {
        happy -> abs(sin(t * 9f)) * 6f
        walking -> abs(sin(phase)) * 3.5f
        high -> abs(sin(t * 3f)) * 2.5f
        else -> sin(t * (if (sleep) 1.3f else 2f)) * 0.8f
    }
    val sway = when {
        walking -> sin(phase) * 3f
        sleep -> -6f
        sad -> 2f
        else -> 0f
    }
    val (armL, armR) = when {
        happy -> Pair(-18f + sin(t * 10f) * 4f, -18f - sin(t * 10f) * 4f)
        walking -> Pair(sin(phase) * 8f, -sin(phase) * 8f)
        sad -> Pair(6f, 6f)
        else -> Pair(sin(t * 2.5f) * 1.5f, -sin(t * 2.5f) * 1.5f)
    }
    val lift1 = if (walking) max(0f, sin(phase)) * 5f else 0f
    val lift2 = if (walking) max(0f, -sin(phase)) * 5f else 0f

    drawOval(Color.Black.copy(alpha = 0.18f), topLeft = Offset(22f, 112f), size = Size(56f, 8f))
    drawOval(foot, Offset(31f, 107f - lift1), Size(18f, 9f))
    drawOval(foot, Offset(51f, 107f - lift2), Size(18f, 9f))

    translate(0f, -hop) {
        rotate(sway, pivot = Offset(50f, 116f)) {
            // хвост
            val wag = if (walking) sin(phase * 2f) * 6f else sin(t * 3f) * 4f
            if (cat) {
                drawLine(body, Offset(32f, 100f), Offset(10f, 80f + wag), strokeWidth = 7f, cap = StrokeCap.Round)
            }
            if (fox) {
                rotate(-35f + wag, pivot = Offset(24f, 100f)) {
                    drawOval(body, Offset(2f, 74f), Size(26f, 40f))
                    drawOval(Color.White, Offset(3f, 74f), Size(24f, 13f))
                }
            }
            // рюкзак за спиной
            if (outfit.backpack) {
                drawRoundRect(orange, Offset(22f, 62f), Size(13f, 30f), CornerRadius(5f))
                drawRoundRect(Color(0xFFB4532A), Offset(24f, 74f), Size(9f, 8f), CornerRadius(2f))
            }
            // руки
            drawLine(limb, Offset(30f, 70f), Offset(20f, 88f + armL), strokeWidth = 7f, cap = StrokeCap.Round)
            drawLine(limb, Offset(70f, 70f), Offset(80f, 88f + armR), strokeWidth = 7f, cap = StrokeCap.Round)
            // туловище и пузо
            drawOval(body, Offset(26f, 54f), Size(48f, 58f))
            drawOval(belly, Offset(34f, 64f), Size(32f, 44f))
            if (outfit.backpack) {
                drawLine(Color(0xFFB4532A), Offset(36f, 58f), Offset(38f, 84f), strokeWidth = 2.5f, cap = StrokeCap.Round)
            }
            // уши
            if (cat) {
                drawPath(Path().apply { moveTo(30f, 30f); lineTo(32f, 6f); lineTo(47f, 20f); close() }, body)
                drawPath(Path().apply { moveTo(70f, 30f); lineTo(68f, 6f); lineTo(53f, 20f); close() }, body)
                drawPath(Path().apply { moveTo(34f, 26f); lineTo(35f, 13f); lineTo(44f, 21f); close() }, pink)
                drawPath(Path().apply { moveTo(66f, 26f); lineTo(65f, 13f); lineTo(56f, 21f); close() }, pink)
            }
            if (fox) {
                drawPath(Path().apply { moveTo(29f, 30f); lineTo(28f, 2f); lineTo(47f, 19f); close() }, body)
                drawPath(Path().apply { moveTo(71f, 30f); lineTo(72f, 2f); lineTo(53f, 19f); close() }, body)
                drawPath(Path().apply { moveTo(33f, 24f); lineTo(31f, 9f); lineTo(43f, 19f); close() }, Color(0xFF4A2B1B))
                drawPath(Path().apply { moveTo(67f, 24f); lineTo(69f, 9f); lineTo(57f, 19f); close() }, Color(0xFF4A2B1B))
            }
            // голова
            drawCircle(body, 22f, Offset(50f, 40f))
            if (penguin) {
                drawOval(belly, Offset(31f, 31f), Size(17f, 22f))
                drawOval(belly, Offset(52f, 31f), Size(17f, 22f))
            }
            if (fox) drawOval(Color.White, Offset(36f, 43f), Size(28f, 17f))

            // глаза
            val eyeY = if (penguin) 36f else 38f
            val xl = 42f
            val xr = 58f
            when {
                happy -> {
                    drawArc(ink, 200f, 140f, false, Offset(xl - 3f, eyeY - 3f), Size(6f, 6f),
                        style = Stroke(width = 1.8f, cap = StrokeCap.Round))
                    drawArc(ink, 200f, 140f, false, Offset(xr - 3f, eyeY - 3f), Size(6f, 6f),
                        style = Stroke(width = 1.8f, cap = StrokeCap.Round))
                }
                blink -> {
                    drawLine(ink, Offset(xl - 3f, eyeY), Offset(xl + 3f, eyeY), strokeWidth = 1.8f, cap = StrokeCap.Round)
                    drawLine(ink, Offset(xr - 3f, eyeY), Offset(xr + 3f, eyeY), strokeWidth = 1.8f, cap = StrokeCap.Round)
                }
                else -> {
                    val r = if (low) 2.2f else 2.7f
                    drawCircle(ink, r, Offset(xl, eyeY))
                    drawCircle(ink, r, Offset(xr, eyeY))
                    drawCircle(Color.White, 0.9f, Offset(xl + 0.9f, eyeY - 1f))
                    drawCircle(Color.White, 0.9f, Offset(xr + 0.9f, eyeY - 1f))
                }
            }
            if (sad || low) {
                drawLine(ink, Offset(xl - 5f, eyeY - 6f), Offset(xl + 3f, eyeY - 4f), strokeWidth = 1.5f, cap = StrokeCap.Round)
                drawLine(ink, Offset(xr + 5f, eyeY - 6f), Offset(xr - 3f, eyeY - 4f), strokeWidth = 1.5f, cap = StrokeCap.Round)
            }
            if (sad) drawCircle(Color(0xFF6EC1FF), 1.7f, Offset(xl, eyeY + 4f + (t * 6f) % 6f))
            if (happy || high) {
                drawCircle(pink.copy(alpha = 0.55f), 3.4f, Offset(35f, eyeY + 8f))
                drawCircle(pink.copy(alpha = 0.55f), 3.4f, Offset(65f, eyeY + 8f))
            }

            // нос, рот
            val mouthY = if (fox) 50f else 47f
            if (penguin) {
                drawPath(
                    Path().apply { moveTo(44f, 43f); lineTo(56f, 43f); lineTo(50f, 51f); close() },
                    Color(0xFFFF9F1C)
                )
            } else {
                if (cat) {
                    drawPath(Path().apply { moveTo(47.5f, 43f); lineTo(52.5f, 43f); lineTo(50f, 46f); close() }, pink)
                    val whisker = Color.White.copy(alpha = 0.8f)
                    drawLine(whisker, Offset(34f, 45f), Offset(20f, 42f), strokeWidth = 1.2f, cap = StrokeCap.Round)
                    drawLine(whisker, Offset(34f, 48f), Offset(20f, 49f), strokeWidth = 1.2f, cap = StrokeCap.Round)
                    drawLine(whisker, Offset(66f, 45f), Offset(80f, 42f), strokeWidth = 1.2f, cap = StrokeCap.Round)
                    drawLine(whisker, Offset(66f, 48f), Offset(80f, 49f), strokeWidth = 1.2f, cap = StrokeCap.Round)
                } else {
                    drawCircle(ink, 3f, Offset(50f, 46f))
                }
                when {
                    happy || high -> drawArc(ink, 15f, 150f, false, Offset(43f, mouthY - 1f), Size(14f, 9f),
                        style = Stroke(width = 1.7f, cap = StrokeCap.Round))
                    sad || low -> drawArc(ink, 200f, 140f, false, Offset(44f, mouthY + 2f), Size(12f, 6f),
                        style = Stroke(width = 1.6f, cap = StrokeCap.Round))
                    else -> {
                        drawArc(ink, 0f, 180f, false, Offset(45f, mouthY - 3f), Size(5f, 5f),
                            style = Stroke(width = 1.5f, cap = StrokeCap.Round))
                        drawArc(ink, 0f, 180f, false, Offset(50f, mouthY - 3f), Size(5f, 5f),
                            style = Stroke(width = 1.5f, cap = StrokeCap.Round))
                    }
                }
            }
            // очки
            if (outfit.glasses) {
                drawCircle(ink, 5.6f, Offset(xl, eyeY), style = Stroke(width = 1.4f))
                drawCircle(ink, 5.6f, Offset(xr, eyeY), style = Stroke(width = 1.4f))
                drawLine(ink, Offset(xl + 5.6f, eyeY), Offset(xr - 5.6f, eyeY), strokeWidth = 1.4f)
            }
            drawSeasonGear(seasonOrNull(), 50f, 18f, 38f, 50f, eyeY, 8f, !outfit.hat, !outfit.glasses)
            // шапочка
            if (outfit.hat) {
                drawArc(Color(0xFF3D7EDB), 180f, 180f, true, Offset(29f, 8f), Size(42f, 36f))
                drawRoundRect(Color(0xFF9CC3F5), Offset(28f, 23f), Size(44f, 7f), CornerRadius(3.5f))
                drawCircle(Color.White, 4f, Offset(50f, 7f))
            }
        }
    }
    if (sleep) drawZzz(t, 66f, 16f)
    if (high) drawSparkles(t)
}

/** Искорки вокруг головы, когда дела в школе идут хорошо. */
private fun DrawScope.drawSparkles(t: Float) {
    val spots = listOf(Triple(24f, 18f, 0f), Triple(78f, 28f, 1.7f), Triple(70f, 8f, 3.1f))
    for ((x, y, shift) in spots) {
        val s = 3.5f + 2f * (0.5f + 0.5f * sin(t * 3f + shift))
        val a = 0.4f + 0.6f * (0.5f + 0.5f * sin(t * 3f + shift))
        val star = Path().apply {
            moveTo(x, y - s)
            lineTo(x + s * 0.3f, y - s * 0.3f)
            lineTo(x + s, y)
            lineTo(x + s * 0.3f, y + s * 0.3f)
            lineTo(x, y + s)
            lineTo(x - s * 0.3f, y + s * 0.3f)
            lineTo(x - s, y)
            lineTo(x - s * 0.3f, y - s * 0.3f)
            close()
        }
        drawPath(star, Color(0xFFFFE680).copy(alpha = a))
    }
}

private fun DrawScope.drawSnowman(
    phase: Float, walking: Boolean, t: Float, blink: Boolean, mood: String, outfit: Outfit,
    baseline: Int = 0
) {
    val happy = mood == "happy"
    val sad = mood == "sad"
    val sleep = mood == "sleep"
    val high = baseline > 0 && mood == "idle"
    val low = baseline < 0 && mood == "idle"
    val hop = when {
        happy -> abs(sin(t * 9f)) * 6f
        walking -> abs(sin(phase)) * 4f
        high -> abs(sin(t * 3f)) * 2.5f
        else -> sin(t * (if (sleep) 1.3f else 2f)) * 0.8f
    }
    val sway = when {
        walking -> sin(phase) * 4f
        sleep -> -7f
        sad -> 3f
        else -> 0f
    }
    val (armL, armR) = when {
        happy -> Pair(-13f + sin(t * 10f) * 3f, -13f - sin(t * 10f) * 3f)
        walking -> Pair(sin(phase) * 7f, -sin(phase) * 7f)
        sad -> Pair(9f, 9f)
        else -> Pair(sin(t * 2.5f) * 1.5f, -sin(t * 2.5f) * 1.5f)
    }
    val snow = Color(0xFFF4FAFF)
    val shade = Color(0xFFBFD7EA)
    val dark = Color(0xFF2B3A4A)
    val twig = Color(0xFF6B4A2B)
    val red = Color(0xFFD9453B)
    val orange = Color(0xFFE8743B)

    drawOval(Color.Black.copy(alpha = 0.18f), topLeft = Offset(22f, 112f), size = Size(56f, 8f))
    translate(0f, -hop) {
        rotate(sway, pivot = Offset(50f, 118f)) {
            // рюкзак за спиной
            if (outfit.backpack) {
                drawRoundRect(orange, Offset(22f, 50f), Size(15f, 27f), CornerRadius(5f))
                drawRoundRect(Color(0xFFB4532A), Offset(24f, 62f), Size(11f, 8f), CornerRadius(2f))
            }
            // руки-веточки
            drawLine(twig, Offset(34f, 57f), Offset(16f, 47f + armL), strokeWidth = 3f, cap = StrokeCap.Round)
            drawLine(twig, Offset(66f, 57f), Offset(84f, 47f + armR), strokeWidth = 3f, cap = StrokeCap.Round)
            // шары
            drawCircle(shade, 26f, Offset(50f, 92f))
            drawCircle(snow, 24.5f, Offset(48.5f, 90.5f))
            drawCircle(shade, 19f, Offset(50f, 58f))
            drawCircle(snow, 17.5f, Offset(48.8f, 56.8f))
            // лямка рюкзака
            if (outfit.backpack) {
                drawLine(Color(0xFFB4532A), Offset(39f, 47f), Offset(43f, 68f), strokeWidth = 2.5f, cap = StrokeCap.Round)
            }
            // пуговицы
            drawCircle(dark, 2f, Offset(50f, 66f))
            drawCircle(dark, 2f, Offset(50f, 74f))
            drawCircle(dark, 2f, Offset(50f, 82f))
            // шарф
            drawRoundRect(red, Offset(35f, 42f), Size(30f, 7f), CornerRadius(3.5f))
            rotate(if (walking) sin(phase * 2f) * 8f else 0f, pivot = Offset(59f, 47f)) {
                drawRoundRect(red, Offset(55f, 46f), Size(7f, 16f), CornerRadius(3f))
            }
            // голова
            drawCircle(shade, 15f, Offset(50f, 30f))
            drawCircle(snow, 13.8f, Offset(49f, 29f))
            // шапочка или цилиндр
            if (outfit.hat) {
                val wool = Color(0xFF3D7EDB)
                drawArc(wool, 180f, 180f, true, Offset(35f, 6f), Size(30f, 26f))
                drawRoundRect(Color(0xFF9CC3F5), Offset(34f, 17f), Size(32f, 6f), CornerRadius(3f))
                drawCircle(Color.White, 4f, Offset(50f, 5f))
            } else if (!HeadGear.hidden) {
                drawRoundRect(dark, Offset(34f, 15f), Size(32f, 5f), CornerRadius(2.5f))
                drawRoundRect(dark, Offset(40f, 2f), Size(20f, 14f), CornerRadius(2f))
                drawRect(red, Offset(40f, 11f), Size(20f, 3f))
            }
            // глаза
            when {
                happy -> {
                    drawArc(dark, 200f, 140f, false, Offset(43f, 25f), Size(6f, 6f),
                        style = Stroke(width = 1.8f, cap = StrokeCap.Round))
                    drawArc(dark, 200f, 140f, false, Offset(53f, 25f), Size(6f, 6f),
                        style = Stroke(width = 1.8f, cap = StrokeCap.Round))
                }
                blink -> {
                    drawLine(dark, Offset(44f, 27f), Offset(48f, 27f), strokeWidth = 1.8f, cap = StrokeCap.Round)
                    drawLine(dark, Offset(54f, 27f), Offset(58f, 27f), strokeWidth = 1.8f, cap = StrokeCap.Round)
                }
                else -> {
                    drawCircle(dark, 2.2f, Offset(46f, 27f))
                    drawCircle(dark, 2.2f, Offset(56f, 27f))
                }
            }
            if (sad || low) {
                // грустные брови
                drawLine(dark, Offset(43f, 22.5f), Offset(48.5f, 24.5f), strokeWidth = 1.5f, cap = StrokeCap.Round)
                drawLine(dark, Offset(59f, 22.5f), Offset(53.5f, 24.5f), strokeWidth = 1.5f, cap = StrokeCap.Round)
            }
            if (sad) {
                // слезинка
                drawCircle(Color(0xFF6EC1FF), 1.6f, Offset(46f, 31f + (t * 6f) % 6f))
            }
            // очки
            if (outfit.glasses) {
                drawCircle(dark, 4.4f, Offset(46f, 27f), style = Stroke(width = 1.4f))
                drawCircle(dark, 4.4f, Offset(56f, 27f), style = Stroke(width = 1.4f))
                drawLine(dark, Offset(50.3f, 27f), Offset(51.7f, 27f), strokeWidth = 1.4f)
            }
            drawSeasonGear(seasonOrNull(), 50f, 15f, 28f, 51f, 27f, 5f, !outfit.hat, !outfit.glasses)
            // нос-морковка
            val nose = Path().apply {
                moveTo(51f, 30f)
                lineTo(66f, 33.5f)
                lineTo(51f, 36f)
                close()
            }
            drawPath(nose, Color(0xFFFF8A2B))
            // рот
            when {
                happy || high -> drawArc(dark, 15f, 150f, false, Offset(43f, 33.5f), Size(16f, 10f),
                    style = Stroke(width = 1.8f, cap = StrokeCap.Round))
                sad || low -> drawArc(dark, 200f, 140f, false, Offset(44f, 38.5f), Size(12f, 7f),
                    style = Stroke(width = 1.6f, cap = StrokeCap.Round))
                else -> drawArc(dark, 25f, 130f, false, Offset(44f, 34f), Size(14f, 8f),
                    style = Stroke(width = 1.6f, cap = StrokeCap.Round))
            }
        }
    }
    if (sleep) drawZzz(t, 64f, 16f)
    if (high) drawSparkles(t)
}

private fun DrawScope.drawRobot(
    phase: Float, walking: Boolean, t: Float, blink: Boolean, mood: String, outfit: Outfit,
    baseline: Int = 0
) {
    val happy = mood == "happy"
    val sad = mood == "sad"
    val sleep = mood == "sleep"
    val high = baseline > 0 && mood == "idle"
    val low = baseline < 0 && mood == "idle"
    val bob = when {
        happy -> abs(sin(t * 9f)) * 6f
        walking -> abs(sin(phase)) * 3f
        high -> abs(sin(t * 3f)) * 2.5f
        else -> sin(t * (if (sleep) 1.3f else 2f)) * 0.8f
    }
    val (armL, armR) = when {
        happy -> Pair(-30f + sin(t * 10f) * 4f, -30f - sin(t * 10f) * 4f)
        walking -> Pair(sin(phase) * 8f, -sin(phase) * 8f)
        sad -> Pair(4f, 4f)
        else -> Pair(sin(t * 2f) * 1.5f, -sin(t * 2f) * 1.5f)
    }
    val lift1 = if (walking) max(0f, sin(phase)) * 6f else 0f
    val lift2 = if (walking) max(0f, -sin(phase)) * 6f else 0f
    val metal = Color(0xFF8FB3D1)
    val dark = Color(0xFF3F5F7F)
    val light = Color(0xFFC9DDED)
    val screen = Color(0xFF13283C)
    val cyan = Color(0xFF5CE1E6).copy(alpha = if (sleep) 0.5f else 1f)
    val red = Color(0xFFFF5A5F).copy(alpha = if (sleep) 0.4f else 1f)
    val orange = Color(0xFFE8743B)

    drawOval(Color.Black.copy(alpha = 0.18f), topLeft = Offset(22f, 112f), size = Size(56f, 8f))
    // ноги
    drawRoundRect(dark, Offset(37f, 94f), Size(9f, 20f - lift1), CornerRadius(3f))
    drawRoundRect(dark, Offset(54f, 94f), Size(9f, 20f - lift2), CornerRadius(3f))
    drawRoundRect(light, Offset(33f, 112f - lift1), Size(16f, 6f), CornerRadius(3f))
    drawRoundRect(light, Offset(51f, 112f - lift2), Size(16f, 6f), CornerRadius(3f))

    translate(0f, -bob) {
        // рюкзак за спиной
        if (outfit.backpack) {
            drawRoundRect(orange, Offset(18f, 60f), Size(14f, 30f), CornerRadius(5f))
            drawRoundRect(Color(0xFFB4532A), Offset(20f, 74f), Size(10f, 8f), CornerRadius(2f))
        }
        // руки
        drawLine(dark, Offset(28f, 66f), Offset(17f, 86f + armL), strokeWidth = 6f, cap = StrokeCap.Round)
        drawLine(dark, Offset(72f, 66f), Offset(83f, 86f + armR), strokeWidth = 6f, cap = StrokeCap.Round)
        drawCircle(light, 4.5f, Offset(17f, 87f + armL))
        drawCircle(light, 4.5f, Offset(83f, 87f + armR))
        // тело
        drawRoundRect(metal, Offset(28f, 56f), Size(44f, 42f), CornerRadius(10f))
        drawRoundRect(dark, Offset(28f, 56f), Size(44f, 42f), CornerRadius(10f), style = Stroke(width = 2f))
        drawRoundRect(light, Offset(36f, 66f), Size(28f, 20f), CornerRadius(5f))
        val lamp = if (sleep) 0.25f else 1f
        drawCircle(Color(0xFF4CD964).copy(alpha = lamp * (0.55f + 0.45f * sin(t * 4f))), 3f, Offset(43f, 76f))
        drawCircle(Color(0xFFFFC145).copy(alpha = lamp * (0.55f + 0.45f * sin(t * 4f + 2f))), 3f, Offset(50f, 76f))
        drawCircle(Color(0xFF3DA9FC).copy(alpha = lamp * (0.55f + 0.45f * sin(t * 4f + 4f))), 3f, Offset(57f, 76f))
        // лямка рюкзака
        if (outfit.backpack) {
            drawLine(Color(0xFFB4532A), Offset(34f, 58f), Offset(36f, 92f), strokeWidth = 2.5f, cap = StrokeCap.Round)
        }
        // шея
        drawRect(dark, Offset(44f, 51f), Size(12f, 6f))
        // уши и голова
        drawRoundRect(dark, Offset(26f, 32f), Size(4f, 12f), CornerRadius(2f))
        drawRoundRect(dark, Offset(70f, 32f), Size(4f, 12f), CornerRadius(2f))
        drawRoundRect(metal, Offset(30f, 22f), Size(40f, 32f), CornerRadius(9f))
        drawRoundRect(dark, Offset(30f, 22f), Size(40f, 32f), CornerRadius(9f), style = Stroke(width = 2f))
        drawRoundRect(screen, Offset(35f, 28f), Size(30f, 20f), CornerRadius(6f))
        // глаза
        when {
            happy -> {
                drawArc(cyan, 200f, 140f, false, Offset(40.5f, 34f), Size(9f, 9f),
                    style = Stroke(width = 2f, cap = StrokeCap.Round))
                drawArc(cyan, 200f, 140f, false, Offset(54.5f, 34f), Size(9f, 9f),
                    style = Stroke(width = 2f, cap = StrokeCap.Round))
            }
            blink -> {
                drawLine(cyan, Offset(41f, 37f), Offset(49f, 37f), strokeWidth = 1.8f, cap = StrokeCap.Round)
                drawLine(cyan, Offset(55f, 37f), Offset(63f, 37f), strokeWidth = 1.8f, cap = StrokeCap.Round)
            }
            sad -> {
                drawCircle(cyan, 3f, Offset(45f, 37f))
                drawCircle(cyan, 3f, Offset(59f, 37f))
                drawCircle(Color(0xFF6EC1FF), 1.5f, Offset(45f, 41f + (t * 6f) % 4f))
            }
            low -> {
                drawCircle(cyan, 3f, Offset(45f, 37f))
                drawCircle(cyan, 3f, Offset(59f, 37f))
            }
            else -> {
                drawCircle(cyan, 4f, Offset(45f, 37f))
                drawCircle(cyan, 4f, Offset(59f, 37f))
            }
        }
        // очки
        if (outfit.glasses) {
            val frame = Color(0xFFFFC145)
            drawCircle(frame, 6.5f, Offset(45f, 37f), style = Stroke(width = 1.6f))
            drawCircle(frame, 6.5f, Offset(59f, 37f), style = Stroke(width = 1.6f))
            drawLine(frame, Offset(51.5f, 37f), Offset(52.5f, 37f), strokeWidth = 1.6f)
        }
        // рот
        when {
            happy || high -> drawArc(cyan, 20f, 140f, false, Offset(45f, 38f), Size(14f, 9f),
                style = Stroke(width = 1.6f, cap = StrokeCap.Round))
            sad || low -> drawArc(cyan, 200f, 140f, false, Offset(47f, 43f), Size(10f, 5f),
                style = Stroke(width = 1.5f, cap = StrokeCap.Round))
            else -> drawLine(cyan, Offset(47f, 44f), Offset(57f, 44f), strokeWidth = 1.5f, cap = StrokeCap.Round)
        }
        // антенна
        drawLine(dark, Offset(50f, 22f), Offset(50f, 11f), strokeWidth = 2f, cap = StrokeCap.Round)
        drawCircle(red.copy(alpha = red.alpha * 0.25f), 6f + sin(t * 5f), Offset(50f, 9f))
        drawCircle(red, 4f, Offset(50f, 9f))
        drawSeasonGear(seasonOrNull(), 50f, 22f, 40f, 52f, 37f, 7f, !outfit.hat, !outfit.glasses)
        // шапочка
        if (outfit.hat) {
            drawArc(Color(0xFF3D7EDB), 180f, 180f, true, Offset(31f, 8f), Size(38f, 28f))
            drawRoundRect(Color(0xFF9CC3F5), Offset(30f, 19f), Size(40f, 6f), CornerRadius(3f))
            drawCircle(Color.White, 4f, Offset(50f, 7f))
        }
    }
    if (sleep) drawZzz(t, 68f, 14f)
    if (high) drawSparkles(t)
}
