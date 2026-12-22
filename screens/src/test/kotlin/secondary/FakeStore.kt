package secondary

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
import app.tidytasks.core.store.Undo
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.MutableStateFlow
import java.time.Instant
import java.time.ZoneOffset

/** Tuesday 10 March 2026, 12:00. */
val NOW = Moment(Instant.parse("2026-03-10T12:00:00Z"), ZoneOffset.UTC)

/** Keeps tasks in memory, records every call and can be told to fail or to wait. */
class FakeStore(
    tasks: List<Task> = emptyList(),
    projects: List<Project> = emptyList(),
    settings: Settings = Settings(),
    private val checked: Boolean = true,
) : TaskStore {
    override val state = MutableStateFlow<AppState>(ready(tasks, projects, settings))
    override val notices = MutableStateFlow<Notice?>(null)

    /** The next saves fail with this until it is cleared. */
    var failure: Problem? = null

    /** While set, saves wait for it, as they would for a slow phone. */
    var hold: CompletableDeferred<Unit>? = null

    val merged = mutableListOf<MergePlan>()
    val keptBoth = mutableListOf<DuplicateItem>()
    val keptOnly = mutableListOf<Pair<Task, List<Task>>>()
    /** Every attempt to add lines, saved or not. */
    val sent = mutableListOf<List<BulkLine>>()
    val added = mutableListOf<List<BulkLine>>()
    val newProjectNames = mutableListOf<String?>()
    val restored = mutableListOf<String>()
    var erased = 0

    private var lastId = 0
    private val current get() = state.value as AppState.Ready

    private fun ready(tasks: List<Task>, projects: List<Project>, settings: Settings) = AppState.Ready(
        now = NOW, tasks = tasks.associateBy { it.id }, projects = projects.associateBy { it.id }, groups = groupTasks(tasks, NOW),
        duplicates = if (checked) duplicateDetector(tasks).review(emptyList()) else null,
        deleted = tasks.filter { it.isDeleted }.sortedByDescending { it.deletedAt }, settings = settings,
    )

    private fun put(changed: List<Task>, projects: Collection<Project> = current.projects.values, settings: Settings = current.settings) {
        state.value = ready((current.tasks + changed.associateBy { it.id }).values.toList(), projects.toList(), settings)
    }

    private suspend fun saving(change: () -> Unit): SaveResult {
        hold?.await()
        failure?.let { return SaveResult.NotSaved(it) }
        change()
        return SaveResult.Saved
    }

    private fun say(text: String, undo: Undo? = null) { notices.value = Notice(notices.value?.id?.plus(1) ?: 1, text, undo) }

    override suspend fun merge(plan: MergePlan) = saving {
        merged += plan
        put(plan.sources.map { it.copy(deletedAt = NOW.instant, mergeId = "merge") } + plan.target.copy(fields = plan.result!!))
        say("Tasks merged.", Undo.UndoMerge("merge"))
    }

    override suspend fun keepBoth(item: DuplicateItem) = saving { keptBoth += item; say("Kept both.") }

    override suspend fun keepOnly(keep: Task, others: List<Task>) = saving {
        keptOnly += keep to others
        put(others.map { it.copy(deletedAt = NOW.instant) })
        say("Task moved to Recently deleted.", Undo.Restore(others.map { it.id }))
    }

    override suspend fun previewBulk(text: String, options: BulkOptions): BulkPreview =
        app.tidytasks.core.bulk.previewBulk(text, options, duplicateDetector(current.tasks.values), ::newId)

    override suspend fun addAll(lines: List<BulkLine>, newProjectName: String?): SaveResult {
        sent += lines
        return saving {
            added += lines
            newProjectNames += newProjectName
            put(lines.map { newTask(it.id, it.fields, NOW.instant) })
        }
    }

    override fun restore(id: String) {
        restored += id
        put(listOf(current.tasks.getValue(id).copy(deletedAt = null, mergeId = null)))
    }

    override suspend fun eraseDeleted() = saving {
        erased++
        state.value = ready(current.tasks.values.filter { !it.isDeleted }, current.projects.values.toList(), current.settings)
    }

    override suspend fun addProject(name: String) = saving {
        put(emptyList(), current.projects.values + Project(newId(), name, NOW.instant))
    }

    override suspend fun renameProject(id: String, name: String) = saving {
        put(emptyList(), current.projects.values.map { if (it.id == id) it.copy(name = name) else it })
    }

    override suspend fun deleteProject(id: String) = saving {
        put(
            current.tasks.values.filter { it.projectId == id }.map { it.copy(fields = it.fields.copy(projectId = null)) },
            current.projects.values.filter { it.id != id },
        )
    }

    override fun setDensity(density: Density) = put(emptyList(), settings = current.settings.copy(density = density))
    override fun setTheme(theme: ThemeChoice) = put(emptyList(), settings = current.settings.copy(theme = theme))
    override fun setLook(look: Look) = put(emptyList(), settings = current.settings.copy(look = look))
    override fun setReminders(change: (ReminderSettings) -> ReminderSettings) =
        put(emptyList(), settings = current.settings.copy(reminders = change(current.settings.reminders)))
    override fun newId(): String = "new-${++lastId}"
    override fun dismissNotice(id: Long) { notices.value = null }

    override fun start() = Unit
    override fun refreshNow() = Unit
    override suspend fun refresh() = Unit
    override fun undo(notice: Notice) = Unit
    override fun complete(id: String) = Unit
    override fun reopen(id: String) = Unit
    override fun delete(id: String) = Unit
    override fun saveDraft(draft: TaskDraft?) = Unit
    override suspend fun loadDraft(): TaskDraft? = null
    override suspend fun add(id: String, draft: TaskDraft) = saving { }
    override suspend fun edit(original: Task, draft: TaskDraft) = saving { }
    override suspend fun findMatches(fields: TaskFields, ignoreId: String?): List<Match> = emptyList()
}
