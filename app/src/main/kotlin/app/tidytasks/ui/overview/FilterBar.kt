package app.tidytasks.ui.overview

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import app.tidytasks.core.model.Priority
import app.tidytasks.core.model.Project
import app.tidytasks.core.rules.Filters
import app.tidytasks.core.rules.ProjectFilter
import app.tidytasks.core.rules.StatusFilter
import app.tidytasks.core.store.AppState
import app.tidytasks.ui.components.Chips
import app.tidytasks.ui.components.RoundButton
import app.tidytasks.ui.components.SearchBox
import app.tidytasks.ui.components.TextAction
import app.tidytasks.ui.components.TidyIcons
import app.tidytasks.ui.components.count
import app.tidytasks.ui.theme.Pill
import app.tidytasks.ui.theme.Size
import app.tidytasks.ui.theme.Space
import app.tidytasks.ui.theme.TouchTarget
import app.tidytasks.ui.theme.skin
import kotlinx.coroutines.isActive

/** Search, the filters that are on, and how much of the list they leave. */
@Composable
internal fun FilterBar(filters: Filters, state: AppState.Ready, results: OverviewResults, onChange: (Filters) -> Unit, onChoose: () -> Unit) {
    val focus = LocalFocusManager.current
    Column(Modifier.padding(bottom = Space.xs)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.s)) {
            SearchBox(
                filters.query, { onChange(filters.copy(query = it)) }, "Search tasks", "Search tasks", Modifier.weight(1f), onSearch = { focus.clearFocus() },
            )
            val on = filters.sheetCount
            RoundButton(TidyIcons.Filter, if (on == 0) "Filter" else "Filter, ${count(on, "filter")} on", onChoose)
        }
        if (filters.isActive) {
            ActiveFilters(filters, state.projects, onChange)
            Row(Modifier.heightIn(min = TouchTarget), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "Showing ${results.shown} of ${count(results.total, "task")}",
                    Modifier.weight(1f).padding(start = Space.xs).semantics { liveRegion = LiveRegionMode.Polite }, style = MaterialTheme.typography.titleSmall,
                )
                // With nothing to show, the same button is in the middle of the empty list instead.
                if (results.shown > 0) TextAction({ onChange(Filters()) }) { Text("Clear all") }
            }
        }
    }
}

@Composable
private fun ActiveFilters(filters: Filters, projects: Map<String, Project>, onChange: (Filters) -> Unit) {
    if (filters.sheetCount == 0) return
    Chips(Modifier.padding(top = Space.s)) {
        filters.project?.let { FilterChip(projectLabel(it, projects)) { onChange(filters.copy(project = null)) } }
        filters.priority?.let { FilterChip(priorityLabel(it)) { onChange(filters.copy(priority = null)) } }
        filters.date?.let { FilterChip(it.label) { onChange(filters.copy(date = null)) } }
        if (filters.status != StatusFilter.ACTIVE) FilterChip(filters.status.label) { onChange(filters.copy(status = StatusFilter.ACTIVE)) }
    }
}

@Composable
private fun FilterChip(label: String, onRemove: () -> Unit) {
    Box(Modifier.heightIn(min = TouchTarget), contentAlignment = Alignment.Center) {
        Row(
            Modifier.background(skin.well, Pill).clip(Pill).clickable(role = Role.Button, onClick = onRemove)
                .semantics { contentDescription = "Remove filter: $label" }.heightIn(min = Size.chip).padding(horizontal = Space.l),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.s),
        ) {
            Text(label, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Icon(TidyIcons.Close, contentDescription = null, Modifier.size(Size.iconSmall), tint = skin.soft)
        }
    }
}

internal fun projectLabel(filter: ProjectFilter, projects: Map<String, Project>): String = when (filter) {
    ProjectFilter.None -> "No project"
    is ProjectFilter.Is -> projects[filter.id]?.name.orEmpty()
}

internal fun priorityLabel(priority: Priority): String = if (priority == Priority.NONE) "No priority" else "${priority.label} priority"
