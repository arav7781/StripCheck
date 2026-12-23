package com.stripcheck.app.ui.components

import android.graphics.Bitmap
import android.util.LruCache
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.dropShadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.shadow.Shadow
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.stripcheck.app.ui.theme.AppShapes
import com.stripcheck.app.ui.theme.Palette
import kotlin.math.ceil
import kotlin.math.exp
import kotlin.math.roundToInt

/** A capsule in two colours, or a round tablet with a score line. Places are those of the 412 x 915 design. */
internal class Pill(
    val x: Float, val y: Float, val width: Float, val height: Float, val turn: Float, val first: Color, val second: Color, val tablet: Boolean = false,
)

private val LeafLight = Color(0xFF3C8C7A)
private val Salmon = Color(0xFFE9977A)

private fun leaf(x: Float, y: Float, size: Float, turn: Float) = Pill(x, y, size, size, turn, LeafLight, Palette.leaf, tablet = true)

/** The big pills behind each page. */
enum class Backdrop(internal val ground: Color, internal vararg val pills: Pill) {
    HOME(
        Palette.ivory, Pill(286f, 40f, 330f, 142f, -38f, Palette.clay, Palette.turmeric), leaf(-104f, 432f, 214f, 28f),
        Pill(212f, 752f, 290f, 124f, 24f, Palette.turmeric, Salmon),
    ),
    SCAN(
        Palette.night, Pill(-70f, 640f, 230f, 230f, 20f, Color(0xFF2F7565), Color(0xFF255D50), tablet = true),
        Pill(262f, 560f, 300f, 120f, -30f, Color(0xFFA9583D), Color(0xFFB98430)),
    ),
    DETAILS(
        Palette.ivory, Pill(300f, -10f, 300f, 130f, -30f, Palette.turmeric, Palette.clay), leaf(-90f, 560f, 230f, 30f),
        Pill(230f, 770f, 280f, 120f, 20f, Salmon, Palette.turmeric),
    ),
    FAILED(
        Palette.ivory, Pill(232f, 300f, 320f, 140f, -34f, Color(0xFFD65B6E), Palette.turmeric),
        Pill(-96f, 520f, 226f, 226f, 24f, Salmon, Color(0xFFC9684A), tablet = true), Pill(210f, 760f, 300f, 124f, 18f, Palette.turmeric, Palette.clay),
    ),
    POSSIBLE(
        Palette.ivory, Pill(276f, 290f, 220f, 220f, 24f, Palette.clay, Color(0xFFC36546), tablet = true),
        Pill(-140f, 520f, 300f, 130f, -26f, LeafLight, Palette.turmeric), Pill(210f, 745f, 300f, 124f, 18f, Salmon, Palette.turmeric),
    ),
    NOT_LISTED(
        Palette.ivory, Pill(238f, 290f, 310f, 138f, -32f, Color(0xFF7FB0E4), Palette.turmeric), leaf(-96f, 560f, 226f, 24f),
        Pill(210f, 750f, 300f, 124f, 18f, Salmon, Palette.turmeric),
    ),
    FAMILY(
        Palette.ivory, Pill(250f, 150f, 300f, 130f, -34f, Palette.turmeric, Palette.clay), leaf(-90f, 330f, 220f, 24f),
        Pill(190f, 560f, 320f, 134f, 26f, Salmon, Palette.turmeric),
    ),
    ALERTS(
        Palette.ivory, Pill(230f, 20f, 320f, 136f, -34f, Palette.turmeric, Palette.clay), leaf(-90f, 400f, 220f, 24f),
        Pill(210f, 620f, 310f, 130f, 26f, Salmon, Palette.turmeric),
    ),
    CHAT(
        Palette.ivory, Pill(-120f, 130f, 320f, 136f, -30f, Palette.turmeric, Palette.clay), leaf(270f, 400f, 220f, 24f),
        Pill(-90f, 700f, 310f, 130f, 22f, Salmon, Palette.turmeric),
    ),
    SETTINGS(
        Palette.ivory, Pill(230f, 60f, 320f, 136f, -34f, Palette.clay, Palette.turmeric), leaf(-90f, 360f, 220f, 24f),
        Pill(200f, 812f, 310f, 130f, 20f, Palette.turmeric, Salmon),
    ),
}

private const val DESIGN_WIDTH = 412f
private const val DESIGN_HEIGHT = 915f

