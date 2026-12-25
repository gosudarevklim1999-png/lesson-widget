package com.example.lessonwidget

import android.content.Context
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp

class ShopItem(val id: String, val title: String, val price: Int, val wall: Boolean = false)

/** Монеты и покупки для комнаты аватара. Хранятся на устройстве. */
object Coins {
    val items = listOf(
        ShopItem("sky", "Обои «Небо»", 30, true),
        ShopItem("space", "Обои «Космос»", 60, true),
        ShopItem("rug", "Коврик", 20),
        ShopItem("window", "Окно", 30),
        ShopItem("lamp", "Лампа", 40),
        ShopItem("plant", "Цветок", 25)
    )

    private fun prefs(ctx: Context) =
        ctx.applicationContext.getSharedPreferences("coins_state", Context.MODE_PRIVATE)

    fun balance(ctx: Context) = prefs(ctx).getInt("coins", 0)

    private fun set(ctx: Context, key: String): Set<String> =
        prefs(ctx).getStringSet(key, emptySet())?.toSet() ?: emptySet()

    /** Начисляет монеты один раз за каждое событие. */
    fun reward(ctx: Context, key: String, amount: Int) {
        val done = set(ctx, "done")
        if (key in done) return
        prefs(ctx).edit()
            .putStringSet("done", done + key)
            .putInt("coins", balance(ctx) + amount)
            .apply()
    }

    /** Монеты за 5 и 4 из уведомлений «Моей школы» (за последнюю неделю и новее). */
    fun syncGrades(ctx: Context) {
        val p = prefs(ctx)
        var start = p.getLong("start", 0L)
        if (start == 0L) {
            start = System.currentTimeMillis() - 7L * 24 * 60 * 60 * 1000
            p.edit().putLong("start", start).apply()
        }
        ScheduleStore(ctx).gradeLog().filter { it.time >= start }.forEach {
            val amount = if (it.value == 5) 10 else if (it.value == 4) 5 else 0
            if (amount > 0) reward(ctx, "g:${it.time}:${it.school}", amount)
        }
    }

    fun owned(ctx: Context) = set(ctx, "owned")
    fun wall(ctx: Context): String = prefs(ctx).getString("wall", "") ?: ""
    fun hidden(ctx: Context) = set(ctx, "hidden")

    fun buy(ctx: Context, item: ShopItem) {
        if (item.id in owned(ctx) || balance(ctx) < item.price) return
        prefs(ctx).edit()
            .putInt("coins", balance(ctx) - item.price)
            .putStringSet("owned", owned(ctx) + item.id)
            .apply()
        if (item.wall) prefs(ctx).edit().putString("wall", item.id).apply()
    }

    fun toggle(ctx: Context, item: ShopItem) {
        if (item.wall) {
            prefs(ctx).edit().putString("wall", if (wall(ctx) == item.id) "" else item.id).apply()
        } else {
            val h = hidden(ctx)
            prefs(ctx).edit()
                .putStringSet("hidden", if (item.id in h) h - item.id else h + item.id)
                .apply()
        }
    }
}

@Composable
fun RoomDialog(onClose: () -> Unit) {
    val ctx = LocalContext.current
    var version by remember { mutableIntStateOf(0) }
    remember {
        MascotPrefs.load(ctx)
        Coins.syncGrades(ctx)
    }
    val coins = remember(version) { Coins.balance(ctx) }
    val owned = remember(version) { Coins.owned(ctx) }
    val wall = remember(version) { Coins.wall(ctx) }
    val hidden = remember(version) { Coins.hidden(ctx) }
    val shown = owned - hidden
    val warmth = Pet.warmth(coins, owned)

    AlertDialog(
        onDismissRequest = onClose,
        title = { Text("Комната · 🪙 $coins") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Box(Modifier.fillMaxWidth().height(180.dp), contentAlignment = Alignment.BottomCenter) {
                    Canvas(Modifier.fillMaxWidth().height(180.dp)) {
                        val w = size.width
                        val h = size.height
                        val wallColor = when (wall) {
                            "sky" -> Color(0xFF9ED8FF)
                            "space" -> Color(0xFF1B1F4A)
                            else -> Color(0xFFF2E3C6)
                        }
                        drawRect(wallColor, size = Size(w, h * 0.75f))
                        if (wall == "space") {
                            for (i in 0 until 30) {
                                drawCircle(Color.White, 2f, Offset((i * 97 % 100) / 100f * w, (i * 53 % 70) / 100f * h))
                            }
                        }
                        drawRect(Color(0xFFB07A4F), Offset(0f, h * 0.75f), Size(w, h * 0.25f))
                        if ("window" in shown) {
                            drawRect(Color.White, Offset(w * 0.06f, h * 0.12f), Size(w * 0.22f, h * 0.34f))
                            drawRect(Color(0xFF4A90D9), Offset(w * 0.08f, h * 0.15f), Size(w * 0.18f, h * 0.28f))
                        }
                        if ("rug" in shown) {
                            drawOval(Color(0xFFD9534F), Offset(w * 0.25f, h * 0.82f), Size(w * 0.5f, h * 0.15f))
                        }
                        if ("lamp" in shown) {
                            drawRect(Color.DarkGray, Offset(w * 0.85f, h * 0.35f), Size(w * 0.015f, h * 0.45f))
                            drawCircle(Color(0xFFFFD54F), h * 0.1f, Offset(w * 0.857f, h * 0.32f))
                        }
                        if ("plant" in shown) {
                            drawRect(Color(0xFF8D4A2F), Offset(w * 0.1f, h * 0.7f), Size(w * 0.09f, h * 0.14f))
                            drawCircle(Color(0xFF3E9B4F), h * 0.11f, Offset(w * 0.145f, h * 0.62f))
                        }
                        drawPet(Pet.stage(warmth), w * 0.73f, h * 0.93f)
                    }
                    Canvas(Modifier.size(100.dp, 120.dp)) {
                        drawMascot(MascotPrefs.id, 0f, false, 1f, true, "happy", MascotPrefs.outfit())
                    }
                }
                Text(Pet.status(warmth))
                Text("За 5: 10 монет, за 4: 5, за ДЗ и собранный рюкзак: по 3.")
                Coins.items.forEach { item ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(item.title, Modifier.weight(1f))
                        val have = item.id in owned
                        val on = if (item.wall) wall == item.id else item.id !in hidden
                        TextButton(
                            enabled = have || coins >= item.price,
                            onClick = {
                                if (have) Coins.toggle(ctx, item) else Coins.buy(ctx, item)
                                version += 1
                            }
                        ) { Text(if (!have) "🪙 ${item.price}" else if (on) "Убрать" else "Поставить") }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onClose) { Text("Закрыть") } }
    )
}
