package com.example.lessonwidget

import android.content.Context
import android.util.Base64
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec

/** Файл настроек, в котором жили данные до появления аккаунтов. */
const val LEGACY_PREFS = "lesson_widget"

/** Какой аккаунт сейчас активен. Читается виджетом и хранилищами. */
object AccountManager {
    private const val FILE = "accounts"

    fun activePrefs(ctx: Context): String =
        ctx.getSharedPreferences(FILE, Context.MODE_PRIVATE).getString("active_prefs", null) ?: LEGACY_PREFS

    fun activeClass(ctx: Context): String =
        ctx.getSharedPreferences(FILE, Context.MODE_PRIVATE).getString("active_class", null) ?: "6М"

    fun photoName(prefsName: String): String =
        if (prefsName == LEGACY_PREFS) "widget_bg.jpg"
        else "widget_bg_${prefsName.removePrefix(LEGACY_PREFS + "_")}.jpg"

    fun norm(s: String): String = s.trim().lowercase().replace('ё', 'е')

    /** «6м», «6 M» (латиницей) → «6М». Если класс записан неверно, вернёт null. */
    fun normalizeClass(raw: String): String? {
        val lookalike = mapOf(
            'M' to 'М', 'A' to 'А', 'B' to 'В', 'K' to 'К', 'E' to 'Е',
            'H' to 'Н', 'C' to 'С', 'T' to 'Т', 'O' to 'О', 'P' to 'Р', 'X' to 'Х'
        )
        val s = raw.trim().replace(" ", "").uppercase().map { lookalike[it] ?: it }.joinToString("")
        if (!Regex("^\\d{1,2}[А-ЯЁ]$").matches(s)) return null
        val n = s.dropLast(1).toIntOrNull() ?: return null
        return if (n in 1..11) s else null
    }
}

/** Готовые расписания по классам. Пока есть только 6М. */
object ClassSchedules {
    fun forClass(cls: String): List<Lesson>? = if (cls == "6М") DefaultSchedule.lessons() else null
}

class Account(
    val id: String,
    val name: String,
    val surname: String,
    val cls: String,
    val salt: String,
    val hash: String,
    val prefsName: String,
    val created: Long = 0L,
    val lastLogin: Long = 0L
) {
    val fullName: String get() = "$name $surname"
}

class VerifyResult(val ok: Boolean, val lockSeconds: Int = 0, val attemptsLeft: Int = 0)

/** Локальные аккаунты. PIN хранится только в виде хэша, всё остаётся на телефоне. */
class AccountStore(private val context: Context) {
    private val prefs = context.getSharedPreferences("accounts", Context.MODE_PRIVATE)

    fun list(): List<Account> {
        val raw = prefs.getString("list", null) ?: return emptyList()
        return try {
            val arr = JSONArray(raw)
            (0 until arr.length()).map { i ->
                val o = arr.getJSONObject(i)
                Account(
                    o.getString("id"), o.getString("name"), o.getString("surname"), o.getString("cls"),
                    o.getString("salt"), o.getString("hash"), o.getString("prefs"),
                    o.optLong("created", 0L), o.optLong("last", 0L)
                )
            }
        } catch (e: Exception) {
            emptyList()
        }
    }

    private fun save(list: List<Account>) {
        val arr = JSONArray()
        list.forEach {
            arr.put(
                JSONObject().put("id", it.id).put("name", it.name).put("surname", it.surname)
                    .put("cls", it.cls).put("salt", it.salt).put("hash", it.hash).put("prefs", it.prefsName)
                    .put("created", it.created).put("last", it.lastLogin)
            )
        }
        prefs.edit().putString("list", arr.toString()).apply()
    }

    fun active(): Account? {
        val id = prefs.getString("active_id", null)
        val all = list()
        return all.firstOrNull { it.id == id } ?: all.firstOrNull()
    }

    fun setActive(a: Account) {
        prefs.edit()
            .putString("active_id", a.id)
            .putString("active_prefs", a.prefsName)
            .putString("active_class", a.cls)
            .apply()
        val now = System.currentTimeMillis()
        save(list().map {
            if (it.id == a.id) Account(it.id, it.name, it.surname, it.cls, it.salt, it.hash, it.prefsName, it.created, now)
            else it
        })
    }

