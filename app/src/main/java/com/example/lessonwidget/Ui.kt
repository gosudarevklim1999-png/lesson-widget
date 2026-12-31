package com.example.lessonwidget

import androidx.compose.ui.graphics.nativeCanvas
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Face
import androidx.compose.material.icons.filled.School
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.Widgets
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.time.LocalDate
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.zIndex
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntSize
import kotlin.math.atan2
import kotlin.math.sqrt
import java.time.LocalTime
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

// ───────────────────────── Цвета и темы ─────────────────────────

internal fun toHex(c: Int) = "%06X".format(c and 0xFFFFFF)

internal fun hsvOf(c: Int): Triple<Float, Float, Float> {
    val a = FloatArray(3)
    android.graphics.Color.colorToHSV(c, a)
    return Triple(a[0], a[1], a[2])
}

internal fun colorOf(h: Triple<Float, Float, Float>): Int =
    android.graphics.Color.HSVToColor(floatArrayOf(h.first, h.second, h.third))

/** Цвет акцента для интерфейса: слишком тёмные цвета чуть осветляем, чтобы были видны на тёмном фоне. */
private fun uiAccent(c: Int): Color {
    val h = hsvOf(c)
    return Color(colorOf(Triple(h.first, h.second, maxOf(h.third, 0.65f))))
}

/** Фон «под цвет»: тёмный градиент того же оттенка, что и акцент. */
private fun autoBg(c: Int): Pair<Color, Color> {
    val h = hsvOf(c)
    val s = minOf(h.second, 0.85f)
    return Color(colorOf(Triple(h.first, s * 0.9f, 0.13f))) to
        Color(colorOf(Triple(h.first, s * 0.8f, 0.36f)))
}

class BgTheme(val name: String, val top: Color, val bottom: Color, val auto: Boolean = false)

val BG_THEMES = listOf(
    BgTheme("Ночной космос", Color(0xFF0B1A2B), Color(0xFF16405E)),
    BgTheme("Холодный океан", Color(0xFF062A36), Color(0xFF0F6E82)),
    BgTheme("Фиолетовый сумрак", Color(0xFF1B1038), Color(0xFF4A2A7A)),
    BgTheme("Тёмный лес", Color(0xFF0B2216), Color(0xFF1F5A3A)),
    BgTheme("Рассвет", Color(0xFF2A1230), Color(0xFF8A3B4F)),
    BgTheme("Графит", Color(0xFF101114), Color(0xFF2B2D33)),
    BgTheme("Под мой цвет", Color.Black, Color.Black, auto = true)
)

internal val PRESETS = listOf(
    0xFFD49A35, 0xFFF2B134, 0xFFE8743B, 0xFFD64545, 0xFFE0607E, 0xFFB5476B,
    0xFF8E6CEF, 0xFF5B6CFF, 0xFF3FA7D6, 0xFF2BB3B3, 0xFF4CAF7A, 0xFF9CCC4A,
    0xFF607D8B, 0xFF8D6E63, 0xFF1F2A44, 0xFFF5F0E6, 0xFFFFFFFF, 0xFF202124
)

@Composable
fun LessonTheme(accent: Color, light: Boolean = false, content: @Composable () -> Unit) {
    val base = Color(0xFF12283D)
    val view = androidx.compose.ui.platform.LocalView.current
    androidx.compose.runtime.SideEffect {
        // тёмные значки в строке состояния на светлом фоне
        (view.context as? android.app.Activity)?.window?.let {
            androidx.core.view.WindowCompat.getInsetsController(it, view).isAppearanceLightStatusBars = light
        }
    }
    MaterialTheme(
        colorScheme = if (light) androidx.compose.material3.lightColorScheme(
            primary = lerp(accent, Color.Black, 0.25f),
            onPrimary = Color.White,
            secondary = lerp(accent, Color.Black, 0.25f),
            secondaryContainer = lerp(Color.White, accent, 0.35f),
            onSecondaryContainer = Color(0xFF14213D),
            background = Color(0xFFF3F6FB),
            surface = Color.White,
            onSurface = Color(0xFF14213D)
        ) else darkColorScheme(
            primary = accent,
            onPrimary = if (accent.luminance() > 0.5f) Color(0xFF111111) else Color.White,
            secondary = accent,
            secondaryContainer = lerp(base, accent, 0.45f),
            onSecondaryContainer = Color.White,
            background = Color(0xFF0B1A2B),
            surface = base,
            onSurface = Ink
        ),
        content = content
    )
}

// ───────────────────────── Жидкое стекло ─────────────────────────

/** tint — цвет стекла (из цвета фона), base — подложка, чтобы снег за карточкой не просвечивал резко. */
@Immutable
data class GlassStyle(val liquid: Boolean, val alpha: Float, val tint: Color, val base: Color)

val LocalGlass = compositionLocalOf { GlassStyle(true, 0.28f, Color(0xFFBFD7EA), Color(0xFF12283D)) }
val LocalSnowCaps = compositionLocalOf { true }

