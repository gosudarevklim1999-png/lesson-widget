package com.example.lessonwidget

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.speech.tts.TextToSpeech
import android.speech.tts.Voice
import androidx.compose.material3.Button
import androidx.compose.material3.Slider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.time.LocalDateTime
import java.util.Locale
import org.json.JSONArray
import org.json.JSONObject

/** Ошибка с текстом, который можно показать в облачке. */
class ApiError(message: String) : Exception(message)

/**
 * Вопросы аватару: голос превращается в текст системным распознаванием Android,
 * текст уходит в DeepSeek, ответ приходит в облачко (и по желанию озвучивается).
 * Ключ DeepSeek хранится только на этом телефоне и вводится в настройках.
 */
object MascotAi {
    private const val FILE = "mascot_ai"
    private const val API_URL = "https://api.deepseek.com/chat/completions"
    private const val MODEL = "deepseek-flash"
    private const val BLAZE_URL = "https://api.blazeapi.org/paid/v1/chat/completions"
    private const val BLAZE_MODEL = "free/kimi-k3.1-pro"

    fun useBlaze(ctx: Context): Boolean = prefs(ctx).getBoolean("blaze", false)
    fun setUseBlaze(ctx: Context, value: Boolean) {
        prefs(ctx).edit().putBoolean("blaze", value).apply()
    }

    fun blazeModel(ctx: Context): String = prefs(ctx).getString("blaze_model", BLAZE_MODEL) ?: BLAZE_MODEL
    fun setBlazeModel(ctx: Context, value: String) {
        prefs(ctx).edit().putString("blaze_model", value.trim()).apply()
    }

    private fun keyName(ctx: Context) = if (useBlaze(ctx)) "blaze_key" else "key"

    private val main = Handler(Looper.getMainLooper())
    private val history = ArrayList<Pair<String, String>>()
    private var seq = 0

    /** Новый разговор: прошлые вопросы не учитываются. */
    fun reset() {
        cancel()
        history.clear()
    }

    /** Забыть вопрос, на который ещё нет ответа: опоздавший ответ не покажется. */
    fun cancel() {
        seq++
    }

    private fun prefs(ctx: Context) =
        ctx.applicationContext.getSharedPreferences(FILE, Context.MODE_PRIVATE)

    fun key(ctx: Context): String = prefs(ctx).getString(keyName(ctx), "")?.trim().orEmpty()
    fun hasKey(ctx: Context): Boolean = key(ctx).isNotEmpty()
    fun setKey(ctx: Context, value: String) {
        prefs(ctx).edit().putString(keyName(ctx), value.trim()).apply()
    }

    fun speakAnswers(ctx: Context): Boolean = prefs(ctx).getBoolean("speak", false)
    fun setSpeak(ctx: Context, value: Boolean) {
        prefs(ctx).edit().putBoolean("speak", value).apply()
    }

    fun kids(ctx: Context): Boolean = prefs(ctx).getBoolean("kids", true)
    fun setKids(ctx: Context, value: Boolean) {
        prefs(ctx).edit().putBoolean("kids", value).apply()
    }

    fun voiceName(ctx: Context): String = prefs(ctx).getString("voice", "") ?: ""
    fun rate(ctx: Context): Float = prefs(ctx).getFloat("rate", 1f)
    fun pitch(ctx: Context): Float = prefs(ctx).getFloat("pitch", 1f)
    fun setVoiceName(ctx: Context, value: String) {
        prefs(ctx).edit().putString("voice", value).apply()
    }
    fun setTone(ctx: Context, rate: Float, pitch: Float) {
        prefs(ctx).edit().putFloat("rate", rate).putFloat("pitch", pitch).apply()
    }

    private fun systemPrompt(hero: String, lessons: List<Lesson>): String {
        val now = LocalDateTime.now()
        val dow = now.dayOfWeek.value
        fun day(d: Int): String {
            val list = lessons.filter { it.day == d }.sortedBy { it.startMin }
            if (list.isEmpty()) return "уроков нет"
            return list.joinToString("; ") {
                val room = if (it.room.isNotBlank()) ", каб. ${it.room}" else ""
                "${fmt(it.startMin)}–${fmt(it.endMin)} ${it.subject}$room"
            }
        }
        return "Ты дружелюбный аватар-помощник школьника, тебя зовут $hero. " +
            "Отвечай по-русски, тепло и просто, коротко: не больше пяти предложений. " +
            "Пиши простым текстом, без звёздочек, решёток, таблиц и списков с символами. " +
            "Помогай с учёбой и школьной жизнью. " +
            "Не обсуждай ничего для взрослых, насилие и опасные вещи. " +
            "Не проси и не запоминай личные данные: адрес, телефон, пароли, фотографии. " +
            "Если вопрос не для детей или опасный, мягко откажись и посоветуй поговорить с родителями или учителем. " +
            "Если не уверен в ответе, честно скажи об этом. " +
            "Сегодня ${DAYS[dow - 1]}, время ${fmt(now.hour * 60 + now.minute)}. " +
            "Расписание на сегодня: ${day(dow)}. Расписание на завтра: ${day(dow % 7 + 1)}."
    }

