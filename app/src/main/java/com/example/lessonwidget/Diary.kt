package com.example.lessonwidget

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import android.webkit.CookieManager
import android.webkit.WebResourceRequest
import android.webkit.WebStorage
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.webkit.WebViewCompat
import androidx.webkit.WebViewFeature
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject
import org.json.JSONTokener
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs

private const val PAGE = "https://authedu.mosreg.ru/diary/homeworks/homeworks/"

/**
 * Запоминает на странице дневника ответы про домашние задания, которые она сама загрузила.
 * Пароли и ключ входа приложение не читает.
 */
private const val HOOK = """
(function(){
  if (window.__hw || !/(^|\.)mosreg\.ru$/.test(location.hostname)) return;
  window.__hw = [];
  function keep(u, t) {
    try {
      u = String(u);
      if (!/homework|mark|event|schedule|lesson/i.test(u) || !t || t.length > 2000000) return;
      window.__hw.push({u: u.split('?')[0], t: t});
      if (window.__hw.length > 40) window.__hw.shift();
    } catch (e) {}
  }
  var f = window.fetch;
  if (f) window.fetch = function() {
    return f.apply(this, arguments).then(function(r) {
      try { r.clone().text().then(function(t) { keep(r.url, t); }); } catch (e) {}
      return r;
    });
  };
  var o = XMLHttpRequest.prototype.open;
  XMLHttpRequest.prototype.open = function(m, u) {
    this.addEventListener('load', function() {
      try { keep(u, this.responseType === 'json' ? JSON.stringify(this.response) : this.responseText); } catch (e) {}
    });
    return o.apply(this, arguments);
  };
})();
"""

private fun diaryPrefs(c: Context) = c.getSharedPreferences("diary", Context.MODE_PRIVATE)

private data class Found(val subject: String, val text: String, val date: LocalDate?)

private fun JSONObject.text(vararg names: String): String {
    for (n in names) {
        val v = opt(n)
        if (v is String && v.isNotBlank()) return v.trim()
    }
    return ""
}

/** Обходит весь ответ и берёт записи, где есть предмет и текст задания. */
private fun collect(node: Any?, out: MutableList<Found>) {
    if (node is JSONArray) {
        for (i in 0 until node.length()) collect(node.opt(i), out)
        return
    }
    if (node !is JSONObject) return
    val subject = node.text("subject_name", "subjectName")
    if (subject.isNotEmpty()) {
        val inner = node.opt("homework")
        val text = when {
            inner is String -> inner.trim()
            inner is JSONObject && inner.opt("descriptions") is JSONArray -> {
                val a = inner.getJSONArray("descriptions")
                (0 until a.length()).joinToString("; ") { a.optString(it) }
            }
            else -> node.text("description", "homework_description")
        }
        val date = try {
            LocalDate.parse(node.text("date_prepared_for", "date", "start_at").take(10))
        } catch (e: Exception) {
            null
        }
        if (text.isNotBlank()) {
            out.add(Found(subject, text, date))
            return
        }
    }
    node.keys().forEach { collect(node.opt(it), out) }
}

private data class Mark(val subject: String, val value: Int, val weight: Int, val date: LocalDate)

/** Отметка это запись с баллом от 1 до 5 и весом. Предмет и дата могут стоять уровнем выше. */
private fun marks(node: Any?, subject: String, date: LocalDate?, strict: Boolean, out: MutableMap<String, Mark>) {
    if (node is JSONArray) {
        for (i in 0 until node.length()) marks(node.opt(i), subject, date, strict, out)
        return
    }
    if (node !is JSONObject) return
    val name = node.text("subject_name", "subjectName").ifEmpty { subject }
    val day = try {
        LocalDate.parse(node.text("date", "start_at").take(10))
    } catch (e: Exception) {
        date
    }
    val value = node.opt("value")?.toString()?.toIntOrNull()
    // в списке оценок у настоящей отметки есть своя дата, у средних и итоговых её нет
    if (value != null && value in 1..5 && node.has("weight") && name.isNotEmpty() && day != null &&
        (!strict || node.text("date").isNotEmpty())
    ) {
        val id = node.opt("id")?.toString() ?: "$name|$value|$day|${out.size}"
        out[id] = Mark(name, value, node.optInt("weight", 1).coerceAtLeast(1), day)
        return
    }
    node.keys().forEach { marks(node.opt(it), name, day, strict, out) }
}

/** Начало текущего триместра. Даты известны только на 2026/27 учебный год, в другие годы не отсеиваем. */
private fun periodStart(today: LocalDate): LocalDate {
    if (today < LocalDate.of(2026, 9, 1) || today > LocalDate.of(2027, 8, 31)) return LocalDate.MIN
    return listOf(LocalDate.of(2027, 2, 22), LocalDate.of(2026, 11, 23), LocalDate.of(2026, 9, 1))
        .first { it <= today }
}

