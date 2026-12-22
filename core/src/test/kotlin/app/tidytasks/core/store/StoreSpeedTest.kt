package app.tidytasks.core.store

import app.tidytasks.core.data.LATER
import app.tidytasks.core.data.NOON
import app.tidytasks.core.data.SqliteTaskRepository
import app.tidytasks.core.data.TODAY
import app.tidytasks.core.data.task
import app.tidytasks.core.model.Priority
import app.tidytasks.core.rules.Moment
import app.tidytasks.core.rules.groupTasks
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import java.io.File
import java.time.LocalTime
import java.time.ZoneOffset
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds
import kotlin.time.measureTimedValue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.Rule
import org.junit.rules.TemporaryFolder

class StoreSpeedTest {
    @get:Rule
    val folder = TemporaryFolder()

    @Test
    fun `five thousand tasks are stored, opened and grouped quickly`() = runBlocking<Unit> {
        val tasks = List(5_000) {
            task(
                "task-$it", "Task number $it with an ordinary title", "A line of notes", TODAY.plusDays(it % 40L - 10),
                LocalTime.of(it % 24, 0).takeIf { _ -> it % 3 == 0 }, Priority.of(it % 4), createdAt = NOON.plusMillis(it.toLong()),
            )
        }
        val path = File(folder.root, "tasks.db").path
        val first = SqliteTaskRepository(BundledSQLiteDriver(), path, Dispatchers.IO)
        report("Stored 5,000 tasks") { first.insert(tasks) }
        first.close()

        val repository = SqliteTaskRepository(BundledSQLiteDriver(), path, Dispatchers.IO)
        val loaded = report("Opened the file and loaded 5,000 tasks") { repository.load() }.tasks
        val groups = report("Grouped 5,000 tasks") { groupTasks(loaded, Moment(NOON, ZoneOffset.UTC)) }
        report("Completed one of 5,000 tasks") { repository.complete("task-1", LATER) }
        repository.close()

        assertEquals(tasks.toSet(), loaded.toSet())
        assertEquals(5_000, groups.activeCount)
    }

    private suspend fun <T> report(what: String, limit: Duration = 10.seconds, action: suspend () -> T): T {
        val (result, time) = measureTimedValue { action() }
        println("$what in $time")
        assertTrue(time < limit, "$what took $time")
        return result
    }
}