    /** Задаёт вопрос. onDone вызывается в главном потоке. */
    fun ask(
        ctx: Context, question: String, lessons: List<Lesson>, hero: String,
        onDone: (Result<String>) -> Unit
    ) {
        val kids = kids(ctx)
        val found = calc(question)
        // в детском режиме ответ не называется
        val quick = if (kids && found != null) "Попробуй сначала сам! Напиши свой ответ, а я проверю." else found
        if (quick != null) {
            val number = ++seq
            main.post { if (number == seq) onDone(Result.success(quick)) }
            return
        }
        val apiKey = key(ctx)
        val level = SchoolClass.get(ctx).let { if (it > 0) " Ученик учится в $it классе, объясняй на этом уровне." else "" }
        val system = systemPrompt(hero, lessons) + level + Authors.prompt(ctx) + Textbooks.prompt(ctx) + if (kids) {
            " Включён детский режим: не называй готовый ответ. Дай подсказку или первый шаг и спроси, что получилось. " +
                "Если ученик назвал свой ответ, скажи, верный ли он."
        } else {
            " Детский режим выключен: сразу дай прямой ответ, потом коротко объясни."
        }
        val past = history.takeLast(6).toList()
        val blaze = useBlaze(ctx)
        val model = if (blaze) blazeModel(ctx) else MODEL
        val mine = ++seq
        Thread {
            val result: Result<String> = try {
                Result.success(request(apiKey, system, past, question, blaze, model))
            } catch (e: ApiError) {
                Result.failure(e)
            } catch (e: java.net.SocketTimeoutException) {
                Result.failure(ApiError("Сервис слишком долго думает. Спроси ещё раз."))
            } catch (e: IOException) {
                Result.failure(ApiError("Нет связи с интернетом. Попробуй ещё раз."))
            } catch (e: Exception) {
                Result.failure(ApiError("Не получилось ответить. Попробуй ещё раз."))
            }
            main.post {
                if (mine != seq) return@post
                result.onSuccess { answer ->
                    history.add("user" to question)
                    history.add("assistant" to answer)
                    while (history.size > 8) history.removeAt(0)
                }
                onDone(result)
            }
        }.start()
    }

    /** Длинный ответ для разборов и тренировок, без истории разговора. */
    fun material(ctx: Context, question: String, onDone: (Result<String>) -> Unit) {
        val apiKey = key(ctx)
        val blaze = useBlaze(ctx)
        val model = if (blaze) blazeModel(ctx) else MODEL
        val system = "Ты помощник школьника. Пиши по-русски, просто и точно, по российской школьной программе. " +
            "Без звёздочек, решёток и таблиц. Только для учёбы, ничего для взрослых и опасного. " +
            "Если не знаешь точно, например содержания произведения, честно скажи и не выдумывай."
        Thread {
            val result: Result<String> = try {
                Result.success(request(apiKey, system, emptyList(), question, blaze, model, 1500))
            } catch (e: ApiError) {
                Result.failure(e)
            } catch (e: Exception) {
                Result.failure(ApiError("Не получилось. Проверьте интернет и ключ помощника."))
            }
            main.post { onDone(result) }
        }.start()
    }

    /** Простые примеры вида «сколько будет 2 + 2» считаются на телефоне, мгновенно. */
    private fun calc(question: String): String? {
        val text = question.lowercase()
            .replace(Regex("сколько будет|сколько|чему равно|в математике|равно|[?=]"), " ")
            .replace("плюс", "+").replace("минус", "-")
            .replace(Regex("(раз)?делить на|поделить на"), "/")
            .replace(Regex("умножить на"), "*")
            .replace(',', '.')
            .trim().trimEnd('.')
        val m = Regex("""(\d{1,9}(?:\.\d{1,6})?)\s*([-+*/×хx:÷−–])\s*(\d{1,9}(?:\.\d{1,6})?)""")
            .matchEntire(text) ?: return null
        val a = m.groupValues[1].toBigDecimal()
        val b = m.groupValues[3].toBigDecimal()
        val op = m.groupValues[2]
        val result = when (op) {
            "+" -> a + b
            "-", "−", "–" -> a - b
            "*", "×", "х", "x" -> a * b
            else -> {
                if (b.signum() == 0) return "На ноль делить нельзя."
                a.divide(b, java.math.MathContext(8))
            }
        }
        val shown = result.stripTrailingZeros().toPlainString().replace('.', ',')
        val exact = op !in listOf("/", ":", "÷") || result.multiply(b).compareTo(a) == 0
        return if (exact) "Будет $shown." else "Примерно $shown."
    }

