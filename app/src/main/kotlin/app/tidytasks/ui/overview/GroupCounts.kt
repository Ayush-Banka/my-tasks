package app.tidytasks.ui.overview

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import app.tidytasks.core.rules.Group
import app.tidytasks.core.rules.GroupedTasks
import app.tidytasks.ui.components.TabBar
import app.tidytasks.ui.theme.Radius
import app.tidytasks.ui.theme.Size
import app.tidytasks.ui.theme.Space
import app.tidytasks.ui.theme.lit
import app.tidytasks.ui.theme.skin

/**
 * How many tasks are in each group, and which group is listed: all of them, or the [chosen] one. Every one can be
 * chosen, even with nothing in it, so there is always a way back.
 */
@Composable
internal fun GroupCounts(groups: GroupedTasks, chosen: Group?, onChoose: (Group?) -> Unit) {
    TabBar(Modifier.padding(vertical = Space.xs)) {
        for (group in listOf(null) + Group.entries) {
            CountTab(group, group?.let { groups[it].size } ?: groups.activeCount, group == chosen) { onChoose(group) }
        }
    }
}

@Composable
private fun RowScope.CountTab(group: Group?, count: Int, selected: Boolean, onClick: () -> Unit) {
    val label = group?.label ?: "All"
    val shape = RoundedCornerShape(Radius.panel - Space.xs)
    Column(
        // Longer names get more of the width, so that none of them is cut off on a small phone.
        Modifier.weight(label.length + 3f).then(if (selected) Modifier.lit(skin, shape) else Modifier).clip(shape)
            .selectable(selected, role = Role.Tab, onClick = onClick).heightIn(min = Size.tallRow).padding(vertical = Space.xs),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center,
    ) {
        val number = if (selected) skin.onBlue else if (group == Group.OVERDUE && count > 0) skin.red else skin.ink
        Text("$count", style = MaterialTheme.typography.headlineSmall, color = number, maxLines = 1)
        Text(label, style = MaterialTheme.typography.labelSmall, maxLines = 1, softWrap = false, color = if (selected) skin.onBlue else skin.soft)
    }
}
