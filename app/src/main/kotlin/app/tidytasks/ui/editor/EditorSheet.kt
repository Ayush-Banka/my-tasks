package app.tidytasks.ui.editor

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import app.tidytasks.core.duplicates.Match
import app.tidytasks.core.model.Task
import app.tidytasks.core.model.TaskDraft
import app.tidytasks.core.model.TaskFields
import app.tidytasks.core.rules.Limits
import app.tidytasks.core.store.AppState
import app.tidytasks.core.store.TaskStore
import app.tidytasks.ui.EditorRequest
import app.tidytasks.ui.LocalPhone
import app.tidytasks.ui.components.ConfirmDialog
import app.tidytasks.ui.components.MainButton
import app.tidytasks.ui.components.ProblemText
import app.tidytasks.ui.components.Sheet
import app.tidytasks.ui.components.TextAction
import kotlinx.coroutines.delay

private const val DRAFT_PAUSE = 400L
private const val MATCH_PAUSE = 500L
private const val TOO_MUCH_TEXT = "That is too much text for one task, so it was left out. Notes can be up to ${Limits.NOTES} characters."

/** Adds a task or edits one, over whatever screen is showing. */
@Composable
fun EditorSheet(request: EditorRequest, state: AppState.Ready, store: TaskStore, onClose: () -> Unit, onPasteList: (() -> Unit)? = null) {
    // Opening a similar task swaps what is being edited without closing the sheet.
    var taskId by rememberSaveable(request.taskId, request.newDueDate?.toString(), request.newProjectId) { mutableStateOf(request.taskId) }
    val task = taskId?.let { state.tasks[it] }?.takeUnless { it.isDeleted }
    if (taskId != null && task == null) {
        LaunchedEffect(Unit) { onClose() }
        return
    }
    val blank = TaskFields("", dueDate = request.newDueDate, projectId = request.newProjectId?.takeIf { it in state.projects })
    val form = key(taskId) {
        rememberSaveable(saver = EditorForm.Saver) { task?.let(EditorForm::of) ?: EditorForm(store.newId(), openedRevision = null, TaskDraft(blank)) }
    }
    KeepDraft(form, store)
    Editor(form, task, blank, state, store, onClose, onPasteList, onOpen = { taskId = it })
}

/** Offers back an unfinished new task once, then keeps this one safe while it is typed. */
@Composable
private fun KeepDraft(form: EditorForm, store: TaskStore) {
    if (!form.isNew) return
    var kept by remember(form) { mutableStateOf<TaskDraft?>(null) }
    LaunchedEffect(form) {
        if (form.draftChecked) return@LaunchedEffect
        val draft = store.loadDraft()
        if (draft != null && !form.isChanged) {
            form.restore(draft)
            kept = draft
        }
        form.draftChecked = true
    }
    LaunchedEffect(form.draftChecked, form.draftToKeep) {
        if (!form.draftChecked || form.draftToKeep == kept) return@LaunchedEffect
        delay(DRAFT_PAUSE)
        kept = form.draftToKeep
        store.saveDraft(kept)
    }
}

