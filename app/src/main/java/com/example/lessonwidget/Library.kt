package com.example.lessonwidget

import android.content.Context
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.webkit.CookieManager
import android.webkit.URLUtil
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

private const val LIBRARY = "https://authedu.mosreg.ru/"

/** Скачивает PDF с входом из этого окна и добавляет в учебники. */
private fun fetch(c: Context, start: String, agent: String, name: String, done: (String) -> Unit) {
    val app = c.applicationContext
    val main = Handler(Looper.getMainLooper())
    Thread {
        val file = File(app.cacheDir, "download.pdf")
        val ok = try {
            var address = start
            var conn: HttpURLConnection
            var hops = 0
            while (true) {
                require(address.startsWith("https://"))
                conn = URL(address).openConnection() as HttpURLConnection
                conn.instanceFollowRedirects = false
                conn.connectTimeout = 10_000
                conn.readTimeout = 60_000
                conn.setRequestProperty("User-Agent", agent)
                // каждому адресу только его собственные куки
                CookieManager.getInstance().getCookie(address)?.let { conn.setRequestProperty("Cookie", it) }
                if (conn.responseCode !in 300..399 || hops++ >= 5) break
                address = URL(URL(address), conn.getHeaderField("Location")).toString()
            }
            check(conn.responseCode == 200)
            conn.inputStream.use { input -> file.outputStream().use { input.copyTo(it) } }
            val head = ByteArray(4)
            file.inputStream().use { it.read(head) }
            String(head) == "%PDF"
        } catch (e: Exception) {
            false
        }
        main.post {
            if (ok) {
                Textbooks.addBook(app, Uri.fromFile(file), name, name.lowercase().contains("english"))
                done("Учебник добавлен: $name")
            } else {
                done("Это не получилось скачать как PDF.")
            }
        }
    }.start()
}

@Composable
fun LibraryDialog(onClose: () -> Unit) {
    var web by remember { mutableStateOf<WebView?>(null) }
    var message by remember {
        mutableStateOf("Откройте библиотеку и скачайте учебник: PDF добавится сам.")
    }
    Dialog(
        onDismissRequest = { web?.let { if (it.canGoBack()) it.goBack() else onClose() } ?: onClose() },
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(Modifier.fillMaxSize()) {
            Column(Modifier.systemBarsPadding().imePadding()) {
                Row(Modifier.padding(horizontal = 8.dp)) {
                    Text(message, Modifier.weight(1f), fontSize = 13.sp)
                    TextButton(onClick = onClose) { Text("✕") }
                }
                AndroidView(
                    modifier = Modifier.fillMaxWidth().weight(1f),
                    factory = { context ->
                        WebView(context).apply {
                            settings.javaScriptEnabled = true
                            settings.domStorageEnabled = true
                            settings.allowFileAccess = false
                            webViewClient = object : WebViewClient() {
                                override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest) =
                                    request.url.scheme != "https"
                            }
                            setDownloadListener { url, agent, disposition, mime, _ ->
                                if (!url.startsWith("https://")) {
                                    message = "Такую загрузку сохраните в браузере и выберите файл в «Учебниках»."
                                } else {
                                    val name = URLUtil.guessFileName(url, disposition, mime)
                                        .substringBeforeLast('.')
                                    message = "Скачиваю «$name»…"
                                    fetch(context, url, agent, name) { message = it }
                                }
                            }
                            loadUrl(LIBRARY)
                            web = this
                        }
                    },
                    onRelease = { it.destroy() }
                )
            }
        }
    }
}
