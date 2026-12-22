package app.tidytasks.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import app.tidytasks.ui.theme.BarText
import app.tidytasks.ui.theme.Pill
import app.tidytasks.ui.theme.Radius
import app.tidytasks.ui.theme.Size
import app.tidytasks.ui.theme.Space
import app.tidytasks.ui.theme.TouchTarget
import androidx.compose.ui.unit.IntOffset
import app.tidytasks.ui.theme.largeText
import app.tidytasks.ui.theme.lit
import app.tidytasks.ui.theme.pane
import app.tidytasks.ui.theme.skin

/** A bead: open for what is still to do or not chosen, filled and ticked for what is done or chosen. */
@Composable
fun Bead(on: Boolean, modifier: Modifier = Modifier, late: Boolean = false, size: Dp = Size.bead) {
    val skin = skin
    val color = if (late && !on) skin.red else skin.blue
    Box(
        modifier.size(size).drawBehind {
            if (on) { drawCircle(color); return@drawBehind }
            drawCircle(skin.bead)
            if (skin.glass) drawCircle(Brush.verticalGradient(listOf(color.copy(alpha = 0.02f), color.copy(alpha = 0.2f))))
            val line = Size.lineWidth.toPx()
            drawCircle(color, radius = this.size.minDimension / 2 - line / 2, style = Stroke(line))
        },
        contentAlignment = Alignment.Center,
    ) { if (on) Icon(TidyIcons.Check, contentDescription = null, Modifier.size(size * 0.68f), tint = skin.onBlue) }
}

/** The name of a form field, above it. */
@Composable
fun FieldLabel(text: String, modifier: Modifier = Modifier) {
    Text(text, modifier.padding(top = Space.m, bottom = Space.s), style = MaterialTheme.typography.titleSmall, color = skin.soft)
}

/** One choice out of a few, all visible at once. [options] pairs each value with its words. */
@Composable
fun <T> ChoiceChips(label: String, options: List<Pair<T, String>>, selected: T, onSelect: (T) -> Unit, modifier: Modifier = Modifier) {
    ChipField(label, modifier) {
        for ((value, text) in options) ChoiceChip(text, value == selected) { onSelect(value) }
    }
}

