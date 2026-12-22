package app.tidytasks.ui.components

import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.semantics.clearAndSetSemantics
import app.tidytasks.ui.theme.Layers

/** What is open over the page, lowest first: a sheet, perhaps a chooser on it, perhaps a question on that. */
class Overlays { internal val open = mutableStateListOf<State<@Composable () -> Unit>>() }

val LocalOverlays = staticCompositionLocalOf<Overlays?> { null }

/** Sheets can be this deep and still each blur everything under them. Any more share the top level. */
private const val LEVELS = 4

/** Shows [content] over the whole app instead of where it is called from, for as long as it is called. */
@Composable
fun Overlay(content: @Composable () -> Unit) {
    val overlays = checkNotNull(LocalOverlays.current) { "Sheets need an OverlayHost above them" }
    val latest = rememberUpdatedState(content)
    DisposableEffect(overlays) {
        overlays.open.add(latest)
        onDispose { overlays.open.remove(latest) }
    }
}

/** Gives [Overlay] a place to appear. While something is open, what is under it cannot be reached, by touch or by a screen reader. */
@Composable
fun OverlayHost(content: @Composable BoxScope.() -> Unit) {
    val overlays = remember { Overlays() }
    CompositionLocalProvider(LocalOverlays provides overlays) { Level(LEVELS - 1, overlays, content) }
}

@Composable
private fun Level(level: Int, overlays: Overlays, page: @Composable BoxScope.() -> Unit) {
    val here = if (level < LEVELS - 1) overlays.open.drop(level).take(1) else overlays.open.drop(level)
    val covered = if (overlays.open.size > level) Modifier.clearAndSetSemantics { }.focusProperties { canFocus = false }.focusGroup() else Modifier
    Layers(Modifier.fillMaxSize(), over = { here.forEach { key(it) { it.value() } } }) {
        Box(Modifier.fillMaxSize().then(covered)) { if (level == 0) page() else Level(level - 1, overlays, page) }
    }
}
