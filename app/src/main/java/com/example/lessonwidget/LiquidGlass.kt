package com.example.lessonwidget

import android.graphics.Bitmap
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** Единый стеклянный материал: тень, размытый фон с преломлением, блики и кромка. */
@Composable
fun LiquidGlassSurface(modifier: Modifier = Modifier, corner: Dp = 20.dp, content: @Composable () -> Unit) {
    val style = LocalGlass.current
    Box(
        modifier
            .then(if (style.liquid) Modifier.outerShadow(corner) else Modifier)
            .refraction(corner)
            .glass(RoundedCornerShape(corner), style)
    ) { content() }
}

/** Мягкая тень только снаружи: под прозрачным стеклом она не проступает тёмным пятном. */
internal fun Modifier.outerShadow(corner: Dp): Modifier = drawBehind {
    val step = 1.5.dp.toPx()
    for (i in 1..4) {
        val grow = step * i - step / 2
        drawRoundRect(
            color = Color.Black.copy(alpha = 0.10f - 0.02f * i),
            topLeft = Offset(-grow, -grow + step),
            size = Size(size.width + grow * 2, size.height + grow * 2),
            cornerRadius = CornerRadius(corner.toPx() + grow),
            style = Stroke(step)
        )
    }
}

/** Уменьшенная копия фона: при растягивании даёт дешёвое размытие. Считается один раз на фон. */
object BlurredBackdrop {
    const val FACTOR = 8
    private var source: Bitmap? = null
    private var small: Bitmap? = null

    fun of(bitmap: Bitmap): Bitmap {
        small?.let { if (source === bitmap) return it }
        var result = bitmap
        var factor = 1
        while (factor < FACTOR) {
            result = Bitmap.createScaledBitmap(
                result, (result.width / 2).coerceAtLeast(1), (result.height / 2).coerceAtLeast(1), true
            )
            factor *= 2
        }
        source = bitmap
        small = result
        return result
    }
}
