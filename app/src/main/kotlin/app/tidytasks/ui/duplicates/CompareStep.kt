package app.tidytasks.ui.duplicates

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import app.tidytasks.core.duplicates.MergeField
import app.tidytasks.core.model.Task
import app.tidytasks.core.rules.isOverdue
import app.tidytasks.core.store.AppState
import app.tidytasks.core.store.TaskStore
import app.tidytasks.ui.components.ActionPage
import app.tidytasks.ui.components.Intro
import app.tidytasks.ui.components.MainButton
import app.tidytasks.ui.components.Panel
import app.tidytasks.ui.components.RowDivider
import app.tidytasks.ui.components.Saving
import app.tidytasks.ui.components.SecondaryButton
import app.tidytasks.ui.components.Tag
import app.tidytasks.ui.components.TextAction
import app.tidytasks.ui.components.TwoButtons
import app.tidytasks.ui.components.dueText
import app.tidytasks.ui.components.formatInstant
import app.tidytasks.ui.components.inWords
import app.tidytasks.ui.theme.Radius
import app.tidytasks.ui.theme.Space
import app.tidytasks.ui.theme.largeText
import app.tidytasks.ui.theme.pane
import app.tidytasks.ui.theme.skin

@Composable
fun CompareStep(
    tasks: List<Task>, state: AppState.Ready, store: TaskStore, saving: Saving,
    onBack: () -> Unit, onKeepAll: () -> Unit, onKeepOnly: (Task) -> Unit, onMerge: () -> Unit,
) {
    val differing = differences(tasks)
    val pair = tasks.size == 2
    ActionPage(
        "Compare tasks", onBack, store, saving.problem,
        actions = {
            CompareActions(if (pair) "Keep both" else "Keep all", enabled = !saving.running, onKeepAll, onMerge)
            Text(
                if (pair) "If you keep both, this pair is not suggested again unless one of them changes."
                else "If you keep all, these tasks are not suggested together again unless one of them changes.",
                style = MaterialTheme.typography.bodySmall, color = skin.soft,
            )
        },
    ) { tail ->
        Column(Modifier.verticalScroll(rememberScrollState()).padding(bottom = Space.l)) {
            Intro(summary(differing))
            if (pair && !largeText()) {
                Row(Modifier.padding(horizontal = Space.l).height(IntrinsicSize.Max), horizontalArrangement = Arrangement.spacedBy(Space.m)) {
                    tasks.forEach { task -> TaskColumn(task, differing, state, enabled = !saving.running, Modifier.weight(1f).fillMaxHeight()) { onKeepOnly(task) } }
                }
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(Space.m)) {
                    tasks.forEach { task -> TaskPanel(task, differing, state, enabled = !saving.running) { onKeepOnly(task) } }
                }
            }
            tail()
        }
    }
}

private fun summary(differing: Set<MergeField>): String =
    if (differing.isEmpty()) "Title, due date, priority, project and notes are all the same."
    else "Different here: ${inWords(differing.map { it.inSentence })}."

@Composable
private fun CompareActions(keepLabel: String, enabled: Boolean, onKeepAll: () -> Unit, onMerge: () -> Unit) {
    TwoButtons(
        quiet = { SecondaryButton(onKeepAll, it, enabled) { Text(keepLabel) } },
        main = { MainButton(onMerge, it, enabled) { Text("Merge") } },
    )
}