/** [unit] is the number of pixels in one dp of the picture being drawn. */
private fun DrawScope.drawPills(backdrop: Backdrop, unit: Float) {
    drawRect(backdrop.ground)
    val wider = size.width - DESIGN_WIDTH * unit
    val taller = size.height - DESIGN_HEIGHT * unit
    for (pill in backdrop.pills) {
        // On other screen sizes, pills keep their distance to the side they are on.
        val left = pill.x * unit + if (pill.x + pill.width / 2 > DESIGN_WIDTH / 2) wider else 0f
        val top = pill.y * unit + taller * (pill.y / DESIGN_HEIGHT)
        val box = Size(pill.width * unit, pill.height * unit)
        val halves = if (pill.tablet) arrayOf(0.49f to pill.first, 0.49f to pill.second, 0.51f to pill.second, 0.51f to pill.first)
        else arrayOf(0.5f to pill.first, 0.5f to pill.second)
        rotate(pill.turn, Offset(left + box.width / 2, top + box.height / 2)) {
            drawRoundRect(
                Brush.horizontalGradient(*halves, startX = left, endX = left + box.width),
                Offset(left, top), box, CornerRadius(box.height / 2),
            )
        }
    }
}

/**
 * The backdrop as seen through frosted glass. The pills do not move, so this is worked out once per page and screen size in a small
 * picture, and every glass surface shows its own part of it. That costs nothing while scrolling, and works on every Android version.
 */
private object Frost {
    /** One pixel of the small picture covers this many dp. */
    private const val STEP = 4f
    private const val BLUR = 20f / STEP
    private const val SATURATION = 1.7f
    private val made = LruCache<Pair<Backdrop, IntSize>, ImageBitmap>(12)

    fun of(backdrop: Backdrop, size: IntSize, density: Float): ImageBitmap =
        made[backdrop to size] ?: make(backdrop, size, density).also { made.put(backdrop to size, it) }

    private fun make(backdrop: Backdrop, size: IntSize, density: Float): ImageBitmap {
        val width = ceil(size.width / density / STEP).toInt().coerceAtLeast(1)
        val height = ceil(size.height / density / STEP).toInt().coerceAtLeast(1)
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        CanvasDrawScope().draw(Density(1f), LayoutDirection.Ltr, Canvas(bitmap.asImageBitmap()), Size(width.toFloat(), height.toFloat())) {
            drawPills(backdrop, 1f / STEP)
        }
        val pixels = IntArray(width * height)
        bitmap.getPixels(pixels, 0, width, 0, 0, width, height)
        val reach = ceil(BLUR * 2.5f).toInt()
        val kernel = FloatArray(2 * reach + 1) { exp(-((it - reach) * (it - reach)) / (2 * BLUR * BLUR)) }
        val sum = kernel.sum()
        for (i in kernel.indices) kernel[i] /= sum
        blur(pixels, kernel, reach, width, height, 1, width)
        blur(pixels, kernel, reach, height, width, width, 1)
        for (i in pixels.indices) pixels[i] = saturate(pixels[i])
        bitmap.setPixels(pixels, 0, width, 0, 0, width, height)
        return bitmap.asImageBitmap()
    }

    /** Blurs [lines] lines of [length] pixels. Pixels past an end repeat the last one. */
    private fun blur(pixels: IntArray, kernel: FloatArray, reach: Int, length: Int, lines: Int, step: Int, next: Int) {
        val line = IntArray(length)
        for (l in 0 until lines) {
            val start = l * next
            for (i in 0 until length) line[i] = pixels[start + i * step]
            for (i in 0 until length) {
                var r = 0f
                var g = 0f
                var b = 0f
                for (k in kernel.indices) {
                    val p = line[(i + k - reach).coerceIn(0, length - 1)]
                    r += kernel[k] * (p shr 16 and 0xFF)
                    g += kernel[k] * (p shr 8 and 0xFF)
                    b += kernel[k] * (p and 0xFF)
                }
                pixels[start + i * step] = rgb(r, g, b)
            }
        }
    }

    private fun saturate(p: Int): Int {
        val r = (p shr 16 and 0xFF).toFloat()
        val g = (p shr 8 and 0xFF).toFloat()
        val b = (p and 0xFF).toFloat()
        val grey = 0.213f * r + 0.715f * g + 0.072f * b
        return rgb(grey + (r - grey) * SATURATION, grey + (g - grey) * SATURATION, grey + (b - grey) * SATURATION)
    }

    private fun rgb(r: Float, g: Float, b: Float) =
        (0xFF shl 24) or (r.roundToInt().coerceIn(0, 255) shl 16) or (g.roundToInt().coerceIn(0, 255) shl 8) or b.roundToInt().coerceIn(0, 255)
}