/** Блики и преломляющая кромка: свет сверху слева, отсвет снизу справа. */
internal fun Modifier.sheen(shape: Shape, tint: Color = Color.White): Modifier {
    val light = lerp(tint, Color.White, 0.7f)
    return this
        // мягкий свет по верхнему краю, как на настоящем стекле
        .drawBehind {
            drawRect(
                Brush.verticalGradient(
                    listOf(Color.White.copy(alpha = 0.26f), Color.Transparent),
                    startY = 0f, endY = minOf(size.height * 0.5f, 56.dp.toPx())
                )
            )
            drawRect(
                Brush.verticalGradient(
                    listOf(Color.Transparent, Color.Black.copy(alpha = 0.12f)),
                    startY = size.height - minOf(size.height * 0.4f, 40.dp.toPx()), endY = size.height
                )
            )
        }
        // косой блик из левого верхнего угла, главный признак стекла
        .drawBehind {
            drawRect(
                Brush.radialGradient(
                    listOf(Color.White.copy(alpha = 0.22f), Color.Transparent),
                    center = Offset(size.width * 0.12f, 0f), radius = (size.width * 0.6f).coerceAtLeast(1f)
                )
            )
            drawRect(
                Brush.radialGradient(
                    listOf(light.copy(alpha = 0.16f), Color.Transparent),
                    center = Offset(size.width * 0.95f, size.height), radius = (size.width * 0.5f).coerceAtLeast(1f)
                )
            )
        }
        // одна тонкая кромка: ярче сверху слева, еле заметна в середине
        .border(
            1.5.dp,
            Brush.linearGradient(
                listOf(
                    Color.White.copy(alpha = 0.90f),
                    light.copy(alpha = 0.16f),
                    light.copy(alpha = 0.08f),
                    Color.White.copy(alpha = 0.55f)
                )
            ),
            shape
        )
}

/** Жидкое стекло почти прозрачное, фон и снег видны насквозь. Выключено — плотная карточка. */
fun Modifier.glass(shape: Shape, g: GlassStyle): Modifier {
    val a = g.alpha
    if (!g.liquid) {
        return this.clip(shape)
            .background(g.base.copy(alpha = 0.88f))
            .background(g.tint.copy(alpha = a * 0.35f))
    }
    return this
        .clip(shape)
        // подложка плотнее, чтобы снег не мешал читать текст
        .background(g.base.copy(alpha = 0.45f))
        .background(
            Brush.linearGradient(
                listOf(
                    g.tint.copy(alpha = (a * 0.8f).coerceAtMost(0.6f)),
                    g.tint.copy(alpha = a * 0.15f),
                    g.tint.copy(alpha = a * 0.45f)
                )
            )
        )
        .sheen(shape, g.tint)
}

/** Снежная шапка на верхнем крае карточки. Контур считается один раз и кэшируется. */
private fun Modifier.snowCap(seed: Int): Modifier = this.drawWithCache {
    val w = size.width
    val corner = 22.dp.toPx()
    val x0 = corner * 0.7f
    val x1 = w - corner * 0.7f
    var cap: Path? = null
    if (x1 - x0 >= 40f) {
        val rnd = Random(seed)
        val p = Path()
        val base = 3.dp.toPx()
        p.moveTo(x0, base)
        var x = x0
        while (x < x1 - 1f) {
            val nx = minOf(x + rnd.nextInt(20, 38).dp.toPx(), x1)
            val hgt = rnd.nextInt(2, 8).dp.toPx()
            p.quadraticBezierTo((x + nx) / 2f, base - hgt * 2f, nx, base)
            x = nx
        }
        val bottomBase = 10.dp.toPx()
        p.lineTo(x1, bottomBase)
        x = x1
        while (x > x0 + 1f) {
            val nx = maxOf(x - rnd.nextInt(14, 30).dp.toPx(), x0)
            val dep = rnd.nextInt(2, 7).dp.toPx()
            p.quadraticBezierTo((x + nx) / 2f, bottomBase + dep * 2f, nx, bottomBase)
            x = nx
        }
        p.close()
        cap = p
    }
    val shift = 2.5.dp.toPx()
    val shadow = Color(0xFF9DB8D6).copy(alpha = 0.55f)
    val snow = Color.White.copy(alpha = 0.96f)
    onDrawWithContent {
        drawContent()
        val c = cap
        if (c != null) {
            translate(top = shift) { drawPath(c, shadow) }
            drawPath(c, snow)
        }
    }
}

@Composable
fun GlassCard(modifier: Modifier = Modifier, snowSeed: Int? = null, content: @Composable () -> Unit) {
    val caps = LocalSnowCaps.current && snowSeed != null
    Box(
        modifier
            .fillMaxWidth()
            .then(if (caps) Modifier.snowCap(snowSeed ?: 0) else Modifier)
            .refraction()
            .glass(RoundedCornerShape(20.dp), LocalGlass.current)
            .padding(14.dp)
    ) { content() }
}

/** Сугроб внизу экрана. */
@Composable
fun SnowDrift(modifier: Modifier = Modifier) {
    Canvas(modifier) {
        val w = size.width
        val h = size.height
        fun drift(ys: List<Float>, alpha: Float) {
            val p = Path()
            val seg = ys.size - 1
            val step = w / seg
            p.moveTo(0f, ys[0] * h)
            for (i in 0 until seg) {
                val ctrl = (minOf(ys[i], ys[i + 1]) - 0.14f) * h
                p.quadraticBezierTo((i + 0.5f) * step, ctrl, (i + 1) * step, ys[i + 1] * h)
            }
            p.lineTo(w, h)
            p.lineTo(0f, h)
            p.close()
            drawPath(
                p,
                Brush.verticalGradient(
                    listOf(Color.White.copy(alpha = alpha), Color(0xFFD3E4F6).copy(alpha = alpha)),
                    startY = 0f, endY = h
                )
            )
        }
        drift(listOf(0.42f, 0.30f, 0.50f, 0.28f, 0.46f, 0.34f, 0.48f), 0.45f)
        drift(listOf(0.62f, 0.52f, 0.66f, 0.50f, 0.64f, 0.54f, 0.62f), 0.92f)
    }
}

// ───────────────────────── Снег ─────────────────────────

private class Flake(
    val x: Float, val phase: Float, val speed: Int, val sizeDp: Float,
    val rot0: Float, val rotDir: Int, val swayDp: Float, val alpha: Float
)

