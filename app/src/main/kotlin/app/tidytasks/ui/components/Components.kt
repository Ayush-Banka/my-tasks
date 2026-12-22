package app.tidytasks.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.tidytasks.ui.theme.BarText
import app.tidytasks.ui.theme.Size
import app.tidytasks.ui.theme.Space
import app.tidytasks.ui.theme.largeText
import app.tidytasks.ui.theme.skin

/** The smallest a title gets before it needs a second line. */
private const val SMALLEST_TITLE = 0.68f

/**
 * Title and actions, with [edge] unless the page has its side edges already. A title that is too long for one line gets a
 * little smaller first, and only then takes up to [lines] of them.
 */
@Composable
fun ScreenHeader(
    title: String, modifier: Modifier = Modifier, onBack: (() -> Unit)? = null, edge: Boolean = true, lines: Int = 2, actions: @Composable RowScope.() -> Unit = {},
) {
    val side = if (edge) Space.l else 0.dp
    Row(
        modifier.fillMaxWidth().padding(start = side, end = side, top = Space.s, bottom = Space.xs).heightIn(min = Size.fieldRow),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.s),
    ) {
        if (onBack != null) RoundButton(TidyIcons.Back, "Back", onBack)
        BarText(1.3f) {
            val style = MaterialTheme.typography.headlineMedium
            Text(
                title, Modifier.weight(1f).padding(start = if (onBack != null) Space.xs else 0.dp).semantics { heading() }, style = style, color = skin.ink,
                autoSize = TextAutoSize.StepBased(style.fontSize * SMALLEST_TITLE, style.fontSize), maxLines = if (largeText()) 2 else lines,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.xs), content = actions)
    }
}

/** What to show when a list has nothing in it: what that means, and what to do next. */
@Composable
fun EmptyState(title: String, body: String, modifier: Modifier = Modifier, actionLabel: String? = null, onAction: () -> Unit = {}) {
    Column(
        modifier.fillMaxWidth().padding(horizontal = Space.xl, vertical = Space.xxl),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(Space.s),
    ) {
        Text(title, style = MaterialTheme.typography.titleLarge, textAlign = TextAlign.Center)
        Text(body, Modifier.widthIn(max = Size.shortScreen * 0.72f), style = MaterialTheme.typography.bodyLarge, color = skin.soft, textAlign = TextAlign.Center)
        if (actionLabel != null) MainButton(onAction, Modifier.padding(top = Space.m)) { Text(actionLabel, Modifier.padding(horizontal = Space.s)) }
    }
}

@Composable
fun MessageScreen(title: String, body: String, actionLabel: String? = null, onAction: () -> Unit = {}) {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { EmptyState(title, body, actionLabel = actionLabel, onAction = onAction) }
}
