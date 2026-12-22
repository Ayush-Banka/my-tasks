package app.tidytasks.core.data

import app.tidytasks.core.model.Density
import app.tidytasks.core.model.KeptPair
import app.tidytasks.core.model.Priority
import app.tidytasks.core.model.Problem
import app.tidytasks.core.model.Settings
import app.tidytasks.core.model.TaskDraft
import app.tidytasks.core.model.TaskFields
import app.tidytasks.core.model.TaskPair
import app.tidytasks.core.model.ThemeChoice
import java.io.File
import java.time.LocalTime
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.test.runTest
import org.junit.Rule
import org.junit.rules.TemporaryFolder

class SqliteTaskRepositoryTest {
    @get:Rule
    val folder = TemporaryFolder()

    private val driver = ScriptedDriver()
    private val file by lazy { File(folder.root, "tasks.db") }
    private val repository by lazy { SqliteTaskRepository(driver, file.path, Dispatchers.Unconfined) }

    @AfterTest
    fun `every statement is closed`() = assertEquals(0, driver.unclosedStatements)

    @Test
    fun `everything stored is still there after the file is closed and opened again`() = runTest {
        val home = project("home", "Home")
        val full = task(
            "a", "Büro 👩‍👩‍👧 — “zahlen” שלום", "Line one\n\n  Line \"two\"", TODAY, LocalTime.of(9, 5), Priority.HIGH, "home",
        )
        val stored = repository.insert(listOf(full, task("b"), task("c")), listOf(home))
        val completed = repository.complete("b", LATER)
        val deleted = repository.delete(listOf("c"), LATER).single()
        val kept = KeptPair(TaskPair.of("a", "b"), "key a", "key b")
        repository.keepBoth(listOf(kept), LATER)
        repository.saveSettings(Settings(Density.COMPACT, ThemeChoice.DARK))
        repository.saveDraft(TaskDraft(TaskFields("Half a tho")))
        repository.close()

        val data = repository.load()

        assertEquals(full, stored.first())
        assertEquals(setOf(full, completed, deleted), data.tasks.toSet())
        assertEquals(listOf(home), data.projects)
        assertEquals(listOf(kept), data.keptPairs)
        assertEquals(Settings(Density.COMPACT, ThemeChoice.DARK), data.settings)
        assertEquals(TaskDraft(TaskFields("Half a tho")), repository.loadDraft())
    }

    @Test
    fun `a new file is empty and has the default settings`() = runTest {
        assertEquals(StoredData(emptyList(), emptyList(), emptyList(), Settings()), repository.load())
        assertNull(repository.loadDraft())
    }

    @Test
    fun `text that looks like SQL is only ever text`() = runTest {
        val title = "'); DROP TABLE tasks; -- ?1 %s"
        repository.insert(listOf(task("a' OR '1'='1", title, notes = "\"; DELETE FROM tasks")))
        repository.insert(listOf(task("b")))

        repository.delete(listOf("a' OR '1'='1"), LATER)

        assertEquals(listOf(title), repository.load().tasks.filter { it.isDeleted }.map { it.title })
        assertTrue(repository.task("b").isActive)
    }

    @Test
    fun `two tasks may have the same title`() = runTest {
        repository.insert(listOf(task("a", "Call mum"), task("b", "Call mum")))
        assertEquals(2, repository.load().tasks.size)
    }

    @Test
    fun `adding a task with an id already stored leaves the stored one as it is`() = runTest {
        repository.insert(listOf(task("a", "First")))
        val edited = repository.update("a", TaskFields("Edited"), 1, LATER)

        val again = repository.insert(listOf(task("a", "First"), task("b")), listOf(project("p", "Unused")))

        assertEquals(edited, again.first())
        assertEquals(listOf("a", "b"), again.map { it.id })
        assertEquals(2, repository.load().tasks.size)
    }

    @Test
    fun `one task that cannot be stored stops the whole batch`() = runTest {
        assertProblem(Problem.Kind.INVALID) {
            repository.insert(listOf(task("a"), task("b", title = "  ")), listOf(project("p", "Home")))
        }
        assertProblem(Problem.Kind.INVALID) { repository.insert(listOf(task("a"), task("b", time = LocalTime.NOON))) }

        assertEquals(emptyList(), repository.load().tasks)
        assertEquals(emptyList(), repository.load().projects)
    }

