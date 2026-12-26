package com.example.lessonwidget

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.BlurMaskFilter
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import androidx.core.graphics.ColorUtils
import java.io.File
import kotlin.random.Random

/** Рисует фон виджета в картинку: так работают закругление, фото и необычные стили. */
object WidgetBg {
    const val GLASS = 0
    const val NORMAL = 1
    const val NEON = 2
    const val BLACK = 3
    const val PASTEL = 4
    const val SPACE = 5
    const val PHOTO = 6

    val NAMES = listOf("Стекло", "Обычный", "Неон", "Чёрный", "Пастель", "Космос", "Фото")

    private const val WHITE = -1 // 0xFFFFFFFF
    private const val NEAR_BLACK = 0xFF1B1B1B.toInt()

    fun effectiveStyle(store: ScheduleStore): Int {
        val st = store.wStyle
        return if (st == PHOTO && !store.hasPhoto()) GLASS else st
    }

    private fun isDark(style: Int) = style == NEON || style == BLACK || style == SPACE || style == PHOTO

    fun textColor(style: Int, color: Int): Int = when {
        isDark(style) -> WHITE
        style == PASTEL -> NEAR_BLACK
        ColorUtils.calculateLuminance(color) > 0.5 -> NEAR_BLACK
        else -> WHITE
    }

    /** Цвет подписей «СЕЙЧАС», «ДАЛЬШЕ». */
    fun labelColor(style: Int, color: Int, text: Int): Int =
        if (isDark(style)) ColorUtils.blendARGB(color, WHITE, 0.35f) else text

    private fun paint(col: Int, alpha: Int = -1, stroke: Float = 0f): Paint {
        val p = Paint(Paint.ANTI_ALIAS_FLAG)
        p.color = col
        if (alpha >= 0) p.alpha = alpha.coerceIn(0, 255)
        if (stroke > 0f) {
            p.style = Paint.Style.STROKE
            p.strokeWidth = stroke
        }
        return p
    }

    private fun loadPhoto(f: File, w: Int, h: Int): Bitmap? {
        val b = BitmapFactory.Options()
        b.inJustDecodeBounds = true
        BitmapFactory.decodeFile(f.path, b)
        var s = 1
        while (b.outWidth / (s * 2) >= w && b.outHeight / (s * 2) >= h) s *= 2
        val o = BitmapFactory.Options()
        o.inSampleSize = s
        return BitmapFactory.decodeFile(f.path, o)
    }

