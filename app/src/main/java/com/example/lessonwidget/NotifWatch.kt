package com.example.lessonwidget

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.provider.Settings
import android.service.notification.NotificationListenerService
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.core.app.NotificationManagerCompat
import kotlinx.coroutines.delay

/**
 * Следит за чтением уведомлений. В настройках Android доступ может быть «включён»,
 * а саму службу система уже отключила (так часто делают MIUI и HyperOS). Здесь мы отличаем эти случаи.
 */
object NotifWatch {
    /** Подключена ли служба прямо сейчас. Служба и приложение живут в одном процессе. */
    @Volatile var connected = false

    /** Растёт при каждом возврате в приложение, чтобы проверка шла заново. */
    val resumeTick = mutableIntStateOf(0)

    fun granted(ctx: Context): Boolean =
        NotificationManagerCompat.getEnabledListenerPackages(ctx).contains(ctx.packageName)

    /** Просит систему заново подключить службу, если доступ есть, а подключения нет. */
    fun ensure(ctx: Context) {
        if (granted(ctx) && !connected) rebind(ctx)
    }

    fun rebind(ctx: Context) {
        try {
            NotificationListenerService.requestRebind(
                ComponentName(ctx, SchoolNotificationService::class.java)
            )
        } catch (e: Exception) {
        }
    }

    fun openSettings(ctx: Context) {
        ctx.startActivity(
            Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        )
    }
}

/**
 * Окно при запуске: если чтение уведомлений выключено или система отключила службу, просит включить заново.
 * «Позже» скрывает окно до следующего запуска.
 */
@Composable
fun NotifAccessHost() {
    val ctx = LocalContext.current
    var dismissed by remember { mutableStateOf(false) }
    var problem by remember { mutableIntStateOf(0) } // 0 всё хорошо, 1 нет доступа, 2 служба отключена
    val tick = NotifWatch.resumeTick.intValue

    LaunchedEffect(tick) {
        // даём службе несколько секунд подключиться после запуска приложения
        delay(4000)
        problem = when {
            !NotifWatch.granted(ctx) -> 1
            !NotifWatch.connected -> 2
            else -> 0
        }
    }

    if (dismissed || problem == 0) return

    AlertDialog(
        onDismissRequest = { dismissed = true },
        title = {
            Text(if (problem == 1) "Включи чтение уведомлений" else "Чтение уведомлений отключилось")
        },
        text = {
            Text(
                if (problem == 1)
                    "Без этого оценки из школьного приложения не попадут в Lesson Widget. " +
                        "Открой настройки и разреши доступ."
                else
                    "Доступ выдан, но система остановила службу. Выключи доступ для Lesson Widget " +
                        "и включи снова. Ещё помогает автозапуск и «Нет ограничений» в экономии заряда."
            )
        },
        confirmButton = {
            TextButton(onClick = { NotifWatch.openSettings(ctx) }) { Text("Открыть настройки") }
        },
        dismissButton = {
            TextButton(onClick = { dismissed = true }) { Text("Позже") }
        }
    )
}
