package com.example.lessonwidget

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay

private enum class Step { WELCOME, REG_DATA, REG_PIN, REG_PIN2, LOGIN_DATA, PIN }

/** Пока не введён PIN, приложение закрыто экраном входа. После выхода экран появляется снова. */
@Composable
fun AuthGate(content: @Composable (onLogout: () -> Unit) -> Unit) {
    val ctx = LocalContext.current
    val accounts = remember { AccountStore(ctx) }
    var loggedIn by rememberSaveable { mutableStateOf(false) }
    if (loggedIn) {
        content { loggedIn = false }
    } else {
        LessonTheme(Color(0xFF7FD1E8)) {
            AuthScreen(accounts) { acc ->
                accounts.setActive(acc)
                LessonWidgetProvider.refreshAll(ctx)
                loggedIn = true
            }
        }
    }
}

@Composable
private fun PinDots(count: Int) {
    Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
        for (i in 0 until 4) {
            Box(
                Modifier.size(16.dp).clip(CircleShape)
                    .background(if (i < count) Color.White else Color.White.copy(alpha = 0.25f))
            )
        }
    }
}

/** Ввод PIN из четырёх цифр цифровой клавиатурой. */
@Composable
private fun PinEntry(
    title: String,
    subtitle: String,
    error: String,
    resetKey: Any,
    onComplete: (String) -> Unit
) {
    var entry by remember(resetKey) { mutableStateOf("") }
    val cb by rememberUpdatedState(onComplete)

    LaunchedEffect(entry) {
        if (entry.length == 4) {
            delay(120)
            val value = entry
            entry = ""
            cb(value)
        }
    }

    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Text(title, fontSize = 26.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
        Text(subtitle, color = Color.White.copy(alpha = 0.75f), textAlign = TextAlign.Center)
        PinDots(entry.length)
        Text(
            error,
            color = Color(0xFFFF8A80),
            textAlign = TextAlign.Center,
            modifier = Modifier.heightIn(min = 22.dp)
        )
        val keys = listOf(
            listOf("1", "2", "3"), listOf("4", "5", "6"),
            listOf("7", "8", "9"), listOf("", "0", "⌫")
        )
        keys.forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                row.forEach { k ->
                    if (k.isEmpty()) {
                        Spacer(Modifier.size(72.dp))
                    } else {
                        Box(
                            Modifier.size(72.dp).clip(CircleShape)
                                .background(Color.White.copy(alpha = 0.12f))
                                .clickable {
                                    if (k == "⌫") {
                                        if (entry.isNotEmpty()) entry = entry.dropLast(1)
                                    } else if (entry.length < 4) {
                                        entry += k
                                    }
                                },
                            contentAlignment = Alignment.Center
                        ) { Text(k, fontSize = 26.sp) }
                    }
                }
            }
        }
    }
}

@Composable
private fun PersonFields(
    name: String, onName: (String) -> Unit,
    surname: String, onSurname: (String) -> Unit,
    cls: String, onCls: (String) -> Unit
) {
    val caps = KeyboardOptions(capitalization = KeyboardCapitalization.Words)
    OutlinedTextField(name, onName, label = { Text("Имя") }, singleLine = true,
        keyboardOptions = caps, modifier = Modifier.fillMaxWidth())
    OutlinedTextField(surname, onSurname, label = { Text("Фамилия") }, singleLine = true,
        keyboardOptions = caps, modifier = Modifier.fillMaxWidth())
    OutlinedTextField(cls, onCls, label = { Text("Класс (цифра и буква, например 6М)") }, singleLine = true,
        modifier = Modifier.fillMaxWidth())
}