private val FLAKES: List<Flake> = run {
    val r = Random(7)
    List(40) {
        val size = 3f + r.nextFloat() * 13f
        Flake(
            x = r.nextFloat(),
            phase = r.nextFloat(),
            speed = if (size > 10f) 3 else if (size > 6f) 2 else 1,
            sizeDp = size,
            rot0 = r.nextFloat() * 360f,
            rotDir = if (r.nextBoolean()) 1 else -1,
            swayDp = 6f + r.nextFloat() * 18f,
            alpha = 0.35f + r.nextFloat() * 0.45f
        )
    }
}

/** Шестилучевая снежинка с веточками. */
private fun DrawScope.drawFlake(cx: Float, cy: Float, r: Float, rotDeg: Float, alpha: Float) {
    val c = Color.White.copy(alpha = alpha)
    val sw = (r * 0.12f).coerceAtLeast(1.2f)
    val rad = Math.PI.toFloat() / 180f
    for (k in 0 until 6) {
        val a = (rotDeg + k * 60f) * rad
        val dx = cos(a)
        val dy = sin(a)
        drawLine(c, Offset(cx, cy), Offset(cx + dx * r, cy + dy * r), strokeWidth = sw, cap = StrokeCap.Round)
        for ((pos, len) in listOf(0.62f to 0.30f, 0.38f to 0.18f)) {
            val px = cx + dx * r * pos
            val py = cy + dy * r * pos
            for (s in listOf(-1f, 1f)) {
                val b = a + s * 50f * rad
                drawLine(
                    c, Offset(px, py),
                    Offset(px + cos(b) * r * len, py + sin(b) * r * len),
                    strokeWidth = sw * 0.8f, cap = StrokeCap.Round
                )
            }
        }
    }
}

private const val SPRITE_PX = 128

/** Снежинка рисуется один раз в картинку, дальше только копируется. Так плавно даже на слабых телефонах. */
private fun makeFlakeSprite(): ImageBitmap {
    val bmp = ImageBitmap(SPRITE_PX, SPRITE_PX)
    val canvas = androidx.compose.ui.graphics.Canvas(bmp)
    CanvasDrawScope().draw(
        Density(1f), LayoutDirection.Ltr, canvas, Size(SPRITE_PX.toFloat(), SPRITE_PX.toFloat())
    ) {
        drawFlake(SPRITE_PX / 2f, SPRITE_PX / 2f, SPRITE_PX / 2f - 4f, 0f, 1f)
    }
    return bmp
}

@Composable
fun SnowOverlay(modifier: Modifier = Modifier) {
    val sprite = remember { makeFlakeSprite() }
    val t by rememberInfiniteTransition(label = "snow").animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(durationMillis = 24000, easing = LinearEasing)),
        label = "t"
    )
    Canvas(modifier.fillMaxSize()) {
        val w = size.width
        val h = size.height
        for (f in FLAKES) {
            val r = f.sizeDp.dp.toPx()
            val y = ((f.phase + t * f.speed) % 1f) * (h + 2 * r) - r
            val x = f.x * w +
                sin(2.0 * Math.PI * (t * f.speed + f.phase)).toFloat() * f.swayDp.dp.toPx()
            if (f.sizeDp < 6f) {
                drawCircle(Color.White.copy(alpha = f.alpha), radius = r * 0.5f, center = Offset(x, y))
            } else {
                rotate(f.rot0 + 360f * t * f.rotDir, pivot = Offset(x, y)) {
                    drawImage(
                        image = sprite,
                        dstOffset = IntOffset((x - r).toInt(), (y - r).toInt()),
                        dstSize = IntSize((2 * r).toInt(), (2 * r).toInt()),
                        alpha = f.alpha
                    )
                }
            }
        }
    }
}

// ───────────────────────── Корень ─────────────────────────

