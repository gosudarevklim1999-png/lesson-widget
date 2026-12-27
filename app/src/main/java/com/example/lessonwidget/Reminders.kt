package com.example.lessonwidget

import android.Manifest
import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.TimePickerDialog
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.FilterChip
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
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
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/**
 * Напоминания: за несколько минут до урока и вечером про завтрашний день
 * (уроки, первый урок и невыполненное домашнее задание).
 * Настройки общие для устройства. Следующее уведомление ставится одним точным будильником.
 */
object Reminders {
    const val ACTION_FIRE = "com.example.lessonwidget.REMINDER_FIRE"
    private const val FILE = "reminders_state"
    private const val CH_LESSON = "lesson_reminders"
    private const val CH_EVENING = "evening_reminders"
    private var loaded = false

    var lessonOn by mutableStateOf(true)
        private set
    var minutes by mutableIntStateOf(5)
        private set
    var eachLesson by mutableStateOf(true)
        private set
    var eveningOn by mutableStateOf(true)
        private set
    var eveningMin by mutableIntStateOf(19 * 60)
        private set

    private fun prefs(ctx: Context) =
        ctx.applicationContext.getSharedPreferences(FILE, Context.MODE_PRIVATE)

    fun load(ctx: Context) {
        if (loaded) return
        val p = prefs(ctx)
        lessonOn = p.getBoolean("lesson_on", true)
        minutes = p.getInt("minutes", 5)
        eachLesson = p.getBoolean("each", true)
        eveningOn = p.getBoolean("evening_on", true)
        eveningMin = p.getInt("evening_min", 19 * 60)
        loaded = true
    }

    fun setLessonOn(ctx: Context, v: Boolean) {
        lessonOn = v
        prefs(ctx).edit().putBoolean("lesson_on", v).apply()
        refresh(ctx)
    }

    fun setMinutes(ctx: Context, v: Int) {
        minutes = v
        prefs(ctx).edit().putInt("minutes", v).apply()
        refresh(ctx)
    }

    fun setEachLesson(ctx: Context, v: Boolean) {
        eachLesson = v
        prefs(ctx).edit().putBoolean("each", v).apply()
        refresh(ctx)
    }

    fun setEveningOn(ctx: Context, v: Boolean) {
        eveningOn = v
        prefs(ctx).edit().putBoolean("evening_on", v).apply()
        refresh(ctx)
    }

    fun setEveningMin(ctx: Context, v: Int) {
        eveningMin = v
        prefs(ctx).edit().putInt("evening_min", v).apply()
        refresh(ctx)
    }

    /** Разрешены ли уведомления от приложения (на Android 13+ нужно отдельное разрешение). */
    fun canNotify(ctx: Context): Boolean {
        val enabled = NotificationManagerCompat.from(ctx).areNotificationsEnabled()
        val perm = Build.VERSION.SDK_INT < 33 ||
            ctx.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
        return enabled && perm
    }

    private fun alarmManager(ctx: Context) = ctx.getSystemService(Context.ALARM_SERVICE) as AlarmManager

    private data class Ev(val at: Long, val kind: String, val lessonId: Long, val day: Int)

