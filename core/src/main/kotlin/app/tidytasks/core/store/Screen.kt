package app.tidytasks.core.store

import app.tidytasks.core.data.StoredData
import app.tidytasks.core.duplicates.DuplicateDetector
import app.tidytasks.core.duplicates.DuplicateItem
import app.tidytasks.core.model.KeptPair
import app.tidytasks.core.model.Problem
import app.tidytasks.core.model.Project
import app.tidytasks.core.model.Settings
import app.tidytasks.core.model.Task
import app.tidytasks.core.model.TaskPair
import app.tidytasks.core.rules.Moment
import app.tidytasks.core.rules.groupTasks
import app.tidytasks.core.rules.nextChange
import java.time.Clock
import java.time.Duration
import java.time.Instant
import java.time.ZoneId
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/**
 * Turns stored tasks into the state on screen, and keeps that right as time passes.
 *
 * Every function that changes the state is called while holding [turn], so a change never works from an old state.
 */
internal class Screen(
    private val clock: Clock,
    private val zone: () -> ZoneId,
    private val scope: CoroutineScope,
    private val compute: CoroutineDispatcher,
    private val turn: Mutex,
    detectorFor: (Collection<Task>) -> DuplicateDetector,
) {
    private val shown = MutableStateFlow<AppState>(AppState.Loading)
    val state: StateFlow<AppState> = shown.asStateFlow()

    private val checks = DuplicateChecks(scope, compute, detectorFor)
    private var kept: Map<TaskPair, KeptPair> = emptyMap()

    @Volatile
    private var nextRegroup: Instant = Instant.MAX

    fun moment() = Moment(clock.instant(), zone())

    fun ready(): AppState.Ready = when (val now = shown.value) {
        is AppState.Ready -> now
        is AppState.Failed -> throw now.problem
        AppState.Loading -> throw Problem(Problem.Kind.STORAGE, "Your tasks are still opening. Try again in a moment.")
    }

    fun showLoading() {
        shown.value = AppState.Loading
    }

    fun showFailure(problem: Problem) {
        shown.value = AppState.Failed(problem)
    }

    suspend fun open(data: StoredData) {
        kept = data.keptPairs.associateBy { it.pair }
        show(data.tasks.associateBy { it.id }, data.projects.associateBy { it.id }, data.settings, duplicates = null)
        scope.launch { followClock() }
    }

    // Changes

    /** [newProject] is one the tasks may have been stored with. */
    suspend fun showTasks(changed: List<Task>, newProject: Project? = null) {
        val ready = ready()
        // The repository prefers an existing project of the same name, and then the new one was never stored.
        val made = newProject?.takeIf { new -> changed.any { it.projectId == new.id } }
        val projects = if (made == null) ready.projects else ready.projects + (made.id to made)
        show(ready.tasks + changed.associateBy { it.id }, projects, ready.settings, ready.duplicates)
    }

    suspend fun removeTasks(ids: Set<String>) {
        val ready = ready()
        kept = kept.filterKeys { it.first !in ids && it.second !in ids }
        show(ready.tasks - ids, ready.projects, ready.settings, ready.duplicates)
    }

    fun showProject(project: Project) {
        val ready = ready()
        shown.value = ready.copy(projects = ready.projects + (project.id to project))
    }

    suspend fun removeProject(id: String, freed: List<Task>) {
        val ready = ready()
        val tasks = if (freed.isEmpty()) ready.tasks else ready.tasks + freed.associateBy { it.id }
        show(tasks, ready.projects - id, ready.settings, ready.duplicates)
    }

    fun showSettings(settings: Settings) {
        shown.value = ready().copy(settings = settings)
    }

    fun showKept(item: DuplicateItem, pairs: List<KeptPair>) {
        val ready = ready()
        kept = kept + pairs.associateBy { it.pair }
        shown.value = ready.copy(duplicates = ready.duplicates?.filter { it.id != item.id })
        checkDuplicates()
    }

    fun forgetKept(pairs: List<TaskPair>) {
        kept = kept - pairs.toSet()
        checkDuplicates()
    }

    private suspend fun show(
        tasks: Map<String, Task>,
        projects: Map<String, Project>,
        settings: Settings,
        duplicates: List<DuplicateItem>?,
    ) {
        val before = (shown.value as? AppState.Ready)?.tasks
        val now = moment()
        shown.value = withContext(compute) {
            nextRegroup = nextChange(tasks.values, now)
            AppState.Ready(
                now = now,
                tasks = tasks,
                projects = projects,
                groups = groupTasks(tasks.values, now),
                // Until the next check has finished, leave out whatever is no longer as that check saw it.
                duplicates = duplicates?.filter { item -> item.tasks.all { tasks[it.id] == it } },
                deleted = tasks.values.filter { it.isDeleted }.sortedWith(NEWEST_DELETED_FIRST),
                settings = settings,
            )
        }
        if (tasks !== before) checkDuplicates()
    }

    // Duplicates

    suspend fun <T> askDetector(question: (DuplicateDetector) -> T): T =
        checks.ask((shown.value as? AppState.Ready)?.tasks.orEmpty(), question)

    private fun checkDuplicates() {
        val tasks = ready().tasks
        val decisions = kept
        checks.review(tasks, decisions.values) { items ->
            turn.withLock {
                val ready = ready()
                if (ready.tasks === tasks && kept === decisions) shown.value = ready.copy(duplicates = items)
            }
        }
    }

    // Time

    private suspend fun followClock(): Nothing = shown.collectLatest {
        while (it is AppState.Ready) {
            // Never a long wait, because the phone's clock may be changed in the meantime.
            val wait = minOf(Duration.between(clock.instant(), nextRegroup), LONGEST_WAIT)
            delay(wait.toMillis().coerceAtLeast(1))
            refresh()
        }
    }

    /** Groups again if the day, the timezone or a deadline has passed since the last time. */
    suspend fun refresh() = turn.withLock {
        val ready = shown.value as? AppState.Ready ?: return@withLock
        val now = moment()
        val wentBack = now.instant < ready.now.instant
        if (now.zone != ready.now.zone || wentBack || now.instant >= nextRegroup) {
            show(ready.tasks, ready.projects, ready.settings, ready.duplicates)
        }
    }

    private companion object {
        val LONGEST_WAIT: Duration = Duration.ofMinutes(1)
        val NEWEST_DELETED_FIRST: Comparator<Task> = compareByDescending<Task> { it.deletedAt }.thenBy { it.id }
    }
}
