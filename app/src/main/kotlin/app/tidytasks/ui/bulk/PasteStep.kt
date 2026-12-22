package app.tidytasks.ui.bulk

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardCapitalization
import app.tidytasks.core.model.Priority
import app.tidytasks.core.rules.normalise
import app.tidytasks.core.store.AppState
import app.tidytasks.core.store.TaskStore
import app.tidytasks.ui.components.ActionPage
import app.tidytasks.ui.components.Choice
import app.tidytasks.ui.components.ChoiceChips
import app.tidytasks.ui.components.DueDateField
import app.tidytasks.ui.components.LONGEST_LINE
import app.tidytasks.ui.components.MainButton
import app.tidytasks.ui.components.MenuField
import app.tidytasks.ui.components.SectionTitle
import app.tidytasks.ui.components.TextAction
import app.tidytasks.ui.components.TextBox
import app.tidytasks.ui.components.TidyIcons
import app.tidytasks.ui.theme.Size
import app.tidytasks.ui.theme.Space

/** The box grows with the list up to here, then scrolls inside. */
private const val PASTE_LINES = 9

@Composable
fun PasteStep(
    form: BulkForm, state: AppState.Ready, store: TaskStore, problem: String?, reading: Boolean,
    onBack: () -> Unit, onRead: () -> Unit, onChange: (BulkForm) -> Unit, onTooLong: () -> Unit,
) {
    ActionPage(
        "Paste a list", onBack, store, problem,
        headerActions = {
            if (form.text.isNotEmpty()) TextAction({ onChange(form.copy(text = "")) }) { Text("Clear") }
        },
        actions = {
            MainButton(onRead, Modifier.fillMaxWidth(), enabled = form.text.isNotBlank() && !reading) { Text("Preview") }
        },
    ) { tail ->
        Column(Modifier.verticalScroll(rememberScrollState()).padding(bottom = Space.l)) {
            TextBox(
                form.text, { if (it.length <= BulkForm.MAX_TEXT) onChange(form.copy(text = it)) else onTooLong() }, "One task per line",
                Modifier.padding(horizontal = Space.l, vertical = Space.s), lines = 4..PASTE_LINES, minHeight = Size.textArea,
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
            )
            SectionTitle("For every task", edge = Space.l)
            Column(Modifier.padding(horizontal = Space.l), verticalArrangement = Arrangement.spacedBy(Space.xs)) {
                DueDateField(form.date, state.now.date, { onChange(form.copy(date = it)) })
                ChoiceChips("Priority", Priority.entries.map { it to it.label }, form.priority, { onChange(form.copy(priority = it)) })
                ProjectField(form, state, onChange)
            }
            tail()
        }
    }
}

@Composable
private fun ProjectField(form: BulkForm, state: AppState.Ready, onChange: (BulkForm) -> Unit) {
    val projects = state.projects.values.sortedBy { normalise(it.name) }
    val newName = form.newProjectName
    MenuField(
        TidyIcons.Folder, "Project", if (newName != null) "New project" else state.projects[form.projectId]?.name ?: "No project", "Which project?",
        listOf(Choice("No project", newName == null && form.projectId == null) { onChange(form.copy(projectId = null, newProjectName = null)) }) +
            projects.map { Choice(it.name, it.id == form.projectId) { onChange(form.copy(projectId = it.id, newProjectName = null)) } },
        set = newName != null || form.projectId != null,
        last = "New project" to { onChange(form.copy(projectId = null, newProjectName = newName.orEmpty())) },
    )
    if (newName != null) {
        TextBox(
            newName, { if (it.length <= LONGEST_LINE) onChange(form.copy(newProjectName = it)) }, "Name of the new project",
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
        )
    }
}