    @Test
    fun `a new project whose name is already used becomes the existing project`() = runTest {
        repository.addProject(project("home", "Home"))

        val added = repository.insert(listOf(task("a", projectId = "new")), listOf(project("new", " HOME ")))
        val moved = repository.insert(listOf(task("b"))).single().let {
            repository.update("b", it.fields.copy(projectId = "other"), 1, LATER, project("other", "home"))
        }

        assertEquals("home", added.single().projectId)
        assertEquals("home", moved.projectId)
        assertEquals(project("home", "Home"), repository.addProject(project("third", "hOME")))
        assertEquals(listOf(project("home", "Home")), repository.load().projects)
    }

    @Test
    fun `a task cannot be put in a project that is gone`() = runTest {
        repository.insert(listOf(task("a")))
        assertProblem(Problem.Kind.INVALID) { repository.insert(listOf(task("b", projectId = "gone"))) }
        assertProblem(Problem.Kind.INVALID) { repository.update("a", TaskFields("A", projectId = "gone"), 1, LATER) }
        assertEquals(listOf(task("a")), repository.load().tasks)
    }

    @Test
    fun `an edit replaces the fields and moves the revision on`() = runTest {
        repository.insert(listOf(task("a", due = TODAY, time = LocalTime.NOON)))

        val edited = repository.update("a", TaskFields("New", "Notes", priority = Priority.LOW), 1, LATER)

        assertEquals(task("a").copy(fields = TaskFields("New", "Notes", priority = Priority.LOW), updatedAt = LATER, revision = 2), edited)
        assertEquals(edited, repository.task("a"))
    }

    @Test
    fun `an edit that changes nothing is not a change`() = runTest {
        val stored = repository.insert(listOf(task("a"))).single()
        assertEquals(stored, repository.update("a", stored.fields, 1, LATER))
    }

    @Test
    fun `an edit made from an old copy is refused and the stored task stays`() = runTest {
        repository.insert(listOf(task("a")))
        val edited = repository.update("a", TaskFields("Newer"), 1, LATER)

        assertProblem(Problem.Kind.CONFLICT) {
            repository.update("a", TaskFields("From an old copy"), 1, LATER, project("p", "Home"))
        }
        assertProblem(Problem.Kind.CONFLICT) { repository.update("missing", TaskFields("X"), 1, LATER) }

        assertEquals(edited, repository.task("a"))
        assertEquals(emptyList(), repository.load().projects)
    }

    @Test
    fun `a deleted task cannot be edited, completed or reopened`() = runTest {
        repository.insert(listOf(task("a")))
        val deleted = repository.delete(listOf("a"), LATER).single()

        assertProblem(Problem.Kind.CONFLICT) { repository.update("a", TaskFields("X"), deleted.revision, LATER) }
        assertProblem(Problem.Kind.CONFLICT) { repository.complete("a", LATER) }
        assertProblem(Problem.Kind.CONFLICT) { repository.reopen("a", LATER) }

        assertEquals(deleted, repository.task("a"))
    }

    @Test
    fun `completing twice keeps the first time, and reopening clears it`() = runTest {
        repository.insert(listOf(task("a")))
        val first = repository.complete("a", LATER)
        val second = repository.complete("a", LATER.plusSeconds(5))
        val reopened = repository.reopen("a", LATER.plusSeconds(9))

        assertEquals(LATER, first.completedAt)
        assertEquals(first, second)
        assertNull(reopened.completedAt)
        assertEquals(3, reopened.revision)
        assertEquals(reopened, repository.reopen("a", LATER.plusSeconds(20)))
    }

    @Test
    fun `a deleted task comes back as it was, still completed`() = runTest {
        repository.insert(listOf(task("a"), task("b")))
        repository.complete("a", LATER)

        val deleted = repository.delete(listOf("a", "b", "missing"), LATER)
        val deletedAgain = repository.delete(listOf("a"), LATER.plusSeconds(5)).single()
        val restored = repository.restore(listOf("a", "b"), LATER.plusSeconds(9))

        assertEquals(listOf("a", "b"), deleted.map { it.id })
        assertEquals(LATER, deletedAgain.deletedAt)
        assertTrue(restored.first().isCompleted)
        assertTrue(restored.last().isActive)
        assertProblem(Problem.Kind.CONFLICT) { repository.restore(listOf("missing"), LATER) }
    }