    /** Ближайшее напоминание из всех включённых, на неделю вперёд. */
    private fun nextEvent(ctx: Context, nowMs: Long): Ev? {
        val store = ScheduleStore(ctx)
        val zone = ZoneId.systemDefault()
        val today = LocalDate.now(zone)
        val found = ArrayList<Ev>()
        for (off in 0..7) {
            val date = today.plusDays(off.toLong())
            val dow = date.dayOfWeek.value
            val dayLessons = store.lessonsOn(date).sortedBy { it.startMin }
            if (lessonOn) {
                val list = if (eachLesson) dayLessons else dayLessons.take(1)
                for (l in list) {
                    val t = date.atStartOfDay(zone).plusMinutes((l.startMin - minutes).toLong())
                        .toInstant().toEpochMilli()
                    found.add(Ev(t, "lesson", l.id, dow))
                }
            }
            if (eveningOn) {
                val tomorrow = date.plusDays(1).dayOfWeek.value
                if (store.lessonsOn(date.plusDays(1)).isNotEmpty()) {
                    val t = date.atStartOfDay(zone).plusMinutes(eveningMin.toLong())
                        .toInstant().toEpochMilli()
                    found.add(Ev(t, "evening", 0L, tomorrow))
                }
            }
            if (Exams.load(ctx).any { it.date == date.plusDays(1) }) {
                val t = date.atStartOfDay(zone).plusMinutes(18 * 60L).toInstant().toEpochMilli()
                found.add(Ev(t, "exam", 0L, 0))
            }
            if (Birthdays.hasAny(ctx)) {
                if (Birthdays.on(ctx, date.plusDays(1)).isNotEmpty()) {
                    val t = date.atStartOfDay(zone).plusMinutes(19 * 60L).toInstant().toEpochMilli()
                    found.add(Ev(t, "bday_eve", 0L, 0))
                }
                if (Birthdays.on(ctx, date).isNotEmpty()) {
                    val t = date.atStartOfDay(zone).plusMinutes(8 * 60L).toInstant().toEpochMilli()
                    found.add(Ev(t, "bday", 0L, 0))
                }
            }
            if (Pack.morningOn(ctx) && store.lessonsOn(date).isNotEmpty()) {
                val t = date.atStartOfDay(zone).plusMinutes(7 * 60L + 15L).toInstant().toEpochMilli()
                found.add(Ev(t, "pack", 0L, dow))
            }
        }
        return found.filter { it.at > nowMs + 5_000 }.minByOrNull { it.at }
    }

