package app.tidytasks.ui.editor

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import app.tidytasks.core.duplicates.MatchLevel
import app.tidytasks.core.store.AppState
import app.tidytasks.core.store.SaveResult
import app.tidytasks.core.store.TaskStore
import app.tidytasks.ui.components.Saving
import app.tidytasks.ui.components.rememberSaving
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/** Saves the form. When the same task is already on the list, it asks first by setting [sameTaskId]. */
@Stable
internal class EditorSave(private val form: EditorForm, private val store: TaskStore, private val scope: CoroutineScope, private val saving: Saving) {
    private var checking by mutableStateOf(false)
    var sameTaskId: String? by mutableStateOf(null)
        private set

    val busy: Boolean get() = checking || saving.running
    val problem: String? get() = saving.problem

    fun forgetSame() { sameTaskId = null }

    fun run(state: AppState.Ready, anyway: Boolean = false, onSaved: () -> Unit) {
        if (busy) return
        sameTaskId = null
        when {
            !form.isNew && !form.isChanged -> onSaved()
            anyway -> write(state, onSaved)
            else -> {
                checking = true
                scope.launch {
                    val same = findSame(state)
                    checking = false
                    if (same != null) sameTaskId = same else write(state, onSaved)
                }
            }
        }
    }

    /** Looks again at the moment of saving, because the last look may be from before the final word was typed. */
    private suspend fun findSame(state: AppState.Ready): String? {
        val named = form.projectNamed(state.projects)
        // A task in a project that does not exist yet cannot already be on the list.
        if (named == null && form.toDraft().newProjectName != null) return null
        val candidate = form.fields.copy(projectId = named ?: form.fields.projectId)
        return store.findMatches(candidate, ignoreId = form.taskId).firstOrNull()?.takeIf { it.level == MatchLevel.SAME }?.task?.id
    }

    private fun write(state: AppState.Ready, onSaved: () -> Unit) = saving.run({ write(state) }, onSaved)

    private suspend fun write(state: AppState.Ready): SaveResult {
        val revision = form.openedRevision ?: return store.add(form.taskId, form.toDraft())
        val original = state.tasks.getValue(form.taskId).copy(fields = form.opened.fields, revision = revision)
        return store.edit(original, form.toDraft())
    }
}

@Composable
internal fun rememberEditorSave(form: EditorForm, store: TaskStore): EditorSave {
    val scope = rememberCoroutineScope()
    val saving = rememberSaving()
    return remember(form, store, scope, saving) { EditorSave(form, store, scope, saving) }
}
