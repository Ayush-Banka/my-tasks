package app.tidytasks.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import app.tidytasks.core.store.TaskStore
import app.tidytasks.ui.theme.Size
import app.tidytasks.ui.theme.Space
import app.tidytasks.ui.theme.largeText
import app.tidytasks.ui.theme.skin

/** A screen that opens on top of another: title, back, and content that stops growing at a readable width. */
@Composable
fun Page(title: String, onBack: () -> Unit, actions: @Composable RowScope.() -> Unit = {}, content: @Composable ColumnScope.() -> Unit) {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        Column(Modifier.widthIn(max = Size.readableWidth).fillMaxSize()) {
            ScreenHeader(title, onBack = onBack, actions = actions)
            content()
        }
    }
}

/**
 * A screen with a decision at the end of it.
 *
 * [actions] stay in thumb reach at the bottom while there is room. On a short screen, with the keyboard
 * open or with large text they come after the content instead: [body] puts `tail` at its very end.
 */
@Composable
fun ActionPage(
    title: String, onBack: () -> Unit, store: TaskStore, problem: String?,
    headerActions: @Composable RowScope.() -> Unit = {},
    actions: @Composable ColumnScope.() -> Unit,
    body: @Composable (tail: @Composable () -> Unit) -> Unit,
) {
    val notice by store.notices.collectAsState()
    BoxWithConstraints(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        val pinned = maxHeight >= Size.shortScreen && !largeText()
        Column(Modifier.widthIn(max = Size.readableWidth).fillMaxSize()) {
            ScreenHeader(title, onBack = onBack, actions = headerActions)
            Box(Modifier.weight(1f).fillMaxWidth()) {
                body { if (!pinned) Actions(Modifier.padding(top = Space.l, bottom = Size.noticeRoom), actions) }
            }
            if (pinned || problem != null) {
                Column(Modifier.fillMaxWidth()) {
                    Box(Modifier.fillMaxWidth().height(Size.divider).background(skin.rule))
                    if (problem != null) {
                        ProblemText(
                            problem,
                            Modifier.padding(start = Space.l, end = Space.l, top = Space.m, bottom = if (pinned) Space.xs else Space.m)
                                .semantics { liveRegion = LiveRegionMode.Polite },
                        )
                    }
                    if (pinned) Actions(Modifier.padding(top = Space.m, bottom = if (notice == null) Space.m else Size.noticeRoom), actions)
                }
            }
        }
    }
}

@Composable
private fun Actions(modifier: Modifier, content: @Composable ColumnScope.() -> Unit) {
    Column(modifier.fillMaxWidth().padding(horizontal = Space.l), verticalArrangement = Arrangement.spacedBy(Space.s), content = content)
}
