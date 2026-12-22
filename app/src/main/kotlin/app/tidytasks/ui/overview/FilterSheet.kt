package app.tidytasks.ui.overview

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import app.tidytasks.core.model.Priority
import app.tidytasks.core.rules.DateFilter
import app.tidytasks.core.rules.Filters
import app.tidytasks.core.rules.ProjectFilter
import app.tidytasks.core.rules.StatusFilter
import app.tidytasks.core.store.AppState
import app.tidytasks.ui.components.Choice
import app.tidytasks.ui.components.ChoiceChips
import app.tidytasks.ui.components.MainButton
import app.tidytasks.ui.components.MenuField
import app.tidytasks.ui.components.Sheet
import app.tidytasks.ui.components.TextAction
import app.tidytasks.ui.components.TidyIcons
import app.tidytasks.ui.components.count
import app.tidytasks.ui.theme.Space
import kotlinx.coroutines.isActive

/** Every choice applies at once, and the button says how many tasks are left before the sheet is closed. */
@Composable
internal fun FilterSheet(filters: Filters, state: AppState.Ready, shown: Int, onChange: (Filters) -> Unit, onClose: () -> Unit) {
    Sheet(
        "Filter", onClose,
        action = { if (filters.isActive) TextAction({ onChange(Filters()) }) { Text("Clear all") } },
        footer = { MainButton(onClose, Modifier.fillMaxWidth()) { Text("Show ${count(shown, "task")}") } },
    ) {
        ChoiceChips("Date", listOf(null to "Any") + DateFilter.entries.map { it to it.label }, filters.date, { onChange(filters.copy(date = it)) })
        ChoiceChips(
            "Priority", listOf(null to "Any") + Priority.entries.reversed().map { it to it.label }, filters.priority, { onChange(filters.copy(priority = it)) },
        )
        ProjectChoice(filters, state, onChange)
        ChoiceChips("Show", StatusFilter.entries.map { it to it.label }, filters.status, { onChange(filters.copy(status = it)) })
    }
}

@Composable
private fun ProjectChoice(filters: Filters, state: AppState.Ready, onChange: (Filters) -> Unit) {
    val byName = state.projects.values.sortedBy { it.name.lowercase() }
    val choices: List<ProjectFilter?> = listOf(null, ProjectFilter.None) + byName.map { ProjectFilter.Is(it.id) }
    fun words(choice: ProjectFilter?) = if (choice == null) "Any project" else projectLabel(choice, state.projects)
    MenuField(
        TidyIcons.Folder, "Project", words(filters.project), "Which project?",
        choices.map { choice -> Choice(words(choice), choice == filters.project) { onChange(filters.copy(project = choice)) } },
        Modifier.padding(top = Space.s), set = filters.project != null,
    )
}