@Composable
fun AppRoot(onLogout: () -> Unit = {}) {
    val ctx = LocalContext.current
    val store = remember { ScheduleStore(ctx).also { it.touchVisit() } }
    var lessons by remember { mutableStateOf(store.loadLessons()) }
    val asked = remember { MainActivity.openTab.also { MainActivity.openTab = 0 } }
    val studyStart = if (asked == 3) 1 else 0
    var tab by remember { mutableIntStateOf(if (asked == 3) 2 else 0) }
    var bg by remember { mutableIntStateOf(store.bgTheme.coerceIn(0, BG_THEMES.lastIndex)) }
    var snow by remember { mutableStateOf(store.snow) }
    var drifts by remember { mutableStateOf(store.drifts) }
    val winter = remember { Seasons.winterLike() }
    var accent by remember { mutableIntStateOf(store.widgetColor) }
    var liquid by remember { mutableStateOf(store.liquid) }
    var glassUi by remember { mutableFloatStateOf(store.glassUi / 100f) }
    var appText by remember { mutableFloatStateOf(store.appText / 100f) }
    var showHelper by remember { mutableStateOf(false) }
    var barH by remember { mutableIntStateOf(0) }
    remember { MascotPrefs.load(ctx) }
    remember { Eco.load(ctx) }
    remember { ThemeMode.load(ctx) }
    remember { Trial.load(ctx) }
    var showTour by rememberSaveable { mutableStateOf(!Tour.done(ctx)) }
    if (showTour) TourDialog { showTour = false }
    // раз в полминуты проверяем, не настал ли вечер
    var hour by remember { mutableIntStateOf(java.time.LocalTime.now().hour) }
    androidx.compose.runtime.LaunchedEffect(Unit) {
        while (true) {
            kotlinx.coroutines.delay(30_000)
            hour = java.time.LocalTime.now().hour
            ThemeMode.hour = hour
        }
    }
    val night = Eco.isNight(hour) && !ThemeMode.light
    var greetingOn by remember { mutableStateOf(store.greeting) }
    var showGreeting by rememberSaveable { mutableStateOf(store.greeting && !MainActivity.skipGreeting) }
    BackHandler(enabled = showHelper) { showHelper = false }

    fun commit(new: List<Lesson>) {
        lessons = new
        store.saveLessons(new)
        LessonWidgetProvider.refreshAll(ctx)
    }

    val accentColor = uiAccent(accent)
    val tabs = listOf(
        "Сегодня" to Icons.Default.Home,
        "Расписание" to Icons.Default.DateRange,
        "Учёба" to Icons.Default.School,
        "Ещё" to Icons.Default.Menu
    )
    val theme = BG_THEMES[bg]
    // в светлой теме фон бледный, с оттенком выбранного цвета
    val target = if (ThemeMode.light) lerp(Color.White, Color(accent), 0.08f) to lerp(Color.White, Color(accent), 0.22f)
        else if (theme.auto) autoBg(accent) else theme.top to theme.bottom
    val top by animateColorAsState(target.first, tween(700), label = "bgTop")
    val bottom by animateColorAsState(target.second, tween(700), label = "bgBottom")
    val glassStyle = GlassStyle(liquid, glassUi, lerp(bottom, Color.White, 0.5f),
        if (ThemeMode.light) Color.White else lerp(top, bottom, 0.5f))
    val dens = LocalDensity.current
    val wallContext = androidx.compose.ui.platform.LocalContext.current
    remember { Wallpaper.load(wallContext) }
    var rootSize by remember { mutableStateOf(androidx.compose.ui.unit.IntSize.Zero) }
    var wallAccent by remember { mutableIntStateOf(accent) }
    androidx.compose.runtime.LaunchedEffect(accent) {
        kotlinx.coroutines.delay(250)
        wallAccent = accent
    }
    val backdrop = remember(rootSize, Wallpaper.id, Wallpaper.version, wallAccent) {
        Wallpaper.bitmap(wallContext, rootSize.width, rootSize.height, wallAccent)
    }
    // за стеклом приветствия приложение размыто; когда приветствие уходит, оно плавно проясняется
    var blurOn by remember { mutableStateOf(showGreeting) }
    val blurR by animateDpAsState(if (blurOn) 22.dp else 0.dp, tween(700), label = "blur")
    val blurMod = if (blurR > 0.dp) Modifier.blur(blurR) else Modifier

    CompositionLocalProvider(LocalDensity provides Density(dens.density, dens.fontScale * appText)) {
        LessonTheme(accentColor, ThemeMode.light) {
            CompositionLocalProvider(LocalGlass provides glassStyle, LocalSnowCaps provides (drifts && winter), LocalBackdrop provides backdrop) {
                Box(
                    Modifier.fillMaxSize()
                        .background(Brush.verticalGradient(listOf(top, bottom)))
                        .onSizeChanged { rootSize = it }
                        .drawBehind { if (backdrop != null && !ThemeMode.light) drawContext.canvas.nativeCanvas.drawBitmap(backdrop, 0f, 0f, null)
                            drawRect(Color.Black.copy(alpha = if (ThemeMode.light) 0f else if (night) maxOf(Eco.dim, 0.6f) else Eco.dim)) }
                ) {
                    if (snow && !ThemeMode.light && !Eco.on && !night) SeasonOverlay(blurMod)
                    if (snow && !ThemeMode.light && !Eco.on && !night && drifts && winter) {
                        SnowDrift(Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(150.dp).then(blurMod))
                    }
                    if (showGreeting) {
                        GreetingOverlay(top, bottom, Modifier.zIndex(10f), onFade = { blurOn = false }) {
                            showGreeting = false
                            blurOn = false
                        }
                    }
                    Scaffold(
                        modifier = blurMod,
                        containerColor = Color.Transparent,
                        contentColor = Ink,
                        bottomBar = {
                            if (liquid) {
                                LiquidNavBar(
                                    tabs, tab, glassStyle,
                                    modifier = Modifier.onSizeChanged { barH = it.height }
                                ) { i -> tab = i; showHelper = false }
                            } else NavigationBar(
                                modifier = Modifier.onSizeChanged { barH = it.height }.glass(
                                    RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp), glassStyle
                                ),
                                containerColor = Color.Transparent
                            ) {
                                tabs.forEachIndexed { i, (title, icon) ->
                                    NavigationBarItem(
                                        selected = tab == i,
                                        onClick = { tab = i; showHelper = false },
                                        icon = { Icon(icon, contentDescription = title) },
                                        label = { Text(title, fontSize = 10.sp, maxLines = 1, softWrap = false) }
                                    )
                                }
                            }
                        }
                    ) { padding ->
                        Box(Modifier.padding(padding).fillMaxSize()) {
                            if (showHelper) {
                                HelperScreen(lessons) { showHelper = false }
                            } else AnimatedContent(
                                targetState = tab,
                                transitionSpec = {
                                    (fadeIn(tween(280)) + slideInVertically(tween(280)) { it / 24 }) togetherWith
                                        fadeOut(tween(160))
                                },
                                label = "tabs"
                            ) { t ->
                                when (t) {
                                    0 -> HomeScreen(
                                        onStudy = { tab = 2 },
                                        onSchedule = { tab = 1 }
                                    ) { showHelper = true }
                                    1 -> ScheduleScreen(
                                        lessons = lessons,
                                        colors = remember(lessons) { store.subjectColors() },
                                        accent = accent,
                                        emojiOf = remember(lessons) {
                                            val m = store.subjectEmojis()
                                            val f: (String) -> String = { s -> m[s] ?: Emojis.auto(s) }
                                            f
                                        },
                                        onHelper = { showHelper = true }
                                    ) { commit(it) }
                                    2 -> StudyScreen(store, lessons, studyStart)
                                    else -> MoreScreen(store, lessons, accent, { c, commitIt ->
                                        accent = c
                                        if (commitIt) {
                                            store.widgetColor = c
                                            LessonWidgetProvider.refreshAll(ctx)
                                        }
                                    }) { SettingsScreen(
                                        store = store,
                                        onLogout = onLogout,
                                        accent = accent,
                                        bg = bg,
                                        onBg = { bg = it; store.bgTheme = it },
                                        snow = snow,
                                        onSnow = { snow = it; store.snow = it },
                                        drifts = drifts,
                                        onDrifts = { drifts = it; store.drifts = it },
                                        greeting = greetingOn,
                                        onGreeting = { greetingOn = it; store.greeting = it },
                                        liquid = liquid,
                                        onLiquid = {
                                            liquid = it
                                            store.liquid = it
                                            LessonWidgetProvider.refreshAll(ctx)
                                        },
                                        glassUi = glassUi,
                                        onGlassUi = { glassUi = it; store.glassUi = (it * 100).toInt() },
                                        appText = appText,
                                        onAppText = { appText = it; store.appText = (it * 100).toInt() },
                                        onImported = {
                                            lessons = store.loadLessons()
                                            LessonWidgetProvider.refreshAll(ctx)
                                        }
                                    ) }
                                }
                            }
                        }
                    }
                    if (!showHelper && !showGreeting && MascotPrefs.enabled && !Eco.on) {
                        MascotLayer(lessons, barH, liquid) { showHelper = true }
                    }
                    if (night) {
                        // тёплая приглушающая плёнка; нажатия проходят сквозь неё
                        Box(Modifier.fillMaxSize().zIndex(20f).background(Color(0x14FF8A00)))
                        Box(Modifier.fillMaxSize().zIndex(20f).background(Color(0x26000000)))
                    }
                }
            }
        }
    }
}

