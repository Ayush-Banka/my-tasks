package app.tidytasks.core.store

import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import app.tidytasks.core.bulk.BulkOptions
import app.tidytasks.core.data.NOON
import app.tidytasks.core.data.SqliteTaskRepository
import app.tidytasks.core.data.TODAY
import app.tidytasks.core.duplicates.Due
import app.tidytasks.core.duplicates.MatchLevel
import app.tidytasks.core.duplicates.mergePlan
import app.tidytasks.core.model.TaskDraft
import app.tidytasks.core.model.TaskFields
import app.tidytasks.core.rules.Group
import java.io.File
import java.time.Clock
import java.time.ZoneOffset
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.filterIsInstance
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Rule
import org.junit.rules.TemporaryFolder

/** Everything real, on real threads: the file, the duplicate detector and the store as the phone runs them. */
class WholeAppTest {
    @get:Rule
    val folder = TemporaryFolder()

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    @AfterTest
    fun stop() = scope.cancel()

    private fun openStore(): TaskStore {
        val repository = SqliteTaskRepository(BundledSQLiteDriver(), File(folder.root, "tasks.db").path, Dispatchers.IO)
        return DefaultTaskStore(repository, Clock.fixed(NOON, ZoneOffset.UTC), { ZoneOffset.UTC }, scope).apply { start() }
    }

    /** Waits for the first state that fits, whichever thread it comes from. */
    private suspend fun TaskStore.waitFor(fits: (AppState.Ready) -> Boolean): AppState.Ready =
        withTimeout(20.seconds) { state.filterIsInstance<AppState.Ready>().first(fits) }

    @Test
    fun `a pasted list is reviewed, merged, undone and still there next time`() = runBlocking<Unit> {
        val store = openStore()
        store.waitFor { true }
        store.add(store.newId(), TaskDraft(TaskFields("Buy milk", "Two pints", dueDate = TODAY)))

        val preview = store.previewBulk("- Buy milk\n- buy  MILK\n\n* Call Sam", BulkOptions())
        assertEquals(3, preview.lines.size)
        assertEquals(SaveResult.Saved, store.addAll(preview.lines.map { it.copy(selected = true) }, "Errands"))

        val found = store.waitFor { it.tasks.size == 4 && !it.duplicates.isNullOrEmpty() }
        val same = found.duplicates!!.first { it.level == MatchLevel.SAME }
        assertEquals(setOf("Buy milk", "buy MILK"), same.tasks.map { it.title }.toSet())
        assertEquals(SaveResult.Saved, store.keepBoth(same))
        val kept = store.waitFor { state -> state.duplicates?.none { it.id == same.id } == true }

        val milk = kept.groups[Group.TODAY].single()
        val plan = mergePlan(listOf(milk) + same.tasks, milk.id).withDue(Due(TODAY, null))
        assertEquals(SaveResult.Saved, store.merge(plan))
        val merged = store.waitFor { it.deleted.size == 2 }
        assertEquals(2, merged.groups.activeCount)
        assertEquals("Two pints", merged.tasks.getValue(milk.id).notes)

        store.undo(checkNotNull(store.notices.value))
        val undone = store.waitFor { it.deleted.isEmpty() }
        assertEquals(milk.fields, undone.tasks.getValue(milk.id).fields)

        val next = openStore().waitFor { it.duplicates != null }
        assertEquals(undone.tasks, next.tasks)
        assertEquals(undone.projects, next.projects)
        // The first store may still be checking, so wait for it to agree instead of looking once.
        store.waitFor { it.duplicates == next.duplicates }
    }

    @Test
    fun `many things at once on several threads all happen`() = runBlocking<Unit> {
        val store = openStore()
        store.waitFor { true }
        val results = List(40) { number ->
            async(Dispatchers.Default) {
                val id = "task-$number"
                val saved = store.add(id, TaskDraft(TaskFields("Task $number", dueDate = TODAY), "Project ${number % 4}"))
                store.findMatches(TaskFields("task $number"))
                if (number % 2 == 0) store.complete(id) else store.delete(id)
                saved
            }
        }.awaitAll()

        assertTrue(results.all { it == SaveResult.Saved })
        val done = store.waitFor { it.groups.completed.size == 20 && it.deleted.size == 20 && it.duplicates != null }
        assertEquals(4, done.projects.size)
        assertEquals(done.tasks, openStore().waitFor { true }.tasks)
    }
}