    private fun pending(ctx: Context, ev: Ev?): PendingIntent {
        val i = Intent(ctx, ReminderReceiver::class.java).setAction(ACTION_FIRE)
        if (ev != null) {
            i.putExtra("kind", ev.kind).putExtra("lesson", ev.lessonId)
                .putExtra("day", ev.day).putExtra("at", ev.at)
        }
        return PendingIntent.getBroadcast(
            ctx, 4, i, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
    }

    /** Пересчитывает ближайшее напоминание и ставит на него будильник. */
    fun refresh(ctx: Context) {
        val app = ctx.applicationContext
        load(app)
        val am = alarmManager(app)
        if (!lessonOn && !eveningOn && !Pack.morningOn(app) && !Birthdays.hasAny(app) && Exams.load(app).isEmpty()) {
            am.cancel(pending(app, null))
            return
        }
        val ev = nextEvent(app, System.currentTimeMillis())
        if (ev == null) {
            am.cancel(pending(app, null))
            return
        }
        val pi = pending(app, ev)
        val exact = Build.VERSION.SDK_INT < Build.VERSION_CODES.S || am.canScheduleExactAlarms()
        try {
            if (exact) am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, ev.at, pi)
            else am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, ev.at, pi)
        } catch (e: SecurityException) {
            am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, ev.at, pi)
        }
    }

    private fun channels(ctx: Context) {
        val nm = ctx.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        nm.createNotificationChannel(
            NotificationChannel(CH_LESSON, "Напоминания об уроках", NotificationManager.IMPORTANCE_HIGH)
                .apply { description = "Уведомление за несколько минут до урока" }
        )
        nm.createNotificationChannel(
            NotificationChannel(CH_EVENING, "Вечернее напоминание", NotificationManager.IMPORTANCE_DEFAULT)
                .apply { description = "Что завтра и что осталось сделать" }
        )
    }

    private fun post(ctx: Context, id: Int, channel: String, title: String, text: String) {
        channels(ctx)
        val open = PendingIntent.getActivity(
            ctx, 0, Intent(ctx, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val n = NotificationCompat.Builder(ctx, channel)
            .setSmallIcon(R.drawable.ic_snowflake)
            .setContentTitle(title)
            .setContentText(text.lineSequence().first())
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setContentIntent(open)
            .setAutoCancel(true)
            .build()
        try {
            NotificationManagerCompat.from(ctx).notify(id, n)
        } catch (e: SecurityException) {
        }
    }

    /** Сработал будильник: показываем уведомление. */
    fun fire(ctx: Context, intent: Intent) {
        val app = ctx.applicationContext
        if (!canNotify(app)) return
        val at = intent.getLongExtra("at", 0L)
        val late = System.currentTimeMillis() - at
        when (intent.getStringExtra("kind")) {
            "lesson" -> {
                if (late > 10 * 60_000L) return // телефон «спал», урок уже прошёл
                val id = intent.getLongExtra("lesson", -1L)
                val l = ScheduleStore(app).lessonsOn(LocalDate.now()).firstOrNull { it.id == id } ?: return
                val now = LocalDateTime.now()
                val left = l.startMin - (now.hour * 60 + now.minute)
                val title = if (left > 0) "Через $left мин: ${l.subject}" else "Начинается: ${l.subject}"
                val room = if (l.room.isNotBlank()) "каб. ${l.room}, " else ""
                post(app, (id % 100000).toInt() + 1000, CH_LESSON, title, room + "${fmt(l.startMin)}–${fmt(l.endMin)}")
            }
            "bday_eve", "bday" -> {
                if (late > 3 * 3_600_000L) return
                val eve = intent.getStringExtra("kind") == "bday_eve"
                val date = if (eve) LocalDate.now().plusDays(1) else LocalDate.now()
                val names = Birthdays.on(app, date).map { it.name }
                if (names.isEmpty()) return
                val joined = names.joinToString(", ")
                if (eve) {
                    post(app, 7201, CH_EVENING, "Завтра день рождения 🎂", "Завтра день рождения: $joined. Не забудь поздравить!")
                } else {
                    post(app, 7202, CH_EVENING, "Сегодня день рождения 🎉", "Сегодня день рождения: $joined. Поздравь!")
                }
            }
            "exam" -> {
                if (late > 3 * 3_600_000L) return
                val names = Exams.load(app).filter { it.date == LocalDate.now().plusDays(1) }.map { it.subject }
                if (names.isEmpty()) return
                post(app, 7401, CH_EVENING, "Завтра контрольная 📝", names.joinToString(", ") + ". Повтори сегодня вечером.")
            }
            "pack" -> {
                if (late > 2 * 3_600_000L) return
                val today = LocalDate.now()
                val done = Pack.checked(app, today)
                val left = Pack.items(ScheduleStore(app), today).filter { it.first !in done }
                if (left.isEmpty()) return
                val sb = StringBuilder()
                left.take(6).forEach { sb.append("• ").append(it.second).append("\n") }
                if (left.size > 6) sb.append("и ещё ${left.size - 6}")
                post(app, 7301, CH_LESSON, "Проверь рюкзак", sb.toString().trim())
            }
            "evening" -> {
                if (late > 2 * 3_600_000L) return
                val day = intent.getIntExtra("day", 0)
                val store = ScheduleStore(app)
                val list = store.lessonsOn(LocalDate.now().plusDays(1)).sortedBy { it.startMin }
                if (list.isEmpty()) return
                val title = "Завтра ${DAYS[day - 1]}: уроков ${list.size}, первый в ${fmt(list.first().startMin)}"
                val sb = StringBuilder(list.joinToString(", ") { DayWidgetProvider.shortSubject(it.subject) })
                val notes = store.loadNotes()
                val take = list.map { it.subject }.distinct().mapNotNull { s ->
                    notes[s]?.takeIf { it.isNotBlank() }?.let { DayWidgetProvider.shortSubject(s) + ": " + it }
                }
                if (take.isNotEmpty()) {
                    sb.append("\n\nВзять:")
                    take.forEach { sb.append("\n• ").append(it) }
                }
                val homework = pendingHomework(app)
                if (homework.isNotEmpty()) {
                    sb.append("\n\nНе сделано:")
                    homework.take(4).forEach { sb.append("\n• ").append(it) }
                    if (homework.size > 4) sb.append("\nи ещё ${homework.size - 4}")
                }
                post(app, 7001, CH_EVENING, title, sb.toString())
            }
        }
    }

    /** Невыполненное дз со сроком не позже завтра (или без понятного срока). */
    private fun pendingHomework(ctx: Context): List<String> {
        val fmtDate = DateTimeFormatter.ofPattern("d.M.uuuu")
        val tomorrow = LocalDate.now().plusDays(1)
        return HomeworkStore(ctx).load().filter { !it.done }.filter {
            val due = try { LocalDate.parse(it.dueDate.trim(), fmtDate) } catch (e: Exception) { null }
            due == null || !due.isAfter(tomorrow)
        }.map { DayWidgetProvider.shortSubject(it.subject) + ": " + it.description.take(40) }
    }

    /** Пример для проверки: показывает, как выглядит напоминание. */
    fun sample(ctx: Context) {
        val app = ctx.applicationContext
        if (!canNotify(app)) return
        post(app, 7002, CH_LESSON, "Так выглядит напоминание", "Через $minutes мин: Математика, каб. 307")
    }
}

/** Срабатывает по будильнику, после перезагрузки, смены времени и обновления приложения. */
class ReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == Reminders.ACTION_FIRE) Reminders.fire(context, intent)
        Reminders.refresh(context)
    }
}

