package com.example.lessonwidget

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/**
 * Полная копия настроек и данных. Не входят: ключ помощника, файлы PDF и фото.
 */
object Backup {
    private const val MARK = "allPrefs"

    private fun names(c: Context): List<String> =
        File(c.applicationInfo.dataDir, "shared_prefs").listFiles().orEmpty()
            .filter { it.name.endsWith(".xml") }.map { it.name.removeSuffix(".xml") }

    private fun secret(file: String, key: String) = file == "mascot_ai" && key.contains("key")

    fun export(c: Context): String {
        val all = JSONObject()
        names(c).forEach { name ->
            val data = JSONObject()
            c.getSharedPreferences(name, Context.MODE_PRIVATE).all.forEach { (key, value) ->
                if (!secret(name, key)) {
                    val (type, stored) = when (value) {
                        is Boolean -> "b" to value
                        is Int -> "i" to value
                        is Long -> "l" to value
                        is Float -> "f" to value.toDouble()
                        is Set<*> -> "set" to JSONArray(value.toList())
                        else -> "s" to value.toString()
                    }
                    data.put(key, JSONObject().put("t", type).put("v", stored))
                }
            }
            all.put(name, data)
        }
        return JSONObject().put("version", 3).put(MARK, all).toString()
    }

    fun isFull(text: String): Boolean = try {
        JSONObject(text).has(MARK)
    } catch (e: Exception) {
        false
    }

    /** Сначала читает весь файл, и только если он цел, записывает. */
    fun restore(c: Context, text: String): Boolean = try {
        val all = JSONObject(text).getJSONObject(MARK)
        val writes = all.keys().asSequence().toList().map { name ->
            require(name.none { it == '/' })
            val data = all.getJSONObject(name)
            val prefs = c.getSharedPreferences(name, Context.MODE_PRIVATE)
            val edit = prefs.edit()
            // ключ помощника на этом телефоне остаётся
            prefs.all.keys.filter { !secret(name, it) }.forEach { edit.remove(it) }
            data.keys().forEach { key ->
                val item = data.getJSONObject(key)
                when (item.getString("t")) {
                    "b" -> edit.putBoolean(key, item.getBoolean("v"))
                    "i" -> edit.putInt(key, item.getInt("v"))
                    "l" -> edit.putLong(key, item.getLong("v"))
                    "f" -> edit.putFloat(key, item.getDouble("v").toFloat())
                    "set" -> item.getJSONArray("v").let { a ->
                        edit.putStringSet(key, (0 until a.length()).map { a.getString(it) }.toSet())
                    }
                    else -> edit.putString(key, item.getString("v"))
                }
            }
            edit
        }
        writes.forEach { it.commit() }
        true
    } catch (e: Exception) {
        false
    }

    /** Приложение держит данные в памяти, поэтому после восстановления запускается заново. */
    fun restart(c: Context) {
        LessonWidgetProvider.refreshAll(c)
        c.packageManager.getLaunchIntentForPackage(c.packageName)?.let {
            c.startActivity(android.content.Intent.makeRestartActivityTask(it.component))
        }
        Runtime.getRuntime().exit(0)
    }
}
