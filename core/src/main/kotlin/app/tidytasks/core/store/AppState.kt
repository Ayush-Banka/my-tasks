package app.tidytasks.core.store

import app.tidytasks.core.bulk.BulkLine
import app.tidytasks.core.bulk.BulkOptions
import app.tidytasks.core.bulk.BulkPreview
import app.tidytasks.core.duplicates.DuplicateItem
import app.tidytasks.core.duplicates.Match
import app.tidytasks.core.duplicates.MergePlan
import app.tidytasks.core.model.Density
import app.tidytasks.core.model.KeptPair
import app.tidytasks.core.model.Look
import app.tidytasks.core.model.Problem
import app.tidytasks.core.model.Project
import app.tidytasks.core.model.ReminderSettings
import app.tidytasks.core.model.Settings
import app.tidytasks.core.model.Task
import app.tidytasks.core.model.TaskDraft
import app.tidytasks.core.model.TaskFields
import app.tidytasks.core.model.ThemeChoice
import app.tidytasks.core.rules.GroupedTasks
import app.tidytasks.core.rules.Moment
import kotlinx.coroutines.flow.StateFlow

sealed interface AppState {
    data object Loading : AppState

    /** The tasks could not be opened. Nothing was changed on disk; [TaskStore.start] tries again. */
    data class Failed(val problem: Problem) : AppState

    /**
     * [groups] covers every task that is not deleted, for [now]. [duplicates] is null until the first check
     * has finished. [deleted] is newest first and includes tasks set aside by a merge.
     */
    data class Ready(
        val now: Moment,
        val tasks: Map<String, Task>,
        val projects: Map<String, Project>,
        val groups: GroupedTasks,
        val duplicates: List<DuplicateItem>?,
        val deleted: List<Task>,
        val settings: Settings,
    ) : AppState
}

/** How to reverse the last change. Opaque to the screens. */
sealed interface Undo {
    data class Reopen(val id: String) : Undo
    data class Complete(val id: String) : Undo
    data class Restore(val ids: List<String>) : Undo
    data class Delete(val ids: List<String>) : Undo
    data class UndoMerge(val mergeId: String) : Undo
    data class ForgetKeepBoth(val pairs: List<KeptPair>) : Undo
}

/** A short confirmation shown after something really happened, or an explanation of why it did not. */
data class Notice(val id: Long, val text: String, val undo: Undo? = null, val isProblem: Boolean = false)

/** The result of saving a form: the form stays open, with everything typed, unless this is [Saved]. */
sealed interface SaveResult {
    data object Saved : SaveResult
    data class NotSaved(val problem: Problem) : SaveResult
}

/**
 * The one place screens read from and act through.
 *
 * Changes are written first and shown second, so the screen never claims something that was not stored.
 * One-tap actions report through [notices]; forms get a [SaveResult] so they can keep what was typed.
 * Repeating an action that is already running does nothing.
 */
interface TaskStore {
    val state: StateFlow<AppState>

    /** The latest notice, or null once dismissed. */
    val notices: StateFlow<Notice?>

    fun start()

    /** Re-reads the clock and timezone. Call when the app comes back to the front. */
    fun refreshNow()

    /** The same, for whoever has to wait for it. */
    suspend fun refresh()

    fun dismissNotice(id: Long)
    fun undo(notice: Notice)

    fun complete(id: String)
    fun reopen(id: String)
    fun delete(id: String)
    fun restore(id: String)

    /** [id] is chosen when the editor opens, so pressing Save twice cannot add two tasks. */
    suspend fun add(id: String, draft: TaskDraft): SaveResult
    suspend fun edit(original: Task, draft: TaskDraft): SaveResult
    suspend fun addAll(lines: List<BulkLine>, newProjectName: String? = null): SaveResult

    /** Runs off the main thread. */
    suspend fun findMatches(fields: TaskFields, ignoreId: String? = null): List<Match>
    suspend fun previewBulk(text: String, options: BulkOptions): BulkPreview

    suspend fun keepBoth(item: DuplicateItem): SaveResult
    suspend fun keepOnly(keep: Task, others: List<Task>): SaveResult
    suspend fun merge(plan: MergePlan): SaveResult

    suspend fun eraseDeleted(): SaveResult

    suspend fun addProject(name: String): SaveResult
    suspend fun renameProject(id: String, name: String): SaveResult
    suspend fun deleteProject(id: String): SaveResult

    fun setDensity(density: Density)
    fun setTheme(theme: ThemeChoice)
    fun setLook(look: Look)
    fun setReminders(change: (ReminderSettings) -> ReminderSettings)

    /** Keeps the unfinished task for later, or forgets it when [draft] is null. */
    fun saveDraft(draft: TaskDraft?)
    suspend fun loadDraft(): TaskDraft?
    fun newId(): String
}
