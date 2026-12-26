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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.webkit.WebViewCompat
import androidx.webkit.WebViewFeature
import org.json.JSONArray
import org.json.JSONObject
import org.json.JSONTokener
import java.time.LocalDate
import java.time.format.DateTimeFormatter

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
      if (u.toLowerCase().indexOf('homework') < 0 || !t || t.length > 2000000) return;
      window.__hw.push({u: u.split('?')[0], t: t});
      if (window.__hw.length > 20) window.__hw.shift();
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

/** Добавляет новые задания и возвращает сообщение для человека. */
private fun take(c: Context, raw: String): String {
    val pages = try {
        JSONArray(JSONTokener(raw).nextValue() as String)
    } catch (e: Exception) {
        JSONArray()
    }
    if (pages.length() == 0) return "Пока нечего забирать. Откройте домашние задания, подождите и нажмите «Обновить»."
    val found = mutableListOf<Found>()
    val shapes = mutableListOf<String>()
    for (i in 0 until pages.length()) {
        val page = pages.getJSONObject(i)
        val body = try {
            JSONTokener(page.getString("t")).nextValue()
        } catch (e: Exception) {
            null
        }
        collect(body, found)
        // только названия полей, без данных: чтобы поправить разбор, если формат другой
        var sample: Any? = body
        if (sample is JSONObject) sample = sample.opt("payload") ?: sample.opt("response") ?: sample
        if (sample is JSONArray) sample = sample.opt(0)
        shapes.add(Uri.parse(page.getString("u")).path.orEmpty() + ": " +
            ((sample as? JSONObject)?.keys()?.asSequence()?.joinToString() ?: "пусто"))
    }
    if (found.isEmpty()) return "Задания не распознаны. Пришлите снимок этого текста:\n" + shapes.distinct().joinToString("\n")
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
    return if (added == 0) "Новых заданий нет." else "Добавлено заданий: $added"
}

@Composable
fun DiaryDialog(onClose: () -> Unit) {
    var web by remember { mutableStateOf<WebView?>(null) }
    var message by remember { mutableStateOf("Войдите и откройте домашние задания, потом нажмите «Забрать».") }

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
                    TextButton(onClick = { web?.loadUrl(PAGE) }) { Text("Обновить") }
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