/** A labelled field made of chips, which wrap when they run out of room. */
@Composable
fun ChipField(label: String, modifier: Modifier = Modifier, chips: @Composable () -> Unit) {
    Column(modifier.fillMaxWidth()) {
        FieldLabel(label)
        Chips { chips() }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun Chips(modifier: Modifier = Modifier, chips: @Composable () -> Unit) {
    FlowRow(
        modifier.fillMaxWidth().selectableGroup(),
        horizontalArrangement = Arrangement.spacedBy(Space.s), verticalArrangement = Arrangement.spacedBy(Space.xs),
    ) { chips() }
}

@Composable
fun ChoiceChip(text: String, selected: Boolean, enabled: Boolean = true, onClick: () -> Unit) {
    // The touch area is taller than what is drawn, so that chips can sit close together and still be easy to hit.
    Box(Modifier.heightIn(min = TouchTarget), contentAlignment = Alignment.Center) {
        Box(
            Modifier.alpha(if (enabled) 1f else 0.45f).then(if (selected) Modifier.lit(skin) else Modifier.background(skin.well, Pill)).clip(Pill)
                .selectable(selected, enabled, Role.RadioButton, onClick = onClick).heightIn(min = Size.chip).padding(horizontal = Space.l, vertical = Space.s),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text, style = MaterialTheme.typography.labelMedium.merge(fontSize = MaterialTheme.typography.titleSmall.fontSize),
                color = if (selected) skin.onBlue else skin.ink, maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/** A few choices in one row, for a setting that always has exactly one of them. They stack once large text needs the width. */
@Composable
fun <T> Segments(options: List<Pair<T, String>>, selected: T, onSelect: (T) -> Unit, modifier: Modifier = Modifier, icon: (T) -> ImageVector? = { null }) {
    val shape = RoundedCornerShape(Radius.panel)
    val choice = @Composable { value: T, text: String, choiceModifier: Modifier ->
        val on = value == selected
        val color = if (on) skin.onBlue else skin.ink
        Row(
            choiceModifier.then(if (on) Modifier.lit(skin) else Modifier).clip(Pill)
                .selectable(on, role = Role.RadioButton) { onSelect(value) }.heightIn(min = TouchTarget).padding(horizontal = Space.s),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.s, Alignment.CenterHorizontally),
        ) {
            icon(value)?.let { Icon(it, contentDescription = null, Modifier.size(Size.iconSmall), tint = color) }
            Text(text, style = MaterialTheme.typography.titleSmall, color = color, textAlign = TextAlign.Center)
        }
    }
    if (largeText()) {
        Column(modifier.fillMaxWidth().pane(skin, shape).selectableGroup().padding(Space.xs)) { options.forEach { choice(it.first, it.second, Modifier.fillMaxWidth()) } }
    } else {
        Row(modifier.fillMaxWidth().pane(skin, shape).selectableGroup().padding(Space.xs)) { options.forEach { choice(it.first, it.second, Modifier.weight(1f)) } }
    }
}

/** On or off. The bead slides across when it changes. */
@Composable
fun SwitchRow(icon: ImageVector, name: String, on: Boolean, onChange: (Boolean) -> Unit, modifier: Modifier = Modifier, words: String? = null) {
    val skin = skin
    val along by animateFloatAsState(if (on) 1f else 0f)
    Row(
        modifier.fillMaxWidth().toggleable(on, role = Role.Switch, onValueChange = onChange).heightIn(min = Size.tallRow).padding(vertical = Space.s),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.m),
    ) {
        Icon(icon, contentDescription = null, Modifier.size(Size.iconLarge), tint = skin.soft)
        Column(Modifier.weight(1f)) {
            Text(name, style = MaterialTheme.typography.bodyLarge)
            if (words != null) Text(words, style = MaterialTheme.typography.bodyMedium, color = skin.soft)
        }
        Box(
            Modifier.size(Size.switchWidth, Size.switchHeight).then(if (on) Modifier.lit(skin) else Modifier.background(skin.well, Pill).clip(Pill)),
            contentAlignment = Alignment.CenterStart,
        ) {
            val inset = (Size.switchHeight - Size.switchBead) / 2
            Box(
                Modifier.offset { IntOffset((inset + (Size.switchWidth - Size.switchBead - inset * 2) * along).roundToPx(), 0) }.size(Size.switchBead)
                    .background(if (on) skin.onBlue else skin.soft, Pill),
            )
        }
    }
}

/** A detail of a task or a setting: what it is, what it is set to, and a tap to change it. */
@Composable
fun FieldRow(icon: ImageVector, name: String, value: String, onClick: () -> Unit, modifier: Modifier = Modifier, set: Boolean = true, enabled: Boolean = true) {
    Row(
        modifier.fillMaxWidth().alpha(if (enabled) 1f else 0.45f).clip(RoundedCornerShape(Radius.small))
            .clickable(enabled, role = Role.Button, onClick = onClick).semantics { contentDescription = "$name: $value" }
            .heightIn(min = Size.fieldRow).padding(vertical = Space.s),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.m),
    ) {
        Icon(icon, contentDescription = null, Modifier.size(Size.iconLarge), tint = skin.soft)
        val words = @Composable { valueModifier: Modifier ->
            Text(
                value, valueModifier, style = MaterialTheme.typography.titleMedium.merge(fontSize = MaterialTheme.typography.bodyLarge.fontSize),
                color = if (set) skin.blue else skin.soft, maxLines = if (largeText()) 3 else 1, overflow = TextOverflow.Ellipsis,
                textAlign = if (largeText()) TextAlign.Start else TextAlign.End,
            )
        }
        if (largeText()) {
            Column(Modifier.weight(1f)) { Text(name, style = MaterialTheme.typography.bodyLarge); words(Modifier) }
        } else {
            Text(name, style = MaterialTheme.typography.bodyLarge, maxLines = 1)
            words(Modifier.weight(1f))
        }
        Icon(TidyIcons.Next, contentDescription = null, Modifier.size(Size.iconSmall), tint = skin.soft)
    }
}

/** One option of several. Put the options in a column with `selectableGroup`. */
@Composable
fun ChoiceRow(
    label: String, selected: Boolean, onSelect: () -> Unit, modifier: Modifier = Modifier,
    supporting: String? = null, enabled: Boolean = true, supportingLines: Int = Int.MAX_VALUE, end: @Composable RowScope.() -> Unit = {},
) {
    val shape = RoundedCornerShape(Radius.panel)
    Row(
        modifier.fillMaxWidth().then(if (selected) Modifier.pane(skin, shape) else Modifier).clip(shape)
            .selectable(selected, enabled = enabled, role = Role.RadioButton, onClick = onSelect)
            .heightIn(min = Size.fieldRow).padding(horizontal = Space.m, vertical = Space.m),
        verticalAlignment = if (supporting == null) Alignment.CenterVertically else Alignment.Top,
        horizontalArrangement = Arrangement.spacedBy(Space.m),
    ) {
        Bead(selected)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(Space.xs)) {
            Text(label, style = MaterialTheme.typography.titleMedium)
            if (supporting != null) {
                Text(
                    supporting, style = MaterialTheme.typography.bodyMedium, color = skin.soft,
                    maxLines = supportingLines, overflow = TextOverflow.Ellipsis,
                )
            }
        }
        end()
    }
}

/** An option in a [ChoicesSheet]. [detail] says a little more, such as how many tasks it has. */
class Choice(val text: String, val selected: Boolean, val detail: String? = null, val onPick: () -> Unit)

/** One choice out of many. Picking one closes the sheet. [last] is an option that leads somewhere else, such as making a new project. */
@Composable
fun ChoicesSheet(title: String, choices: List<Choice>, onDismiss: () -> Unit, last: Pair<String, () -> Unit>? = null) {
    Sheet(title, onDismiss) {
        Column(Modifier.selectableGroup().padding(bottom = Space.xs)) {
            for (choice in choices) {
                val below = largeText()
                ChoiceRow(choice.text, choice.selected, { choice.onPick(); onDismiss() }, supporting = choice.detail.takeIf { below }) {
                    if (choice.detail != null && !below) Text(choice.detail, style = MaterialTheme.typography.bodyMedium, color = skin.soft)
                }
            }
        }
        if (last != null) AddRow(last.first) { onDismiss(); last.second() }
    }
}

/** Makes something new at the end of a list. */
@Composable
fun AddRow(text: String, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Row(
        modifier.fillMaxWidth().clip(RoundedCornerShape(Radius.panel)).clickable(role = Role.Button, onClick = onClick)
            .heightIn(min = Size.tallRow).padding(horizontal = Space.m),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.m),
    ) {
        Icon(TidyIcons.Add, contentDescription = null, Modifier.size(Size.iconLarge), tint = skin.blue)
        Text(text, style = MaterialTheme.typography.labelLarge, color = skin.blue)
    }
}

