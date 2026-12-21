package com.example.lessonwidget

import android.app.Notification
import android.content.ComponentName
import android.content.Context
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification

/**
 * Читает уведомления «Новая оценка» из школьного приложения и кладёт оценку в калькулятор.
 * Все остальные уведомления сразу игнорируются и нигде не сохраняются.
 */
class SchoolNotificationService : NotificationListenerService() {
    override fun onListenerConnected() {
        super.onListenerConnected()
        NotifWatch.connected = true
    }

    override fun onListenerDisconnected() {
        super.onListenerDisconnected()
        NotifWatch.connected = false
        // просим систему подключить службу снова
        try {
            NotificationListenerService.requestRebind(ComponentName(this, SchoolNotificationService::class.java))
        } catch (e: Exception) {
        }
    }

    override fun onNotificationPosted(sbn: StatusBarNotification) {
        try {
            GradeImporter.handle(applicationContext, sbn)
        } catch (e: Exception) {
            // разбор не удался: пропускаем, приложение не должно падать из-за чужого уведомления
        }
    }
}

object GradeImporter {
    private val GRADE = Regex("^\\s*([2-5])\\s*[,.:]\\s*(.+?)\\s*$")

    fun handle(context: Context, sbn: StatusBarNotification) {
        if (sbn.packageName == context.packageName) return
        val n = sbn.notification ?: return
        if (n.flags and Notification.FLAG_GROUP_SUMMARY != 0) return
        val extras = n.extras ?: return

        val title = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString() ?: return
        if (!title.contains("оценк", ignoreCase = true)) return

        val text = (extras.getCharSequence(Notification.EXTRA_TEXT)
            ?: extras.getCharSequence(Notification.EXTRA_BIG_TEXT))?.toString() ?: return
        val m = GRADE.find(text.lines().firstOrNull { it.isNotBlank() } ?: return) ?: return
        val value = m.groupValues[1].toInt()
        val school = m.groupValues[2]

        val key = sbn.packageName + "|" + sbn.id + "|" + sbn.postTime
        val subject = ScheduleStore(context).importGrade(key, school, value) ?: return
        // аватар радуется или грустит
        MascotPrefs.load(context)
        if (MascotPrefs.reactions) {
            MascotEvents.post(context, if (value >= 4) "happy" else "sad", MascotEvents.textFor(value, subject))
        }
    }
}

/** Названия предметов в школьном дневнике и в расписании могут отличаться. */
object SubjectMatch {
    private val SYN = listOf(
        "физическ" to "физкульт", "изобразит" to "изо", "иностран" to "англи",
        "безопасности" to "обзр", "труд" to "технолог", "алгебр" to "математ"
    )
    private val STOP = setOf("язык", "урок", "мои", "для", "при")

    fun resolve(school: String, ours: List<String>): String {
        val s0 = school.lowercase().replace('ё', 'е').trim()
        ours.firstOrNull { it.lowercase().replace('ё', 'е') == s0 }?.let { return it }
        var s = s0
        for ((a, b) in SYN) if (s.contains(a)) s = "$s $b"
        val found = ours.firstOrNull { o ->
            o.lowercase().replace('ё', 'е').split(Regex("[^а-я0-9]+"))
                .filter { it.length >= 3 && it !in STOP }
                .any { w -> s.contains(w.take(5)) }
        }
        return found ?: school.trim()
    }
}
