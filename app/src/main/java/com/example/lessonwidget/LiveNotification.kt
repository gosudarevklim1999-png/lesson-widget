package com.example.lessonwidget

import android.Manifest
import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import java.time.LocalDateTime

/**
 * Постоянное уведомление в шторке: что идёт сейчас, сколько осталось и что дальше, с полоской прогресса.
 * Во время урока обновляется каждую минуту, перед уроком (за час) показывает «Дальше», в остальное время скрыто.
 */
object LiveNotification {
    const val ACTION_TICK = "com.example.lessonwidget.LIVE_TICK"
    private const val FILE = "live_state"
    private const val CHANNEL = "live_lesson"
    private const val ID = 7100
    private var loaded = false

    var enabled by mutableStateOf(false)
        private set

    private fun prefs(ctx: Context) =
        ctx.applicationContext.getSharedPreferences(FILE, Context.MODE_PRIVATE)

    fun load(ctx: Context) {
        if (loaded) return
        enabled = prefs(ctx).getBoolean("enabled", false)
        loaded = true
    }

    fun setEnabled(ctx: Context, value: Boolean) {
        enabled = value
        prefs(ctx).edit().putBoolean("enabled", value).apply()
        refresh(ctx)
    }

    private fun tickIntent(app: Context): PendingIntent = PendingIntent.getBroadcast(
        app, 5,
        Intent(app, LiveReceiver::class.java).setAction(ACTION_TICK),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
    )

    private fun clear(app: Context) {
        NotificationManagerCompat.from(app).cancel(ID)
    }

    private fun schedule(app: Context, delayMin: Int, secondsIntoMinute: Int) {
        val am = app.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val at = System.currentTimeMillis() + delayMin.coerceAtLeast(1) * 60_000L - secondsIntoMinute * 1000L
        am.setAndAllowWhileIdle(AlarmManager.RTC, at, tickIntent(app))
    }

    /** Показывает, обновляет или убирает уведомление и ставит следующую проверку. */
    fun refresh(ctx: Context) {
        val app = ctx.applicationContext
        load(app)
        if (!enabled || !Reminders.canNotify(app)) {
            clear(app)
            (app.getSystemService(Context.ALARM_SERVICE) as AlarmManager).cancel(tickIntent(app))
            return
        }
        val store = ScheduleStore(app)
        val now = LocalDateTime.now()
        val dow = now.dayOfWeek.value
        val nowMin = now.hour * 60 + now.minute
        val exact = nowMin + now.second / 60f
        val today = store.loadLessonsEffective().filter { it.day == dow }.sortedBy { it.startMin }
        val cur = today.firstOrNull { nowMin >= it.startMin && nowMin < it.endMin }

        val title: String
        val text: String
        val progress: Int?
        val delayMin: Int
        if (cur != null) {
            val after = today.firstOrNull { it.startMin >= cur.endMin && it.id != cur.id }
            val room = if (cur.room.isNotBlank()) ", каб. ${cur.room}" else ""
            val next = if (after != null) " · дальше ${DayWidgetProvider.shortSubject(after.subject)}" else ""
            title = "Сейчас: ${store.emojiFor(cur.subject)} ${cur.subject}"
            text = "до ${fmt(cur.endMin)}, ещё ${cur.endMin - nowMin} мин$room$next"
            progress = (((exact - cur.startMin) / (cur.endMin - cur.startMin).coerceAtLeast(1)) * 100f)
                .toInt().coerceIn(0, 100)
            delayMin = 1
        } else {
            val nxt = today.firstOrNull { it.startMin > nowMin }
            if (nxt == null || nxt.startMin - nowMin > 60) {
                clear(app)
                schedule(app, 15, now.second)
                return
            }
            val room = if (nxt.room.isNotBlank()) ", каб. ${nxt.room}" else ""
            title = "Дальше: ${store.emojiFor(nxt.subject)} ${nxt.subject}"
            text = "в ${fmt(nxt.startMin)}, через ${nxt.startMin - nowMin} мин$room"
            progress = null
            delayMin = minOf(nxt.startMin - nowMin, 5)
        }

        val channel = NotificationChannel(CHANNEL, "Урок в шторке", NotificationManager.IMPORTANCE_LOW)
            .apply {
                description = "Постоянное уведомление: что сейчас идёт и что дальше"
                setShowBadge(false)
            }
        (app.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager).createNotificationChannel(channel)

        val open = PendingIntent.getActivity(
            app, 0, Intent(app, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val builder = NotificationCompat.Builder(app, CHANNEL)
            .setSmallIcon(R.drawable.ic_snowflake)
            .setContentTitle(title)
            .setContentText(text)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setShowWhen(false)
            .setCategory(NotificationCompat.CATEGORY_STATUS)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setContentIntent(open)
        if (progress != null) builder.setProgress(100, progress, false)
        try {
            NotificationManagerCompat.from(app).notify(ID, builder.build())
        } catch (e: SecurityException) {
        }
        schedule(app, delayMin, now.second)
    }
}

/** Срабатывает раз в минуту во время урока, после перезагрузки, смены времени и обновления. */
class LiveReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        LiveNotification.refresh(context)
    }
}

/** Карточка в настройках. */
@Composable
fun LiveCard() {
    val ctx = LocalContext.current
    LiveNotification.load(ctx)
    val askPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        LiveNotification.refresh(ctx)
    }
    Row(verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text("Урок в шторке", fontWeight = FontWeight.SemiBold)
            Text(
                "Постоянное уведомление: что сейчас идёт, сколько осталось и что дальше, с полоской прогресса.",
                fontSize = 12.sp, color = Color.White.copy(alpha = 0.7f)
            )
        }
        Switch(checked = LiveNotification.enabled, onCheckedChange = { on ->
            LiveNotification.setEnabled(ctx, on)
            if (on && !Reminders.canNotify(ctx) && Build.VERSION.SDK_INT >= 33) {
                askPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        })
    }
}
