package app.tidytasks.core.data

import app.tidytasks.core.model.Priority
import app.tidytasks.core.model.Problem
import app.tidytasks.core.model.Task
import app.tidytasks.core.model.TaskFields
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.test.runTest
import org.junit.Rule
import org.junit.rules.TemporaryFolder

class MergeStorageTest {
    @get:Rule
    val folder = TemporaryFolder()

    private val driver = ScriptedDriver()
    private val repository by lazy {
        SqliteTaskRepository(driver, File(folder.root, "tasks.db").path, Dispatchers.Unconfined)
    }

    private val early = NOON.minusSeconds(3600)
    private val target = task("t", "Buy milk", "Two pints", projectId = "p")
    private val sourceA = task("a", "buy milk", "From the corner shop", due = TODAY, createdAt = early)
    private val sourceB = task("b", "Buy  milk", priority = Priority.HIGH)
    private val result = TaskFields("Buy milk", "Two pints\nFrom the corner shop", TODAY, null, Priority.HIGH, "p")

    private suspend fun storeTasks() = repository.insert(listOf(target, sourceA, sourceB, task("x")), listOf(project("p", "Home")))

    private fun command(id: String = "m1", target: Task = this.target, sources: List<Task> = listOf(sourceA, sourceB)) =
        MergeCommand(id, target, result, early, sources, LATER)

    @Test
    fun `a merge updates the kept task and sets the others aside`() = runTest {
        storeTasks()

        val merged = repository.merge(command())

        assertEquals(listOf("t", "a", "b"), merged.map { it.id })
        assertEquals(target.copy(fields = result, createdAt = early, updatedAt = LATER, revision = 2), merged.first())
        merged.drop(1).forEach {
            assertEquals(LATER, it.deletedAt)
            assertEquals("m1", it.mergeId)
        }
        assertEquals((merged + task("x")).toSet(), repository.load().tasks.toSet())
    }

    @Test
    fun `a merge is refused when any task changed, was completed or was deleted, and nothing changes`() = runTest {
        storeTasks()
        repository.update("b", TaskFields("Buy oat milk"), 1, LATER)
        assertMergeRefused(command())
        assertMergeRefused(command(sources = listOf(sourceA, repository.complete("b", LATER))))
        assertMergeRefused(command(sources = listOf(sourceA, repository.delete(listOf("b"), LATER).single())))
        assertMergeRefused(command(target = target.copy(revision = 7), sources = listOf(sourceA)))
        assertMergeRefused(command(sources = listOf(sourceA, task("missing"))))
    }

    private suspend fun assertMergeRefused(command: MergeCommand) {
        val before = repository.load()
        assertProblem(Problem.Kind.CONFLICT) { repository.merge(command) }
        assertEquals(before, repository.load())
    }

    @Test
    fun `a merge needs two different tasks`() = runTest {
        storeTasks()
        assertProblem(Problem.Kind.INVALID) { repository.merge(command(sources = emptyList())) }
        assertProblem(Problem.Kind.INVALID) { repository.merge(command(sources = listOf(target))) }
        assertProblem(Problem.Kind.INVALID) { repository.merge(command(sources = listOf(sourceA, sourceA))) }
    }

    @Test
    fun `a merge that fails half way leaves nothing behind and works when tried again`() = runTest {
        storeTasks()
        val before = repository.load()
        val updatesBefore = driver.count("UPDATE tasks")
        // The kept task and the first source are already written when the second source fails.
        driver.failOnce("UPDATE tasks", count = 3)

        assertProblem(Problem.Kind.STORAGE) { repository.merge(command()) }

        assertEquals(3, driver.count("UPDATE tasks") - updatesBefore)
        assertEquals(before, repository.load())
        assertProblem(Problem.Kind.CONFLICT) { repository.undoMerge("m1", LATER) }
        assertEquals(result, repository.merge(command()).first().fields)
    }

    @Test
    fun `undoing a merge puts every task back`() = runTest {
        storeTasks()
        repository.merge(command())

        val undone = repository.undoMerge("m1", LATER.plusSeconds(5))

        assertTrue(undone.targetRestored)
        assertEquals(listOf(target, sourceA, sourceB).map { it.fields }, undone.tasks.map { it.fields })
        assertEquals(listOf(NOON, early, NOON), undone.tasks.map { it.createdAt })
        assertTrue(undone.tasks.all { it.isActive && it.mergeId == null && it.revision == 3L })
        assertProblem(Problem.Kind.CONFLICT) { repository.undoMerge("m1", LATER) }
    }

    @Test
    fun `undoing a merge keeps later edits to the kept task and still brings the others back`() = runTest {
        storeTasks()
        repository.merge(command())
        val edited = repository.update("t", result.copy(title = "Buy milk and eggs"), 2, LATER)

        val undone = repository.undoMerge("m1", LATER.plusSeconds(5))

        assertFalse(undone.targetRestored)
        assertEquals(edited, undone.tasks.first())
        assertEquals(edited, repository.task("t"))
        assertTrue(repository.task("a").isActive && repository.task("b").isActive)
    }

    @Test
    fun `completing the kept task is not an edit`() = runTest {
        storeTasks()
        repository.merge(command())
        repository.complete("t", LATER)

        val undone = repository.undoMerge("m1", LATER.plusSeconds(5))

        assertTrue(undone.targetRestored)
        assertEquals(target.fields, undone.tasks.first().fields)
        assertTrue(undone.tasks.first().isCompleted)
    }

