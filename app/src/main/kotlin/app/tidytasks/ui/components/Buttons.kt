package app.tidytasks.ui.components

import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.clickable
import androidx.compose.foundation.indication
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import app.tidytasks.ui.theme.Pill
import app.tidytasks.ui.theme.Size
import app.tidytasks.ui.theme.Space
import app.tidytasks.ui.theme.TouchTarget
import app.tidytasks.ui.theme.lit
import app.tidytasks.ui.theme.pane
import app.tidytasks.ui.theme.skin

private const val OFF = 0.45f

/** The one main action of a page or sheet. */
@Composable
fun MainButton(onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true, content: @Composable RowScope.() -> Unit) =
    Pressable(onClick, modifier.alpha(if (enabled) 1f else OFF).lit(skin), enabled, skin.onBlue, content = content)

/** The other choice next to the main button. [danger] colours it for something that deletes. */
@Composable
fun SecondaryButton(
    onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true, danger: Boolean = false, content: @Composable RowScope.() -> Unit,
) = Pressable(onClick, modifier.alpha(if (enabled) 1f else OFF).pane(skin, Pill), enabled, if (danger) skin.red else skin.ink, content = content)

@Composable
private fun Pressable(onClick: () -> Unit, modifier: Modifier, enabled: Boolean, color: Color, content: @Composable RowScope.() -> Unit) {
    Row(
        modifier.clip(Pill).clickable(enabled, role = Role.Button, onClick = onClick).heightIn(min = Size.button).padding(horizontal = Space.l, vertical = Space.s),
        horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically,
    ) { Coloured(color) { content() } }
}

/** An action made of words alone, for what is asked for less often. */
@Composable
fun TextAction(
    onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true, color: Color = skin.blue,
    padding: PaddingValues = PaddingValues(horizontal = Space.m), content: @Composable RowScope.() -> Unit,
) {
    Row(
        modifier.alpha(if (enabled) 1f else OFF).clip(Pill).clickable(enabled, role = Role.Button, onClick = onClick)
            .heightIn(min = TouchTarget).padding(padding),
        horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically,
    ) { Coloured(color) { content() } }
}

@Composable
private fun Coloured(color: Color, content: @Composable () -> Unit) {
    CompositionLocalProvider(
        LocalContentColor provides color,
        LocalTextStyle provides MaterialTheme.typography.labelLarge.copy(textAlign = TextAlign.Center),
        content = content,
    )
}

/** A round button with a picture and no words. [description] is what a screen reader says. */
@Composable
fun RoundButton(icon: ImageVector, description: String, onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true, bare: Boolean = false) {
    val touches = remember { MutableInteractionSource() }
    Box(
        modifier.defaultMinSize(TouchTarget, TouchTarget).alpha(if (enabled) 1f else OFF)
            .clickable(touches, indication = null, enabled = enabled, role = Role.Button, onClick = onClick)
            .semantics { contentDescription = description },
        contentAlignment = Alignment.Center,
    ) {
        Box(
            Modifier.size(Size.roundButton).then(if (bare) Modifier else Modifier.pane(skin, Pill)).clip(Pill).indication(touches, LocalIndication.current),
            contentAlignment = Alignment.Center,
        ) { Icon(icon, contentDescription = null, Modifier.size(if (bare) Size.icon else Size.iconLarge), tint = if (bare) skin.soft else skin.ink) }
    }
}