/** Where glass finds the picture behind it. */
class SceneState internal constructor() {
    internal var image by mutableStateOf<ImageBitmap?>(null)
    internal var size by mutableStateOf(IntSize.Zero)
    internal var place: LayoutCoordinates? = null
}

private val LocalScene = staticCompositionLocalOf<SceneState?> { null }

/** A page: the pills of [backdrop], and glass on top of them. */
@Composable
fun Scene(backdrop: Backdrop, modifier: Modifier = Modifier, pills: Boolean = true, content: @Composable BoxScope.() -> Unit) {
    val state = remember(backdrop) { SceneState() }
    val density = LocalDensity.current.density
    Box(
        modifier.fillMaxSize().onPlaced { state.place = it }.onSizeChanged {
            state.size = it
            if (it.width > 0 && it.height > 0) state.image = Frost.of(backdrop, it, density)
        },
    ) {
        if (pills) Canvas(Modifier.matchParentSize()) { drawPills(backdrop, density) }
        CompositionLocalProvider(LocalScene provides state) { content() }
    }
}

/** For sheets and dialogs, which have no pills behind them. */
@Composable
fun NoScene(content: @Composable () -> Unit) = CompositionLocalProvider(LocalScene provides null, content = content)

private val GlassShadow = Shadow(radius = 34.dp, spread = (-18).dp, offset = DpOffset(0.dp, 16.dp), color = Palette.shade.copy(alpha = 0.38f))
private val DarkGlassShadow = Shadow(radius = 34.dp, spread = (-16).dp, offset = DpOffset(0.dp, 16.dp), color = Color.Black.copy(alpha = 0.6f))
private val ClayShadow = Shadow(radius = 22.dp, spread = (-10).dp, offset = DpOffset(0.dp, 12.dp), color = Color(0xFFA8482A).copy(alpha = 0.6f))
private val TintShadow = Shadow(radius = 36.dp, spread = (-18).dp, offset = DpOffset(0.dp, 20.dp), color = Color(0xFF3C1414).copy(alpha = 0.55f))
private val DomeShadow = Shadow(radius = 7.dp, spread = (-2).dp, offset = DpOffset(0.dp, 4.dp), color = Palette.shade.copy(alpha = 0.32f))
private val FoilShadow = Shadow(radius = 6.dp, offset = DpOffset(0.dp, 2.dp), color = Palette.shade.copy(alpha = 0.16f))

private val LightEdge = Brush.verticalGradient(listOf(Color.White, Color.White.copy(alpha = 0.85f)))
private val DarkEdge = Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.6f), Color.White.copy(alpha = 0.22f)))
private val ColourEdge = Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.75f), Color.White.copy(alpha = 0.4f)))

/** Light frosted glass. Without a scene behind it, it is a plain warm white. */
@Composable
fun Modifier.glass(shape: Shape = AppShapes.card, shadow: Shape = shape): Modifier {
    val scene = LocalScene.current
    if (scene == null) return clip(shape).drawBehind { drawRect(Palette.glass) }.border(1.dp, Palette.glassEdge, shape)
    return dropShadow(shadow, GlassShadow).pane(scene, shape) {
        drawRect(Brush.linearGradient(listOf(Color.White.copy(alpha = 0.76f), Color.White.copy(alpha = 0.44f)), Offset.Zero, Offset(size.width, size.height)))
        glow(14.dp, 0.5f)
    }.border(1.dp, LightEdge, shape)
}

/** Dark glass over the camera. [live] is true when a camera picture is behind it, which the glass then lets through. */
@Composable
fun Modifier.darkGlass(shape: Shape = AppShapes.panel, live: Boolean = false): Modifier {
    val scene = LocalScene.current
    val tint: DrawScope.() -> Unit = {
        drawRect(Color(0xFF261E17).copy(alpha = if (live) 0.72f else 0.5f))
        drawRect(Brush.linearGradient(listOf(Color.White.copy(alpha = 0.24f), Color.White.copy(alpha = 0.10f)), Offset.Zero, Offset(size.width, size.height)))
    }
    val pane = if (scene == null || live) clip(shape).drawBehind(tint) else dropShadow(shape, DarkGlassShadow).pane(scene, shape, tint)
    return pane.border(1.dp, DarkEdge, shape)
}

