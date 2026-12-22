package app.tidytasks.core.store

import app.tidytasks.core.bulk.BulkLine
import app.tidytasks.core.bulk.BulkOptions
import app.tidytasks.core.bulk.BulkPreview
import app.tidytasks.core.data.MergeCommand
import app.tidytasks.core.data.TaskRepository
import app.tidytasks.core.duplicates.DuplicateDetector
import app.tidytasks.core.duplicates.DuplicateItem
import app.tidytasks.core.duplicates.Match
import app.tidytasks.core.duplicates.MergePlan
import app.tidytasks.core.duplicates.contentKey
import app.tidytasks.core.duplicates.duplicateDetector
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
import app.tidytasks.core.model.TaskPair
import app.tidytasks.core.model.ThemeChoice
import app.tidytasks.core.rules.Group
import app.tidytasks.core.rules.groupOf
import app.tidytasks.core.rules.newTask
import app.tidytasks.core.rules.normalise
import app.tidytasks.core.rules.validated
import app.tidytasks.core.rules.validatedProjectName
import java.time.Clock
import java.time.Instant
import java.time.ZoneId
import java.time.temporal.ChronoUnit
import java.util.UUID
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * Carries out what a person asks for: the repository stores it, then [Screen] shows what was stored, then a
 * notice says so. If storing fails, nothing after it happens.
 */
