package app.tidytasks.core.store

import app.tidytasks.core.data.NOON
import app.tidytasks.core.data.TODAY
import app.tidytasks.core.data.task
import app.tidytasks.core.model.Problem
import app.tidytasks.core.model.Task
import app.tidytasks.core.model.TaskDraft
import app.tidytasks.core.model.TaskFields
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class StoreDuplicatesTest : StoreTest() {
    private val milk = listOf(task("a", "Buy milk"), task("b", "buy milk"), task("c", "Buy  milk", "Oat"), task("x", "Other"))

    private fun App.items() = ready.duplicates.orEmpty().map { item -> item.tasks.map { it.id } }

    @Test
    fun `tasks are shown before the check for duplicates has finished`() = storeTest { app ->
        app.open(milk)
        val first = app.states.filterIsInstance<AppState.Ready>().first()
        assertNull(first.duplicates)
        assertEquals(4, first.tasks.size)
        assertEquals(listOf(listOf("a", "b", "c")), app.items())
    }

    @Test
    fun `items follow every change and never mention a task that is gone`() = storeTest { app ->
        app.open(milk)
        app.store.delete("a")
        app.store.complete("b")
        app.settle()
        assertEquals(emptyList(), app.items())

        app.store.reopen("b")
        app.settle()
        assertEquals(listOf(listOf("b", "c")), app.items())
        app.store.edit(app.task("x"), TaskDraft(TaskFields("BUY MILK")))
        app.settle()
        assertEquals(listOf(listOf("b", "c", "x")), app.items())
        app.assertInStep()
    }

    @Test
    fun `matches are found among the tasks as they are now`() = storeTest { app ->
        app.open(milk)
        assertEquals(listOf("a", "b", "c"), app.store.findMatches(TaskFields("buy milk")).map { it.task.id })
        assertEquals(listOf("b", "c"), app.store.findMatches(TaskFields("buy milk"), ignoreId = "a").map { it.task.id })
        app.store.delete("b")
        app.settle()
        assertEquals(listOf("a", "c"), app.store.findMatches(TaskFields("buy milk")).map { it.task.id })
    }

    @Test
    fun `keeping all of them hides the item until one changes, and can be undone`() = storeTest { app ->
        app.open(milk)
        assertEquals(SaveResult.Saved, app.store.keepBoth(app.ready.duplicates!!.single()))
        assertEquals(emptyList(), app.items())
        assertEquals("Kept all 3 tasks", app.notice.text)
        app.settle()
        assertEquals(emptyList(), app.items())
        assertEquals(3, app.repository.load().keptPairs.size)

        app.undo()
        assertEquals(listOf(listOf("a", "b", "c")), app.items())
        assertEquals(emptyList(), app.repository.load().keptPairs)

        app.store.keepBoth(app.ready.duplicates!!.single())
        app.store.edit(app.task("a"), TaskDraft(TaskFields("Buy milk", "Changed")))
        app.settle()
        assertEquals(listOf(listOf("a", "b", "c")), app.items())
        app.assertInStep()
    }

    @Test
    fun `a decision to keep both is remembered the next time the app starts`() = storeTest { app ->
        app.open(milk.take(2))
        app.store.keepBoth(app.ready.duplicates!!.single())
        assertEquals("Kept both tasks", app.notice.text)
        app.repository.close()

        val next = App(this, NOON)
        next.store.start()
        next.settle()
        assertEquals(emptyList(), next.ready.duplicates)
    }

    @Test
    fun `keeping only one deletes the others, and undo brings them back`() = storeTest { app ->
        app.open(milk)
        val (a, b, c) = app.ready.duplicates!!.single().tasks
        assertEquals(SaveResult.Saved, app.store.keepOnly(b, listOf(a, b, c)))
        assertTrue(app.task("b").isActive && app.task("a").isDeleted && app.task("c").isDeleted)
        assertEquals("Kept “buy milk” and deleted 2 tasks", app.notice.text)
        app.assertInStep()

        app.undo()
        assertEquals("Restored 2 tasks", app.notice.text)
        assertEquals(listOf(listOf("a", "b", "c")), app.items())
        app.assertInStep()
    }

    @Test
    fun `a choice made on an old copy never deletes the last one`() = storeTest { app ->
        app.open(milk)
        val item = app.ready.duplicates!!.single()
        val (a, b) = item.tasks
        app.store.delete("a")
        app.settle()

        assertNotSaved(Problem.Kind.CONFLICT, app.store.keepOnly(a, listOf(b)))
        assertNotSaved(Problem.Kind.CONFLICT, app.store.keepBoth(item))
        assertNotSaved(Problem.Kind.CONFLICT, app.store.merge(DecidedPlan(a, listOf(b), TaskFields("Buy milk"))))
        assertNotSaved(Problem.Kind.INVALID, app.store.keepOnly(b, listOf(b)))
        assertTrue(app.task("b").isActive)
        app.assertInStep()
    }

    private suspend fun App.mergeMilk(): Pair<Task, Task> {
        val a = task("a")
        val b = task("b")
        val plan = DecidedPlan(a, listOf(b), TaskFields("Buy milk", "Both", TODAY), createdAt = NOON.minusSeconds(60))
        assertEquals(SaveResult.Saved, store.merge(plan))
        return a to b
    }

    @Test
    fun `merging and its undo`() = storeTest { app ->
        app.open(milk)
        val (a, b) = app.mergeMilk()
        assertEquals(TaskFields("Buy milk", "Both", TODAY), app.task("a").fields)
        assertEquals(NOON.minusSeconds(60), app.task("a").createdAt)
        assertEquals("Merged 2 tasks into “Buy milk”", app.notice.text)
        app.assertInStep()

        app.undo()
        assertEquals(a.fields, app.task("a").fields)
        assertEquals(b.fields, app.task("b").fields)
        assertTrue(app.task("b").isActive)
        assertEquals("Merge undone", app.notice.text)
        assertNull(app.notice.undo)
        app.assertInStep()
    }

    @Test
    fun `undoing a merge after editing the kept task says the edit was left`() = storeTest { app ->
        app.open(milk)
        app.mergeMilk()
        val merged = app.notice
        app.store.edit(app.task("a"), TaskDraft(TaskFields("Buy two pints")))
        app.store.undo(merged)
        app.settle()

        assertEquals("Buy two pints", app.task("a").title)
        assertTrue(app.task("b").isActive)
        assertEquals("Merge undone. Later changes to “Buy two pints” were left in place.", app.notice.text)
        app.assertInStep()
    }

    @Test
    fun `restoring a merged task from recently deleted undoes its merge`() = storeTest { app ->
        app.open(milk)
        val (a) = app.mergeMilk()
        assertEquals(listOf("b"), app.ready.deleted.map { it.id })
        app.store.restore("b")
        app.settle()
        assertEquals(a.fields, app.task("a").fields)
        assertTrue(app.task("b").isActive)
        app.assertInStep()
    }

    @Test
    fun `a merge with a choice still open is not saved`() = storeTest { app ->
        app.open(milk)
        assertNotSaved(Problem.Kind.INVALID, app.store.merge(DecidedPlan(app.task("a"), listOf(app.task("b")), result = null)))
        assertNotSaved(
            Problem.Kind.INVALID,
            app.store.merge(DecidedPlan(app.task("a"), listOf(app.task("b")), TaskFields("Long", "n".repeat(10_001)))),
        )
        app.assertInStep()
    }
}