@Composable
private fun Modifier.pane(scene: SceneState, shape: Shape, over: DrawScope.() -> Unit): Modifier {
    var at by remember(scene) { mutableStateOf(Offset.Zero) }
    return onGloballyPositioned { me -> scene.place?.takeIf { it.isAttached && me.isAttached }?.let { at = it.localPositionOf(me, Offset.Zero) } }
        .clip(shape)
        .drawBehind {
            val image = scene.image
            if (image == null) drawRect(Palette.glass)
            else drawImage(
                image, dstOffset = IntOffset(-at.x.roundToInt(), -at.y.roundToInt()), dstSize = scene.size, filterQuality = FilterQuality.Low,
            )
            over()
        }
}

/** Light gathering along the lower edge. */
private fun DrawScope.glow(height: Dp, alpha: Float) {
    val top = size.height - height.toPx()
    drawRect(
        Brush.verticalGradient(listOf(Color.Transparent, Color.White.copy(alpha = alpha)), startY = top, endY = size.height),
        Offset(0f, top), Size(size.width, height.toPx()),
    )
}

/** The one main action of a page. */
fun Modifier.clay(shape: Shape = CircleShape): Modifier = dropShadow(shape, ClayShadow).clip(shape).drawBehind {
    drawRect(Brush.verticalGradient(0f to Color(0xFFEE9C7D), 0.58f to Palette.clay, 1f to Color(0xFFE08663)))
    glow(10.dp, 0.28f)
}.border(1.5.dp, ColourEdge, shape)

/** The coloured panel that says what a check found. */
enum class Tint(internal val from: Color, internal val middle: Color, internal val to: Color, val ink: Color) {
    FAILED(Color(0xFFC02844), Palette.crimson, Color(0xFF8C0F26), Color.White),
    POSSIBLE(Color(0xFFF9CD78), Palette.turmeric, Color(0xFFE5A437), Palette.ink),
    NOT_LISTED(Color(0xFF3373BD), Palette.blue, Color(0xFF194F8D), Color.White),
}

fun Modifier.tint(tint: Tint, shape: Shape = AppShapes.panel): Modifier = dropShadow(shape, TintShadow).clip(shape).drawBehind {
    drawRect(Brush.linearGradient(0f to tint.from, 0.55f to tint.middle, 1f to tint.to, start = Offset(size.width * 0.4f, 0f), end = Offset(size.width * 0.6f, size.height)))
    glow(22.dp, 0.2f)
}.border(1.5.dp, ColourEdge, shape)

/** A sheet of paper lying on the page. */
fun Modifier.paper(shape: Shape = AppShapes.field): Modifier =
    dropShadow(shape, TintShadow).clip(shape).drawBehind { drawRect(Palette.paper) }.border(1.dp, Palette.glassEdge, shape)

/** A shallow hollow for text fields and tracks. */
fun Modifier.well(shape: Shape = AppShapes.field): Modifier = clip(shape).drawBehind {
    drawRect(Color.White.copy(alpha = 0.86f))
    drawRect(Brush.verticalGradient(listOf(Palette.shade.copy(alpha = 0.10f), Color.Transparent), endY = 6.dp.toPx()), size = Size(size.width, 6.dp.toPx()))
}

/** The aluminium of a strip. */
fun Modifier.foil(shape: Shape): Modifier = dropShadow(shape, FoilShadow).clip(shape).drawBehind {
    drawRect(
        Brush.linearGradient(
            0f to Color(0xFFE1DBD0), 0.31f to Color(0xFFFAF7F1), 0.57f to Color(0xFFD5CDBF), 1f to Color(0xFFF2EDE4),
            start = Offset(0f, 0f), end = Offset(size.width, size.height * 0.55f),
        ),
    )
}.border(1.dp, Color.White.copy(alpha = 0.9f), shape)

/** A tablet under its plastic bubble. */
@Composable
fun Dome(color: Color, modifier: Modifier = Modifier, fill: Float = 0.5f, content: @Composable BoxScope.() -> Unit = {}) {
    Box(
        modifier.dropShadow(CircleShape, DomeShadow).clip(CircleShape).drawBehind {
            val side = size.minDimension
            drawRect(Brush.radialGradient(0f to color, fill to color, fill + 0.06f to Color.White.copy(alpha = 0.6f), radius = side * 0.707f))
            drawRect(Brush.radialGradient(0.78f to Color.Transparent, 1f to Color(0xFF785436).copy(alpha = 0.3f), center = Offset(side / 2, side * 0.42f), radius = side * 0.6f))
            drawRect(Brush.radialGradient(0.09f to Color.White, 0.28f to Color.White.copy(alpha = 0f), center = Offset(side * 0.34f, side * 0.24f), radius = side))
        },
        Alignment.Center, content = content,
    )
}

@Composable
fun Dome(color: Color, size: Dp) = Dome(color, Modifier.size(size))
