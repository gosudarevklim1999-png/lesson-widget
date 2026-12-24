package com.example.lessonwidget

import android.app.AlarmManager
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.time.LocalDateTime

/**
 * Тихий режим на уроках: в начале урока включает «Не беспокоить», на перемене и после уроков выключает.
 * Выключает только то, что включило само: если телефон уже был в «Не беспокоить» сам по себе, не трогает.
 * Настройка общая для устройства и не зависит от аккаунта.
 */
object QuietMode {
    const val ACTION_TICK = "com.example.lessonwidget.QUIET_TICK"
    private const val PREFS = "quiet_state"

    /** Растёт при возврате в приложение, чтобы карточка настроек заново проверила доступ. */
    val resumeTick = mutableStateOf(0)

    private fun prefs(ctx: Context) = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
    private fun nm(ctx: Context) = ctx.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
    private fun am(ctx: Context) = ctx.getSystemService(Context.ALARM_SERVICE) as AlarmManager

    fun isEnabled(ctx: Context): Boolean = prefs(ctx).getBoolean("enabled", false)

    fun setEnabled(ctx: Context, value: Boolean) {
        prefs(ctx).edit().putBoolean("enabled", value).apply()
        refresh(ctx)
    }

    fun hasAccess(ctx: Context): Boolean = nm(ctx).isNotificationPolicyAccessGranted

    fun openAccessSettings(ctx: Context) {
        try {
            ctx.startActivity(
                Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            )
        } catch (e: Exception) {
            ctx.startActivity(
                Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${ctx.packageName}"))
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            )
        }
    }

    /** Приводит телефон в нужное состояние и ставит будильник на ближайшую границу урока. */
    fun refresh(ctx: Context) {
        val app = ctx.applicationContext
        if (!isEnabled(app) || !hasAccess(app)) {
            release(app)
            cancel(app)
            return
        }
        val now = LocalDateTime.now()
        val nowMin = now.hour * 60 + now.minute
        val lessons = ScheduleStore(app).loadLessonsEffective(includeClubs = false)
        val st = ScheduleLogic.compute(lessons, now.dayOfWeek.value, nowMin)

        if (st.current != null) engage(app) else release(app)

        val delayMin: Int? = when {
            st.current != null -> st.current.endMin - nowMin
            st.next != null -> st.nextDayOffset * 1440 + st.next.startMin - nowMin
            else -> null
        }
        val minutes = (delayMin ?: 60).coerceAtLeast(1)
        schedule(app, System.currentTimeMillis() + minutes * 60_000L - now.second * 1000L)
    }

    private fun engage(app: Context) {
        val n = nm(app)
        val cur = n.currentInterruptionFilter
        // Если телефон уже в «Не беспокоить» сам по себе, не трогаем и не запоминаем.
        if (cur == NotificationManager.INTERRUPTION_FILTER_ALL ||
            cur == NotificationManager.INTERRUPTION_FILTER_UNKNOWN
        ) {
            try {
                n.setInterruptionFilter(NotificationManager.INTERRUPTION_FILTER_PRIORITY)
                prefs(app).edit().putBoolean("set_by_us", true).apply()
            } catch (e: SecurityException) {
            }
        }
    }

    private fun release(app: Context) {
        if (!prefs(app).getBoolean("set_by_us", false)) return
        try {
            if (hasAccess(app)) nm(app).setInterruptionFilter(NotificationManager.INTERRUPTION_FILTER_ALL)
        } catch (e: SecurityException) {
        }
        prefs(app).edit().putBoolean("set_by_us", false).apply()
    }

    private fun tickIntent(app: Context): PendingIntent = PendingIntent.getBroadcast(
        app, 2,
        Intent(app, QuietReceiver::class.java).setAction(ACTION_TICK),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
    )

    private fun cancel(app: Context) {
        am(app).cancel(tickIntent(app))
    }

    private fun schedule(app: Context, at: Long) {
        val alarm = am(app)
        val pi = tickIntent(app)
        val exact = Build.VERSION.SDK_INT < Build.VERSION_CODES.S || alarm.canScheduleExactAlarms()
        try {
            if (exact) alarm.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi)
            else alarm.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi)
        } catch (e: SecurityException) {
            alarm.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi)
        }
    }
}

/** Срабатывает на границах уроков, после перезагрузки, смены времени и обновления приложения. */
class QuietReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        QuietMode.refresh(context)
    }
}

/** Карточка в настройках с переключателем. */
@Composable
fun QuietCard() {
    val ctx = LocalContext.current
    var on by remember { mutableStateOf(QuietMode.isEnabled(ctx)) }
    val tick = QuietMode.resumeTick.value
    val granted = remember(tick, on) { QuietMode.hasAccess(ctx) }

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Тихий режим на уроках", fontWeight = FontWeight.SemiBold)
                Text(
                    "В начале урока включается «Не беспокоить», на перемене и после уроков выключается. " +
                        "Будильники и важные контакты проходят, как настроено в телефоне.",
                    fontSize = 12.sp, color = Color.White.copy(alpha = 0.7f)
                )
            }
            Switch(checked = on, onCheckedChange = { v ->
                on = v
                QuietMode.setEnabled(ctx, v)
                if (v && !QuietMode.hasAccess(ctx)) QuietMode.openAccessSettings(ctx)
            })
        }
        if (on && !granted) {
            Text(
                "Нужен доступ к режиму «Не беспокоить». Найди Lesson Widget в списке и включи.",
                fontSize = 12.sp, color = Color(0xFFFFB74D)
            )
            OutlinedButton(
                onClick = { QuietMode.openAccessSettings(ctx) },
                modifier = Modifier.fillMaxWidth()
            ) { Text("Дать доступ") }
        }
    }
}