    fun render(ctx: Context, store: ScheduleStore, base: Int, wDp: Int, hDp: Int): Bitmap {
        val dm = ctx.resources.displayMetrics
        var d = dm.density
        var w = (wDp * d).toInt().coerceAtLeast(60)
        var h = (hDp * d).toInt().coerceAtLeast(40)
        val k = minOf(1f, 900f / maxOf(w, h))
        w = (w * k).toInt().coerceAtLeast(40)
        h = (h * k).toInt().coerceAtLeast(30)
        d *= k

        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        val r = store.wCorner * d
        val rect = RectF(0f, 0f, w.toFloat(), h.toFloat())
        val clip = Path()
        clip.addRoundRect(rect, r, r, Path.Direction.CW)
        val a = store.glass * 255 / 100
        val st = effectiveStyle(store)

        val second = ColorExtras.get(ctx, "grad")
        c.save()
        c.clipPath(clip)
        when (st) {
            GLASS -> {
                val gp = Paint(Paint.ANTI_ALIAS_FLAG)
                gp.shader = LinearGradient(
                    0f, 0f, 0f, h.toFloat(),
                    ColorUtils.blendARGB(base, WHITE, 0.16f),
                    ColorUtils.blendARGB(if (second != 0) second else base, 0xFF000000.toInt(), 0.28f),
                    Shader.TileMode.CLAMP
                )
                gp.alpha = a
                c.drawRect(rect, gp)
                val hp = Paint(Paint.ANTI_ALIAS_FLAG)
                hp.shader = LinearGradient(0f, 0f, 0f, h * 0.55f, 0x66FFFFFF, 0x00FFFFFF, Shader.TileMode.CLAMP)
                c.drawRect(0f, 0f, w.toFloat(), h * 0.55f, hp)
            }
            NORMAL -> {
                val np = paint(base, a)
                if (second != 0) {
                    np.shader = LinearGradient(0f, 0f, w.toFloat(), h.toFloat(), base, second, Shader.TileMode.CLAMP)
                    np.alpha = a
                }
                c.drawRect(rect, np)
            }
            NEON -> c.drawRect(rect, paint(0xFF0A0A14.toInt(), maxOf(a, 215)))
            BLACK -> c.drawRect(rect, paint(0xFF000000.toInt(), maxOf(a, 200)))
            PASTEL -> c.drawRect(rect, paint(ColorUtils.blendARGB(base, WHITE, 0.62f), a))
            SPACE -> {
                val g = Paint(Paint.ANTI_ALIAS_FLAG)
                g.shader = LinearGradient(
                    0f, 0f, w.toFloat(), h.toFloat(),
                    intArrayOf(0xFF050816.toInt(), 0xFF1B1146.toInt(), 0xFF3A1D6E.toInt()),
                    floatArrayOf(0f, 0.6f, 1f), Shader.TileMode.CLAMP
                )
                g.alpha = maxOf(a, 220)
                c.drawRect(rect, g)
                val neb = Paint(Paint.ANTI_ALIAS_FLAG)
                neb.shader = RadialGradient(
                    w * 0.8f, h * 0.25f, maxOf(w, h) * 0.6f,
                    ColorUtils.setAlphaComponent(base, 110), 0x00000000, Shader.TileMode.CLAMP
                )
                c.drawRect(rect, neb)
                val rnd = Random(42)
                repeat(46) {
                    val x = rnd.nextFloat() * w
                    val y = rnd.nextFloat() * h
                    val rad = (0.5f + rnd.nextFloat() * 1.2f) * d
                    c.drawCircle(x, y, rad, paint(ColorUtils.setAlphaComponent(WHITE, 110 + rnd.nextInt(145))))
                }
                val glow = paint(ColorUtils.setAlphaComponent(WHITE, 230))
                glow.maskFilter = BlurMaskFilter(3f * d, BlurMaskFilter.Blur.NORMAL)
                repeat(4) {
                    c.drawCircle(rnd.nextFloat() * w, rnd.nextFloat() * h, 1.8f * d, glow)
                }
            }
            PHOTO -> {
                val photo = loadPhoto(store.photoFile(), w, h)
                if (photo != null) {
                    val sc = maxOf(w.toFloat() / photo.width, h.toFloat() / photo.height)
                    val m = Matrix()
                    m.postScale(sc, sc)
                    m.postTranslate((w - photo.width * sc) / 2f, (h - photo.height * sc) / 2f)
                    val pp = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
                    c.drawBitmap(photo, m, pp)
                    c.drawRect(rect, paint(0x73000000))
                } else {
                    c.drawRect(rect, paint(base, a))
                }
            }
        }
        c.restore()

        // обводка
        when (st) {
            GLASS, PASTEL -> {
                val sw = 1.2f * d
                val p = paint(WHITE, -1, sw)
                p.shader = LinearGradient(
                    0f, 0f, w.toFloat(), h.toFloat(),
                    intArrayOf(0xCCFFFFFF.toInt(), 0x14FFFFFF, 0x77FFFFFF), null, Shader.TileMode.CLAMP
                )
                val ins = sw / 2f
                val rr = maxOf(r - ins, 0f)
                c.drawRoundRect(RectF(ins, ins, w - ins, h - ins), rr, rr, p)
            }
            NEON -> {
                val ins = 5f * d
                val rr = maxOf(r - ins, 0f)
                val box = RectF(ins, ins, w - ins, h - ins)
                val glow = paint(base, 200, 5f * d)
                glow.maskFilter = BlurMaskFilter(6f * d, BlurMaskFilter.Blur.NORMAL)
                c.drawRoundRect(box, rr, rr, glow)
                c.drawRoundRect(box, rr, rr, glow)
                val core = paint(ColorUtils.blendARGB(base, WHITE, 0.4f), -1, 2f * d)
                c.drawRoundRect(box, rr, rr, core)
            }
            BLACK, SPACE, PHOTO -> {
                val sw = 1f * d
                val ins = sw / 2f
                val rr = maxOf(r - ins, 0f)
                c.drawRoundRect(RectF(ins, ins, w - ins, h - ins), rr, rr, paint(0x33FFFFFF, -1, sw))
            }
        }
        return bmp
    }
}
