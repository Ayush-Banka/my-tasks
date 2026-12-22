package app.tidytasks.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.inset
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.error
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.Dp
import app.tidytasks.ui.theme.Pill
import app.tidytasks.ui.theme.Radius
import app.tidytasks.ui.theme.Size
import app.tidytasks.ui.theme.Space
import app.tidytasks.ui.theme.pane
import app.tidytasks.ui.theme.skin

/**
 * The most a one-line field takes. Android keeps open screens in a small shared space, so a huge paste must not end up
 * in one. Anything a field can really save is far shorter and gets its own explanation.
 */
const val LONGEST_LINE = 1_000

/** A place to type. [label] stays readable after typing starts, and [problem] says under it what to put right. */
@Composable
fun TextBox(
    value: String, onValueChange: (String) -> Unit, label: String, modifier: Modifier = Modifier, big: Boolean = false, problem: String? = null, note: String? = null,
    enabled: Boolean = true, lines: IntRange = 1..1, minHeight: Dp = Size.fieldRow,
    keyboardOptions: KeyboardOptions = KeyboardOptions.Default, keyboardActions: KeyboardActions = KeyboardActions.Default,
) {
    val skin = skin
    val touches = remember { MutableInteractionSource() }
    val focused by touches.collectIsFocusedAsState()
    val style = if (big) MaterialTheme.typography.headlineSmall else MaterialTheme.typography.bodyLarge
    // Starts with the cursor after the text that is already there, ready to add to it.
    var typed by remember { mutableStateOf(TextFieldValue(value, TextRange(value.length))) }
    val shown = if (typed.text == value) typed else TextFieldValue(value, TextRange(typed.selection.end.coerceAtMost(value.length)))
    Column(modifier.fillMaxWidth()) {
        BasicTextField(
            shown, { next -> typed = next; if (next.text != value) onValueChange(next.text) },
            Modifier.fillMaxWidth().semantics { if (problem != null) error(problem) },
            enabled = enabled, textStyle = style.copy(color = skin.ink), keyboardOptions = keyboardOptions, keyboardActions = keyboardActions,
            singleLine = lines.last == 1, minLines = lines.first, maxLines = lines.last, interactionSource = touches, cursorBrush = SolidColor(skin.blue),
        ) { field ->
            Column(
                Modifier.fillMaxWidth().background(skin.well, RoundedCornerShape(Radius.field)).drawBehind {
                    val line = Size.lineWidth.toPx()
                    val color = if (problem != null) skin.red else if (focused) skin.blue else return@drawBehind
                    // Wholly inside the box, because a sheet that scrolls cuts off whatever reaches past it.
                    inset(line / 2) { drawRoundRect(color, cornerRadius = CornerRadius(Radius.field.toPx() - line / 2), style = Stroke(line)) }
                }.heightIn(min = minHeight).padding(horizontal = Space.l, vertical = Space.m),
                verticalArrangement = if (lines.last == 1) Arrangement.Center else Arrangement.Top,
            ) {
                if (value.isNotEmpty()) Text(label, style = MaterialTheme.typography.labelSmall, color = skin.soft)
                Box {
                    if (value.isEmpty()) Text(label, style = style, color = skin.soft)
                    field()
                }
            }
        }
        if (problem != null) ProblemText(problem, Modifier.padding(start = Space.l, end = Space.l, top = Space.xs))
        else if (note != null) Text(note, Modifier.padding(start = Space.l, end = Space.l, top = Space.xs), style = MaterialTheme.typography.bodySmall, color = skin.soft)
    }
}

/** A pill to search with. [label] is what a screen reader calls it, and [hint] shows until something is typed. */
@Composable
fun SearchBox(value: String, onValueChange: (String) -> Unit, label: String, hint: String, modifier: Modifier = Modifier, onSearch: () -> Unit = {}) {
    val skin = skin
    BasicTextField(
        value, { onValueChange(it.take(LONGEST_LINE)) }, modifier.semantics { contentDescription = label },
        textStyle = MaterialTheme.typography.bodyLarge.copy(color = skin.ink), singleLine = true, cursorBrush = SolidColor(skin.blue),
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search), keyboardActions = KeyboardActions(onSearch = { onSearch() }),
    ) { typed ->
        Row(
            Modifier.fillMaxWidth().pane(skin, Pill).heightIn(min = Size.fieldRow).padding(start = Space.l, end = Space.xs),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(TidyIcons.Search, contentDescription = null, Modifier.size(Size.icon), tint = skin.soft)
            Box(Modifier.weight(1f).padding(horizontal = Space.m)) {
                if (value.isEmpty()) Text(hint, style = MaterialTheme.typography.bodyLarge, color = skin.soft, maxLines = 1)
                typed()
            }
            if (value.isNotEmpty()) RoundButton(TidyIcons.Close, "Clear search", { onValueChange("") }, bare = true)
        }
    }
}

/** An explanation shown next to the thing that needs attention. */
@Composable
fun ProblemText(text: String, modifier: Modifier = Modifier, icon: ImageVector? = null) {
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        if (icon != null) Icon(icon, contentDescription = null, Modifier.padding(end = Space.s).size(Size.icon), tint = skin.red)
        Text(text, style = MaterialTheme.typography.bodyMedium, color = skin.red)
    }
}
