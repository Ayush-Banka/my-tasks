package app.tidytasks.ui.duplicates

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import app.tidytasks.core.duplicates.FieldChoice
import app.tidytasks.core.duplicates.MergeField
import app.tidytasks.core.duplicates.MergePlan
import app.tidytasks.core.model.Task
import app.tidytasks.core.store.AppState
import app.tidytasks.core.store.TaskStore
import app.tidytasks.ui.components.ActionPage
import app.tidytasks.ui.components.ChoiceRow
import app.tidytasks.ui.components.MainButton
import app.tidytasks.ui.components.Panel
import app.tidytasks.ui.components.RowDivider
import app.tidytasks.ui.components.Saving
import app.tidytasks.ui.components.SectionTitle
import app.tidytasks.ui.components.Tag
import app.tidytasks.ui.components.formatInstant
import app.tidytasks.ui.components.inSentence
import app.tidytasks.ui.components.inWords
import app.tidytasks.ui.theme.Space
import app.tidytasks.ui.theme.skin

/** The merged task, field by field, with every conflict left for the person to decide. */
@Composable
fun MergeStep(
    tasks: List<Task>, choices: MergeChoices, state: AppState.Ready, store: TaskStore, saving: Saving,
    onChoose: (MergeChoices) -> Unit, onMerge: (MergePlan) -> Unit, onBack: () -> Unit,
) {
    val plan = remember(tasks, choices) { choices.plan(tasks) }
    val enabled = !saving.running
    ActionPage(
        "Merge tasks", onBack, store, saving.problem,
        actions = {
            Text(
                whatIsNext(plan), Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                style = MaterialTheme.typography.bodySmall, color = skin.soft,
            )
            MainButton({ onMerge(plan) }, Modifier.fillMaxWidth(), enabled = enabled && plan.unresolved.isEmpty()) { Text("Merge tasks") }
        },
    ) { tail ->
        Column(Modifier.verticalScroll(rememberScrollState()).padding(bottom = Space.l)) {
            SectionTitle("Task to keep")
            Panel(Modifier.selectableGroup()) {
                tasks.forEach { task ->
                    ChoiceRow(
                        task.title, task.id == plan.target.id, { onChoose(choices.copy(targetId = task.id)) }, Modifier.padding(Space.xs),
                        supporting = "Added ${inSentence(formatInstant(task.createdAt, state.now))}", enabled = enabled,
                    )
                }
            }

            SectionTitle("After merging")
            Panel {
                Field(MergeField.TITLE, plan.title, { it }, enabled) { onChoose(choices.copy(title = it)) }
                RowDivider()
                Field(MergeField.DUE, plan.due, { it.text(state.now) }, enabled) { onChoose(choices.copy(due = it)) }
                RowDivider()
                Field(MergeField.PRIORITY, plan.priority, { it.label }, enabled) { onChoose(choices.copy(priority = it)) }
                RowDivider()
                Field(MergeField.PROJECT, plan.project, { state.projects[it]?.name ?: "None" }, enabled) { onChoose(choices.copy(projectId = it)) }
                RowDivider()
                NotesField(plan.notes, enabled) { onChoose(choices.copy(notes = it)) }
                RowDivider()
                Decided("Added", formatInstant(plan.createdAt, state.now))
            }
            tail()
        }
    }
}

private fun whatIsNext(plan: MergePlan): String {
    if (plan.unresolved.isNotEmpty()) return "Still to choose: ${inWords(plan.unresolved.map { it.inSentence })}."
    return if (plan.sources.size == 1) "The other task moves to Recently deleted. You can undo this."
    else "The other ${plan.sources.size} tasks move to Recently deleted. You can undo this."
}

@Composable
private fun <T : Any> Field(field: MergeField, choice: FieldChoice<T>, text: (T) -> String, enabled: Boolean, onChoose: (T) -> Unit) {
    if (choice.options.size < 2) {
        Decided(field.label, (choice.chosen ?: choice.options.firstOrNull())?.let(text) ?: "None")
        return
    }
    FieldTitle(field, waiting = choice.chosen == null)
    Column(Modifier.selectableGroup().padding(top = Space.xs, bottom = Space.s)) {
        choice.options.forEach { option ->
            ChoiceRow(text(option), option == choice.chosen, { onChoose(option) }, Modifier.padding(horizontal = Space.xs), enabled = enabled)
        }
    }
}

/**
 * Notes can be long, so only the chosen version is shown in full. The first option is all notes joined together,
 * unless that would be too long to store; the person then has to choose.
 */
@Composable
private fun NotesField(choice: FieldChoice<String>, enabled: Boolean, onChoose: (String) -> Unit) {
    if (choice.options.size < 2) {
        Decided(MergeField.NOTES.label, (choice.chosen ?: choice.options.firstOrNull()).orEmpty().ifEmpty { "None" })
        return
    }
    FieldTitle(MergeField.NOTES, waiting = choice.chosen == null)
    Column(Modifier.selectableGroup().padding(top = Space.xs, bottom = Space.s)) {
        choice.options.forEachIndexed { index, notes ->
            ChoiceRow(
                if (index == 0 && !choice.needsChoice) "All notes together" else "Only these notes", notes == choice.chosen, { onChoose(notes) },
                Modifier.padding(horizontal = Space.xs), supporting = notes, enabled = enabled, supportingLines = if (notes == choice.chosen) Int.MAX_VALUE else 3,
            )
        }
    }
}

@Composable
private fun FieldTitle(field: MergeField, waiting: Boolean) {
    Row(
        Modifier.fillMaxWidth().padding(start = Space.l, end = Space.l, top = Space.m).semantics(mergeDescendants = true) { heading() },
        horizontalArrangement = Arrangement.spacedBy(Space.s), verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(field.label, style = MaterialTheme.typography.bodyMedium, color = skin.soft)
        if (waiting) Tag("Choose one")
    }
}

/** A field with nothing to decide. */
@Composable
private fun Decided(label: String, value: String) {
    Column(Modifier.fillMaxWidth().padding(horizontal = Space.l, vertical = Space.m).semantics(mergeDescendants = true) {}) {
        Text(label, style = MaterialTheme.typography.bodyMedium, color = skin.soft)
        Text(value, style = MaterialTheme.typography.bodyLarge)
    }
}