    fun find(name: String, surname: String, cls: String): Account? {
        val c = AccountManager.normalizeClass(cls) ?: return null
        return list().firstOrNull {
            AccountManager.norm(it.name) == AccountManager.norm(name) &&
                AccountManager.norm(it.surname) == AccountManager.norm(surname) &&
                it.cls == c
        }
    }

    private fun hash(pin: String, salt: ByteArray): String {
        val spec = PBEKeySpec(pin.toCharArray(), salt, 20000, 256)
        val bytes = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded
        return Base64.encodeToString(bytes, Base64.NO_WRAP)
    }

    private fun newSalt(): ByteArray = ByteArray(16).also { SecureRandom().nextBytes(it) }

    /** Создаёт аккаунт. null — если такой уже есть или класс записан неверно. */
    fun create(name: String, surname: String, cls: String, pin: String): Account? {
        val c = AccountManager.normalizeClass(cls) ?: return null
        if (find(name, surname, c) != null) return null
        val all = list()
        val id = java.lang.Long.toHexString(System.nanoTime())
        val salt = newSalt()
        // данные прежней версии достаются первому аккаунту класса 6М
        val adopt = c == "6М" && all.none { it.prefsName == LEGACY_PREFS }
        val acc = Account(
            id, name.trim(), surname.trim(), c,
            Base64.encodeToString(salt, Base64.NO_WRAP), hash(pin, salt),
            if (adopt) LEGACY_PREFS else LEGACY_PREFS + "_" + id,
            System.currentTimeMillis()
        )
        save(all + acc)
        return acc
    }

    /** Проверка PIN: после 5 ошибок подряд вход закрывается на минуту. */
    fun verify(a: Account, pin: String): VerifyResult {
        val now = System.currentTimeMillis()
        val lockUntil = prefs.getLong("lock_" + a.id, 0L)
        if (lockUntil > now) return VerifyResult(false, ((lockUntil - now + 999) / 1000).toInt(), 0)

        val salt = Base64.decode(a.salt, Base64.NO_WRAP)
        val ok = MessageDigest.isEqual(hash(pin, salt).toByteArray(), a.hash.toByteArray())
        if (ok) {
            prefs.edit().remove("fails_" + a.id).remove("lock_" + a.id).apply()
            return VerifyResult(true)
        }
        val fails = prefs.getInt("fails_" + a.id, 0) + 1
        if (fails >= 5) {
            prefs.edit().putInt("fails_" + a.id, 0).putLong("lock_" + a.id, now + 60_000L).apply()
            return VerifyResult(false, 60, 0)
        }
        prefs.edit().putInt("fails_" + a.id, fails).apply()
        return VerifyResult(false, 0, 5 - fails)
    }

    fun changePin(a: Account, oldPin: String, newPin: String): VerifyResult {
        val r = verify(a, oldPin)
        if (!r.ok) return r
        val salt = newSalt()
        val updated = Account(
            a.id, a.name, a.surname, a.cls,
            Base64.encodeToString(salt, Base64.NO_WRAP), hash(newPin, salt), a.prefsName,
            a.created, a.lastLogin
        )
        save(list().map { if (it.id == a.id) updated else it })
        return r
    }

    /** Удаляет аккаунт вместе с его расписанием, оценками, заданиями и фото. */
    fun delete(a: Account) {
        val rest = list().filter { it.id != a.id }
        save(rest)
        context.getSharedPreferences(a.prefsName, Context.MODE_PRIVATE).edit().clear().commit()
        File(context.filesDir, AccountManager.photoName(a.prefsName)).delete()
        prefs.edit().remove("fails_" + a.id).remove("lock_" + a.id).apply()
        if (prefs.getString("active_id", null) == a.id) {
            val next = rest.firstOrNull()
            if (next != null) {
                setActive(next)
            } else {
                prefs.edit().remove("active_id").remove("active_prefs").remove("active_class").apply()
            }
        }
    }
}
