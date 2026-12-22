package app.tidytasks.ui.editor

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import app.tidytasks.core.duplicates.Match
import app.tidytasks.core.model.Task
import app.tidytasks.core.store.AppState
import app.tidytasks.ui.components.MainButton
import app.tidytasks.ui.components.SecondaryButton
import app.tidytasks.ui.components.Sheet
import app.tidytasks.ui.components.TaskMeta
import app.tidytasks.ui.components.TextAction
import app.tidytasks.ui.components.TwoButtons
import app.tidytasks.ui.theme.Radius
import app.tidytasks.ui.theme.Space
import app.tidytasks.ui.theme.largeText
import app.tidytasks.ui.theme.skin
import kotlinx.coroutines.isActive

private const val MOST_SHOWN = 2

/** A quiet hint that never gets in the way of typing or saving. */
@Composable
internal fun SimilarTasks(matches: List<Match>, state: AppState.Ready, onOpen: (String) -> Unit) {
    // The match says why; the task itself is always the current one.
    val shown = matches.mapNotNull { match -> state.tasks[match.task.id]?.takeIf { it.isActive }?.let { it to match.reasons } }.take(MOST_SHOWN)
    if (shown.isEmpty()) return
    Column(
        Modifier.padding(bottom = Space.s).fillMaxWidth().background(skin.well, RoundedCornerShape(Radius.field))
            .semantics { liveRegion = LiveRegionMode.Polite }.padding(start = Space.l, top = Space.m, bottom = Space.xs),
    ) {
        Text(
            if (shown.size == 1) "Similar task already on your list" else "Similar tasks already on your list",
            style = MaterialTheme.typography.labelMedium, color = skin.soft,
        )
        for ((task, reasons) in shown) SimilarTask(task, reasons, state) { onOpen(task.id) }
    }
}

@Composable
private fun SimilarTask(task: Task, reasons: List<String>, state: AppState.Ready, onOpen: () -> Unit) {
    val details: @Composable (Modifier) -> Unit = { modifier ->
        Column(modifier.padding(top = Space.xs, bottom = Space.xs, end = Space.s)) {
            TaskSummary(task, state)
            if (reasons.isNotEmpty()) {
                Text(reasons.joinToString(". "), style = MaterialTheme.typography.bodySmall, color = skin.soft)
            }
        }
    }
    val open: @Composable () -> Unit = {
        TextAction(onOpen, Modifier.semantics { contentDescription = "Open ${task.title}" }) { Text("Open") }
    }
    if (largeText()) {
        Column { details(Modifier); open() }
    } else {
        Row(verticalAlignment = Alignment.CenterVertically) { details(Modifier.weight(1f)); open() }
    }
}

@Composable
private fun TaskSummary(task: Task, state: AppState.Ready) {
    Text(
        task.title, style = MaterialTheme.typography.bodyLarge, maxLines = 2, overflow = TextOverflow.Ellipsis,
    )
    TaskMeta(task, task.projectId?.let { state.projects[it]?.name }, state.now, withDate = true)
}

/** Nothing is saved until one of the two buttons is pressed. Closing the dialog goes back to the form. */
@Composable
internal fun AlreadyThereDialog(task: Task, state: AppState.Ready, isNew: Boolean, onDismiss: () -> Unit, onAnyway: () -> Unit, onOpen: () -> Unit) {
    Sheet(
        "You already have this task", onDismiss, question = true,
        footer = {
            TwoButtons(
                quiet = { SecondaryButton(onAnyway, it) { Text(if (isNew) "Add anyway" else "Save anyway") } },
                main = { MainButton(onOpen, it) { Text("Open existing") } },
            )
        },
    ) { TaskSummary(task, state) }
}
