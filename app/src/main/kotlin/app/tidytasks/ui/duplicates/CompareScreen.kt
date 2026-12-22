package app.tidytasks.ui.duplicates

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import app.tidytasks.core.duplicates.DuplicateItem
import app.tidytasks.core.duplicates.MatchLevel
import app.tidytasks.core.duplicates.lostByKeeping
import app.tidytasks.core.model.Task
import app.tidytasks.core.store.AppState
import app.tidytasks.core.store.SaveResult
import app.tidytasks.core.store.TaskStore
import app.tidytasks.ui.LocalBackHandler
import app.tidytasks.ui.Navigator
import app.tidytasks.ui.components.EmptyState
import app.tidytasks.ui.components.Page
import app.tidytasks.ui.components.formatDate
import app.tidytasks.ui.components.inSentence
import app.tidytasks.ui.components.rememberSaving
import java.time.LocalDate
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.isActive

/** Compares tasks that look alike, then keeps all, keeps one, or merges them in a second step. */
@Composable
fun CompareScreen(taskIds: List<String>, state: AppState.Ready, store: TaskStore, nav: Navigator) {
    val tasks = taskIds.mapNotNull { state.tasks[it] }.filter { it.isActive }
    var merging by rememberSaveable { mutableStateOf(false) }
    var choices by rememberSaveable(stateSaver = MergeChoices.Saver) { mutableStateOf(MergeChoices(taskIds.first())) }
    var askingAboutId by rememberSaveable { mutableStateOf<String?>(null) }
    val saving = rememberSaving()

    val backToCompare = { if (!saving.running) merging = false }
    LocalBackHandler.current(merging, backToCompare)

    if (tasks.size < 2) {
        Page("Compare tasks", nav::back) {
            // The store removes the other tasks a moment before this screen closes; that is not news.
            if (!saving.running) {
                EmptyState(
                    "This is already resolved", "Fewer than two of these tasks are still to do, so there is nothing left to compare.",
                    actionLabel = "Go back", onAction = nav::back,
                )
            }
        }
        return
    }

    /** The screen's own state outlives it, so a finished comparison must not reopen halfway through. */
    val finish = {
        merging = false
        choices = MergeChoices(taskIds.first())
        nav.back()
    }
    val decide = { save: suspend () -> SaveResult -> saving.run(save, finish) }
    val keepOnly = { keep: Task -> decide { store.keepOnly(keep, tasks.filter { it.id != keep.id }) } }
    val startMerge = { targetId: String -> choices = choices.copy(targetId = targetId); merging = true }

    if (merging) {
        MergeStep(tasks, choices, state, store, saving, onChoose = { choices = it }, onMerge = { plan -> decide { store.merge(plan) } }, onBack = backToCompare)
    } else {
        CompareStep(
            tasks, state, store, saving, onBack = nav::back,
            onKeepAll = { decide { store.keepBoth(itemFor(tasks, state)) } },
            onKeepOnly = { task ->
                if (lostByKeeping(task, tasks.filter { it.id != task.id }).isEmpty()) keepOnly(task) else askingAboutId = task.id
            },
            onMerge = { merging = true },
        )
        tasks.find { it.id == askingAboutId }?.let { keep ->
            LossDialog(
                lostInWords(keep, tasks.filter { it.id != keep.id }, state.now.date),
                onMerge = { askingAboutId = null; startMerge(keep.id) },
                onKeepOnly = { askingAboutId = null; keepOnly(keep) },
                onDismiss = { askingAboutId = null },
            )
        }
    }
}

private fun itemFor(tasks: List<Task>, state: AppState.Ready): DuplicateItem {
    val ids = tasks.map { it.id }.toSet()
    return state.duplicates?.find { item -> item.tasks.map { it.id }.toSet() == ids } ?: DuplicateItem(tasks, MatchLevel.POSSIBLE, emptyList())
}

/** The facts name dates as 2026-03-13. This writes them as the rest of the app does; quoted titles stay as they are. */
private fun lostInWords(keep: Task, others: List<Task>, today: LocalDate): List<String> = lostByKeeping(keep, others).map { fact ->
    if ('“' in fact) fact
    else others.mapNotNull { it.dueDate }.fold(fact) { text, date -> text.replace("due $date", "due ${inSentence(formatDate(date, today))}") }
}