/** One choice out of many, such as a project, in a sheet of its own. */
@Composable
fun MenuField(
    icon: ImageVector, label: String, value: String, title: String, choices: List<Choice>, modifier: Modifier = Modifier,
    set: Boolean = true, last: Pair<String, () -> Unit>? = null,
) {
    var open by rememberSaveable { mutableStateOf(false) }
    FieldRow(icon, label, value, { open = true }, modifier, set)
    if (open) ChoicesSheet(title, choices, { open = false }, last)
}

/** Numbers side by side in a bar, one of them chosen. Their text stops growing so that all of them stay in view. */
@Composable
fun TabBar(modifier: Modifier = Modifier, tabs: @Composable RowScope.() -> Unit) {
    BarText(1.15f) {
        Row(modifier.fillMaxWidth().pane(skin, RoundedCornerShape(Radius.panel)).selectableGroup().padding(Space.xs), content = tabs)
    }
}

/** Something to do from a sheet of actions. [danger] colours one that deletes. */
@Composable
fun ActionRow(icon: ImageVector, text: String, modifier: Modifier = Modifier, danger: Boolean = false, enabled: Boolean = true, onClick: () -> Unit) {
    val color = if (danger) skin.red else skin.ink
    Row(
        modifier.fillMaxWidth().alpha(if (enabled) 1f else 0.45f).clip(RoundedCornerShape(Radius.small)).clickable(enabled, role = Role.Button, onClick = onClick)
            .heightIn(min = Size.tallRow),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.m),
    ) {
        Icon(icon, contentDescription = null, Modifier.size(Size.iconLarge), tint = color)
        Text(text, style = MaterialTheme.typography.titleMedium, color = color)
    }
}
