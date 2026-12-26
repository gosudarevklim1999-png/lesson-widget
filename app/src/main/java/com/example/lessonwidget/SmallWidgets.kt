package com.example.lessonwidget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.view.View
import android.widget.RemoteViews
import java.time.LocalDate
import java.time.LocalDateTime

private fun openApp(c: Context): PendingIntent = PendingIntent.getActivity(
    c, 700, Intent(c, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
)

private fun ids(c: Context, type: Class<*>): IntArray =
    AppWidgetManager.getInstance(c).getAppWidgetIds(ComponentName(c, type))

/** Виджет «Рюкзак»: что собрать, с галочками. */
class BagWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(context: Context, manager: AppWidgetManager, appWidgetIds: IntArray) {
        appWidgetIds.forEach { render(context, manager, it) }
    }

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        when (intent.action) {
            TOGGLE -> {
                val date = try {
                    LocalDate.parse(intent.getStringExtra("date"))
                } catch (e: Exception) {
                    return
                }
                val key = intent.getStringExtra("key") ?: return
                Pack.setChecked(context, date, key, key !in Pack.checked(context, date))
                refreshAll(context)
            }
            Intent.ACTION_BOOT_COMPLETED, Intent.ACTION_TIME_CHANGED, Intent.ACTION_TIMEZONE_CHANGED -> refreshAll(context)
        }
    }

    companion object {
        private const val TOGGLE = "com.example.lessonwidget.BAG_TOGGLE"
        private val ROWS = intArrayOf(
            R.id.bag_0, R.id.bag_1, R.id.bag_2, R.id.bag_3, R.id.bag_4, R.id.bag_5, R.id.bag_6, R.id.bag_7
        )

        fun refreshAll(context: Context) {
            val manager = AppWidgetManager.getInstance(context)
            ids(context, BagWidgetProvider::class.java).forEach { render(context, manager, it) }
        }

        private fun render(context: Context, manager: AppWidgetManager, id: Int) {
            val store = ScheduleStore(context)
            val now = LocalDateTime.now()
            // до полудня показываем сегодня, потом ближайший следующий учебный день
            val start = if (now.hour < 12) now.toLocalDate() else now.toLocalDate().plusDays(1)
            val date = (0L..13L).map { start.plusDays(it) }
                .firstOrNull { Pack.items(store, it).isNotEmpty() } ?: start
            val items = Pack.items(store, date)
            val checked = Pack.checked(context, date)
            // несобранное сверху, чтобы всё можно было отметить
            val sorted = items.sortedBy { it.first in checked }

            val views = RemoteViews(context.packageName, R.layout.widget_bag)
            val day = when (date) {
                now.toLocalDate() -> "сегодня"
                now.toLocalDate().plusDays(1) -> "завтра"
                else -> DAYS[date.dayOfWeek.value - 1]
            }
            val done = items.count { it.first in checked }
            views.setTextViewText(
                R.id.bag_title,
                if (items.isEmpty()) "🎒 Уроков нет" else "🎒 На $day: $done из ${items.size}"
            )
            views.setOnClickPendingIntent(R.id.bag_title, openApp(context))
            views.setInt(R.id.bag_bg, "setColorFilter", ColorExtras.panel(context))
            ROWS.forEachIndexed { i, row ->
                val item = sorted.getOrNull(i)
                if (item == null) {
                    views.setViewVisibility(row, View.GONE)
                } else {
                    val (key, label) = item
                    views.setViewVisibility(row, View.VISIBLE)
                    views.setTextViewText(row, (if (key in checked) "✅ " else "⬜ ") + label)
                    val intent = Intent(context, BagWidgetProvider::class.java)
                        .setAction(TOGGLE)
                        .setData(Uri.parse("bag://$date/${Uri.encode(key)}"))
                        .putExtra("date", date.toString())
                        .putExtra("key", key)
                    views.setOnClickPendingIntent(
                        row,
                        PendingIntent.getBroadcast(
                            context, 0, intent,
                            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                        )
                    )
                }
            }
            manager.updateAppWidget(id, views)
        }
    }
}

/** Виджет с аватаром. */
class AvatarWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(context: Context, manager: AppWidgetManager, appWidgetIds: IntArray) {
        appWidgetIds.forEach { render(context, manager, it) }
    }

    companion object {
        fun refreshAll(context: Context) {
            val manager = AppWidgetManager.getInstance(context)
            ids(context, AvatarWidgetProvider::class.java).forEach { render(context, manager, it) }
        }

        private fun render(context: Context, manager: AppWidgetManager, id: Int) {
            val lessons = ScheduleStore(context).loadLessonsEffective()
            val views = RemoteViews(context.packageName, R.layout.widget_avatar)
            views.setImageViewBitmap(R.id.avatar_image, widgetMascotBitmap(context, lessons, LocalDateTime.now(), 300))
            views.setOnClickPendingIntent(R.id.avatar_image, openApp(context))
            val panel = ColorExtras.panel(context)
            views.setViewVisibility(R.id.avatar_bg, if (panel == 0) View.GONE else View.VISIBLE)
            views.setInt(R.id.avatar_bg, "setColorFilter", panel)
            manager.updateAppWidget(id, views)
        }
    }
}
