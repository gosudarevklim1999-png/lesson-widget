package com.example.lessonwidget

import android.content.Context
import android.graphics.BitmapFactory
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.graphics.ColorUtils
import java.time.LocalTime

/** Дополнительные цвета. 0 означает «не выбран». */
object ColorExtras {
    private fun prefs(c: Context) = c.applicationContext.getSharedPreferences("color_extras", Context.MODE_PRIVATE)
    fun get(c: Context, key: String): Int = prefs(c).getInt(key, 0)
    fun set(c: Context, key: String, value: Int) {
        prefs(c).edit().putInt(key, value).apply()
        LessonWidgetProvider.refreshAll(c)
    }

    /** Главный цвет виджета с учётом времени суток: день с 7:00 до 19:00. */
    fun main(c: Context, usual: Int): Int {
        val own = get(c, if (LocalTime.now().hour in 7..18) "day" else "night")
        return if (own != 0) own else usual
    }

    /** Фон тёмных виджетов: цвет затемняется, чтобы белый текст читался. */
    fun panel(c: Context): Int {
        val color = get(c, "panel")
        return if (color == 0) 0 else ColorUtils.blendARGB(color, 0xFF000000.toInt(), 0.6f)
    }

    fun accent(c: Context, usual: Int): Int = get(c, "accent").let { if (it != 0) it else usual }

    fun matching(color: Int): List<Int> {
        val hsv = FloatArray(3)
        android.graphics.Color.colorToHSV(color, hsv)
        fun turn(deg: Float, value: Float = hsv[2]) = android.graphics.Color.HSVToColor(
            floatArrayOf((hsv[0] + deg + 360f) % 360f, hsv[1], value.coerceIn(0.2f, 1f))
        )
        return listOf(turn(30f), turn(-30f), turn(180f), turn(120f), turn(-120f), turn(0f, hsv[2] * 0.6f))
    }

    /** До пяти самых заметных цветов картинки. */
    fun fromPhoto(c: Context, uri: Uri): List<Int> = try {
        val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        c.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, options) }
        options.inSampleSize = maxOf(1, maxOf(options.outWidth, options.outHeight) / 120)
        options.inJustDecodeBounds = false
        val bmp = c.contentResolver.openInputStream(uri)!!.use { BitmapFactory.decodeStream(it, null, options)!! }
        val pixels = IntArray(bmp.width * bmp.height)
        bmp.getPixels(pixels, 0, bmp.width, 0, 0, bmp.width, bmp.height)
        val hsv = FloatArray(3)
        // группы по оттенку; серые и почти чёрные точки не считаются
        val groups = pixels.filter {
            android.graphics.Color.colorToHSV(it, hsv)
            hsv[1] > 0.2f && hsv[2] > 0.2f
        }.groupBy {
            android.graphics.Color.colorToHSV(it, hsv)
            (hsv[0] / 30f).toInt()
        }
        groups.values.sortedByDescending { it.size }.take(5).map { list ->
            android.graphics.Color.rgb(
                list.map { android.graphics.Color.red(it) }.average().toInt(),
                list.map { android.graphics.Color.green(it) }.average().toInt(),
                list.map { android.graphics.Color.blue(it) }.average().toInt()
            )
        }
    } catch (e: Exception) {
        emptyList()
    }
}

@Composable
private fun Dots(colors: List<Int>, onPick: (Int) -> Unit) {
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        colors.forEach { c ->
            Box(Modifier.size(36.dp).clip(CircleShape).background(Color(c)).clickable { onPick(c) })
        }
    }
}

@Composable
private fun Choice(title: String, key: String) {
    val ctx = LocalContext.current
    var value by remember { mutableIntStateOf(ColorExtras.get(ctx, key)) }
    var open by remember { mutableStateOf(false) }
    fun save(c: Int) {
        value = c
        open = false
        ColorExtras.set(ctx, key, c)
    }
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(24.dp).clip(CircleShape).background(if (value == 0) Color.Gray else Color(value)))
        Spacer(Modifier.width(8.dp))
        Text(title, Modifier.weight(1f))
        TextButton(onClick = { open = !open }) { Text("Выбрать") }
        if (value != 0) TextButton(onClick = { save(0) }) { Text("Сброс") }
    }
    if (open) ColorGrid(selected = value, size = 32.dp, gap = 6.dp) { save(it) }
}

/** Блок внизу вкладки «Цвета». */
@Composable
fun ColorExtrasSection(current: Int, onPick: (Int) -> Unit) {
    val ctx = LocalContext.current
    var photo by remember { mutableStateOf(emptyList<Int>()) }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) {
            photo = ColorExtras.fromPhoto(ctx, uri)
            if (photo.isEmpty()) Toast.makeText(ctx, "Не нашёл ярких цветов на фото", Toast.LENGTH_SHORT).show()
        }
    }

    Text("Подходящие цвета", fontWeight = FontWeight.SemiBold)
    Text("Нажми, чтобы сделать главным.", fontSize = 12.sp)
    Dots(ColorExtras.matching(current), onPick)

    Text("Цвета из фото", fontWeight = FontWeight.SemiBold)
    OutlinedButton(onClick = { picker.launch("image/*") }) { Text("Выбрать картинку") }
    if (photo.isNotEmpty()) Dots(photo, onPick)

    Text("Градиент виджета", fontWeight = FontWeight.SemiBold)
    Text("Для стилей «Стекло» и «Обычный». Первый цвет главный.", fontSize = 12.sp)
    Choice("Второй цвет", "grad")

    Text("День и вечер", fontWeight = FontWeight.SemiBold)
    Text("Меняют цвет виджета сами. Цвет по предмету главнее.", fontSize = 12.sp)
    Choice("Днём (7:00–19:00)", "day")
    Choice("Вечером и ночью", "night")

    Text("Виджеты «День», «Рюкзак», «Аватар»", fontWeight = FontWeight.SemiBold)
    Choice("Фон", "panel")
    Choice("Акцент «Дня»", "accent")
    Spacer(Modifier.height(80.dp))
}
