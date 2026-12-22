package daily

import app.tidytasks.core.bulk.BulkLine
import app.tidytasks.core.bulk.BulkOptions
import app.tidytasks.core.bulk.BulkPreview
import app.tidytasks.core.duplicates.DuplicateItem
import app.tidytasks.core.duplicates.Match
import app.tidytasks.core.duplicates.MergePlan
import app.tidytasks.core.duplicates.duplicateDetector
import app.tidytasks.core.model.Density
import app.tidytasks.core.model.Look
import app.tidytasks.core.model.Problem
import app.tidytasks.core.model.Project
import app.tidytasks.core.model.ReminderSettings
import app.tidytasks.core.model.Settings
import app.tidytasks.core.model.Task
import app.tidytasks.core.model.TaskDraft
import app.tidytasks.core.model.TaskFields
import app.tidytasks.core.model.ThemeChoice
import app.tidytasks.core.rules.Moment
import app.tidytasks.core.rules.groupTasks
import app.tidytasks.core.rules.newTask
import app.tidytasks.core.store.AppState
import app.tidytasks.core.store.Notice
import app.tidytasks.core.store.SaveResult
import app.tidytasks.core.store.TaskStore
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.withContext

/** Keeps tasks in memory, finds duplicates with the real rules and records what the screens asked for. Anything these screens never call fails loudly. */
class FakeStore(
    tasks: List<Task> = emptyList(), projects: List<Project> = emptyList(), private val now: Moment = NOW,
    settings: Settings = Settings(),
) : TaskStore {
    override val state = MutableStateFlow<AppState>(ready(tasks, projects, duplicateDetector(tasks).review(emptyList()), settings))
    override val notices = MutableStateFlow<Notice?>(null)

    val added = mutableListOf<Pair<String, TaskDraft>>()
    val edited = mutableListOf<Pair<Task, TaskDraft>>()
    val drafts = mutableListOf<TaskDraft?>()
    val lookups = mutableListOf<TaskFields>()
    var draft: TaskDraft? = null

    /** Set to make the next save fail with this reason. */
    var failure: Problem? = null
    /** Set to hold a save open until it completes. */
    var hold: CompletableDeferred<Unit>? = null
    private var ids = 0

    val ready: AppState.Ready get() = state.value as AppState.Ready

    private fun ready(tasks: List<Task>, projects: List<Project>, duplicates: List<DuplicateItem>?, settings: Settings) = AppState.Ready(
        now, tasks.associateBy { it.id }, projects.associateBy { it.id }, groupTasks(tasks, now), duplicates,
        tasks.filter { it.isDeleted }, settings,
    )

    private fun put(task: Task) {
        val s = ready
        state.value = ready((s.tasks + (task.id to task)).values.toList(), s.projects.values.toList(), s.duplicates, s.settings)
    }

    private fun change(id: String, change: Task.() -> Task) = put(ready.tasks.getValue(id).change().let { it.copy(revision = it.revision + 1) })

    /** Like the real store, it finishes even if the screen that asked is gone by then. */
    private suspend fun result(save: () -> Unit): SaveResult = withContext(NonCancellable) {
        hold?.await()
        failure?.let { failure = null; return@withContext SaveResult.NotSaved(it) }
        try { save(); SaveResult.Saved } catch (e: Problem) { SaveResult.NotSaved(e) }
    }

    override fun complete(id: String) = change(id) { copy(completedAt = now.instant) }
    override fun reopen(id: String) = change(id) { copy(completedAt = null) }
    override fun delete(id: String) = change(id) { copy(deletedAt = now.instant) }
    override fun restore(id: String) = change(id) { copy(deletedAt = null) }

    override suspend fun add(id: String, draft: TaskDraft): SaveResult {
        added += id to draft
        return result { put(newTask(id, draft.fields, now.instant)) }
    }

    override suspend fun edit(original: Task, draft: TaskDraft): SaveResult {
        edited += original to draft
        return result { change(original.id) { copy(fields = draft.fields) } }
    }

    override suspend fun findMatches(fields: TaskFields, ignoreId: String?): List<Match> {
        lookups += fields
        return duplicateDetector(ready.tasks.values).matches(fields, ignoreId)
    }

    override fun setDensity(density: Density) {
        val s = ready
        state.value = s.copy(settings = s.settings.copy(density = density))
    }

    override fun setLook(look: Look) {
        val s = ready
        state.value = s.copy(settings = s.settings.copy(look = look))
    }

    override fun saveDraft(draft: TaskDraft?) { drafts += draft; this.draft = draft }
    override suspend fun loadDraft(): TaskDraft? = draft
    override fun newId(): String = "new-${++ids}"

    override fun start() = Unit
    override fun refreshNow() = Unit
    override suspend fun refresh() = Unit
    override fun dismissNotice(id: Long) { notices.value = null }
    override fun undo(notice: Notice) = error("not used here")
    override suspend fun addAll(lines: List<BulkLine>, newProjectName: String?): SaveResult = error("not used here")
    override suspend fun previewBulk(text: String, options: BulkOptions): BulkPreview = error("not used here")
    override suspend fun keepBoth(item: DuplicateItem): SaveResult = error("not used here")
    override suspend fun keepOnly(keep: Task, others: List<Task>): SaveResult = error("not used here")
    override suspend fun merge(plan: MergePlan): SaveResult = error("not used here")
    override suspend fun eraseDeleted(): SaveResult = error("not used here")
    override suspend fun addProject(name: String): SaveResult = error("not used here")
    override suspend fun renameProject(id: String, name: String): SaveResult = error("not used here")
    override suspend fun deleteProject(id: String): SaveResult = error("not used here")
    override fun setTheme(theme: ThemeChoice) = error("not used here")
    override fun setReminders(change: (ReminderSettings) -> ReminderSettings) = error("not used here")
}
