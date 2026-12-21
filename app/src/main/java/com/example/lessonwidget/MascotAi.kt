package com.example.lessonwidget

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.speech.tts.TextToSpeech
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

    private val main = Handler(Looper.getMainLooper())
    private val history = ArrayList<Pair<String, String>>()

    private fun prefs(ctx: Context) =
        ctx.applicationContext.getSharedPreferences(FILE, Context.MODE_PRIVATE)

    fun key(ctx: Context): String = prefs(ctx).getString("key", "")?.trim().orEmpty()
    fun hasKey(ctx: Context): Boolean = key(ctx).isNotEmpty()
    fun setKey(ctx: Context, value: String) {
        prefs(ctx).edit().putString("key", value.trim()).apply()
    }

    fun speakAnswers(ctx: Context): Boolean = prefs(ctx).getBoolean("speak", false)
    fun setSpeak(ctx: Context, value: Boolean) {
        prefs(ctx).edit().putBoolean("speak", value).apply()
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
            "Помогай с учёбой и школьной жизнью. Объясняй, а не решай всё за ученика: " +
            "в задачах давай наводящие шаги и подсказки. " +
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
        val apiKey = key(ctx)
        val system = systemPrompt(hero, lessons)
        val past = history.takeLast(6).toList()
        Thread {
            val result: Result<String> = try {
                Result.success(request(apiKey, system, past, question))
            } catch (e: ApiError) {
                Result.failure(e)
            } catch (e: IOException) {
                Result.failure(ApiError("Нет связи с интернетом. Попробуй ещё раз."))
            } catch (e: Exception) {
                Result.failure(ApiError("Не получилось ответить. Попробуй ещё раз."))
            }
            main.post {
                result.onSuccess { answer ->
                    history.add("user" to question)
                    history.add("assistant" to answer)
                    while (history.size > 8) history.removeAt(0)
                }
                onDone(result)
            }
        }.start()
    }

    private fun request(
        apiKey: String, system: String, past: List<Pair<String, String>>, question: String
    ): String {
        val msgs = JSONArray()
        msgs.put(JSONObject().put("role", "system").put("content", system))
        past.forEach { msgs.put(JSONObject().put("role", it.first).put("content", it.second)) }
        msgs.put(JSONObject().put("role", "user").put("content", question))

        for (attempt in 0..1) {
            val body = JSONObject()
                .put("model", MODEL)
                .put("messages", msgs)
                .put("max_tokens", 400)
                .put("temperature", 0.6)
                .put("stream", false)
            // быстрый ответ без «размышлений»; если сервис не принял параметр, повторим без него
            if (attempt == 0) body.put("thinking", JSONObject().put("type", "disabled"))

            val conn = URL(API_URL).openConnection() as HttpURLConnection
            try {
                conn.requestMethod = "POST"
                conn.connectTimeout = 10_000
                conn.readTimeout = 40_000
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
                        401 -> "Ключ DeepSeek не подошёл. Проверь его в настройках аватара."
                        402 -> "На счёте DeepSeek закончились деньги."
                        429 -> "Слишком много вопросов сразу. Попробуй чуть позже."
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
        if (status != TextToSpeech.SUCCESS) return
        val t = tts ?: return
        val r = t.setLanguage(Locale("ru", "RU"))
        ready = r != TextToSpeech.LANG_MISSING_DATA && r != TextToSpeech.LANG_NOT_SUPPORTED
        val text = pending
        pending = null
        if (ready && text != null) t.speak(text, TextToSpeech.QUEUE_FLUSH, null, "mascot")
    }

    fun speak(text: String) {
        val t = tts
        if (t == null) {
            pending = text
            tts = TextToSpeech(ctx.applicationContext, this)
        } else if (ready) {
            t.speak(text, TextToSpeech.QUEUE_FLUSH, null, "mascot")
        }
    }

    fun stop() {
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
    var key by remember { mutableStateOf(MascotAi.key(ctx)) }
    var speak by remember { mutableStateOf(MascotAi.speakAnswers(ctx)) }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("Вопросы аватару (DeepSeek)", fontWeight = FontWeight.SemiBold)
        Text(
            "Зажми аватара и скажи вопрос вслух. Вопрос уходит в DeepSeek через интернет, " +
                "ключ хранится только на этом телефоне. Ключ создаётся в личном кабинете DeepSeek.",
            fontSize = 12.sp, color = Color.White.copy(alpha = 0.7f)
        )
        OutlinedTextField(
            value = key,
            onValueChange = {
                key = it
                MascotAi.setKey(ctx, it)
            },
            label = { Text("Ключ DeepSeek") },
            singleLine = true,
            visualTransformation = PasswordVisualTransformation(),
            modifier = Modifier.fillMaxWidth()
        )
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Читать ответ вслух", Modifier.weight(1f))
            Switch(checked = speak, onCheckedChange = {
                speak = it
                MascotAi.setSpeak(ctx, it)
            })
        }
    }
}