@Composable
fun AuthScreen(accounts: AccountStore, onSuccess: (Account) -> Unit) {
    val ctx = LocalContext.current
    var step by remember { mutableStateOf(if (accounts.list().isEmpty()) Step.WELCOME else Step.PIN) }
    var target by remember { mutableStateOf(accounts.active()) }
    var name by remember { mutableStateOf("") }
    var surname by remember { mutableStateOf("") }
    var cls by remember { mutableStateOf("") }
    var pin1 by remember { mutableStateOf("") }
    var error by remember { mutableStateOf("") }
    var forgot by remember { mutableStateOf(false) }

    fun checkData(): String? {
        if (name.trim().length < 2) return "Введи имя"
        if (surname.trim().length < 2) return "Введи фамилию"
        if (AccountManager.normalizeClass(cls) == null) return "Класс: цифра от 1 до 11 и буква, например 6М"
        return null
    }

    fun backFromForm() {
        error = ""
        step = if (accounts.list().isEmpty()) Step.WELCOME else Step.PIN
    }

    Box(
        Modifier.fillMaxSize()
            .background(Brush.verticalGradient(listOf(Color(0xFF0B1A2B), Color(0xFF16405E))))
            .statusBarsPadding().navigationBarsPadding().imePadding()
    ) {
        Surface(color = Color.Transparent, contentColor = Color.White) {
            Column(
                Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                when (step) {
                    Step.WELCOME -> {
                        Text("Добро пожаловать", fontSize = 28.sp, fontWeight = FontWeight.Bold,
                            textAlign = TextAlign.Center)
                        Spacer(Modifier.height(8.dp))
                        Text(
                            "Создай личный кабинет или войди. Данные хранятся только на этом телефоне.",
                            color = Color.White.copy(alpha = 0.75f), textAlign = TextAlign.Center
                        )
                        Spacer(Modifier.height(28.dp))
                        Button(onClick = { error = ""; step = Step.REG_DATA }, modifier = Modifier.fillMaxWidth()) {
                            Text("Регистрация")
                        }
                        Spacer(Modifier.height(10.dp))
                        OutlinedButton(onClick = { error = ""; step = Step.LOGIN_DATA }, modifier = Modifier.fillMaxWidth()) {
                            Text("Войти")
                        }
                    }

                    Step.REG_DATA, Step.LOGIN_DATA -> {
                        val registering = step == Step.REG_DATA
                        Text(if (registering) "Регистрация" else "Вход", fontSize = 26.sp,
                            fontWeight = FontWeight.Bold)
                        Spacer(Modifier.height(14.dp))
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            PersonFields(name, { name = it }, surname, { surname = it }, cls, { cls = it })
                        }
                        val cn = AccountManager.normalizeClass(cls)
                        if (registering && cn != null) {
                            Spacer(Modifier.height(8.dp))
                            Text(
                                if (ClassSchedules.forClass(cn) != null) "Расписание $cn подставится автоматически"
                                else "Для класса $cn готового расписания пока нет, уроки добавишь сам",
                                fontSize = 13.sp, color = Color.White.copy(alpha = 0.75f),
                                textAlign = TextAlign.Center
                            )
                        }
                        Text(error, color = Color(0xFFFF8A80), textAlign = TextAlign.Center,
                            modifier = Modifier.padding(top = 8.dp).heightIn(min = 20.dp))
                        Spacer(Modifier.height(8.dp))
                        Button(
                            onClick = {
                                val e = checkData()
                                if (e != null) {
                                    error = e
                                } else if (registering) {
                                    if (accounts.find(name, surname, cls) != null) {
                                        error = "Такой аккаунт уже есть. Нажми «Войти»"
                                    } else {
                                        error = ""
                                        step = Step.REG_PIN
                                    }
                                } else {
                                    val acc = accounts.find(name, surname, cls)
                                    if (acc == null) {
                                        error = "Аккаунт не найден. Проверь данные или зарегистрируйся"
                                    } else {
                                        target = acc
                                        error = ""
                                        step = Step.PIN
                                    }
                                }
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) { Text("Дальше") }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            TextButton(onClick = { backFromForm() }) { Text("Назад") }
                            TextButton(onClick = {
                                error = ""
                                step = if (registering) Step.LOGIN_DATA else Step.REG_DATA
                            }) { Text(if (registering) "Уже есть аккаунт" else "Регистрация") }
                        }
                    }

                    Step.REG_PIN -> PinEntry(
                        "Придумай PIN", "4 цифры. Не используй PIN от банка или телефона.", error, step
                    ) { p ->
                        pin1 = p
                        error = ""
                        step = Step.REG_PIN2
                    }

                    Step.REG_PIN2 -> PinEntry("Повтори PIN", "Ещё раз те же 4 цифры", error, step) { p ->
                        if (p == pin1) {
                            val acc = accounts.create(name, surname, cls, p)
                            if (acc != null) {
                                onSuccess(acc)
                            } else {
                                error = "Не получилось создать аккаунт"
                                step = Step.REG_DATA
                            }
                        } else {
                            error = "PIN не совпал, попробуй ещё раз"
                            pin1 = ""
                            step = Step.REG_PIN
                        }
                    }

                    Step.PIN -> {
                        val t = target
                        if (t == null) {
                            Text("Аккаунтов на этом телефоне нет", fontSize = 22.sp, textAlign = TextAlign.Center)
                            Spacer(Modifier.height(16.dp))
                            Button(onClick = { step = Step.REG_DATA }) { Text("Регистрация") }
                        } else {
                            PinEntry("Привет, ${t.name}!", "Введи PIN", error, step) { p ->
                                val r = accounts.verify(t, p)
                                if (r.ok) {
                                    onSuccess(t)
                                } else {
                                    error = if (r.lockSeconds > 0) "Слишком много попыток. Подожди ${r.lockSeconds} с"
                                    else "Неверный PIN. Осталось попыток: ${r.attemptsLeft}"
                                }
                            }
                            Spacer(Modifier.height(12.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                TextButton(onClick = { error = ""; name = ""; surname = ""; cls = ""; step = Step.LOGIN_DATA }) {
                                    Text("Войти другим")
                                }
                                TextButton(onClick = { error = ""; step = Step.REG_DATA }) { Text("Регистрация") }
                            }
                            TextButton(onClick = { forgot = true }) { Text("Забыл PIN") }
                        }
                    }
                }
            }
        }
    }

    val t = target
    if (forgot && t != null) {
        AlertDialog(
            onDismissRequest = { forgot = false },
            title = { Text("Забыл PIN?") },
            text = {
                Text(
                    "PIN нельзя восстановить: всё хранится только на этом телефоне. " +
                        "Можно удалить аккаунт ${t.fullName} вместе с его данными и зарегистрироваться заново."
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    accounts.delete(t)
                    LessonWidgetProvider.refreshAll(ctx)
                    forgot = false
                    error = ""
                    target = accounts.active()
                    step = if (accounts.list().isEmpty()) Step.WELCOME else Step.PIN
                }) { Text("Удалить аккаунт", color = Color(0xFFFF6B6B)) }
            },
            dismissButton = { TextButton(onClick = { forgot = false }) { Text("Отмена") } }
        )
    }
}

