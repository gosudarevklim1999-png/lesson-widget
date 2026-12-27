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
import java.time.format.DateTimeFormatter

/** Виджет «Домашка»: задания на завтра и долги, с галочками. */
class HomeworkWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(context: Context, manager: AppWidgetManager, appWidgetIds: IntArray) {
        refreshAll(context)
    }

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        if (intent.action != TOGGLE) return
        val id = intent.getLongExtra("id", -1L)
        val store = HomeworkStore(context)
        val tasks = store.load()
        val task = tasks.firstOrNull { it.id == id } ?: return
        if (!task.done) Coins.reward(context, "h:$id", 3)
        store.save(tasks.map { if (it.id == id) it.copy(done = !it.done) else it })
    }

    companion object {
        private const val TOGGLE = "com.example.lessonwidget.HOMEWORK_TOGGLE"
        private val ROWS = intArrayOf(
            R.id.bag_0, R.id.bag_1, R.id.bag_2, R.id.bag_3, R.id.bag_4, R.id.bag_5, R.id.bag_6, R.id.bag_7
        )

        fun refreshAll(context: Context) {
            val manager = AppWidgetManager.getInstance(context)
            val ids = manager.getAppWidgetIds(ComponentName(context, HomeworkWidgetProvider::class.java))
            if (ids.isEmpty()) return
            val format = DateTimeFormatter.ofPattern("d.M.uuuu")
            fun due(text: String) = try {
                LocalDate.parse(text.trim(), format)
            } catch (e: Exception) {
                null
            }
            val today = LocalDate.now()
            val all = HomeworkStore(context).load()
            // ближайший срок после сегодняшнего дня, в пятницу это понедельник
            val next = all.mapNotNull { due(it.dueDate) }.filter { it.isAfter(today) }.minOrNull() ?: today.plusDays(1)
            val list = all.filter { task ->
                val date = due(task.dueDate)
                if (task.done) date == next else date == null || !date.isAfter(next)
            }.sortedBy { it.done }

            // разметка та же, что у виджета «Рюкзак»
            val views = RemoteViews(context.packageName, R.layout.widget_bag)
            views.setInt(R.id.bag_bg, "setColorFilter", ColorExtras.panel(context))
            val left = list.count { !it.done }
            views.setTextViewText(
                R.id.bag_title,
                if (list.isEmpty()) "📚 Заданий нет" else if (left == 0) "📚 Всё сделано!" else "📚 Домашка: осталось $left"
            )
            views.setOnClickPendingIntent(
                R.id.bag_title,
                PendingIntent.getActivity(
                    context, 702, Intent(context, MainActivity::class.java),
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                )
            )
            ROWS.forEachIndexed { i, row ->
                val task = list.getOrNull(i)
                if (task == null) {
                    views.setViewVisibility(row, View.GONE)
                } else {
                    views.setViewVisibility(row, View.VISIBLE)
                    views.setTextViewText(row, (if (task.done) "✅ " else "⬜ ") + task.subject + ": " + task.description)
                    val intent = Intent(context, HomeworkWidgetProvider::class.java)
                        .setAction(TOGGLE)
                        .setData(Uri.parse("homework://${task.id}"))
                        .putExtra("id", task.id)
                    views.setOnClickPendingIntent(
                        row,
                        PendingIntent.getBroadcast(
                            context, 0, intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                        )
                    )
                }
            }
            ids.forEach { manager.updateAppWidget(it, views) }
        }
    }
}
