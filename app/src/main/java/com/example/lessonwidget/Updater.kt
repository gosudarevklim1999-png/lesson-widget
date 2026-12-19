package com.example.lessonwidget

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.FileProvider
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

/** Что нашли в последнем релизе на GitHub. */
data class UpdateInfo(val version: String, val apkUrl: String, val notes: String)

/**
 * Обновление приложения из самого приложения.
 * Смотрит последний релиз репозитория, сравнивает версию, скачивает APK и открывает установщик Android.
 * Интернет нужен только для этого.
 */
object Updater {
    private const val API =
        "https://api.github.com/repos/gosudarevklim1999-png/lesson-widget/releases/latest"

    private val main = Handler(Looper.getMainLooper())

    fun currentVersion(context: Context): String =
        try {
            context.packageManager.getPackageInfo(context.packageName, 0).versionName ?: "0"
        } catch (e: Exception) {
            "0"
        }

    /** Проверяет релиз. onResult вызывается в главном потоке; null — нового нет или нет сети. */
    fun check(context: Context, onResult: (UpdateInfo?) -> Unit) {
        val appContext = context.applicationContext
        Thread {
            val info = try {
                val conn = URL(API).openConnection() as HttpURLConnection
                conn.connectTimeout = 8000
                conn.readTimeout = 8000
                conn.setRequestProperty("Accept", "application/vnd.github+json")
                conn.setRequestProperty("User-Agent", "LessonWidget")
                if (conn.responseCode != 200) {
                    null
                } else {
                    val json = JSONObject(conn.inputStream.bufferedReader().use { it.readText() })
                    val name = json.optString("name")
                    val version = Regex("""\d+(\.\d+)*""").find(name)?.value
                    val assets = json.optJSONArray("assets")
                    var apk: String? = null
                    if (assets != null) {
                        for (i in 0 until assets.length()) {
                            val a = assets.getJSONObject(i)
                            if (a.optString("name").endsWith(".apk")) {
                                apk = a.optString("browser_download_url")
                                break
                            }
                        }
                    }
                    if (version != null && apk != null && isNewer(version, currentVersion(appContext))) {
                        UpdateInfo(version, apk, json.optString("body"))
                    } else null
                }
            } catch (e: Exception) {
                null
            }
            main.post { onResult(info) }
        }.start()
    }

    fun isNewer(remote: String, local: String): Boolean {
        val r = remote.split(".").map { it.toIntOrNull() ?: 0 }
        val l = local.split(".").map { it.toIntOrNull() ?: 0 }
        for (i in 0 until maxOf(r.size, l.size)) {
            val a = r.getOrElse(i) { 0 }
            val b = l.getOrElse(i) { 0 }
            if (a != b) return a > b
        }
        return false
    }

    /** Скачивает APK в кэш. onProgress: 0..100, либо -1 если размер неизвестен. */
    fun download(
        context: Context,
        info: UpdateInfo,
        onProgress: (Int) -> Unit,
        onDone: (File?) -> Unit
    ) {
        val appContext = context.applicationContext
        Thread {
            var result: File? = null
            try {
                val dir = File(appContext.cacheDir, "updates").apply { mkdirs() }
                dir.listFiles()?.forEach { it.delete() }
                val file = File(dir, "LessonWidget.apk")
                val conn = URL(info.apkUrl).openConnection() as HttpURLConnection
                conn.connectTimeout = 10000
                conn.readTimeout = 20000
                conn.setRequestProperty("User-Agent", "LessonWidget")
                val total = conn.contentLength
                var done = 0L
                var last = -2
                conn.inputStream.use { input ->
                    file.outputStream().use { out ->
                        val buf = ByteArray(32 * 1024)
                        while (true) {
                            val n = input.read(buf)
                            if (n < 0) break
                            out.write(buf, 0, n)
                            done += n
                            val p = if (total > 0) (done * 100 / total).toInt() else -1
                            if (p != last) {
                                last = p
                                main.post { onProgress(p) }
                            }
                        }
                    }
                }
                if (file.length() > 0) result = file
            } catch (e: Exception) {
                result = null
            }
            main.post { onDone(result) }
        }.start()
    }

    /** Открывает установщик. Если нужно разрешение «Установка неизвестных приложений» — открывает настройки. */
    fun install(context: Context, apk: File): Boolean {
        if (!context.packageManager.canRequestPackageInstalls()) {
            val intent = Intent(
                Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                Uri.parse("package:${context.packageName}")
            ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(intent)
            return false
        }
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", apk)
        val intent = Intent(Intent.ACTION_VIEW)
            .setDataAndType(uri, "application/vnd.android.package-archive")
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(intent)
        return true
    }
}

/** Окно «Доступна версия X». Ничего не рисует, пока нового релиза нет. */
@Composable
fun UpdateHost() {
    val context = LocalContext.current
    var info by remember { mutableStateOf<UpdateInfo?>(null) }
    var dismissed by remember { mutableStateOf(false) }
    var progress by remember { mutableStateOf<Int?>(null) }
    var apk by remember { mutableStateOf<java.io.File?>(null) }
    var error by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(Unit) { Updater.check(context) { info = it } }

    val update = info
    if (update == null || dismissed) return

    val downloading = progress != null && apk == null

    AlertDialog(
        onDismissRequest = { if (!downloading) dismissed = true },
        title = { Text("Доступна версия ${update.version}") },
        text = {
            Text(
                when {
                    error != null -> error!!
                    downloading -> {
                        val p = progress ?: -1
                        if (p >= 0) "Скачиваю… $p%" else "Скачиваю…"
                    }
                    apk != null -> "Готово. Нажми «Установить»; если Android попросит разрешение, включи его и вернись в приложение."
                    else -> "У тебя ${Updater.currentVersion(context)}. Обновить сейчас? Расписание и настройки сохранятся."
                }
            )
        },
        confirmButton = {
            TextButton(
                enabled = !downloading,
                onClick = {
                    error = null
                    val ready = apk
                    if (ready != null) {
                        Updater.install(context, ready)
                    } else {
                        progress = -1
                        Updater.download(context, update, { progress = it }) { file ->
                            if (file == null) {
                                progress = null
                                error = "Не получилось скачать. Проверь интернет и попробуй ещё раз."
                            } else {
                                apk = file
                                Updater.install(context, file)
                            }
                        }
                    }
                }
            ) { Text(if (apk != null) "Установить" else "Обновить") }
        },
        dismissButton = {
            TextButton(enabled = !downloading, onClick = { dismissed = true }) { Text("Позже") }
        }
    )
}