// ───────────────────────── Расписание ─────────────────────────

@Composable
fun ScheduleScreen(
    lessons: List<Lesson>,
    colors: Map<String, Int>,
    accent: Int,
    emojiOf: (String) -> String,
    onHelper: () -> Unit,
    onChange: (List<Lesson>) -> Unit
) {
    var day by remember { mutableIntStateOf(minOf(LocalDate.now().dayOfWeek.value, 7)) }
    var showAdd by remember { mutableStateOf(false) }
    var showMore by remember { mutableStateOf(false) }
    var openSubject by remember { mutableStateOf("") }
    if (openSubject.isNotEmpty()) SubjectsDialog(openSubject) { openSubject = "" }
    if (showMore) MoreDialog { showMore = false }

    Column(Modifier.fillMaxSize()) {
        // Компактная шапка: заголовок и помощник в одной тонкой строке
        Row(
            Modifier.fillMaxWidth().padding(start = 16.dp, end = 8.dp, top = 2.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("Расписание", fontSize = 28.sp, fontWeight = FontWeight.Bold, maxLines = 1,
                modifier = Modifier.weight(1f))
            TextButton(
                onClick = { showMore = true },
                modifier = Modifier.height(36.dp),
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp)
            ) { Text("☰ Ещё", fontSize = 14.sp) }
            TextButton(
                onClick = onHelper,
                modifier = Modifier.height(36.dp),
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp)
            ) { Text("💬 Помощник", fontSize = 14.sp) }
        }
        // Все семь дней сразу, без прокрутки, невысокие
        Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp)) {
            DAYS.forEachIndexed { i, name ->
                val selected = day == i + 1
                val tint = if (selected) MaterialTheme.colorScheme.primary else Ink.copy(alpha = 0.75f)
                Column(
                    Modifier.weight(1f).height(34.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .clickable { day = i + 1 },
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    Text(
                        name, fontSize = 15.sp, color = tint,
                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal
                    )
                    Box(
                        Modifier.padding(top = 2.dp).width(22.dp).height(3.dp)
                            .clip(RoundedCornerShape(2.dp))
                            .background(if (selected) tint else Color.Transparent)
                    )
                }
            }
        }
        AnimatedContent(
            targetState = day,
            transitionSpec = {
                val dir = if (targetState > initialState) 1 else -1
                (fadeIn(tween(240)) + slideInHorizontally(tween(240)) { it / 8 * dir }) togetherWith
                    (fadeOut(tween(140)) + slideOutHorizontally(tween(240)) { -it / 8 * dir })
            },
            modifier = Modifier.weight(1f),
            label = "day"
        ) { d ->
            val todays = lessons.filter { it.day == d }.sortedBy { it.startMin }
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (todays.isEmpty()) {
                    item { FreeDay(lessons, d) }
                }
                todays.forEachIndexed { idx, l ->
                    if (idx > 0) {
                        val prev = todays[idx - 1]
                        val gap = l.startMin - prev.endMin
                        if (gap > 0) item(key = "break${l.id}") { BreakRow(gap, prev.endMin, l.startMin) }
                    }
                    item(key = l.id) {
                        GlassCard(snowSeed = l.id.toInt()) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Box(
                                    Modifier.width(5.dp).height(42.dp)
                                        .clip(RoundedCornerShape(3.dp))
                                        .background(Color(colors[l.subject] ?: accent))
                                )
                                Spacer(Modifier.width(12.dp))
                                Column(Modifier.weight(1f).clickable { openSubject = l.subject }) {
                                    Text(
                                        "${emojiOf(l.subject)}  ${l.subject}",
                                        fontSize = 18.sp, fontWeight = FontWeight.SemiBold
                                    )
                                    Text(lessonTime(l), color = Ink.copy(alpha = 0.7f))
                                }
                                var confirm by remember(l) { mutableStateOf(false) }
                                if (confirm) androidx.compose.material3.AlertDialog(
                                    onDismissRequest = { confirm = false },
                                    title = { Text("Удалить урок «${l.subject}»?") },
                                    confirmButton = { TextButton(onClick = { confirm = false; onChange(lessons - l) }) { Text("Удалить") } },
                                    dismissButton = { TextButton(onClick = { confirm = false }) { Text("Оставить") } }
                                )
                                IconButton(onClick = { confirm = true }) {
                                    Icon(Icons.Default.Close, contentDescription = "Удалить")
                                }
                            }
                        }
                    }
                }
            }
        }
        Button(
            onClick = { showAdd = true },
            modifier = Modifier.fillMaxWidth().padding(16.dp)
        ) { Text("Добавить урок") }
    }

    if (showAdd) {
        val day0 = day
        AddLessonDialog(
            onDismiss = { showAdd = false },
            onAdd = { subject, s, e, room ->
                onChange(lessons + Lesson(System.currentTimeMillis(), day0, subject, s, e, room))
                showAdd = false
            }
        )
    }
}