/** «Личный кабинет» в настройках. */
@Composable
fun CabinetCard(onLogout: () -> Unit) {
    val ctx = LocalContext.current
    val accounts = remember { AccountStore(ctx) }
    val acc = remember { accounts.active() }
    var changePin by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }

    GlassCard {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Личный кабинет", fontWeight = FontWeight.SemiBold)
            if (acc == null) {
                Text("Аккаунт не создан. Нажми «Выйти», чтобы зарегистрироваться.",
                    color = Color.White.copy(alpha = 0.75f))
            } else {
                Text(acc.fullName, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                Text("Класс ${acc.cls}", color = Color.White.copy(alpha = 0.8f))
                Text("Данные хранятся только на этом телефоне. PIN защищает вход в приложение, " +
                    "а виджет на рабочем столе остаётся виден.",
                    fontSize = 12.sp, color = Color.White.copy(alpha = 0.7f))
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (acc != null) {
                    OutlinedButton(onClick = { changePin = true }) { Text("Сменить PIN") }
                }
                Button(onClick = onLogout) { Text("Выйти") }
            }
            if (acc != null) {
                TextButton(onClick = { confirmDelete = true }) {
                    Text("Удалить аккаунт и данные", color = Color(0xFFFF6B6B))
                }
            }
        }
    }

    if (changePin && acc != null) {
        var old by remember { mutableStateOf("") }
        var new1 by remember { mutableStateOf("") }
        var new2 by remember { mutableStateOf("") }
        val pinOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword)
        AlertDialog(
            onDismissRequest = { changePin = false },
            title = { Text("Сменить PIN") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(old, { old = it.filter(Char::isDigit).take(4) },
                        label = { Text("Старый PIN") }, singleLine = true,
                        visualTransformation = PasswordVisualTransformation(), keyboardOptions = pinOptions)
                    OutlinedTextField(new1, { new1 = it.filter(Char::isDigit).take(4) },
                        label = { Text("Новый PIN (4 цифры)") }, singleLine = true,
                        visualTransformation = PasswordVisualTransformation(), keyboardOptions = pinOptions)
                    OutlinedTextField(new2, { new2 = it.filter(Char::isDigit).take(4) },
                        label = { Text("Повтори новый PIN") }, singleLine = true,
                        visualTransformation = PasswordVisualTransformation(), keyboardOptions = pinOptions)
                }
            },
            confirmButton = {
                TextButton(
                    enabled = old.length == 4 && new1.length == 4 && new1 == new2,
                    onClick = {
                        val r = accounts.changePin(acc, old, new1)
                        val msg = when {
                            r.ok -> "PIN изменён"
                            r.lockSeconds > 0 -> "Слишком много попыток. Подожди ${r.lockSeconds} с"
                            else -> "Старый PIN неверный. Осталось попыток: ${r.attemptsLeft}"
                        }
                        Toast.makeText(ctx, msg, Toast.LENGTH_LONG).show()
                        if (r.ok) changePin = false
                    }
                ) { Text("Сменить") }
            },
            dismissButton = { TextButton(onClick = { changePin = false }) { Text("Отмена") } }
        )
    }

    if (confirmDelete && acc != null) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("Удалить аккаунт?") },
            text = {
                Text("Аккаунт ${acc.fullName} будет удалён вместе с расписанием, оценками, " +
                    "заданиями и фото фона. Вернуть это нельзя.")
            },
            confirmButton = {
                TextButton(onClick = {
                    accounts.delete(acc)
                    LessonWidgetProvider.refreshAll(ctx)
                    confirmDelete = false
                    onLogout()
                }) { Text("Удалить", color = Color(0xFFFF6B6B)) }
            },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("Отмена") } }
        )
    }
}
