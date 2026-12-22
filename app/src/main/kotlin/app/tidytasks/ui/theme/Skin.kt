package app.tidytasks.ui.theme

import androidx.compose.foundation.IndicationNodeFactory
import androidx.compose.foundation.interaction.FocusInteraction
import androidx.compose.foundation.interaction.HoverInteraction
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.ContentDrawScope
import androidx.compose.ui.node.DelegatableNode
import androidx.compose.ui.node.DrawModifierNode
import androidx.compose.ui.node.invalidateDraw
import kotlinx.coroutines.launch

/**
 * The colours the parts are drawn with, for one mode and one style. Glass and Normal share every size and every word;
 * only what a surface is made of differs. [canBlur] is false on phones too old to blur, which get a more solid glass.
 */
class Skin(val dark: Boolean, val glass: Boolean, val canBlur: Boolean = true) {
    val page = if (dark) Color(0xFF10131F) else Color.White
    val raised = if (dark) Color(0xFF1C2134) else Color.White
    val tint = if (dark) Color(0x1AA3B3FF) else Color(0x122B3FD0)
    val ink = if (dark) Color(0xFFF2F4FC) else Color(0xFF131A33)
    val soft = if (dark) Color(0xFFB4BCDA) else Color(0xFF4A5473)
    val blue = if (dark) Color(0xFFA3B3FF) else Color(0xFF2B3FD0)
    val onBlue = if (dark) Color(0xFF0D1230) else Color.White
    val red = if (dark) Color(0xFFFFA596) else Color(0xFFB92B17)
    val line = when {
        glass -> if (dark) Color(0x52C3CDFF) else Color(0x4D3A4FB8)
        else -> if (dark) Color(0xFF39415F) else Color(0xFFD3D9EE)
    }
    val well = when {
        glass -> if (dark) Color(0x1FFFFFFF) else Color(0x8CFFFFFF)
        else -> if (dark) Color(0x26A3B3FF) else Color(0x1A2B3FD0)
    }
    val rule = if (dark) Color(0x24FFFFFF) else Color(0x1F2B3FD0)
    val veil = if (dark) Color(0x7305081C) else Color(0x3D26367A)

    val fillTop = if (dark) Color(0x2EFFFFFF) else Color(0xB8FFFFFF)
    val fillLow = if (dark) Color(0x14FFFFFF) else Color(0x73FFFFFF)
    val edgeTop = if (dark) Color(0x73FFFFFF) else Color.White
    val edgeLow = if (dark) Color(0x1AFFFFFF) else Color(0x66FFFFFF)
    val shade = if (dark) Color(0x80000414) else Color(0x33253A8C)

    /** What floating glass is made of where the phone cannot blur, so that what is behind never mixes with the words. */
    val solid = if (dark) Color(0xF21C2450) else Color(0xF2EDF2FF)

    /** The colour of an empty bead, and the light that runs down it. */
    val bead = when {
        !glass -> page
        dark -> Color(0xFF1A2458)
        else -> Color.White
    }
    val shineTop = Color.White.copy(alpha = if (dark) 0.35f else 0.22f)
    val shineEdge = Color.White.copy(alpha = 0.75f)
    val shineFade = Color.White.copy(alpha = 0.08f)

    val sky = if (dark) listOf(Color(0xFF080D26), Color(0xFF101848), Color(0xFF0B1130)) else listOf(Color(0xFFBFD3FF), Color(0xFFDDE8FF), Color(0xFFE9F0FF))
    val glows = if (dark) listOf(
        Glow(Color(0xB33C52E0), 0.05f, 0.24f, 0.85f), Glow(Color(0x8F1F8FA8), 1.05f, 0.62f, 0.8f), Glow(Color(0x80604BC9), 0.2f, 1f, 0.75f),
    ) else listOf(
        Glow(Color(0xFFFFE7C2), 1f, 0.1f, 0.75f), Glow(Color(0xCC9DBBFF), 0f, 0.5f, 0.8f),
        Glow(Color(0xB3B5EBEE), 1f, 0.78f, 0.75f), Glow(Color(0x99FFD5C4), 0.15f, 1.02f, 0.6f),
    )
}

/** A soft light in the sky: where its middle is, as a share of the page, and how far it reaches, as a share of the width. */
class Glow(val color: Color, val x: Float, val y: Float, val reach: Float)

val LocalSkin = staticCompositionLocalOf { Skin(dark = false, glass = false) }

/** Whether this phone can blur what is behind glass. */
val LocalCanBlur = staticCompositionLocalOf { true }

val skin: Skin
    @Composable @ReadOnlyComposable get() = LocalSkin.current

/** How anything answers a finger: it darkens a little, at once and all over. */
class PressShade(private val ink: Color) : IndicationNodeFactory {
    override fun create(interactionSource: InteractionSource): DelegatableNode = Node(interactionSource, ink)
    override fun equals(other: Any?) = other is PressShade && other.ink == ink
    override fun hashCode() = ink.hashCode()

    private class Node(private val source: InteractionSource, private val ink: Color) : Modifier.Node(), DrawModifierNode {
        private var pressed = 0
        private var focused = 0
        private var hovered = 0

        override fun onAttach() {
            coroutineScope.launch {
                source.interactions.collect { interaction ->
                    when (interaction) {
                        is PressInteraction.Press -> pressed++
                        is PressInteraction.Release, is PressInteraction.Cancel -> pressed--
                        is FocusInteraction.Focus -> focused++
                        is FocusInteraction.Unfocus -> focused--
                        is HoverInteraction.Enter -> hovered++
                        is HoverInteraction.Exit -> hovered--
                    }
                    invalidateDraw()
                }
            }
        }

        override fun ContentDrawScope.draw() {
            drawContent()
            val shade = if (pressed > 0) 0.10f else if (focused > 0) 0.14f else if (hovered > 0) 0.05f else return
            drawRect(ink.copy(alpha = shade))
        }
    }
}
