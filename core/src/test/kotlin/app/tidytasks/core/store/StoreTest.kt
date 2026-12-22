package app.tidytasks.core.store

import app.tidytasks.core.data.NOON
import app.tidytasks.core.data.ScriptedDriver
import app.tidytasks.core.data.SqliteTaskRepository
import app.tidytasks.core.duplicates.Due
import app.tidytasks.core.duplicates.DuplicateDetector
import app.tidytasks.core.duplicates.DuplicateItem
import app.tidytasks.core.duplicates.FieldChoice
import app.tidytasks.core.duplicates.Match
import app.tidytasks.core.duplicates.MatchLevel
import app.tidytasks.core.duplicates.MergeField
import app.tidytasks.core.duplicates.MergePlan
import app.tidytasks.core.model.KeptPair
import app.tidytasks.core.model.Priority
import app.tidytasks.core.model.Problem
import app.tidytasks.core.model.Project
import app.tidytasks.core.model.Task
import app.tidytasks.core.model.TaskFields
import app.tidytasks.core.model.TaskPair
import app.tidytasks.core.rules.normalise
import java.io.File
import java.time.Clock
import java.time.Duration
import java.time.Instant
import java.time.ZoneId
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Rule
import org.junit.rules.TemporaryFolder

/** A store over a real file, on virtual time. The clock moves only as the test moves it. */
@OptIn(ExperimentalCoroutinesApi::class)
abstract class StoreTest {
    @get:Rule
    val folder = TemporaryFolder()

    protected val driver = ScriptedDriver()

    protected inner class App(private val test: TestScope, startsAt: Instant) {
        var zone: ZoneId = ZoneId.of("UTC")

        /** How far someone has moved the phone's clock by hand. */
        var clockMoved: Duration = Duration.ZERO
        private var ids = 0
        private val dispatcher = StandardTestDispatcher(test.testScheduler)

        val clock = object : Clock() {
            override fun instant(): Instant = startsAt.plusMillis(test.currentTime).plus(clockMoved)
            override fun getZone(): ZoneId = error("The store asks for the zone separately")
            override fun withZone(zone: ZoneId): Clock = this
        }
        val repository = SqliteTaskRepository(driver, File(folder.root, "tasks.db").path, dispatcher)
        val store = DefaultTaskStore(
            repository, clock, { zone }, test.backgroundScope, dispatcher, ::SameTitleDetector, { "new-${++ids}" }, ::keyOf,
        )
        val states = mutableListOf<AppState>()

        init {
            test.backgroundScope.launch(UnconfinedTestDispatcher(test.testScheduler)) { store.state.collect { states += it } }
        }

        val ready: AppState.Ready get() = assertIs<AppState.Ready>(store.state.value)
        val notice: Notice get() = checkNotNull(store.notices.value) { "Nothing was said" }

        fun task(id: String): Task = ready.tasks.getValue(id)

        fun settle() = test.runCurrent()

        suspend fun open(tasks: List<Task> = emptyList(), projects: List<Project> = emptyList()) {
            repository.insert(tasks, projects)
            store.start()
            settle()
            assertIs<AppState.Ready>(store.state.value)
        }

        fun undo() {
            store.undo(notice)
            settle()
        }

        /** What is on screen is what is stored, and every state shown on the way made sense. */
        suspend fun assertInStep() {
            settle()
            val stored = repository.load()
            assertEquals(stored.tasks.associateBy { it.id }, ready.tasks)
            assertEquals(stored.projects.associateBy { it.id }, ready.projects)
            assertEquals(stored.settings, ready.settings)
            states.filterIsInstance<AppState.Ready>().forEach { state ->
                val listed = state.groups.active.values.flatten() + state.groups.completed + state.deleted
                assertEquals(state.tasks.values.toSet(), listed.toSet())
                assertEquals(state.tasks.size, listed.size)
                state.duplicates.orEmpty().flatMap { it.tasks }.forEach { assertEquals(it, state.tasks[it.id]) }
            }
        }
    }

    protected fun storeTest(startsAt: Instant = NOON, test: suspend TestScope.(App) -> Unit) =
        runTest { test(App(this, startsAt)) }
}

fun keyOf(task: Task): String = "key of ${task.fields}"

/** Stands in for the real detector: tasks are duplicates when their titles match. */
class SameTitleDetector(tasks: Collection<Task>) : DuplicateDetector {
    private val active = tasks.filter { it.isActive }.sortedBy { it.id }

    override fun matches(candidate: TaskFields, ignoreId: String?): List<Match> =
        active.filter { it.id != ignoreId && normalise(it.title) == normalise(candidate.title) }
            .map { Match(it, MatchLevel.SAME, emptyList()) }

    override fun review(kept: Collection<KeptPair>): List<DuplicateItem> =
        active.groupBy { normalise(it.title) }.values
            .filter { group -> group.size > 1 && !allKept(group, kept) }
            .map { DuplicateItem(it, MatchLevel.SAME, emptyList()) }

    private fun allKept(group: List<Task>, kept: Collection<KeptPair>): Boolean {
        val tasks = group.associateBy { it.id }
        val valid = kept.filter {
            val first = tasks[it.pair.first]
            val second = tasks[it.pair.second]
            first != null && second != null && it.firstKey == keyOf(first) && it.secondKey == keyOf(second)
        }.map { it.pair }
        return group.all { a -> group.all { b -> a == b || TaskPair.of(a.id, b.id) in valid } }
    }
}

/** A plan that is already decided. */
class DecidedPlan(
    override val target: Task,
    override val sources: List<Task>,
    override val result: TaskFields?,
    override val createdAt: Instant = target.createdAt,
) : MergePlan {
    override val title = decided(target.title)
    override val due = decided(Due(target.dueDate, target.dueTime))
    override val priority: FieldChoice<Priority> = decided(target.priority)
    override val project = decided("")
    override val notes = decided(target.notes)
    override val unresolved = if (result == null) listOf(MergeField.DUE) else emptyList()

    private fun <T> decided(value: T) = FieldChoice(listOf(value), value, needsChoice = false)

    override fun withTarget(id: String) = this
    override fun withTitle(value: String) = this
    override fun withDue(value: Due) = this
    override fun withPriority(value: Priority) = this
    override fun withProject(value: String) = this
    override fun withNotes(value: String) = this
}

fun assertNotSaved(kind: Problem.Kind, result: SaveResult): Problem {
    val problem = assertIs<SaveResult.NotSaved>(result).problem
    assertEquals(kind, problem.kind, problem.message)
    return problem
}