/** One of two tasks side by side. What differs is blue, as the line above says in words, and a screen reader says it with each detail. */
@Composable
private fun TaskColumn(task: Task, differing: Set<MergeField>, state: AppState.Ready, enabled: Boolean, modifier: Modifier, onKeepOnly: () -> Unit) {
    val shape = RoundedCornerShape(Radius.panel)
    Column(modifier.pane(skin, shape).clip(shape).padding(start = Space.l, end = Space.m, top = Space.l, bottom = Space.xs)) {
        val titleDiffers = MergeField.TITLE in differing
        Text(
            task.title, Modifier.semantics { heading(); if (titleDiffers) stateDescription = DIFFERENT }, style = MaterialTheme.typography.labelLarge,
            color = if (titleDiffers) skin.blue else skin.ink,
        )
        for ((label, value, field) in facts(task, state)) {
            val differs = field in differing
            Column(Modifier.padding(top = Space.m).semantics(mergeDescendants = true) { if (differs) stateDescription = DIFFERENT }) {
                Text(label, style = MaterialTheme.typography.bodySmall, color = skin.soft)
                Text(value, style = MaterialTheme.typography.labelMedium, color = if (differs) skin.blue else skin.ink)
            }
        }
        Spacer(Modifier.weight(1f))
        TextAction(onKeepOnly, Modifier.padding(top = Space.s), enabled, padding = PaddingValues()) { Text(KEEP_ONLY) }
    }
}

/** Every detail of a task by name. The last, when it was added, is never a difference that matters. */
private fun facts(task: Task, state: AppState.Ready): List<Triple<String, String, MergeField?>> {
    val due = task.dueText(state.now)
    return listOf(
        Triple("Due", if (isOverdue(task, state.now)) "$due, overdue" else due, MergeField.DUE),
        Triple("Priority", task.priority.label, MergeField.PRIORITY),
        Triple("Project", state.projects[task.projectId]?.name ?: "None", MergeField.PROJECT),
        Triple("Notes", task.notes.ifEmpty { "None" }, MergeField.NOTES),
        Triple("Added", formatInstant(task.createdAt, state.now), null),
    )
}

@Composable
private fun TaskPanel(task: Task, differing: Set<MergeField>, state: AppState.Ready, enabled: Boolean, onKeepOnly: () -> Unit) {
    Panel {
        Column(Modifier.padding(Space.l), verticalArrangement = Arrangement.spacedBy(Space.xs)) {
            Row(Modifier.padding(bottom = Space.xs), horizontalArrangement = Arrangement.spacedBy(Space.s)) {
                Text(task.title, Modifier.weight(1f).alignByBaseline().semantics { heading() }, style = MaterialTheme.typography.titleMedium)
                if (MergeField.TITLE in differing) Tag(DIFFERENT, Modifier.alignByBaseline())
            }
            for ((label, value, field) in facts(task, state)) Fact(label, value, field in differing)
        }
        RowDivider()
        TextAction(onKeepOnly, Modifier.padding(horizontal = Space.xs), enabled) { Text(KEEP_ONLY) }
    }
}

private const val DIFFERENT = "Different"

/** One detail of a task. A screen reader hears the name, the value and whether it differs as one phrase. */
@Composable
private fun Fact(label: String, value: String, different: Boolean) {
    val name = @Composable { modifier: Modifier ->
        Text(label, modifier, style = MaterialTheme.typography.bodyMedium, color = skin.soft)
    }
    if (largeText()) {
        Column(Modifier.fillMaxWidth().semantics(mergeDescendants = true) {}) {
            Row(horizontalArrangement = Arrangement.spacedBy(Space.s)) {
                name(Modifier.weight(1f))
                if (different) Tag(DIFFERENT)
            }
            Text(value, style = MaterialTheme.typography.bodyMedium)
        }
    } else {
        Row(Modifier.fillMaxWidth().semantics(mergeDescendants = true) {}, horizontalArrangement = Arrangement.spacedBy(Space.s)) {
            name(Modifier.weight(LABEL_SHARE).alignByBaseline())
            Row(Modifier.weight(1f - LABEL_SHARE).alignByBaseline(), horizontalArrangement = Arrangement.spacedBy(Space.s)) {
                // The space below equals what a tag takes there, so the lines keep one rhythm with or without one.
                Text(value, Modifier.weight(1f).alignByBaseline().padding(bottom = Space.xs), style = MaterialTheme.typography.bodyMedium)
                if (different) Tag(DIFFERENT, Modifier.alignByBaseline())
            }
        }
    }
}

private const val LABEL_SHARE = 0.24f
