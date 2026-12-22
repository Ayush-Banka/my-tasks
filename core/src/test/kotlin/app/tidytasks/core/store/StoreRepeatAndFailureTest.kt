package app.tidytasks.core.store

import app.tidytasks.core.bulk.BulkLine
import app.tidytasks.core.data.TODAY
import app.tidytasks.core.data.project
import app.tidytasks.core.data.task
import app.tidytasks.core.model.Density
import app.tidytasks.core.model.Problem
import app.tidytasks.core.model.TaskDraft
import app.tidytasks.core.model.TaskFields
import app.tidytasks.core.rules.Group
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.launch

class StoreRepeatAndFailureTest : StoreTest() {
    private val draft = TaskDraft(TaskFields("Buy milk"))

    @Test
    fun `pressing save twice adds one task and both presses hear it was saved`() = storeTest { app ->
        app.open()
        val results = List(2) { async { app.store.add("a", draft) } }.awaitAll()

        assertEquals(listOf<SaveResult>(SaveResult.Saved, SaveResult.Saved), results)
        assertEquals(1, driver.count("INSERT INTO tasks"))
        assertEquals(1, app.notice.id)
        assertEquals(SaveResult.Saved, app.store.add("a", draft))
        assertEquals(1, app.notice.id, "A press after it was saved has nothing new to say")
        app.assertInStep()
    }

    @Test
    fun `when the first of two presses fails, the second does not claim it was saved`() = storeTest { app ->
        app.open()
        driver.failOnce("INSERT INTO tasks")
        val results = List(2) { async { app.store.add("a", draft) } }.awaitAll()

        results.forEach { assertNotSaved(Problem.Kind.STORAGE, it) }
        assertTrue(app.ready.tasks.isEmpty())
        assertEquals(SaveResult.Saved, app.store.add("a", draft))
        app.assertInStep()
    }

    @Test
    fun `different text under an id already added is not reported as saved`() = storeTest { app ->
        app.open()
        app.store.add("a", draft)
        assertNotSaved(Problem.Kind.CONFLICT, app.store.add("a", TaskDraft(TaskFields("Buy oat milk"))))
        assertEquals("Buy milk", app.task("a").title)
    }

    @Test
    fun `tapping twice does it once`() = storeTest { app ->
        app.open(listOf(task("a"), task("b")))
        app.store.complete("a")
        app.store.complete("a")
        app.store.delete("b")
        app.store.delete("b")
        app.settle()
        app.store.complete("a")
        app.settle()

        assertEquals(2, app.task("a").revision)
        assertEquals(2, app.task("b").revision)
        assertEquals(2, app.notice.id)
        app.assertInStep()
    }

    @Test
    fun `tapping undo twice undoes once`() = storeTest { app ->
        app.open(listOf(task("a")))
        app.store.complete("a")
        app.settle()
        val notice = app.notice
        app.store.undo(notice)
        app.store.undo(notice)
        app.settle()
        app.store.complete("a")
        app.settle()
        app.store.undo(notice)
        app.settle()

        assertTrue(app.task("a").isCompleted, "An undo that was already used must not undo a later change")
        assertEquals(4, app.task("a").revision)
        app.assertInStep()
    }

    @Test
    fun `saving the same pasted lines or the same edit twice does it once`() = storeTest { app ->
        app.open(listOf(task("a")))
        val lines = List(3) { BulkLine("line-$it", it + 1, TaskFields("Line $it"), null, null, null, true) }
        val added = List(2) { async { app.store.addAll(lines, "Home") } }.awaitAll() + app.store.addAll(lines, "Home")
        val original = app.task("a")
        val edited = List(2) { async { app.store.edit(original, draft) } }.awaitAll()

        assertTrue((added + edited).all { it == SaveResult.Saved })
        assertEquals(4, app.ready.tasks.size)
        assertEquals(1, app.ready.projects.size)
        assertEquals(2, app.task("a").revision)
        assertEquals(2, app.notice.id)
        app.assertInStep()
    }

    @Test
    fun `a screen that goes away while saving does not cut the save short`() = storeTest { app ->
        app.open()
        val saving = launch(start = CoroutineStart.UNDISPATCHED) { app.store.add("a", draft) }
        saving.cancel()
        app.settle()

        assertTrue(saving.isCancelled)
        assertEquals("Buy milk", app.task("a").title)
        app.assertInStep()
    }

    @Test
    fun `a tap that cannot be stored changes nothing on screen and says so`() = storeTest { app ->
        app.open(listOf(task("a", "Zanzibar", due = TODAY), task("gone").copy(deletedAt = app.clock.instant())))
        val before = app.ready
        val taps = listOf<Pair<String, () -> Unit>>(
            "UPDATE tasks" to { app.store.complete("a") },
            "UPDATE tasks" to { app.store.delete("a") },
            "UPDATE tasks" to { app.store.restore("gone") },
            "COMMIT" to { app.store.complete("a") },
            "BEGIN" to { app.store.complete("a") },
            "INSERT INTO settings" to { app.store.setDensity(Density.COMPACT) },
        )
        taps.forEachIndexed { index, (statement, tap) ->
            driver.failOnce(statement, code = 13)
            tap()
            app.settle()
            assertEquals(before, app.ready)
            assertEquals(index + 1L, app.notice.id)
            assertTrue(app.notice.isProblem)
            assertNull(app.notice.undo)
            assertEquals(Problem.Kind.NO_SPACE.message, app.notice.text)
        }
        app.assertInStep()
    }