private fun minutesWord(n: Int): String = when {
    n % 100 in 11..14 -> "минут"
    n % 10 == 1 -> "минуту"
    n % 10 in 2..4 -> "минуты"
    else -> "минут"
}

/** Строка между уроками: сколько длится перемена. */
@Composable
fun BreakRow(gap: Int, from: Int, to: Int) {
    val title = if (gap <= 30) "Перемена" else "Перерыв"
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(Icons.Default.Schedule, contentDescription = null,
            modifier = Modifier.size(18.dp), tint = Ink.copy(alpha = 0.7f))
        Spacer(Modifier.width(8.dp))
        Text("$title $gap ${minutesWord(gap)}", Modifier.weight(1f),
            fontSize = 14.sp, color = Ink.copy(alpha = 0.75f))
        Text("${fmt(from)}–${fmt(to)}", fontSize = 14.sp, color = Ink.copy(alpha = 0.75f))
    }
}

@Composable
fun AddLessonDialog(onDismiss: () -> Unit, onAdd: (String, Int, Int, String) -> Unit) {
    var subject by remember { mutableStateOf("") }
    var start by remember { mutableStateOf("08:00") }
    var end by remember { mutableStateOf("08:40") }
    var room by remember { mutableStateOf("") }
    val s = parseTime(start)
    val e = parseTime(end)
    val valid = subject.isNotBlank() && s != null && e != null && e > s

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Новый урок") },
        text = {
            Column(
                Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(subject, { subject = it }, label = { Text("Предмет") }, singleLine = true)
                OutlinedTextField(start, { start = it }, label = { Text("Начало (ЧЧ:ММ)") },
                    singleLine = true, isError = s == null)
                OutlinedTextField(end, { end = it }, label = { Text("Конец (ЧЧ:ММ)") },
                    singleLine = true, isError = e == null || (s != null && e <= s))
                OutlinedTextField(room, { room = it }, label = { Text("Кабинет (необязательно)") },
                    singleLine = true)
            }
        },
        confirmButton = {
            TextButton(enabled = valid, onClick = { onAdd(subject.trim(), s!!, e!!, room.trim()) }) {
                Text("Добавить")
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Отмена") } }
    )
}

// ───────────────────────── Цвета приложения ─────────────────────────

private fun wheelPick(p: Offset, size: IntSize): Pair<Float, Float> {
    val cx = size.width / 2f
    val cy = size.height / 2f
    val dx = p.x - cx
    val dy = p.y - cy
    val r = minOf(cx, cy)
    val ang = Math.toDegrees(atan2(dy, dx).toDouble()).toFloat()
    val hue = (ang + 360f) % 360f
    val sat = (sqrt(dx * dx + dy * dy) / r).coerceIn(0f, 1f)
    return hue to sat
}

/** Цветовой круг: угол — оттенок, расстояние от центра — насыщенность. */
@Composable
fun ColorWheel(hue: Float, sat: Float, onChange: (Float, Float) -> Unit, onDone: () -> Unit) {
    val cb by rememberUpdatedState(onChange)
    val done by rememberUpdatedState(onDone)
    val hueColors = remember { (0..12).map { Color.hsv((it * 30f) % 360f, 1f, 1f) } }
    Canvas(
        Modifier.size(240.dp)
            .pointerInput(Unit) {
                detectTapGestures(onTap = { p ->
                    val (h, s) = wheelPick(p, size)
                    cb(h, s)
                    done()
                })
            }
            .pointerInput(Unit) {
                detectDragGestures(
                    onDragStart = { p ->
                        val (h, s) = wheelPick(p, size)
                        cb(h, s)
                    },
                    onDragEnd = { done() },
                    onDrag = { change, _ ->
                        change.consume()
                        val (h, s) = wheelPick(change.position, size)
                        cb(h, s)
                    }
                )
            }
    ) {
        val r = size.minDimension / 2f
        val c = center
        drawCircle(brush = Brush.sweepGradient(hueColors, center = c), radius = r, center = c)
        drawCircle(
            brush = Brush.radialGradient(listOf(Color.White, Color.Transparent), center = c, radius = r),
            radius = r, center = c
        )
        val ang = Math.toRadians(hue.toDouble()).toFloat()
        val mp = Offset(c.x + cos(ang) * sat * r, c.y + sin(ang) * sat * r)
        drawCircle(Color.White, radius = 13.dp.toPx(), center = mp, style = Stroke(3.dp.toPx()))
        drawCircle(Color.hsv(hue.coerceIn(0f, 360f), sat.coerceIn(0f, 1f), 1f), radius = 10.dp.toPx(), center = mp)
    }
}

@Composable
fun ColorsScreen(accent: Int, onAccent: (Int, Boolean) -> Unit) {
    var hsv by remember { mutableStateOf(hsvOf(accent)) }
    var hex by remember { mutableStateOf(toHex(accent)) }
    val color = colorOf(hsv)

    fun pick(c: Int) {
        hsv = hsvOf(c)
        hex = toHex(c)
        onAccent(c, true)
    }

    fun slide(h: Triple<Float, Float, Float>, commit: Boolean) {
        hsv = h
        hex = toHex(colorOf(h))
        onAccent(colorOf(h), commit)
    }

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text(
            "Главный цвет красит кнопки, вкладки, переключатели и сам виджет " +
                "(если не включён свой цвет для каждого урока).",
            color = Ink.copy(alpha = 0.7f)
        )

        GlassCard {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Так это выглядит", fontWeight = FontWeight.SemiBold)
                Row(
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Button(onClick = {}) { Text("Кнопка") }
                    OutlinedButton(onClick = {}) { Text("Кнопка") }
                    Switch(checked = true, onCheckedChange = {})
                }
            }
        }

        Text("Цветовой круг")
        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
            ColorWheel(
                hue = hsv.first,
                sat = hsv.second,
                onChange = { h, s -> slide(Triple(h, s, hsv.third), false) },
                onDone = { onAccent(colorOf(hsv), true) }
            )
        }
        Text("Яркость", fontSize = 12.sp, color = Ink.copy(alpha = 0.7f))
        Slider(
            value = hsv.third,
            onValueChange = { slide(hsv.copy(third = it), false) },
            onValueChangeFinished = { onAccent(colorOf(hsv), true) },
            valueRange = 0.1f..1f
        )

        Text("Готовые цвета")
        ColorGrid(selected = color) { pick(it) }

        OutlinedTextField(
            value = hex,
            onValueChange = { v ->
                val clean = v.uppercase().filter { it in "0123456789ABCDEF" }.take(6)
                hex = clean
                if (clean.length == 6) pick((0xFF000000 or clean.toLong(16)).toInt())
            },
            label = { Text("HEX-цвет") },
            singleLine = true
        )

        ColorExtrasSection(color) { pick(it) }
    }
}