/** Карточка в настройках. */
@Composable
fun RemindersCard() {
    val ctx = LocalContext.current
    Reminders.load(ctx)
    var permTick by remember { mutableIntStateOf(0) }
    val resume = QuietMode.resumeTick.value
    val allowed = remember(permTick, resume, Reminders.lessonOn, Reminders.eveningOn) { Reminders.canNotify(ctx) }
    val askPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        permTick += 1
        Reminders.refresh(ctx)
    }
    fun request() {
        if (Build.VERSION.SDK_INT >= 33) askPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
        else openNotificationSettings(ctx)
    }
    val timeText = "%02d:%02d".format(Reminders.eveningMin / 60, Reminders.eveningMin % 60)

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("Напоминания", fontWeight = FontWeight.SemiBold)

        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Перед уроком")
                Text(
                    "Уведомление с названием урока и кабинетом.",
                    fontSize = 12.sp, color = Color.White.copy(alpha = 0.7f)
                )
            }
            Switch(checked = Reminders.lessonOn, onCheckedChange = {
                Reminders.setLessonOn(ctx, it)
                if (it && !Reminders.canNotify(ctx)) request()
            })
        }
        if (Reminders.lessonOn) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(5, 10, 15).forEach { m ->
                    FilterChip(
                        selected = Reminders.minutes == m,
                        onClick = { Reminders.setMinutes(ctx, m) },
                        label = { Text("за $m мин") }
                    )
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(
                    selected = Reminders.eachLesson,
                    onClick = { Reminders.setEachLesson(ctx, true) },
                    label = { Text("Каждый урок") }
                )
                FilterChip(
                    selected = !Reminders.eachLesson,
                    onClick = { Reminders.setEachLesson(ctx, false) },
                    label = { Text("Только первый") }
                )
            }
        }

        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Вечером про завтра")
                Text(
                    "Какие уроки, во сколько первый и что не сделано из дз.",
                    fontSize = 12.sp, color = Color.White.copy(alpha = 0.7f)
                )
            }
            Switch(checked = Reminders.eveningOn, onCheckedChange = {
                Reminders.setEveningOn(ctx, it)
                if (it && !Reminders.canNotify(ctx)) request()
            })
        }
        if (Reminders.eveningOn) {
            OutlinedButton(
                onClick = {
                    TimePickerDialog(
                        ctx,
                        { _, h, m -> Reminders.setEveningMin(ctx, h * 60 + m) },
                        Reminders.eveningMin / 60, Reminders.eveningMin % 60, true
                    ).show()
                },
                modifier = Modifier.fillMaxWidth()
            ) { Text("Время: $timeText") }
        }

        if ((Reminders.lessonOn || Reminders.eveningOn) && !allowed) {
            Text(
                "Уведомления для Дневник+ выключены. Разреши их, иначе напоминания не придут.",
                fontSize = 12.sp, color = Color(0xFFFFB74D)
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = { request() }) { Text("Разрешить") }
                TextButton(onClick = { openNotificationSettings(ctx) }) { Text("Настройки") }
            }
        } else if (Reminders.lessonOn || Reminders.eveningOn) {
            TextButton(onClick = { Reminders.sample(ctx) }) { Text("Прислать пример") }
        }
    }
}

private fun openNotificationSettings(ctx: Context) {
    ctx.startActivity(
        Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
            .putExtra(Settings.EXTRA_APP_PACKAGE, ctx.packageName)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    )
}
