package com.example.lessonwidget

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.layout
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.roundToInt
import kotlinx.coroutines.launch

/**
 * Плавающая панель вкладок из «жидкого стекла».
 * Стеклянная «капля» перетекает между вкладками: передний край бежит быстро, задний отстаёт,
 * поэтому в движении капля растягивается, а потом собирается обратно.
 */
@Composable
fun LiquidNavBar(
    tabs: List<Pair<String, ImageVector>>,
    selected: Int,
    glass: GlassStyle,
    modifier: Modifier = Modifier,
    onSelect: (Int) -> Unit
) {
    val n = tabs.size
    val left = remember { Animatable(selected.toFloat()) }
    val right = remember { Animatable(selected + 1f) }

    LaunchedEffect(selected) {
        val goingRight = selected + 1f > right.value
        val fast = spring<Float>(dampingRatio = 0.72f, stiffness = 520f)
        val slow = spring<Float>(dampingRatio = 0.8f, stiffness = 170f)
        launch { left.animateTo(selected.toFloat(), if (goingRight) slow else fast) }
        launch { right.animateTo(selected + 1f, if (goingRight) fast else slow) }
    }

    val barShape = RoundedCornerShape(32.dp)
    val dropShape = RoundedCornerShape(26.dp)

    Box(
        modifier.fillMaxWidth()
            .navigationBarsPadding()
            .padding(horizontal = 12.dp, vertical = 8.dp)
    ) {
        BoxWithConstraints(
            Modifier.fillMaxWidth()
                .height(64.dp)
                .outerShadow(32.dp)
                .refraction(32.dp)
                .glass(barShape, glass)
                .border(1.dp, Ink.copy(alpha = 0.28f), barShape)
                .padding(5.dp)
        ) {
            val itemW = constraints.maxWidth / n.toFloat()

            // Стеклянная капля под выбранной вкладкой
            Box(
                Modifier
                    .layout { measurable, c ->
                        val x = (left.value * itemW).roundToInt()
                        val w = ((right.value - left.value) * itemW).roundToInt().coerceAtLeast(1)
                        val p = measurable.measure(Constraints.fixed(w, c.maxHeight))
                        layout(minOf(x + w, c.maxWidth), p.height) { p.place(x, 0) }
                    }
                    .clip(dropShape)
                    .background(
                        Brush.verticalGradient(
                            listOf(Ink.copy(alpha = 0.34f), Ink.copy(alpha = 0.16f))
                        )
                    )
                    .sheen(dropShape)
            )

            Row(Modifier.fillMaxSize()) {
                tabs.forEachIndexed { i, (title, icon) ->
                    val sel = i == selected
                    val source = remember { MutableInteractionSource() }
                    val pressed by source.collectIsPressedAsState()
                    val scale by animateFloatAsState(
                        if (pressed) 0.9f else if (sel) 1.14f else 1f,
                        spring(dampingRatio = 0.6f, stiffness = 400f),
                        label = "navScale"
                    )
                    val tint = if (sel) Ink else Ink.copy(alpha = 0.72f)
                    Column(
                        Modifier.weight(1f).fillMaxHeight()
                            .clickable(
                                interactionSource = source,
                                indication = null
                            ) { onSelect(i) },
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        Icon(
                            icon, contentDescription = title, tint = tint,
                            modifier = Modifier.size(24.dp).scale(scale)
                        )
                        Text(
                            title, fontSize = 11.sp, color = tint,
                            fontWeight = if (sel) FontWeight.SemiBold else FontWeight.Normal,
                            maxLines = 1, softWrap = false, overflow = TextOverflow.Clip
                        )
                    }
                }
            }
        }
    }
}
