package app.tidytasks.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import app.tidytasks.ui.theme.Pill
import app.tidytasks.ui.theme.Radius
import app.tidytasks.ui.theme.Size
import app.tidytasks.ui.theme.Space
import app.tidytasks.ui.theme.largeText
import app.tidytasks.ui.theme.pane
import app.tidytasks.ui.theme.skin

/** Text outside a panel starts where the page does. */
val TextEdge = Space.l

/** Rows that belong together, on one surface. */
@Composable
fun Panel(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    val shape = RoundedCornerShape(Radius.panel)
    Column(modifier.fillMaxWidth().padding(horizontal = Space.l).pane(skin, shape).clip(shape), content = content)
}

@Composable
fun RowDivider(modifier: Modifier = Modifier) {
    Box(modifier.padding(horizontal = Space.l).fillMaxWidth().height(Size.divider).background(skin.rule))
}

/** [edge] is where the text starts: in line with the page, unless what follows has an edge of its own. */
@Composable
fun SectionTitle(text: String, modifier: Modifier = Modifier, edge: Dp = TextEdge) {
    Text(
        text,
        modifier.fillMaxWidth().padding(start = edge, end = edge, top = Space.l, bottom = Space.s).semantics { heading() },
        style = MaterialTheme.typography.titleSmall, color = skin.soft,
    )
}

/** A line or two about the screen, above its content. */
@Composable
fun Intro(text: String, modifier: Modifier = Modifier) {
    Text(
        text, modifier.fillMaxWidth().padding(start = TextEdge, end = TextEdge, top = Space.s, bottom = Space.m),
        style = MaterialTheme.typography.bodyLarge, color = skin.soft,
    )
}

/** A few words that point something out, such as "Different" or "Choose one". */
@Composable
fun Tag(text: String, modifier: Modifier = Modifier) {
    Text(
        text, modifier.background(MaterialTheme.colorScheme.primaryContainer, Pill).padding(horizontal = Space.s, vertical = Space.xs),
        style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onPrimaryContainer,
    )
}

/** Opens another screen. [value] says what is there now, such as how many. */
@Composable
fun NavRow(icon: ImageVector, label: String, value: String?, words: String? = null, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable(role = Role.Button, onClick = onClick).heightIn(min = Size.tallRow).padding(horizontal = Space.l, vertical = Space.m),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.m),
    ) {
        Icon(icon, contentDescription = null, Modifier.size(Size.iconLarge), tint = skin.soft)
        Column(Modifier.weight(1f)) {
            Text(label, style = MaterialTheme.typography.titleMedium)
            if (words != null) Text(words, style = MaterialTheme.typography.bodyMedium, color = skin.soft)
            if (value != null && largeText()) Text(value, style = MaterialTheme.typography.titleSmall, color = skin.soft)
        }
        if (value != null && !largeText()) Text(value, style = MaterialTheme.typography.titleSmall, color = skin.soft, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Icon(TidyIcons.Next, contentDescription = null, Modifier.size(Size.iconSmall), tint = skin.soft)
    }
}

/** Text with what can be done about it on the right, or below once large text needs the width. */
@Composable
fun RowWithButtons(buttons: @Composable RowScope.() -> Unit, content: @Composable ColumnScope.() -> Unit) {
    val details = @Composable { modifier: Modifier ->
        Column(modifier.padding(vertical = Space.m), verticalArrangement = Arrangement.spacedBy(Space.xs), content = content)
    }
    val edges = Modifier.fillMaxWidth().padding(start = Space.l, end = Space.xs)
    if (largeText()) {
        Column(edges) {
            details(Modifier.padding(end = Space.m))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End, verticalAlignment = Alignment.CenterVertically, content = buttons)
        }
    } else {
        Row(edges, verticalAlignment = Alignment.CenterVertically) {
            details(Modifier.weight(1f))
            buttons()
        }
    }
}

/** "a", "a and b", "a, b and c". */
fun inWords(items: List<String>): String =
    if (items.size < 2) items.joinToString() else items.dropLast(1).joinToString() + " and " + items.last()

/** "Today" and "Yesterday" are ordinary words inside a sentence; "Fri 13 Mar" keeps its capital. */
fun inSentence(date: String): String =
    if (listOf("Today", "Tomorrow", "Yesterday").any(date::startsWith)) date.replaceFirstChar(Char::lowercase) else date