    @Test
    fun `renaming a project refuses a name in use but allows new capitals`() = runTest {
        repository.addProject(project("home", "Home"))
        repository.addProject(project("work", "Work"))

        val problem = assertProblem(Problem.Kind.INVALID) { repository.renameProject("work", "HOME") }
        assertTrue("name" in problem.message)
        assertEquals("HOME", repository.renameProject("home", "HOME").name)
        assertProblem(Problem.Kind.CONFLICT) { repository.renameProject("missing", "Garden") }

        assertEquals(setOf("HOME", "Work"), repository.load().projects.map { it.name }.toSet())
        repository.renameProject("home", "House")
        assertEquals("new", repository.addProject(project("new", "Home")).id)
    }

    @Test
    fun `deleting a project keeps its tasks, including the deleted ones`() = runTest {
        repository.insert(
            listOf(task("a", projectId = "p"), task("b", projectId = "p"), task("c")),
            listOf(project("p", "Home")),
        )
        repository.delete(listOf("b"), LATER)

        val freed = repository.deleteProject("p", LATER)

        assertEquals(setOf("a", "b"), freed.map { it.id }.toSet())
        assertTrue(freed.all { it.projectId == null })
        assertEquals(emptyList(), repository.load().projects)
        assertEquals(listOf(null, null, null), repository.load().tasks.map { it.projectId })
        assertNull(repository.restore(listOf("b"), LATER).single().projectId)
        assertEquals(emptyList(), repository.deleteProject("p", LATER))
    }

    @Test
    fun `erasing removes deleted tasks for good, down to the text in the file`() = runTest {
        repository.insert(listOf(task("a", "Zanzibar secret", "Quetzal note"), task("b", "Keep me"), task("c", "Also kept")))
        repository.keepBoth(listOf(kept("a", "b"), kept("b", "c")), LATER)
        repository.delete(listOf("a"), LATER)
        assertTrue("Zanzibar" in file.readText(Charsets.ISO_8859_1))

        assertEquals(setOf("a"), repository.eraseDeleted())
        assertEquals(emptySet(), repository.eraseDeleted())

        assertEquals(setOf("b", "c"), repository.load().tasks.map { it.id }.toSet())
        assertEquals(listOf(kept("b", "c")), repository.load().keptPairs)
        folder.root.listFiles().orEmpty().forEach {
            assertFalse("Zanzibar" in it.readText(Charsets.ISO_8859_1), "Erased title is still in ${it.name}")
            assertFalse("Quetzal" in it.readText(Charsets.ISO_8859_1), "Erased notes are still in ${it.name}")
        }
        assertTrue("Keep me" in file.readText(Charsets.ISO_8859_1))
    }

    @Test
    fun `a keep both decision can be updated and forgotten`() = runTest {
        repository.insert(listOf(task("a"), task("b")))
        repository.keepBoth(listOf(KeptPair(TaskPair.of("b", "a"), "old", "old")), NOON)
        repository.keepBoth(listOf(kept("a", "b")), LATER)
        assertEquals(listOf(kept("a", "b")), repository.load().keptPairs)

        repository.forgetKeepBoth(listOf(TaskPair.of("a", "b")))
        assertEquals(emptyList(), repository.load().keptPairs)
        assertProblem(Problem.Kind.CONFLICT) { repository.keepBoth(listOf(kept("a", "missing")), LATER) }
    }

    @Test
    fun `a draft is stored exactly as typed until it is cleared`() = runTest {
        repository.addProject(project("p", "Home"))
        val fields = TaskFields("  Buy  ", "\n\n- ", null, LocalTime.of(7, 0), Priority.MEDIUM, "p")
        val draft = TaskDraft(fields, newProjectName = " Gard")
        val withoutProject = draft.copy(fields = fields.copy(projectId = null))
        repository.saveDraft(TaskDraft(TaskFields("")))
        repository.saveDraft(draft)
        assertEquals(draft, repository.loadDraft())

        repository.deleteProject("p", LATER)
        assertEquals(withoutProject, repository.loadDraft())
        repository.saveDraft(draft)
        assertEquals(withoutProject, repository.loadDraft())

        repository.saveDraft(null)
        assertNull(repository.loadDraft())
    }

    private fun kept(a: String, b: String) = KeptPair(TaskPair.of(a, b), "key", "key")
}