/** Добавляет оценки, которых ещё нет: уже пришедшие из уведомлений не повторяются. */
private fun addMarks(c: Context, found: Collection<Mark>): Int {
    val store = ScheduleStore(c)
    val subjects = store.loadLessons().map { it.subject }.distinct()
    val zone = ZoneId.systemDefault()
    val free = store.grades().mapValues { it.value.toMutableList() }
    var added = 0
    val start = periodStart(LocalDate.now())
    found.filter { it.date >= start }.forEach { m ->
        val subject = SubjectMatch.resolve(m.subject, subjects)
        val list = free[subject]
        val same = list?.indexOfFirst {
            it.value == m.value && it.time > 0 &&
                abs(ChronoUnit.DAYS.between(Instant.ofEpochMilli(it.time).atZone(zone).toLocalDate(), m.date)) <= 3
        } ?: -1
        // оценку без даты (внесённую раньше) тоже считаем уже имеющейся
        val match = if (same >= 0) same else list?.indexOfFirst { it.value == m.value && it.time <= 0 } ?: -1
        if (match >= 0) {
            list?.removeAt(match) // эта оценка уже есть
        } else {
            store.addGrade(subject, m.value, m.weight, m.date.atTime(12, 0).atZone(zone).toInstant().toEpochMilli())
            added++
        }
    }
    return added
}

/** Добавляет новые задания и оценки и возвращает сообщение для человека. */
private fun take(c: Context, raw: String): String {
    val pages = try {
        JSONArray(JSONTokener(raw).nextValue() as String)
    } catch (e: Exception) {
        JSONArray()
    }
    if (pages.length() == 0) return "Пока нечего забирать. Откройте домашние задания, подождите и нажмите «Обновить»."
    val found = mutableListOf<Found>()
    val shapes = mutableListOf<String>()
    // одна и та же оценка приходит в нескольких ответах, поэтому берём наибольшее число из одного, а не сумму
    val fromList = mutableMapOf<Mark, Int>()
    val fromCalendar = mutableMapOf<Mark, Int>()
    val exams = mutableSetOf<Exam>()
    for (i in 0 until pages.length()) {
        val page = pages.getJSONObject(i)
        val body = try {
            JSONTokener(page.getString("t")).nextValue()
        } catch (e: Exception) {
            null
        }
        if (page.getString("u").contains("homework", true) || page.getString("u").contains("eventcalendar", true)) {
            collect(body, found)
        }
        val list = page.getString("u").contains("mark", true)
        val one = mutableMapOf<String, Mark>()
        marks(body, "", null, list, one)
        val target = if (list) fromList else fromCalendar
        one.values.groupingBy { it }.eachCount().forEach { (mark, n) -> target[mark] = maxOf(n, target[mark] ?: 0) }
        Exams.find(body, "", null, exams)
        // только названия полей, без данных: чтобы поправить разбор, если формат другой
        var sample: Any? = body
        if (sample is JSONObject) sample = sample.opt("payload") ?: sample.opt("response") ?: sample
        if (sample is JSONArray) sample = sample.opt(0)
        shapes.add(Uri.parse(page.getString("u")).path.orEmpty() + ": " +
            ((sample as? JSONObject)?.keys()?.asSequence()?.joinToString() ?: "пусто"))
    }
    val subjects = ScheduleStore(c).loadLessons().map { it.subject }.distinct()
    val newExams = Exams.add(c, exams.map { it.copy(subject = SubjectMatch.resolve(it.subject, subjects)) })
    val grades = (if (fromList.isNotEmpty()) fromList else fromCalendar).flatMap { (mark, n) -> List(n) { mark } }
    val newMarks = addMarks(c, grades)
    val marksText = (if (newExams > 0) "Новых контрольных: $newExams. " else "") +
        (if (grades.isEmpty()) "" else "Новых оценок: $newMarks. ")
    if (found.isEmpty() && marksText.isNotEmpty()) return marksText
    if (found.isEmpty()) return "Задания и оценки не распознаны. Пришлите снимок этого текста:\n" + shapes.distinct().joinToString("\n")
    val store = HomeworkStore(c)
    val tasks = store.load().toMutableList()
    val format = DateTimeFormatter.ofPattern("dd.MM.yyyy")
    val oldest = LocalDate.now().minusDays(7)
    var added = 0
    found.distinct().filter { it.date == null || !it.date.isBefore(oldest) }.forEach { f ->
        val due = f.date?.format(format).orEmpty()
        if (tasks.none { it.subject == f.subject && it.description == f.text && it.dueDate == due }) {
            tasks.add(HomeworkTask(System.currentTimeMillis() + added, f.subject, f.text, due))
            added++
        }
    }
    store.save(tasks)
    return marksText + if (added == 0) "Новых заданий нет." else "Добавлено заданий: $added"
}