@Composable
private fun Editor(
    form: EditorForm, task: Task?, blank: TaskFields, state: AppState.Ready, store: TaskStore,
    onClose: () -> Unit, onPasteList: (() -> Unit)?, onOpen: (String) -> Unit,
) {
    val phone = LocalPhone.current
    val save = rememberEditorSave(form, store)
    // What to do once the sheet has gone down.
    var then by remember { mutableStateOf<(() -> Unit)?>(null) }
    val leaving = then != null
    // What to do once unsaved changes are given up: close, or open the task with this id.
    var discardFor by rememberSaveable { mutableStateOf<String?>(null) }

    fun leave(next: () -> Unit = onClose) { if (then == null) then = next }

    fun openTask(id: String) {
        when {
            !form.isNew && form.isChanged -> discardFor = id
            else -> {
                // The unfinished task is kept as a draft and offered back the next time one is added.
                if (form.isNew) store.saveDraft(form.draftToKeep)
                onOpen(id)
            }
        }
    }

    fun forgetDraft() {
        form.finish()
        if (form.isNew) store.saveDraft(null)
    }

    fun added() {
        // Asked for only now, when the reason is plain: without it this reminder could not be shown.
        if (form.fields.reminder != null && !phone.allowed.value.notifications) phone.askToNotify()
        forgetDraft()
        leave()
    }

    /** Whatever was changed is saved first, so nothing just typed is thrown away. */
    fun afterSaving(then: () -> Unit) = if (form.isChanged) save.run(state, anyway = true, onSaved = then) else then()

    val busy = save.busy || leaving
    // The task was added, but the screen was built again before the sheet had closed, as when the phone is turned.
    val alreadyAdded = form.isNew && !busy && state.tasks[form.taskId]?.let(form::isHeldBy) == true
    LaunchedEffect(alreadyAdded) { if (alreadyAdded) added() }

    Sheet(
        if (form.isNew) "New task" else "Edit task", onDismiss = { (then ?: onClose)() }, closing = leaving,
        mayClose = { (!form.hasUnsavedWork).also { if (!it) discardFor = CLOSE } },
        action = {
            if (form.isNew && onPasteList != null) TextAction({ store.saveDraft(form.draftToKeep); leave(onPasteList) }) { Text("Paste a list") }
        },
        footer = {
            (if (form.refusedText) TOO_MUCH_TEXT else save.problem)?.let { ProblemText(it, Modifier.semantics { liveRegion = LiveRegionMode.Assertive }) }
            MainButton({ save.run(state, onSaved = ::added) }, Modifier.fillMaxWidth(), enabled = !busy) {
                Text(if (form.isNew) "Add task" else "Save changes")
            }
        },
    ) {
        if (form.restored) RestoredNote { form.startFresh(blank); store.saveDraft(null) }
        TitleField(form, busy, onDone = { save.run(state, onSaved = ::added) })
        SimilarTasks(rememberMatches(form, state, store), state, ::openTask)
        EditorFields(form, state, busy)
        if (task != null) {
            EditorActions(
                task.isCompleted, busy,
                onToggle = { afterSaving { if (task.isCompleted) store.reopen(task.id) else store.complete(task.id); leave() } },
                onDelete = { afterSaving { store.delete(task.id); leave() } },
            )
        }
    }

    save.sameTaskId?.let { state.tasks[it] }?.let { same ->
        AlreadyThereDialog(
            same, state, isNew = form.isNew, onDismiss = save::forgetSame, onAnyway = { save.run(state, anyway = true, onSaved = ::added) },
            onOpen = {
                save.forgetSame()
                // Anything typed that is not in that task, such as notes, is kept and offered back like any unfinished task.
                if (form.isNew && form.isHeldBy(same)) { forgetDraft(); onOpen(same.id) } else openTask(same.id)
            },
        )
    }
    discardFor?.let { next ->
        ConfirmDialog(
            "Discard changes?", if (form.isNew) "This task has not been added yet." else "Your changes to this task have not been saved.", "Discard",
            onConfirm = {
                discardFor = null
                forgetDraft()
                if (next == CLOSE) leave() else onOpen(next)
            },
            onDismiss = { discardFor = null }, dismissLabel = "Keep editing",
        )
    }
}

/** Not a task id: ids are never blank. */
private const val CLOSE = ""

/** Similar tasks, looked up once typing pauses. Tasks that have since changed or gone are left out when shown. */
@Composable
private fun rememberMatches(form: EditorForm, state: AppState.Ready, store: TaskStore): List<Match> {
    var matches by remember(form) { mutableStateOf(emptyList<Match>()) }
    val candidate = form.fields.copy(projectId = form.projectNamed(state.projects) ?: form.fields.projectId)
    val worthChecking = candidate.title.isNotBlank() && (form.isNew || form.isChanged)
    LaunchedEffect(form, candidate, worthChecking) {
        if (!worthChecking) { matches = emptyList(); return@LaunchedEffect }
        delay(MATCH_PAUSE)
        matches = store.findMatches(candidate, ignoreId = form.taskId)
    }
    return matches
}
