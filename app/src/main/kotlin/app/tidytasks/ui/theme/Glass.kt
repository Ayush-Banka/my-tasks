package app.tidytasks.ui.theme

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlurEffect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.ClipOp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.addOutline
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.graphics.shadow.Shadow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.dp

/** A page as it was last drawn, so that glass floating over it can show it blurred. */
private class Behind(val layer: GraphicsLayer) { var at by mutableStateOf(Offset.Zero) }

private val LocalBehind = compositionLocalOf<Behind?> { null }

val Pill: Shape = CircleShape

/** What every page lies on: a soft sky for Glass, because glass needs something behind it, or one flat colour. */
fun Modifier.sky(skin: Skin): Modifier = if (!skin.glass) background(skin.page) else drawWithCache {
    val sky = Brush.verticalGradient(skin.sky)
    val glows = skin.glows.map { glow ->
        val middle = Offset(size.width * glow.x, size.height * glow.y)
        val reach = size.width * glow.reach
        Triple(Brush.radialGradient(listOf(glow.color, glow.color.copy(alpha = 0f)), middle, reach), middle, reach)
    }
    onDrawBehind {
        drawRect(sky)
        glows.forEach { (brush, middle, reach) -> drawCircle(brush, reach, middle) }
    }
}

/** Shows [page], with [over] floating above it. Glass in [over] blurs whatever [page] shows at that moment. */
@Composable
fun Layers(modifier: Modifier = Modifier, over: @Composable BoxScope.() -> Unit, page: @Composable BoxScope.() -> Unit) {
    val glass = skin.glass && skin.canBlur
    val layer = rememberGraphicsLayer()
    val behind = remember(layer) { Behind(layer) }
    val record = if (!glass) Modifier else Modifier.onGloballyPositioned { behind.at = it.positionInRoot() }.drawWithContent {
        behind.layer.record { this@drawWithContent.drawContent() }
        drawLayer(behind.layer)
    }
    Box(modifier) {
        Box(Modifier.fillMaxSize().then(record), content = page)
        CompositionLocalProvider(LocalBehind provides behind) { over() }
    }
}

/** The shadow around a shape, never under it: a see-through surface would show it. */
private fun Modifier.shadowAround(shape: Shape, skin: Skin, lift: Dp) = drawWithCache {
    val path = Path().apply { addOutline(shape.createOutline(size, layoutDirection, this@drawWithCache)) }
    val shadow = obtainShadowContext().createDropShadowPainter(shape, Shadow(radius = lift * 1.4f, color = skin.shade, offset = DpOffset(0.dp, lift * 0.45f)))
    onDrawBehind { clipPath(path, ClipOp.Difference) { with(shadow) { draw(size) } } }
}

private fun Modifier.sheen(shape: Shape, skin: Skin) = drawWithCache {
    val path = Path().apply { addOutline(shape.createOutline(size, layoutDirection, this@drawWithCache)) }
    val fill = Brush.linearGradient(listOf(skin.fillTop, skin.fillLow), Offset.Zero, Offset(size.width * 0.4f, size.height))
    val end = Offset(size.width, size.height)
    val edge = Brush.linearGradient(listOf(skin.edgeTop, skin.edgeLow, skin.edgeTop.copy(alpha = skin.edgeTop.alpha * 0.6f)), Offset.Zero, end)
    val stroke = Stroke(2.6.dp.toPx())
    onDrawBehind {
        drawPath(path, fill)
        clipPath(path) { drawPath(path, edge, style = stroke) }
    }
}

/** A surface lying on the page. The sky under it is already soft, so there is nothing to blur. */
fun Modifier.pane(skin: Skin, shape: Shape = RoundedCornerShape(Radius.panel)): Modifier =
    if (skin.glass) shadowAround(shape, skin, 8.dp).sheen(shape, skin) else background(skin.tint, shape)

/** A surface floating over the page. Glass really blurs what is behind it, on phones that can. */
fun Modifier.floating(skin: Skin, shape: Shape, blur: Dp = 18.dp, veil: Color = Color.Transparent): Modifier = when {
    !skin.glass -> shadowAround(shape, skin, 14.dp).background(skin.raised, shape)
    !skin.canBlur -> shadowAround(shape, skin, 18.dp).background(skin.solid, shape).sheen(shape, skin)
    else -> shadowAround(shape, skin, 18.dp).blurred(shape, blur, veil, skin.solid).sheen(shape, skin)
}

private const val SHEET_FOG = 0.42f

/** [veil] is what already darkens the page around this surface, so that it is dark under the glass too. */
private fun Modifier.blurred(shape: Shape, blur: Dp, veil: Color, otherwise: Color) = composed {
    val behind = LocalBehind.current ?: return@composed background(otherwise, shape)
    val lens = rememberGraphicsLayer()
    var at by remember { mutableStateOf(Offset.Zero) }
    onGloballyPositioned { at = it.positionInRoot() }.drawBehind {
        val path = Path().apply { addOutline(shape.createOutline(size, layoutDirection, this@drawBehind)) }
        lens.renderEffect = BlurEffect(blur.toPx(), blur.toPx(), TileMode.Clamp)
        lens.record { translate(behind.at.x - at.x, behind.at.y - at.y) { drawLayer(behind.layer) } }
        clipPath(path) { drawLayer(lens) }
        if (veil.alpha > 0f) {
            drawPath(path, veil)
            // A sheet is read, not glanced at, so less of what is behind it comes through.
            drawPath(path, otherwise.copy(alpha = SHEET_FOG))
        }
    }
}

/** Coloured glass: the main action, and whatever is chosen. */
fun Modifier.lit(skin: Skin, shape: Shape = Pill): Modifier = if (!skin.glass) background(skin.blue, shape) else shadowAround(shape, skin, 10.dp).drawWithCache {
    val path = Path().apply { addOutline(shape.createOutline(size, layoutDirection, this@drawWithCache)) }
    val shine = Brush.verticalGradient(listOf(skin.shineTop, Color.Transparent))
    val edge = Brush.linearGradient(listOf(skin.shineEdge, skin.shineFade), Offset.Zero, Offset(size.width * 0.6f, size.height))
    val stroke = Stroke(2.4.dp.toPx())
    onDrawBehind {
        drawPath(path, skin.blue)
        drawPath(path, shine)
        clipPath(path) { drawPath(path, edge, style = stroke) }
    }
}
