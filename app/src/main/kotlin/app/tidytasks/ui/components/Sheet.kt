package app.tidytasks.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.EaseIn
import androidx.compose.animation.core.EaseOutCubic
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.dialog
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import app.tidytasks.ui.LocalBackHandler
import app.tidytasks.ui.theme.Pill
import app.tidytasks.ui.theme.Radius
import app.tidytasks.ui.theme.Size
import app.tidytasks.ui.theme.Space
import app.tidytasks.ui.theme.TouchTarget
import app.tidytasks.ui.theme.floating
import app.tidytasks.ui.theme.largeText
import app.tidytasks.ui.theme.skin
import kotlinx.coroutines.launch

/** How far down, as a share of its height, a sheet must be pulled before it closes. */
private const val FAR_ENOUGH = 0.25f

/**
 * A sheet that rises from the bottom, over everything. The content scrolls and [footer], which holds the main button, stays in
 * reach above the keyboard. Back, a tap outside and a pull down all close it, if [mayClose] agrees. Setting [closing] closes it
 * from the page. Either way [onDismiss] is called once it is out of sight.
 */
@Composable
fun Sheet(
    title: String, onDismiss: () -> Unit, action: @Composable () -> Unit = {}, question: Boolean = false, mayClose: () -> Boolean = { true },
    closing: Boolean = false, footer: (@Composable ColumnScope.() -> Unit)? = null, content: @Composable ColumnScope.() -> Unit,
) = Overlay {
    val skin = skin
    val scope = rememberCoroutineScope()
    val focus = LocalFocusManager.current
    // 0 is open and 1 is all the way down.
    val down = remember { Animatable(1f) }
    var height by remember { mutableFloatStateOf(1f) }
    var leaving by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { down.animateTo(0f, tween(280, easing = EaseOutCubic)) }
    fun stay() { scope.launch { down.animateTo(0f, tween(160, easing = EaseOutCubic)) } }
    fun close() {
        if (leaving) return
        leaving = true
        focus.clearFocus()
        scope.launch { down.animateTo(1f, tween(170, easing = EaseIn)); onDismiss() }
    }
    fun leave() { if (mayClose()) close() else stay() }
    LaunchedEffect(closing) { if (closing) close() }
    LocalBackHandler.current(true) { leave() }

    Box(Modifier.fillMaxSize()) {
        Box(
            Modifier.fillMaxSize().drawBehind { drawRect(skin.veil, alpha = 1f - down.value) }
                .clickable(interactionSource = null, indication = null) { leave() }.semantics { contentDescription = "Close sheet" },
        )
        BoxWithConstraints(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing).padding(Space.s), contentAlignment = Alignment.BottomCenter) {
            // On its side with the keyboard up, a phone has no room for a pinned button, so it scrolls with the fields.
            val pinned = maxHeight >= Size.shortScreen * 0.6f
            val shape = MaterialTheme.shapes.extraLarge
            Column(
                Modifier.widthIn(max = Size.readableWidth).fillMaxWidth()
                    .graphicsLayer { height = size.height; translationY = down.value * (size.height + Space.xl.toPx()) }
                    .floating(skin, shape, Radius.panel, skin.veil).clip(shape)
                    .pointerInput(Unit) { detectTapGestures { } }
                    .semantics { paneTitle = title; if (question) dialog() }
                    .padding(start = Space.l + Space.xs, end = Space.l + Space.xs, top = Space.m, bottom = Space.l),
            ) {
                Column(
                    Modifier.fillMaxWidth().draggable(
                        rememberDraggableState { by -> scope.launch { down.snapTo((down.value + by / height).coerceIn(0f, 1f)) } },
                        Orientation.Vertical,
                        onDragStopped = { speed -> if (down.value > FAR_ENOUGH || speed > height * 2) leave() else stay() },
                    ),
                ) {
                    Box(Modifier.align(Alignment.CenterHorizontally).size(Size.grabWidth, Size.grabHeight).clip(Pill).background(skin.soft.copy(alpha = 0.5f)))
                    SheetTitle(title, action)
                }
                Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState())) {
                    content()
                    if (!pinned && footer != null) Footer(footer)
                }
                if (pinned && footer != null) Footer(footer)
            }
        }
    }
}

@Composable
private fun Footer(content: @Composable ColumnScope.() -> Unit) {
    Column(Modifier.fillMaxWidth().padding(top = Space.m), verticalArrangement = Arrangement.spacedBy(Space.s), content = content)
}

/** The sheet's name, with an optional action that moves below it when both do not fit on one line. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SheetTitle(title: String, action: @Composable () -> Unit) {
    FlowRow(
        Modifier.fillMaxWidth().padding(top = Space.xs, bottom = Space.xs),
        horizontalArrangement = Arrangement.SpaceBetween, itemVerticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            title, Modifier.heightIn(min = TouchTarget).wrapContentHeight(Alignment.CenterVertically).semantics { heading() },
            style = MaterialTheme.typography.titleLarge,
        )
        action()
    }
}

/** Two buttons side by side, or one above the other once large text needs the width. The first is the quieter one. */
@Composable
fun TwoButtons(quiet: @Composable (Modifier) -> Unit, main: @Composable (Modifier) -> Unit) {
    if (largeText()) {
        Column(verticalArrangement = Arrangement.spacedBy(Space.s)) { main(Modifier.fillMaxWidth()); quiet(Modifier.fillMaxWidth()) }
    } else {
        Row(horizontalArrangement = Arrangement.spacedBy(Space.m)) { quiet(Modifier.weight(1f)); main(Modifier.weight(1f)) }
    }
}

/** Asks before something that cannot be undone. The button repeats the action instead of saying "OK". */
@Composable
fun ConfirmDialog(
    title: String, body: String, confirmLabel: String, onConfirm: () -> Unit, onDismiss: () -> Unit,
    dismissLabel: String = "Cancel", destructive: Boolean = true,
) = Sheet(
    title, onDismiss, question = true,
    footer = {
        TwoButtons(
            quiet = { SecondaryButton(onDismiss, it) { Text(dismissLabel) } },
            main = {
                if (destructive) SecondaryButton(onConfirm, it, danger = true) { Text(confirmLabel) }
                else MainButton(onConfirm, it) { Text(confirmLabel) }
            },
        )
    },
) { Text(body, style = MaterialTheme.typography.bodyLarge) }
