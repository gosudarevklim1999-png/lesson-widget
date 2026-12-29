package com.example.lessonwidget

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.speech.RecognizerIntent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import org.json.JSONArray
import org.json.JSONObject

/** История вопросов и ответов: хранится на телефоне, последние 100 сообщений. */
object ChatLog {
    val messages = mutableStateListOf<Pair<Boolean, String>>()
    private var loaded = false

    private fun prefs(ctx: Context) = ctx.applicationContext.getSharedPreferences("chat_log", Context.MODE_PRIVATE)

    fun load(ctx: Context) {
        if (loaded) return
        loaded = true
        try {
            val a = JSONArray(prefs(ctx).getString("items", "[]"))
            for (i in 0 until a.length()) {
                val o = a.getJSONObject(i)
                messages.add(o.getBoolean("mine") to o.getString("text"))
            }
        } catch (e: Exception) {
            // история повреждена: начинаем заново
        }
    }

    fun add(ctx: Context, mine: Boolean, text: String) {
        load(ctx)
        messages.add(mine to text)
        while (messages.size > 100) messages.removeAt(0)
        val a = JSONArray()
        messages.forEach { a.put(JSONObject().put("mine", it.first).put("text", it.second)) }
        prefs(ctx).edit().putString("items", a.toString()).apply()
    }
}

private var waiting by mutableStateOf(false)

@Composable
fun ChatDialog(first: String? = null, onClose: () -> Unit) {
    val ctx = LocalContext.current
    var text by remember { mutableStateOf("") }
    remember { ChatLog.load(ctx) }
    val hero = remember {
        MascotPrefs.load(ctx)
        MASCOTS.firstOrNull { it.first == MascotPrefs.id }?.second ?: "Помощник"
    }
    val speaker = remember { Speaker(ctx) }
    DisposableEffect(Unit) { onDispose { speaker.shutdown() } }
    var aloud by remember { mutableStateOf(MascotAi.speakAnswers(ctx)) }
    val close = {
        // недождавшийся ответ отменяется
        if (waiting) {
            MascotAi.cancel()
            waiting = false
        }
        onClose()
    }
    fun send() {
        val q = text.trim()
        if (q.isEmpty() || waiting) return
        text = ""
        ChatLog.add(ctx, true, q)
        if (!MascotAi.hasKey(ctx)) {
            ChatLog.add(ctx, false, "Сначала добавьте ключ в настройках аватара.")
            return
        }
        waiting = true
        MascotAi.ask(ctx, q, ScheduleStore(ctx).loadLessonsEffective(), hero) { result ->
            waiting = false
            val answer = Mistakes.handle(ctx, result.getOrElse { it.message ?: "Не получилось ответить." })
            ChatLog.add(ctx, false, answer)
            if (aloud && result.isSuccess) speaker.speak(answer)
        }
    }

    val voice = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { res ->
        val said = res.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)?.firstOrNull()
        if (res.resultCode == Activity.RESULT_OK && !said.isNullOrBlank()) {
            text = said
            send()
        }
    }

    // вопрос, с которым открыли чат из учебника
    LaunchedEffect(Unit) {
        if (first != null) {
            text = first
            send()
        }
    }

    Dialog(onDismissRequest = close, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Column(Modifier.fillMaxSize().background(Paper).systemBarsPadding().imePadding().padding(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(hero, Modifier.weight(1f), color = Ink, fontWeight = FontWeight.SemiBold)
                TextButton(onClick = {
                    aloud = !aloud
                    MascotAi.setSpeak(ctx, aloud)
                    if (!aloud) speaker.stop()
                }) { Text(if (aloud) "🔊 Вслух" else "🔇 Молча") }
                TextButton(onClick = close) { Text("Закрыть") }
            }
            LazyColumn(
                Modifier.weight(1f).fillMaxWidth(),
                reverseLayout = true,
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (waiting) item { Text("Думаю…", color = Ink.copy(alpha = 0.6f)) }
                items(ChatLog.messages.asReversed()) { (mine, message) ->
                    Column(Modifier.fillMaxWidth(), horizontalAlignment = if (mine) Alignment.End else Alignment.Start) {
                        var board by remember(message) { mutableStateOf(false) }
                        if (board) BoardDialog("Объяснение", message) { board = false }
                        Text(
                            message,
                            Modifier.fillMaxWidth(0.85f)
                                .clip(RoundedCornerShape(20.dp))
                                .background(if (mine) (if (ThemeMode.light) Color(0xFFC9DDFF) else Color(0xFF2F6FDB)) else CardFill)
                                .padding(12.dp),
                            color = Ink
                        )
                        // длинный ответ можно послушать у доски
                        if (!mine && message.length > 80) TextButton(onClick = {
                            speaker.stop()
                            board = true
                        }) { Text("👨‍🏫 Объяснить у доски") }
                    }
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                OutlinedTextField(
                    value = text,
                    onValueChange = { text = it },
                    modifier = Modifier.weight(1f).padding(end = 8.dp),
                    placeholder = { Text("Напиши вопрос") },
                    maxLines = 4
                )
                TextButton(onClick = {
                    speaker.stop()
                    try {
                        voice.launch(
                            Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
                                .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                                .putExtra(RecognizerIntent.EXTRA_LANGUAGE, "ru-RU")
                        )
                    } catch (e: Exception) {
                        ChatLog.add(ctx, false, "На телефоне нет голосового ввода.")
                    }
                }, enabled = !waiting) { Text("🎤") }
                Button(onClick = { send() }, enabled = !waiting && text.isNotBlank()) { Text("➤") }
            }
        }
    }
}