class DefaultTaskStore(
    private val repository: TaskRepository,
    private val clock: Clock,
    zone: () -> ZoneId,
    private val scope: CoroutineScope,
    compute: CoroutineDispatcher = Dispatchers.Default,
    detectorFor: (Collection<Task>) -> DuplicateDetector = ::duplicateDetector,
    newId: () -> String = { UUID.randomUUID().toString() },
    private val contentKeyOf: (Task) -> String = ::contentKey,
) : TaskStore {
    private val makeId = newId

    /** Held while anything is stored and shown. */
    private val turn = Mutex()
    private val screen = Screen(clock, zone, scope, compute, turn, detectorFor)
    private val actions = Actions(scope, turn)
    private val messages = Notices()
    private val drafts = Drafts(repository, scope)
    private val undone = mutableSetOf<Long>()

    override val state: StateFlow<AppState> = screen.state
    override val notices: StateFlow<Notice?> = messages.latest

    override fun start() {
        once("start") {
            if (state.value is AppState.Ready) return@once
            screen.showLoading()
            try {
                screen.open(repository.load())
            } catch (problem: Problem) {
                screen.showFailure(problem)
            }
        }
    }

    override fun refreshNow() {
        scope.launch { refresh() }
    }

    override suspend fun refresh() = screen.refresh()

    override fun dismissNotice(id: Long) = messages.dismiss(id)
    override fun saveDraft(draft: TaskDraft?) = drafts.save(draft)
    override suspend fun loadDraft(): TaskDraft? = drafts.load()
    override fun newId(): String = makeId()

    // One-tap actions

    override fun complete(id: String) = tap("task", id) {
        showIfChanged(repository.complete(id, now())) { say("Completed ${quoted(it.title)}", Undo.Reopen(id)) }
    }

    override fun reopen(id: String) = tap("task", id) {
        showIfChanged(repository.reopen(id, now())) { say("Reopened ${quoted(it.title)}", Undo.Complete(id)) }
    }

    override fun delete(id: String) = tap("task", id) {
        repository.delete(listOf(id), now()).forEach { deleted ->
            showIfChanged(deleted) { say("Deleted ${quoted(it.title)}", Undo.Restore(listOf(id))) }
        }
    }

    override fun restore(id: String) = tap("task", id) {
        val mergeId = screen.ready().tasks[id]?.mergeId
        if (mergeId != null) {
            undoMerge(mergeId)
        } else {
            repository.restore(listOf(id), now()).forEach { restored ->
                showIfChanged(restored) { say("Restored ${quoted(it.title)}", Undo.Delete(listOf(id))) }
            }
        }
    }

    override fun undo(notice: Notice) {
        val undo = notice.undo ?: return
        tap("undo", notice.id) {
            if (notice.id in undone) return@tap
            try {
                reverse(undo)
                undone += notice.id
            } catch (problem: Problem) {
                // When the phone could not save, nothing has changed and trying again may work, so the button stays.
                messages.report(problem, undo.takeIf { problem.kind == Problem.Kind.STORAGE || problem.kind == Problem.Kind.NO_SPACE })
            }
        }
    }

    private suspend fun reverse(undo: Undo) {
        when (undo) {
            is Undo.Reopen -> showIfChanged(repository.reopen(undo.id, now())) { say("Reopened ${quoted(it.title)}") }
            is Undo.Complete -> showIfChanged(repository.complete(undo.id, now())) { say("Completed ${quoted(it.title)}") }
            is Undo.Restore -> {
                val restored = repository.restore(undo.ids, now())
                screen.showTasks(restored)
                say("Restored ${named(restored)}")
            }
            is Undo.Delete -> {
                val deleted = repository.delete(undo.ids, now())
                screen.showTasks(deleted)
                say("Deleted ${named(deleted)}")
            }
            is Undo.UndoMerge -> undoMerge(undo.mergeId)
            is Undo.ForgetKeepBoth -> {
                val pairs = undo.pairs.map { it.pair }
                repository.forgetKeepBoth(pairs)
                screen.forgetKept(pairs)
                say("Back in possible duplicates")
            }
        }
    }

    private suspend fun undoMerge(mergeId: String) {
        val result = repository.undoMerge(mergeId, now())
        screen.showTasks(result.tasks)
        val target = quoted(result.tasks.first().title)
        say(if (result.targetRestored) "Merge undone" else "Merge undone. Later changes to $target were left in place.")
    }

    override fun setDensity(density: Density) = changeSettings { it.copy(density = density) }
    override fun setTheme(theme: ThemeChoice) = changeSettings { it.copy(theme = theme) }

    override fun setLook(look: Look) = changeSettings { it.copy(look = look) }
    override fun setReminders(change: (ReminderSettings) -> ReminderSettings) = changeSettings { it.copy(reminders = change(it.reminders)) }

    private fun changeSettings(change: (Settings) -> Settings) {
        // Takes its place in the queue before returning, so that the last of several quick taps wins.
        scope.launch(start = CoroutineStart.UNDISPATCHED) {
            turn.withLock {
                reportingProblems {
                    val before = screen.ready().settings
                    val settings = change(before)
                    if (settings == before) return@reportingProblems
                    repository.saveSettings(settings)
                    screen.showSettings(settings)
                }
            }
        }
    }

    // Adding and editing

    override suspend fun add(id: String, draft: TaskDraft): SaveResult = once("add", id) {
        val project = projectToMake(draft.newProjectName)
        val fields = validated(draft.fields).inProject(project)
        val existing = screen.ready().tasks[id]
        if (existing != null) {
            // Added by an earlier press. That is only a success if it holds what is being saved now.
            if (existing.fields == fields) return@once
            throw Problem(Problem.Kind.CONFLICT, "This task was already added. Close this and open the task to change it.")
        }
        val added = repository.insert(listOf(newTask(id, fields, now())), listOfNotNull(project), finishesDraft = true)
        screen.showTasks(added, project)
        val isToday = groupOf(added.single(), screen.moment()) == Group.TODAY
        say(if (isToday) "Added to Today" else "Added", Undo.Delete(listOf(id)))
        drafts.save(null)
    }.await()

    override suspend fun edit(original: Task, draft: TaskDraft): SaveResult =
        once("edit", listOf(original.id, original.revision, draft)) {
            val project = projectToMake(draft.newProjectName)
            val fields = validated(draft.fields).inProject(project)
            val saved = repository.update(original.id, fields, original.revision, now(), project)
            showIfChanged(saved, project) { say("Changes saved") }
        }.await()

    override suspend fun addAll(lines: List<BulkLine>, newProjectName: String?): SaveResult {
        val selected = lines.filter { it.selected && it.error == null }
        return once("addAll", selected.map { it.id }) {
            if (selected.isEmpty()) throw Problem(Problem.Kind.INVALID, "Select at least one task to add.")
            val waiting = selected.filter { it.id !in screen.ready().tasks }
            if (waiting.isEmpty()) return@once
            val project = projectToMake(newProjectName)
            val at = now()
            val tasks = waiting.mapIndexed { index, line ->
                // A millisecond apart, because tasks that are otherwise equal are listed oldest first.
                newTask(line.id, line.fields.inProject(project), at.plusMillis(index.toLong()))
            }
            val added = repository.insert(tasks, listOfNotNull(project))
            screen.showTasks(added, project)
            say("Added ${taskCount(added.size)}", Undo.Delete(added.map { it.id }))
        }.await()
    }

    override suspend fun eraseDeleted(): SaveResult = once("erase") {
        screen.ready()
        val erased = repository.eraseDeleted()
        if (erased.isEmpty()) return@once
        screen.removeTasks(erased)
        say("Permanently deleted ${taskCount(erased.size)}")
    }.await()

    // Duplicates

    override suspend fun findMatches(fields: TaskFields, ignoreId: String?): List<Match> =
        screen.askDetector { it.matches(fields, ignoreId) }

    override suspend fun previewBulk(text: String, options: BulkOptions): BulkPreview =
        screen.askDetector { app.tidytasks.core.bulk.previewBulk(text, options, it, makeId) }

    override suspend fun keepBoth(item: DuplicateItem): SaveResult = once("keepBoth", item.id) {
        requireCurrent(item.tasks)
        val keys = item.tasks.associate { it.id to contentKeyOf(it) }
        val pairs = item.tasks.flatMapIndexed { index, task ->
            item.tasks.drop(index + 1).map { other ->
                val pair = TaskPair.of(task.id, other.id)
                KeptPair(pair, keys.getValue(pair.first), keys.getValue(pair.second))
            }
        }
        repository.keepBoth(pairs, now())
        screen.showKept(item, pairs)
        say(if (item.tasks.size == 2) "Kept both tasks" else "Kept all ${item.tasks.size} tasks", Undo.ForgetKeepBoth(pairs))
    }.await()

    override suspend fun keepOnly(keep: Task, others: List<Task>): SaveResult {
        val unwanted = others.filter { it.id != keep.id }
        return once("keepOnly", listOf(keep) + unwanted) {
            if (unwanted.isEmpty()) throw Problem(Problem.Kind.INVALID, "Choose at least two different tasks.")
            // Without this, a task deleted elsewhere could be "kept" while the last copy of it is deleted.
            requireCurrent(unwanted + keep)
            screen.showTasks(repository.delete(unwanted.map { it.id }, now()))
            say("Kept ${quoted(keep.title)} and deleted ${taskCount(unwanted.size)}", Undo.Restore(unwanted.map { it.id }))
        }.await()
    }

    override suspend fun merge(plan: MergePlan): SaveResult =
        once("merge", listOf(plan.target, plan.sources, plan.result)) {
            screen.ready()
            val result = plan.result ?: throw Problem(Problem.Kind.INVALID, "Choose what to keep for each difference first.")
            val mergeId = makeId()
            val merged = repository.merge(
                MergeCommand(mergeId, plan.target, validated(result), plan.createdAt, plan.sources, now()),
            )
            screen.showTasks(merged)
            say("Merged ${taskCount(merged.size)} into ${quoted(merged.first().title)}", Undo.UndoMerge(mergeId))
        }.await()

    private fun requireCurrent(seen: List<Task>) {
        val tasks = screen.ready().tasks
        if (seen.any { tasks[it.id] != it || !it.isActive }) {
            throw Problem(Problem.Kind.CONFLICT, "One of these tasks changed while you were looking, so nothing was changed. Go back and try again.")
        }
    }

    // Projects

    override suspend fun addProject(name: String): SaveResult = once("addProject", normalise(name)) {
        val project = Project(makeId(), validatedProjectName(name), now())
        if (projectNamed(project.name) != null) {
            throw Problem(Problem.Kind.INVALID, "You already have a project with that name.")
        }
        screen.showProject(repository.addProject(project))
    }.await()

    override suspend fun renameProject(id: String, name: String): SaveResult = once("renameProject", id to name) {
        screen.ready()
        screen.showProject(repository.renameProject(id, validatedProjectName(name)))
    }.await()

    override suspend fun deleteProject(id: String): SaveResult = once("deleteProject", id) {
        val project = screen.ready().projects[id] ?: return@once
        screen.removeProject(id, freed = repository.deleteProject(id, now()))
        say("Deleted project ${quoted(project.name)}")
    }.await()

    /** The project to make while saving, or the one that already has that name. Null when none was asked for. */
    private fun projectToMake(name: String?): Project? {
        if (name == null) return null
        val clean = validatedProjectName(name)
        return projectNamed(clean) ?: Project(makeId(), clean, now())
    }

    private fun projectNamed(name: String): Project? =
        screen.ready().projects.values.find { normalise(it.name) == normalise(name) }

    private fun TaskFields.inProject(project: Project?) = if (project == null) this else copy(projectId = project.id)

    // Shared by every action

    private fun once(name: String, about: Any? = null, change: suspend () -> Unit): Deferred<SaveResult> =
        actions.once(Action(name, about), change)

    /** A one-tap action has no form to show its problem in, so the problem becomes a notice. */
    private fun tap(name: String, about: Any, change: suspend () -> Unit) {
        once(name, about) { reportingProblems { screen.ready(); change() } }
    }

    private suspend fun reportingProblems(change: suspend () -> Unit) {
        try {
            change()
        } catch (problem: Problem) {
            messages.report(problem)
        }
    }

    /** Shows [task] and then does [then], unless it is stored just as it was already shown. */
    private suspend fun showIfChanged(task: Task, newProject: Project? = null, then: (Task) -> Unit) {
        if (screen.ready().tasks[task.id] == task) return
        screen.showTasks(listOf(task), newProject)
        then(task)
    }

    private fun say(text: String, undo: Undo? = null) = messages.say(text, undo)

    /** The time to store, at the precision it is stored with. */
    private fun now(): Instant = clock.instant().truncatedTo(ChronoUnit.MILLIS)
}