@Composable
fun DiaryDialog(onClose: () -> Unit) {
    var web by remember { mutableStateOf<WebView?>(null) }
    var message by remember { mutableStateOf("Войдите и откройте домашние задания или оценки: они добавятся сами.") }

    val scope = rememberCoroutineScope()

    // задания забираются сами, как только страница их загрузила
    LaunchedEffect(Unit) {
        var last = ""
        while (true) {
            delay(2000)
            val view = web ?: continue
            if (!Uri.parse(view.url.orEmpty()).host.orEmpty().endsWith("mosreg.ru")) continue
            view.evaluateJavascript("JSON.stringify(window.__hw || [])") { raw ->
                // "[]" в кавычках значит, что пока ничего не поймано
                if (raw != last && raw != "\"[]\"" && raw != "null") {
                    last = raw
                    message = take(view.context, raw)
                    // запоминаем страницы, где были данные, чтобы потом обойти их одной кнопкой
                    val url = view.url.orEmpty()
                    val prefs = diaryPrefs(view.context)
                    val pages = prefs.getStringSet("pages", emptySet()).orEmpty()
                    val edit = prefs.edit().putLong("time", System.currentTimeMillis())
                    if (url.startsWith("https://") && pages.size < 6) edit.putStringSet("pages", pages + url)
                    edit.apply()
                }
            }
        }
    }

    Dialog(
        onDismissRequest = { web?.let { if (it.canGoBack()) it.goBack() else onClose() } ?: onClose() },
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(Modifier.fillMaxSize()) {
            Column(Modifier.systemBarsPadding().imePadding()) {
                Row(Modifier.padding(horizontal = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = {
                        val view = web
                        if (view != null && Uri.parse(view.url.orEmpty()).host.orEmpty().endsWith("mosreg.ru")) {
                            view.evaluateJavascript("JSON.stringify(window.__hw || [])") { message = take(view.context, it) }
                        } else {
                            message = "Сначала войдите в дневник."
                        }
                    }) { Text("📥 Забрать") }
                    TextButton(onClick = {
                        val view = web ?: return@TextButton
                        val pages = setOf(PAGE) + diaryPrefs(view.context).getStringSet("pages", emptySet()).orEmpty()
                        scope.launch {
                            pages.forEachIndexed { i, url ->
                                message = "Обновляю: страница ${i + 1} из ${pages.size}…"
                                view.loadUrl(url)
                                delay(8000)
                            }
                            message = "Обновление закончено."
                        }
                    }) { Text("🔄 Всё") }
                    TextButton(onClick = {
                        CookieManager.getInstance().removeAllCookies(null)
                        WebStorage.getInstance().deleteAllData()
                        web?.loadUrl(PAGE)
                        message = "Вы вышли из дневника."
                    }) { Text("Выйти") }
                    TextButton(onClick = onClose) { Text("✕") }
                }
                Text(
                    message, fontSize = 13.sp,
                    modifier = Modifier.heightIn(max = 140.dp).verticalScroll(rememberScrollState()).padding(horizontal = 12.dp)
                )
                val context = LocalContext.current
                val time = diaryPrefs(context).getLong("time", 0L)
                if (time > 0) Text(
                    "Последние данные: " + SimpleDateFormat("dd.MM HH:mm", Locale.getDefault()).format(Date(time)),
                    fontSize = 12.sp, modifier = Modifier.padding(horizontal = 12.dp)
                )
                AndroidView(
                    modifier = Modifier.fillMaxWidth().weight(1f),
                    factory = { context ->
                        WebView(context).apply {
                            settings.javaScriptEnabled = true
                            settings.domStorageEnabled = true
                            settings.allowFileAccess = false
                            val early = WebViewFeature.isFeatureSupported(WebViewFeature.DOCUMENT_START_SCRIPT)
                            if (early) WebViewCompat.addDocumentStartJavaScript(this, HOOK, setOf("https://*.mosreg.ru"))
                            webViewClient = object : WebViewClient() {
                                override fun onPageStarted(view: WebView, url: String?, favicon: Bitmap?) {
                                    if (!early) view.evaluateJavascript(HOOK, null)
                                }

                                // только защищённые адреса внутри этого окна
                                override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest) =
                                    request.url.scheme != "https"
                            }
                            loadUrl(PAGE)
                            web = this
                        }
                    },
                    onRelease = { it.destroy() }
                )
            }
        }
    }
}

/** Оценки из дневника всегда записаны ровно на 12:00:00, так их и отличаем. */
fun removeDiaryGrades(c: Context) {
    val store = ScheduleStore(c)
    val zone = ZoneId.systemDefault()
    store.grades().forEach { (subject, list) ->
        for (i in list.indices.reversed()) {
            val time = list[i].time
            if (time <= 0) continue
            val at = Instant.ofEpochMilli(time).atZone(zone).toLocalTime()
            if (at.hour == 12 && at.minute == 0 && at.second == 0 && time % 1000 == 0L) store.removeGrade(subject, i)
        }
    }
}