    @Test
    fun `tasks come back without a project that was deleted after the merge`() = runTest {
        storeTasks()
        repository.merge(command())
        repository.deleteProject("p", LATER)

        val undone = repository.undoMerge("m1", LATER.plusSeconds(5))

        assertTrue(undone.targetRestored)
        assertEquals(target.fields.copy(projectId = null), undone.tasks.first().fields)
    }

    @Test
    fun `a merged task cannot be restored on its own`() = runTest {
        storeTasks()
        repository.merge(command())
        repository.delete(listOf("x"), LATER)
        val before = repository.load()

        val problem = assertProblem(Problem.Kind.INVALID) { repository.restore(listOf("x", "a"), LATER) }

        assertTrue("Undo the merge" in problem.message)

        assertEquals(before, repository.load())
    }

    @Test
    fun `merges into one task can be undone in any order and the original comes back`() {
        for (order in listOf("123", "132", "213", "231", "312", "321")) runTest {
            val repository = SqliteTaskRepository(ScriptedDriver(), File(folder.root, "$order.db").path, Dispatchers.Unconfined)
            val kept = target.copy(fields = target.fields.copy(projectId = null))
            val sources = listOf("1", "2", "3").map { task(it, "Buy milk", "Notes $it") }
            repository.insert(sources + kept)
            for (source in sources) {
                val now = repository.task("t")
                val fields = now.fields.copy(notes = source.notes)
                repository.merge(MergeCommand(source.id, now, fields, now.createdAt.minusSeconds(60), listOf(source), LATER))
            }

            order.dropLast(1).forEach { repository.undoMerge("$it", LATER) }
            assertTrue(repository.undoMerge(order.takeLast(1), LATER).targetRestored, order)

            val tasks = repository.load().tasks.associateBy { it.id }
            assertEquals((sources + kept).map { it.fields }, listOf("1", "2", "3", "t").map { tasks.getValue(it).fields }, order)
            assertEquals(kept.createdAt, tasks.getValue("t").createdAt, order)
            assertTrue(tasks.values.all { it.isActive }, order)
        }
    }

    @Test
    fun `undoing the first of two merges leaves the kept task as the second made it`() = runTest {
        storeTasks()
        val kept = repository.merge(command("m1", sources = listOf(sourceA))).first()
        val again = repository.merge(MergeCommand("m2", kept, result.copy(title = "Milk"), early, listOf(sourceB), LATER)).first()

        val undone = repository.undoMerge("m1", LATER)

        assertFalse(undone.targetRestored)
        assertEquals(again, repository.task("t"))
        assertTrue(repository.task("a").isActive)
    }

    @Test
    fun `an edit between two merges is what undoing the second goes back to`() = runTest {
        storeTasks()
        repository.merge(command("m1", sources = listOf(sourceA)))
        val edited = repository.update("t", result.copy(title = "Buy milk and eggs"), 2, LATER)
        repository.merge(MergeCommand("m2", edited, result, early, listOf(sourceB), LATER))

        repository.undoMerge("m1", LATER)
        assertTrue(repository.undoMerge("m2", LATER).targetRestored)

        assertEquals(edited.fields, repository.task("t").fields)
    }

    @Test
    fun `a kept task can be merged again, and each merge undone`() = runTest {
        storeTasks()
        val kept = repository.merge(command("m1", sources = listOf(sourceA))).first()
        repository.merge(MergeCommand("m2", sourceB, result, early, listOf(kept), LATER))

        assertTrue(repository.undoMerge("m2", LATER).targetRestored)
        assertEquals(result, repository.task("t").fields)
        assertTrue(repository.undoMerge("m1", LATER).targetRestored)

        val tasks = repository.load().tasks.associateBy { it.id }
        assertEquals(listOf(target, sourceA, sourceB).map { it.fields }, listOf("t", "a", "b").map { tasks.getValue(it).fields })
        assertTrue(tasks.values.all { it.isActive })
    }

    @Test
    fun `erasing merged tasks makes the merge final and leaves the kept task alone`() = runTest {
        storeTasks()
        val kept = repository.merge(command()).first()

        assertEquals(setOf("a", "b"), repository.eraseDeleted())

        assertEquals(kept, repository.task("t"))
        assertProblem(Problem.Kind.CONFLICT) { repository.undoMerge("m1", LATER) }
        assertNoText("corner shop", except = kept.notes)
    }

    @Test
    fun `erasing works when the kept task was deleted as well`() = runTest {
        storeTasks()
        repository.merge(command())
        repository.delete(listOf("t"), LATER)

        assertEquals(setOf("t", "a", "b"), repository.eraseDeleted())

        assertEquals(listOf("x"), repository.load().tasks.map { it.id })
        assertNoText("corner shop", except = "")
        assertNull(repository.load().tasks.single().mergeId)
    }

    /** The only copies of [text] left in the file are the ones in [except]. */
    private fun assertNoText(text: String, except: String) {
        val stored = File(folder.root, "tasks.db").readText(Charsets.ISO_8859_1)
        assertEquals(except.windowed(text.length).count { it == text }, stored.windowed(text.length).count { it == text })
    }
}