// ───────────────────────── Настройки ─────────────────────────

/** Раздел настроек: заголовок, по нажатию раскрываются карточки. */
@Composable
private fun SettingsSection(
    title: String,
    expanded: Boolean,
    onToggle: () -> Unit,
    content: @Composable () -> Unit
) {
    GlassCard {
        Row(Modifier.fillMaxWidth().clickable { onToggle() }, verticalAlignment = Alignment.CenterVertically) {
            Text(title, Modifier.weight(1f).padding(vertical = 6.dp), fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
            Text(if (expanded) "▲" else "▼")
        }
    }
    if (expanded) content()
}

@Composable
fun SettingsScreen(
    store: ScheduleStore,
    onLogout: () -> Unit,
    accent: Int,
    bg: Int,
    onBg: (Int) -> Unit,
    snow: Boolean,
    onSnow: (Boolean) -> Unit,
    drifts: Boolean,
    onDrifts: (Boolean) -> Unit,
    greeting: Boolean,
    onGreeting: (Boolean) -> Unit,
    liquid: Boolean,
    onLiquid: (Boolean) -> Unit,
    glassUi: Float,
    onGlassUi: (Float) -> Unit,
    appText: Float,
    onAppText: (Float) -> Unit,
    onImported: () -> Unit
) {
    val ctx = LocalContext.current
    var confirmReset by remember { mutableStateOf(false) }
    var open by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf("") }

    val exportLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        if (uri != null) {
            ctx.contentResolver.openOutputStream(uri)?.use { it.write(Backup.export(ctx).toByteArray()) }
            Toast.makeText(ctx, "Файл сохранён", Toast.LENGTH_SHORT).show()
        }
    }
    val importLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            val text = ctx.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
            if (text != null && Backup.isFull(text)) {
                if (Backup.restore(ctx, text)) Backup.restart(ctx)
                else Toast.makeText(ctx, "Копия повреждена", Toast.LENGTH_LONG).show()
            } else if (text != null && store.importJson(text)) {
                onImported()
                Toast.makeText(ctx, "Расписание загружено", Toast.LENGTH_SHORT).show()
            } else {
                Toast.makeText(ctx, "Не удалось прочитать файл", Toast.LENGTH_LONG).show()
            }
        }
    }

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Text("Настройки", fontSize = 26.sp, fontWeight = FontWeight.Bold)

        CabinetCard(onLogout)

        SettingsSection("🎨 Оформление", open == "🎨 Оформление", { open = if (open == "🎨 Оформление") "" else "🎨 Оформление" }) {
            GlassCard { WallpaperSettings() }
            GlassCard {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Оформление", fontWeight = FontWeight.SemiBold)
                    Text("Фон: ${BG_THEMES[bg].name}", color = Ink.copy(alpha = 0.7f))
                    BG_THEMES.withIndex().chunked(4).forEach { row ->
                        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            row.forEach { (i, t) ->
                                val (top, bottom) = if (t.auto) autoBg(accent) else t.top to t.bottom
                                Box(
                                    Modifier.size(44.dp).clip(CircleShape)
                                        .background(Brush.verticalGradient(listOf(top, bottom)))
                                        .then(
                                            if (i == bg) Modifier.border(3.dp, Ink, CircleShape)
                                            else Modifier.border(1.dp, Ink.copy(alpha = 0.3f), CircleShape)
                                        )
                                        .clickable { onBg(i) }
                                )
                            }
                        }
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("Экономия батареи (без снега и гуляющего аватара)", Modifier.weight(1f))
                        Switch(checked = Eco.on, onCheckedChange = { Eco.set(ctx, it) })
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("Ночная тема вечером", Modifier.weight(1f))
                        Switch(checked = Eco.night, onCheckedChange = { Eco.setNight(ctx, it) })
                    }
                    if (Eco.night) {
                        Text("Включается в ${Eco.nightFrom}:00, выключается в 7:00")
                        Slider(
                            value = Eco.nightFrom.toFloat(),
                            onValueChange = { Eco.setNightFrom(ctx, Math.round(it)) },
                            valueRange = 17f..23f, steps = 5
                        )
                    }
                    Text("Затемнение фона: ${(Eco.dim * 100).toInt()}%")
                    Slider(value = Eco.dim, onValueChange = { Eco.setDim(ctx, it) }, valueRange = 0f..0.7f)
                    var changeClass by remember { mutableStateOf(false) }
                    if (changeClass) ClassDialog { changeClass = false }
                    TextButton(onClick = { changeClass = true }) {
                        Text("Класс ученика: " + SchoolClass.get(ctx).let { if (it > 0) "$it" else "не выбран" })
                    }
                    Text("Пробные функции", fontWeight = FontWeight.SemiBold)
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("Помощник повторяет ошибки по учебнику", Modifier.weight(1f))
                        Switch(checked = Trial.mistakes, onCheckedChange = { Trial.setMistakes(ctx, it) })
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("Падающий снег на фоне", Modifier.weight(1f))
                        Switch(checked = snow, onCheckedChange = onSnow)
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("Сугробы на карточках", Modifier.weight(1f))
                        Switch(checked = drifts, onCheckedChange = onDrifts)
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("Приветствие при запуске", Modifier.weight(1f))
                        Switch(checked = greeting, onCheckedChange = onGreeting)
                    }
                }
            }

            GlassCard {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text("Жидкое стекло", fontWeight = FontWeight.SemiBold)
                            Text("Выключено — обычный плотный фон и обычная нижняя панель. Стекло подстраивается под цвет фона, вкладки становятся плавающей стеклянной панелью",
                                fontSize = 12.sp, color = Ink.copy(alpha = 0.7f))
                        }
                        Switch(checked = liquid, onCheckedChange = onLiquid)
                    }
                    Text("Прозрачность стекла: ${(glassUi * 100).toInt()}%")
                    Slider(value = glassUi, onValueChange = onGlassUi, valueRange = 0.1f..0.6f)
                }
            }

            GlassCard {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Размер текста в приложении: ${(appText * 100).toInt()}%", fontWeight = FontWeight.SemiBold)
                    Slider(value = appText, onValueChange = onAppText, valueRange = 0.8f..1.3f)
                }
            }
        }

        SettingsSection("📅 Расписание", open == "📅 Расписание", { open = if (open == "📅 Расписание") "" else "📅 Расписание" }) {
            GlassCard {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Расписание", fontWeight = FontWeight.SemiBold)
                    Button(onClick = { confirmReset = true }, modifier = Modifier.fillMaxWidth()) {
                        Text("Заполнить расписанием 6М")
                    }
                }
            }
        }

        SettingsSection("🔔 Напоминания и тишина", open == "🔔 Напоминания и тишина", { open = if (open == "🔔 Напоминания и тишина") "" else "🔔 Напоминания и тишина" }) {
            GlassCard { RemindersCard() }

            GlassCard { LiveCard() }

            GlassCard { QuietCard() }
        }

        SettingsSection("🤖 Помощник и голос", open == "🤖 Помощник и голос", { open = if (open == "🤖 Помощник и голос") "" else "🤖 Помощник и голос" }) {
            GlassCard { Column(verticalArrangement = Arrangement.spacedBy(8.dp)) { MascotAiSettings() } }
        }

        SettingsSection("💾 Копия и обновление", open == "💾 Копия и обновление", { open = if (open == "💾 Копия и обновление") "" else "💾 Копия и обновление" }) {
            GlassCard {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Резервная копия", fontWeight = FontWeight.SemiBold)
                    Text("Все данные и настройки в одном файле. Ключ помощника, PDF и фото не входят. Импорт копии заменяет то, что сейчас в приложении.",
                        color = Ink.copy(alpha = 0.7f))
                    Button(onClick = { exportLauncher.launch("lessonwidget-backup.json") },
                        modifier = Modifier.fillMaxWidth()) { Text("Экспорт") }
                    OutlinedButton(onClick = { importLauncher.launch(arrayOf("application/json")) },
                        modifier = Modifier.fillMaxWidth()) { Text("Импорт") }
                }
            }

            GlassCard {
                val version = remember {
                    try {
                        ctx.packageManager.getPackageInfo(ctx.packageName, 0).versionName ?: "?"
                    } catch (e: Exception) {
                        "?"
                    }
                }
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Дневник+ $version", fontWeight = FontWeight.SemiBold)
                    Text("Новые версии выкладываются на странице релизов GitHub. Нажми, скачай файл и установи.",
                        fontSize = 12.sp, color = Ink.copy(alpha = 0.7f))
                    OutlinedButton(
                        onClick = {
                            try {
                                ctx.startActivity(
                                    Intent(Intent.ACTION_VIEW,
                                        Uri.parse("https://github.com/gosudarevklim1999-png/lesson-widget/releases/latest"))
                                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                )
                            } catch (e: Exception) {
                                Toast.makeText(ctx, "Не удалось открыть браузер", Toast.LENGTH_LONG).show()
                            }
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) { Text("Скачать новую версию") }
                }
            }
        }

        DevModeEntry()
        Spacer(Modifier.height(80.dp))
    }

    if (confirmReset) {
        AlertDialog(
            onDismissRequest = { confirmReset = false },
            title = { Text("Заполнить расписанием 6М?") },
            text = { Text("Текущее расписание будет заменено.") },
            confirmButton = {
                TextButton(onClick = {
                    store.saveLessons(DefaultSchedule.lessons())
                    confirmReset = false
                    onImported()
                }) { Text("Заполнить") }
            },
            dismissButton = { TextButton(onClick = { confirmReset = false }) { Text("Отмена") } }
        )
    }
}
