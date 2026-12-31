package com.example.lessonwidget

import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.Shape
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.LocalIndication
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

class Tile(val icon: String, val title: String, val note: String, val color: Long, val open: () -> Unit)

/** Мягкий градиент из одного цвета: белый текст на нём читается. */
fun soft(color: Long) = Brush.linearGradient(
    listOf(Color(color), androidx.compose.ui.graphics.lerp(Color(color), Color.Black, 0.45f))
)

/** Цветное стекло: блик, тонкая кромка и плавное «проседание» под пальцем. */
@Composable
fun Modifier.pressGlass(shape: Shape, fill: Brush, onClick: () -> Unit): Modifier {
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    val scale by animateFloatAsState(if (pressed) 0.96f else 1f, label = "press")
    return this
        .graphicsLayer { scaleX = scale; scaleY = scale }
        .clip(shape)
        .background(fill)
        .sheen(shape)
        .clickable(source, LocalIndication.current, onClick = onClick)
}

/** Крупные цветные плитки по две в ряд; одинокая занимает всю ширину. */
@Composable
fun Tiles(tiles: List<Tile>) {
    tiles.chunked(2).forEach { pair ->
        Row(Modifier.fillMaxWidth().height(IntrinsicSize.Max), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            pair.forEach { tile ->
                Column(
                    Modifier.weight(1f).fillMaxHeight().heightIn(min = 132.dp)
                        .pressGlass(RoundedCornerShape(20.dp), soft(tile.color)) { tile.open() }
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(tile.icon, fontSize = 28.sp)
                    Text(tile.title, fontSize = 18.sp, fontWeight = FontWeight.Bold, color = Color.White, maxLines = 1,
                        overflow = TextOverflow.Ellipsis)
                    Text(tile.note, fontSize = 13.sp, lineHeight = 17.sp, color = Color.White.copy(alpha = 0.85f), maxLines = 2,
                        overflow = TextOverflow.Ellipsis)
                }
            }
        }
    }
}

/** Три главные цифры в одной карточке. */
@Composable
fun Stats(items: List<Pair<String, String>>) {
    GlassCard {
        Row(Modifier.fillMaxWidth()) {
            items.forEach { (value, label) ->
                Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(value, fontSize = 28.sp, fontWeight = FontWeight.Bold)
                    Text(label, fontSize = 13.sp, lineHeight = 17.sp, maxLines = 1, textAlign = TextAlign.Center, color = Ink.copy(alpha = 0.7f))
                }
            }
        }
    }
}

/** Вместо пустого экрана в день без уроков: что будет в ближайший учебный день. */
@Composable
fun FreeDay(lessons: List<Lesson>, day: Int) {
    val next = (1..6).map { (day - 1 + it) % 7 + 1 }.firstOrNull { d -> lessons.any { it.day == d } }
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Column(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(soft(0xFF3D7BD9)).padding(20.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text("🎉", fontSize = 48.sp)
            Text("Уроков нет", fontSize = 28.sp, fontWeight = FontWeight.Bold, color = Color.White)
            Text("Можно отдохнуть", color = Color.White.copy(alpha = 0.85f))
        }
        if (next != null) GlassCard {
            Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text("Дальше: ${DAYS[next - 1]}", fontWeight = FontWeight.Bold, fontSize = 18.sp)
                lessons.filter { it.day == next }.sortedBy { it.startMin }.forEach {
                    Text("%d:%02d  %s".format(it.startMin / 60, it.startMin % 60, it.subject))
                }
            }
        }
    }
}
