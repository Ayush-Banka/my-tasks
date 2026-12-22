package app.tidytasks.ui.bulk

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import app.tidytasks.core.bulk.BulkPreview
import app.tidytasks.core.bulk.previewBulk
import app.tidytasks.core.model.Problem
import app.tidytasks.core.rules.validatedProjectName
import app.tidytasks.core.store.AppState
import app.tidytasks.core.store.TaskStore
import app.tidytasks.ui.LocalBackHandler
import app.tidytasks.ui.Navigator
import app.tidytasks.ui.components.EmptyState
import app.tidytasks.ui.components.Page
import app.tidytasks.ui.components.rememberSaving
import kotlinx.coroutines.launch

/** Adds many tasks at once: paste them, then check every line before anything is saved. */
@Composable
fun BulkPasteScreen(state: AppState.Ready, store: TaskStore, nav: Navigator) {
    var form by rememberSaveable(stateSaver = BulkForm.Saver) { mutableStateOf(BulkForm()) }
    var lineChoices by rememberSaveable(stateSaver = LineChoices.Saver) { mutableStateOf<LineChoices?>(null) }
    var preview by remember { mutableStateOf<BulkPreview?>(null) }
    var pasteProblem by rememberSaveable { mutableStateOf<String?>(null) }
    var reading by remember { mutableStateOf(false) }
    val saving = rememberSaving()
    val scope = rememberCoroutineScope()

    val show = { next: BulkPreview? -> preview = next; lineChoices = next?.let(::LineChoices) }
    val backToText = { if (!saving.running) show(null) }
    LocalBackHandler.current(lineChoices != null, backToText)

    fun read() {
        if (reading) return
        pasteProblem = nameProblem(form.newProjectName)
        if (pasteProblem != null) return
        form = form.withKnownProject(state.projects.values)
        reading = true
        scope.launch {
            val result = store.previewBulk(form.text, form.options)
            if (result.lines.isEmpty()) pasteProblem = "There are no tasks in this text. Put one task on each line." else show(result)
            reading = false
        }
    }

    val lines = preview
    val saved = lineChoices
    when {
        saved == null -> PasteStep(
            form, state, store, pasteProblem, reading, onBack = nav::back, onRead = ::read,
            onChange = { form = it; pasteProblem = null }, onTooLong = { pasteProblem = TOO_LONG },
        )
        lines == null -> {
            // The phone was turned, or the app was reopened: the same text gives the same lines.
            LaunchedEffect(Unit) { show(saved.applyTo(store.previewBulk(form.text, form.options))) }
            Page("Check the list", backToText) { EmptyState("Reading your list", "This only takes a moment.") }
        }
        else -> PreviewStep(
            lines, form, state, store, saving, onBack = backToText,
            onToggle = { id -> show(lines.copy(lines = lines.lines.map { if (it.id == id) it.copy(selected = !it.selected) else it })) },
            onAdd = {
                saving.run({ store.addAll(lines.lines.filter { it.selected }, form.newProjectName) }) {
                    // This screen's state outlives it, and these lines are done with.
                    form = BulkForm()
                    show(null)
                    nav.back()
                }
            },
        )
    }
}

private const val TOO_LONG = "That is too much text to paste at once, so it was left out. Paste a shorter part of it."

private fun nameProblem(name: String?): String? =
    try {
        if (name != null) validatedProjectName(name)
        null
    } catch (problem: Problem) {
        problem.message
    }
