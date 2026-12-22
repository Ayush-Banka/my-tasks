package app.tidytasks.core.data

import app.tidytasks.core.model.KeptPair
import app.tidytasks.core.model.Project
import app.tidytasks.core.model.Settings
import app.tidytasks.core.model.Task
import app.tidytasks.core.model.TaskDraft
import app.tidytasks.core.model.TaskFields
import app.tidytasks.core.model.TaskPair
import java.time.Instant

/** Everything stored, including completed and deleted tasks. */
data class StoredData(
    val tasks: List<Task>,
    val projects: List<Project>,
    val keptPairs: List<KeptPair>,
    val settings: Settings,
)

/** A reviewed merge: [target] becomes [result] and every one of [sources] is set aside, or nothing happens. */
data class MergeCommand(
    val mergeId: String,
    val target: Task,
    val result: TaskFields,
    val createdAt: Instant,
    val sources: List<Task>,
    val at: Instant,
)

/** [targetRestored] is false when the kept task was edited or merged again after the merge; those changes are then left alone. */
data class UndoneMerge(val tasks: List<Task>, val targetRestored: Boolean)

/**
 * The only way to read or change stored tasks, and the source of truth for them.
 *
 * Every call is one transaction: it happens completely or not at all. Failures are thrown as
 * [app.tidytasks.core.model.Problem]. Calls that change tasks return those tasks as they are now stored.
 */
interface TaskRepository {
    suspend fun load(): StoredData

    /**
     * Adds tasks, and any projects made along with them. A task whose id is already stored is left as it is.
     * With [finishesDraft] the unfinished task is cleared in the same step, so it is never offered back once added.
     */
    suspend fun insert(tasks: List<Task>, newProjects: List<Project> = emptyList(), finishesDraft: Boolean = false): List<Task>

    /** Replaces the fields if the stored revision is still [expectedRevision]; otherwise a CONFLICT problem. */
    suspend fun update(id: String, fields: TaskFields, expectedRevision: Long, at: Instant, newProject: Project? = null): Task

    /** Completing a completed task keeps its first completion time, so a double tap changes nothing. */
    suspend fun complete(id: String, at: Instant): Task
    suspend fun reopen(id: String, at: Instant): Task

    /** Moves tasks to Recently deleted. */
    suspend fun delete(ids: List<String>, at: Instant): List<Task>

    /** Brings back deleted tasks. Merged tasks come back through [undoMerge] instead. */
    suspend fun restore(ids: List<String>, at: Instant): List<Task>

    suspend fun merge(command: MergeCommand): List<Task>
    suspend fun undoMerge(mergeId: String, at: Instant): UndoneMerge

    suspend fun keepBoth(pairs: List<KeptPair>, at: Instant)
    suspend fun forgetKeepBoth(pairs: List<TaskPair>)

    /** Permanently erases everything in Recently deleted. Returns the erased ids. This cannot be undone. */
    suspend fun eraseDeleted(): Set<String>

    suspend fun addProject(project: Project): Project
    suspend fun renameProject(id: String, name: String): Project

    /** Removes the project and returns the tasks that used it, now without a project. */
    suspend fun deleteProject(id: String, at: Instant): List<Task>

    suspend fun saveSettings(settings: Settings)

    /** An unfinished new task, kept in case Android closes the app while it is being typed. */
    suspend fun saveDraft(draft: TaskDraft?)
    suspend fun loadDraft(): TaskDraft?
}
