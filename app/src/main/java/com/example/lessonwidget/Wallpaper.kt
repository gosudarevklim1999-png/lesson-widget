package com.example.lessonwidget

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.Rect
import android.graphics.RuntimeShader
import android.graphics.Shader
import android.net.Uri
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.RequiresApi
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import java.io.File

val LocalBackdrop = compositionLocalOf<Bitmap?> { null }

/** Задний план: готовые картинки или своё фото. */
object Wallpaper {
    val names = listOf(
        "" to "Цвет темы", "red" to "Красные волны", "neon" to "Неон",
        "gold" to "Золотые круги", "graphite" to "Графит", "photo" to "Моё фото"
    )
    var id by mutableStateOf("")
        private set
    var version by mutableIntStateOf(0)
        private set

    private fun prefs(ctx: Context) = ctx.getSharedPreferences("wallpaper", Context.MODE_PRIVATE)
    private fun photo(ctx: Context) = File(ctx.filesDir, "bg_photo")

    fun load(ctx: Context) {
        id = prefs(ctx).getString("id", "") ?: ""
    }

    fun select(ctx: Context, value: String) {
        id = value
        prefs(ctx).edit().putString("id", value).apply()
    }

    fun savePhoto(ctx: Context, uri: Uri) {
        try {
            val input = ctx.contentResolver.openInputStream(uri) ?: return
            input.use { src -> photo(ctx).outputStream().use { src.copyTo(it) } }
            version++
            select(ctx, "photo")
        } catch (e: Exception) {
            // фото не открылось: остаётся прежний фон
        }
    }

    fun bitmap(ctx: Context, w: Int, h: Int): Bitmap? {
        if (id.isEmpty() || w <= 0 || h <= 0) return null
        val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val c = Canvas(out)
        val p = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        if (id == "photo") {
            val path = photo(ctx).path
            val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(path, o)
            var sample = 1
            while (o.outWidth / (sample * 2) >= w && o.outHeight / (sample * 2) >= h) sample *= 2
            val img = BitmapFactory.decodeFile(path, BitmapFactory.Options().apply { inSampleSize = sample })
                ?: return null
            val scale = maxOf(w.toFloat() / img.width, h.toFloat() / img.height)
            val cw = (w / scale).toInt()
            val ch = (h / scale).toInt()
            val x = (img.width - cw) / 2
            val y = (img.height - ch) / 2
            c.drawBitmap(img, Rect(x, y, x + cw, y + ch), Rect(0, 0, w, h), p)
            c.drawColor(0x40000000) // чуть темнее, чтобы читался белый текст
            return out
        }
        fun blob(x: Float, y: Float, r: Float, color: Int) {
            p.shader = RadialGradient(x, y, r, color, color and 0x00FFFFFF, Shader.TileMode.CLAMP)
            c.drawCircle(x, y, r, p)
            p.shader = null
        }
        p.style = Paint.Style.STROKE
        p.strokeCap = Paint.Cap.ROUND
        fun tube(width: Float, dark: Int, light: Int, draw: () -> Unit) {
            p.color = dark
            p.strokeWidth = width
            draw()
            p.color = light
            p.strokeWidth = width * 0.3f
            draw()
        }
        when (id) {
            "red" -> {
                c.drawColor(0xFF1A0508.toInt())
                var y = -w.toFloat()
                while (y < h + w) {
                    tube(w * 0.09f, 0xFF8E1F2C.toInt(), 0xFFFF8A8A.toInt()) { c.drawLine(0f, y, w.toFloat(), y + w * 0.6f, p) }
                    y += w * 0.19f
                }
            }
            "gold" -> {
                c.drawColor(0xFF150F02.toInt())
                for (i in 1..14) {
                    tube(w * 0.08f, 0xFF8A6412.toInt(), 0xFFFFE08A.toInt()) { c.drawCircle(w * 0.5f, h * 0.35f, i * w * 0.14f, p) }
                }
            }
            "neon" -> {
                c.drawColor(0xFF120A3A.toInt())
                p.style = Paint.Style.FILL
                blob(w * 0.9f, h * 0.15f, w * 0.8f, 0xFFFF3D9A.toInt())
                blob(w * 0.1f, h * 0.35f, w * 0.9f, 0xFF7B2CFF.toInt())
                blob(w * 0.5f, h * 0.9f, w * 1.1f, 0xFF1EA7FF.toInt())
            }
            else -> {
                c.drawColor(0xFF0B0C0E.toInt())
                var x = -h.toFloat()
                while (x < w) {
                    tube(w * 0.1f, 0xFF2A2D33.toInt(), 0xFF8B9099.toInt()) { c.drawLine(x, 0f, x + h * 0.6f, h.toFloat(), p) }
                    x += w * 0.22f
                }
            }
        }
        return out
    }
}

// Толстый край стекла: у границы картинка берётся со смещением внутрь и «ломается».
private const val LENS = """
uniform shader bg;
uniform float2 size;
uniform float2 origin;
uniform float radius;
uniform float edge;
uniform float depth;
half4 main(float2 p) {
    float2 c = p - size * 0.5;
    float2 q = abs(c) - (size * 0.5 - radius);
    float d = length(max(q, 0.0)) + min(max(q.x, q.y), 0.0) - radius;
    float2 n = float2(0.0, sign(c.y));
    if (q.x > q.y) { n = float2(sign(c.x), 0.0); }
    if (q.x > 0.0 && q.y > 0.0) { n = normalize(q) * sign(c); }
    float t = clamp(1.0 + d / edge, 0.0, 1.0);
    return bg.eval(origin + p - n * t * t * depth);
}
"""

@Composable
fun Modifier.refraction(corner: Dp = 22.dp): Modifier {
    val backdrop = LocalBackdrop.current
    if (Build.VERSION.SDK_INT < 33 || backdrop == null || !LocalGlass.current.liquid) return this
    return lens(backdrop, corner)
}

@RequiresApi(33)
@Composable
private fun Modifier.lens(backdrop: Bitmap, round: Dp): Modifier {
    var origin by remember { mutableStateOf(Offset.Zero) }
    val shader = remember(backdrop) {
        RuntimeShader(LENS).apply {
            setInputShader("bg", BitmapShader(backdrop, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP))
        }
    }
    val paint = remember { Paint() }
    return this
        .onGloballyPositioned { origin = it.positionInRoot() }
        .drawBehind {
            val corner = round.toPx()
            shader.setFloatUniform("size", size.width, size.height)
            shader.setFloatUniform("origin", origin.x, origin.y)
            shader.setFloatUniform("radius", corner)
            shader.setFloatUniform("edge", 16f * density)
            shader.setFloatUniform("depth", 26f * density)
            paint.shader = null
            paint.shader = shader
            drawIntoCanvas { it.nativeCanvas.drawRoundRect(0f, 0f, size.width, size.height, corner, corner, paint) }
        }
}

@Composable
fun WallpaperSettings() {
    val ctx = LocalContext.current
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) Wallpaper.savePhoto(ctx, uri)
    }
    Column(Modifier.fillMaxWidth()) {
        Text("Задний план", fontWeight = FontWeight.SemiBold)
        Wallpaper.names.filter { it.first != "photo" }.forEach { (key, title) ->
            TextButton(onClick = { Wallpaper.select(ctx, key) }) {
                Text(if (Wallpaper.id == key) "✓ $title" else title)
            }
        }
        Button(onClick = {
            pick.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
        }) { Text(if (Wallpaper.id == "photo") "✓ Выбрать другое фото" else "🖼 Своё фото") }
    }
}