    @Test
    fun `a form that cannot be stored stays open with the reason and no notice`() = storeTest { app ->
        app.open(listOf(task("a"), task("b"), task("gone").copy(deletedAt = app.clock.instant())), listOf(project("p", "Home")))
        val before = app.ready
        val a = app.task("a")
        val b = app.task("b")
        val line = BulkLine("line", 1, TaskFields("Line"), null, null, null, true)
        val forms = listOf<suspend () -> SaveResult>(
            { app.store.add("new", TaskDraft(TaskFields("New"), "Garden")) },
            { app.store.edit(a, TaskDraft(TaskFields("Edited"), "Garden")) },
            { app.store.addAll(listOf(line), "Garden") },
            { app.store.keepOnly(a, listOf(b)) },
            { app.store.merge(DecidedPlan(a, listOf(b), TaskFields("Both"))) },
            { app.store.eraseDeleted() },
            { app.store.addProject("Garden") },
            { app.store.renameProject("p", "House") },
            { app.store.deleteProject("p") },
        )
        driver.failAlways("COMMIT")
        forms.forEach { assertNotSaved(Problem.Kind.STORAGE, it()) }

        assertEquals(before, app.ready)
        assertNull(app.store.notices.value)
        driver.succeed()
        app.assertInStep()
    }

    @Test
    fun `an undo the phone could not save still has its button, and pressing it works`() = storeTest { app ->
        app.open(listOf(task("a")))
        app.store.delete("a")
        app.settle()
        driver.failOnce("UPDATE tasks")
        app.undo()
        assertTrue(app.notice.isProblem)
        assertTrue(app.task("a").isDeleted)

        app.undo()
        assertTrue(app.task("a").isActive)
        app.assertInStep()
    }

    @Test
    fun `adding a task and clearing its draft happen together or not at all`() = storeTest { app ->
        app.open()
        app.store.saveDraft(draft)
        app.settle()
        driver.failAlways("DELETE FROM draft", code = 13)
        assertNotSaved(Problem.Kind.NO_SPACE, app.store.add("a", draft))
        app.settle()
        assertTrue(app.ready.tasks.isEmpty())
        assertEquals(draft, app.repository.loadDraft())

        driver.succeed()
        assertEquals(SaveResult.Saved, app.store.add("a", draft))
        assertNull(app.repository.loadDraft(), "cleared by the time the task is added, not some time after")
        app.assertInStep()
    }

    @Test
    fun `an undo that fails can be tried again`() = storeTest { app ->
        app.open(listOf(task("a")))
        app.store.delete("a")
        app.settle()
        val deleted = app.notice
        driver.failOnce("UPDATE tasks")
        app.store.undo(deleted)
        app.settle()
        assertTrue(app.notice.isProblem && app.task("a").isDeleted)

        app.store.undo(deleted)
        app.settle()
        assertTrue(app.task("a").isActive)
        app.assertInStep()
    }

    @Test
    fun `tasks that cannot be opened are reported, and starting again opens them`() = storeTest { app ->
        app.repository.insert(listOf(task("a", due = TODAY)))
        driver.failAlways("SELECT id, title")
        app.store.start()
        app.settle()
        assertEquals(Problem.Kind.STORAGE, assertIs<AppState.Failed>(app.store.state.value).problem.kind)
        assertNotSaved(Problem.Kind.STORAGE, app.store.add("b", draft))
        app.store.complete("a")
        app.settle()
        assertTrue(app.notice.isProblem)

        driver.succeed()
        app.store.start()
        app.settle()
        assertEquals(listOf("a"), app.ready.groups[Group.TODAY].map { it.id })
        app.assertInStep()
    }

    @Test
    fun `an unreadable file is reported and nothing the person does can overwrite it`() = storeTest { app ->
        val file = File(folder.root, "tasks.db").apply { writeText("Not tasks. ".repeat(1000)) }
        val before = file.readText()
        app.store.start()
        app.settle()
        assertEquals(Problem.Kind.CORRUPT, assertIs<AppState.Failed>(app.store.state.value).problem.kind)

        app.store.add("a", draft)
        app.store.saveDraft(TaskDraft(TaskFields("Half")))
        app.store.setDensity(Density.COMPACT)
        app.store.start()
        app.settle()
        assertEquals(before, file.readText())
    }

    @Test
    fun `an action that comes before the tasks are open waits for them`() = storeTest { app ->
        app.repository.insert(listOf(task("a")))
        app.store.start()
        app.store.complete("a")
        app.settle()
        assertTrue(app.task("a").isCompleted)
        app.assertInStep()
    }

    @Test
    fun `everything done is there the next time the app starts`() = storeTest { app ->
        app.open()
        app.store.add("a", TaskDraft(TaskFields("Buy milk", dueDate = TODAY), "Home"))
        app.store.add("b", TaskDraft(TaskFields("Old")))
        app.store.delete("b")
        app.settle()
        app.repository.close()

        val next = App(this, app.clock.instant())
        next.store.start()
        next.settle()
        assertEquals(app.ready.tasks, next.ready.tasks)
        assertEquals(app.ready.projects, next.ready.projects)
    }
}