    private fun request(
        apiKey: String, system: String, past: List<Pair<String, String>>, question: String,
        blaze: Boolean, model: String, limit: Int = 400
    ): String {
        val service = if (blaze) "BlazeAPI" else "DeepSeek"
        val msgs = JSONArray()
        msgs.put(JSONObject().put("role", "system").put("content", system))
        past.forEach { msgs.put(JSONObject().put("role", it.first).put("content", it.second)) }
        msgs.put(JSONObject().put("role", "user").put("content", question))

        for (attempt in 0..1) {
            val body = JSONObject()
                .put("model", model)
                .put("messages", msgs)
                .put("max_tokens", if (blaze) 2000 else limit)
                .put("temperature", 0.6)
                .put("stream", false)
            // быстрый ответ без «размышлений»; если сервис не принял параметр, повторим без него
            if (attempt == 0 && !blaze) body.put("thinking", JSONObject().put("type", "disabled"))

            val conn = URL(if (blaze) BLAZE_URL else API_URL).openConnection() as HttpURLConnection
            try {
                conn.requestMethod = "POST"
                conn.connectTimeout = 10_000
                conn.readTimeout = 90_000
                conn.doOutput = true
                conn.setRequestProperty("Content-Type", "application/json")
                conn.setRequestProperty("Authorization", "Bearer $apiKey")
                conn.outputStream.use { it.write(body.toString().toByteArray(Charsets.UTF_8)) }

                val code = conn.responseCode
                if (code == 200) {
                    val text = conn.inputStream.bufferedReader().use { it.readText() }
                    val answer = JSONObject(text).getJSONArray("choices").getJSONObject(0)
                        .getJSONObject("message").optString("content").trim()
                    if (answer.isEmpty()) throw ApiError("Я не придумал ответ. Спроси по-другому.")
                    return answer
                }
                if (code == 400 && attempt == 0) continue
                throw ApiError(
                    when (code) {
                        401 -> "Ключ $service не подошёл. Проверь его в настройках аватара."
                        403 -> "$service не разрешает эту модель для твоего ключа."
                        402 -> "На счёте $service не хватает денег."
                        429 -> "Слишком много вопросов сразу. Попробуй чуть позже."
                        500, 502, 503, 504 -> "Помощник сейчас занят. Попробуй ещё раз через минуту."
                        else -> "Не получилось спросить (код $code)."
                    }
                )
            } finally {
                conn.disconnect()
            }
        }
        throw ApiError("Не получилось спросить. Попробуй ещё раз.")
    }
}

/** Озвучивает ответы голосом телефона. Движок создаётся при первом использовании. */
class Speaker(private val ctx: Context) : TextToSpeech.OnInitListener {
    private var tts: TextToSpeech? = null
    private var ready = false
    private var pending: String? = null

    override fun onInit(status: Int) {
        if (status != TextToSpeech.SUCCESS) {
            pending = null
            return
        }
        val t = tts ?: return
        val r = t.setLanguage(Locale("ru", "RU"))
        ready = r != TextToSpeech.LANG_MISSING_DATA && r != TextToSpeech.LANG_NOT_SUPPORTED
        val text = pending
        pending = null
        if (ready && text != null) say(t, text)
    }

    fun speak(text: String) {
        val t = tts
        if (t == null) {
            pending = text
            tts = TextToSpeech(ctx.applicationContext, this)
        } else if (ready) {
            say(t, text)
        }
    }

    private fun say(t: TextToSpeech, text: String) {
        val name = MascotAi.voiceName(ctx)
        russianVoices().firstOrNull { it.name == name }?.let { t.voice = it }
        t.setSpeechRate(MascotAi.rate(ctx))
        t.setPitch(MascotAi.pitch(ctx))
        t.speak(text, TextToSpeech.QUEUE_FLUSH, null, "mascot")
    }

    fun prepare() {
        if (tts == null) tts = TextToSpeech(ctx.applicationContext, this)
    }

    /** Установленные русские голоса. Пусто, пока движок не запустился. */
    fun russianVoices(): List<Voice> = try {
        tts?.voices.orEmpty()
            .filter {
                it.locale.language == "ru" &&
                    TextToSpeech.Engine.KEY_FEATURE_NOT_INSTALLED !in it.features
            }
            .sortedBy { it.name }
    } catch (e: Exception) {
        emptyList()
    }

    fun isSpeaking(): Boolean = pending != null || tts?.isSpeaking == true

    fun stop() {
        pending = null
        tts?.stop()
    }

