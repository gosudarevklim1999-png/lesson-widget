package com.example.lessonwidget

import android.widget.Toast
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.app.NotificationManagerCompat
import java.security.MessageDigest
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private const val DEV_HASH = "45f08674dac2118f24c30eff9bfa7835daf8da0958a32c0779bbf5bc0ead1cbd"

private fun devHash(p: String): String =
    MessageDigest.getInstance("SHA-256").digest(("lw-dev:" + p).toByteArray())
        .joinToString("") { "%02x".format(it) }

private fun stamp(t: Long): String =
    if (t <= 0L) "—" else SimpleDateFormat("dd.MM.yyyy HH:mm", Locale.getDefault()).format(Date(t))

/** Еле заметная надпись внизу настроек. Открывает режим разработчика по паролю. */
@Composable
fun DevModeEntry() {
    val ctx = LocalContext.current
    var askPass by remember { mutableStateOf(false) }
    var showDev by remember { mutableStateOf(false) }
    var pass by remember { mutableStateOf("") }

    Text(
        "режим разработчика",
        fontSize = 8.sp,
        color = Color.White.copy(alpha = 0.22f),
        textAlign = TextAlign.Center,
        modifier = Modifier.fillMaxWidth().clickable { pass = ""; askPass = true }.padding(vertical = 14.dp)
    )

    if (askPass) {
        AlertDialog(
            onDismissRequest = { askPass = false },
            title = { Text("Пароль") },
            text = {
                OutlinedTextField(
                    value = pass,
                    onValueChange = { pass = it.filter(Char::isDigit).take(8) },
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword)
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    if (devHash(pass) == DEV_HASH) {
                        askPass = false
                        showDev = true
                    } else {
                        Toast.makeText(ctx, "Неверный пароль", Toast.LENGTH_SHORT).show()
                    }
                }) { Text("Войти") }
            },
            dismissButton = { TextButton(onClick = { askPass = false }) { Text("Отмена") } }
        )
    }

    if (showDev) {
        val accounts = remember { AccountStore(ctx) }
        val list = remember { accounts.list() }
        val activeId = remember { accounts.active()?.id }
        val store = remember { ScheduleStore(ctx) }
        val log = remember { store.gradeLog() }
        val version = remember {
            try {
                ctx.packageManager.getPackageInfo(ctx.packageName, 0).versionName ?: "?"
            } catch (e: Exception) {
                "?"
            }
        }
        val listening = NotificationManagerCompat.getEnabledListenerPackages(ctx).contains(ctx.packageName)

        AlertDialog(
            onDismissRequest = { showDev = false },
            title = { Text("Режим разработчика") },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Версия: $version", fontSize = 13.sp)
                    Text("Чтение уведомлений: " + if (listening) "включено" else "выключено", fontSize = 13.sp)
                    Text("Кто пользуется на этом телефоне (${list.size}):", fontSize = 13.sp)
                    if (list.isEmpty()) Text("— аккаунтов нет", fontSize = 12.sp)
                    list.forEach {
                        Text(
                            (if (it.id == activeId) "● " else "○ ") + it.fullName + ", " + it.cls +
                                "\n    создан " + stamp(it.created) + "\n    последний вход " + stamp(it.lastLogin),
                            fontSize = 12.sp
                        )
                    }
                    Text("Последние оценки из уведомлений:", fontSize = 13.sp)
                    if (log.isEmpty()) Text("— пока ничего", fontSize = 12.sp)
                    log.take(10).forEach {
                        Text(
                            stamp(it.time) + ": " + it.value + ", «" + it.school + "» → " + it.subject,
                            fontSize = 12.sp
                        )
                    }
                    Text(
                        "Всё хранится только на этом телефоне и никуда не отправляется. PIN здесь не виден.",
                        fontSize = 11.sp, color = Color.White.copy(alpha = 0.6f)
                    )
                }
            },
            confirmButton = { TextButton(onClick = { showDev = false }) { Text("Закрыть") } }
        )
    }
}