    fun shutdown() {
        tts?.stop()
        tts?.shutdown()
        tts = null
        ready = false
    }
}

/** Запасной вариант, если на телефоне нет голосового ввода: вопрос набирается текстом. */
@Composable
fun AskDialog(onAsk: (String) -> Unit, onDismiss: () -> Unit) {
    var text by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Спроси меня") },
        text = {
            OutlinedTextField(
                value = text,
                onValueChange = { text = it },
                placeholder = { Text("Например: что такое дробь?") }
            )
        },
        confirmButton = {
            TextButton(onClick = { if (text.isNotBlank()) onAsk(text.trim()) }) { Text("Спросить") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Отмена") } }
    )
}

/** Настройки вопросов к аватару: ключ DeepSeek и озвучка ответов. */
@Composable
fun MascotAiSettings() {
    val ctx = LocalContext.current
    var blaze by remember { mutableStateOf(MascotAi.useBlaze(ctx)) }
    var key by remember { mutableStateOf(MascotAi.key(ctx)) }
    var model by remember { mutableStateOf(MascotAi.blazeModel(ctx)) }
    val service = if (blaze) "BlazeAPI" else "DeepSeek"
    var speak by remember { mutableStateOf(MascotAi.speakAnswers(ctx)) }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("Вопросы аватару ($service)", fontWeight = FontWeight.SemiBold)
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Через BlazeAPI", Modifier.weight(1f))
            Switch(checked = blaze, onCheckedChange = {
                blaze = it
                MascotAi.setUseBlaze(ctx, it)
                key = MascotAi.key(ctx)
            })
        }
        Text(
            "Зажми аватара и скажи вопрос вслух. Вопрос и расписание уходят в $service через интернет, " +
                "ключ хранится только на этом телефоне. Ключ создаётся в личном кабинете $service.",
            fontSize = 12.sp, color = Color.White.copy(alpha = 0.7f)
        )
        OutlinedTextField(
            value = key,
            onValueChange = {
                key = it
                MascotAi.setKey(ctx, it)
            },
            label = { Text("Ключ $service") },
            singleLine = true,
            visualTransformation = PasswordVisualTransformation(),
            modifier = Modifier.fillMaxWidth()
        )
        if (blaze) {
            OutlinedTextField(
                value = model,
                onValueChange = {
                    model = it
                    MascotAi.setBlazeModel(ctx, it)
                },
                label = { Text("ID модели из каталога") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
        }
        var kidsMode by remember { mutableStateOf(MascotAi.kids(ctx)) }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Детский режим: подсказки вместо ответов", Modifier.weight(1f))
            Switch(checked = kidsMode, onCheckedChange = {
                kidsMode = it
                MascotAi.setKids(ctx, it)
            })
        }
        VoiceSettings()
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Читать ответ вслух", Modifier.weight(1f))
            Switch(checked = speak, onCheckedChange = {
                speak = it
                MascotAi.setSpeak(ctx, it)
            })
        }
    }
}

/** Выбор голоса телефона, скорости и высоты. */
@Composable
private fun VoiceSettings() {
    val ctx = LocalContext.current
    val speaker = remember { Speaker(ctx) }
    DisposableEffect(Unit) {
        speaker.prepare()
        onDispose { speaker.shutdown() }
    }
    var info by remember { mutableStateOf("") }
    var rate by remember { mutableStateOf(MascotAi.rate(ctx)) }
    var pitch by remember { mutableStateOf(MascotAi.pitch(ctx)) }
    val sample = "Привет! Давай вместе сделаем уроки."

    Button(onClick = {
        val voices = speaker.russianVoices()
        if (voices.isEmpty()) {
            info = "Голоса ещё не загрузились или не установлены. Нажми ещё раз."
        } else {
            val i = (voices.indexOfFirst { it.name == MascotAi.voiceName(ctx) } + 1) % voices.size
            MascotAi.setVoiceName(ctx, voices[i].name)
            info = "Голос ${i + 1} из ${voices.size}"
            speaker.speak(sample)
        }
    }) { Text("🔊 Следующий голос") }
    if (info.isNotEmpty()) Text(info, fontSize = 12.sp)
    Text("Скорость: ${(rate * 100).toInt()}%")
    Slider(
        value = rate,
        onValueChange = { rate = it },
        onValueChangeFinished = {
            MascotAi.setTone(ctx, rate, pitch)
            speaker.speak(sample)
        },
        valueRange = 0.6f..1.5f
    )
    Text("Высота: ${(pitch * 100).toInt()}%")
    Slider(
        value = pitch,
        onValueChange = { pitch = it },
        onValueChangeFinished = {
            MascotAi.setTone(ctx, rate, pitch)
            speaker.speak(sample)
        },
        valueRange = 0.7f..1.6f
    )
}
