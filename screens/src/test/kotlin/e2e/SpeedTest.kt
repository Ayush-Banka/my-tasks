package e2e

import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import app.tidytasks.core.data.SqliteTaskRepository
import app.tidytasks.core.model.Priority
import app.tidytasks.core.model.Project
import app.tidytasks.core.model.Task
import app.tidytasks.core.model.TaskFields
import app.tidytasks.core.rules.Group
import app.tidytasks.ui.AppRoot
import java.io.File
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import kotlin.random.Random
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds
import kotlin.time.measureTime
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.Rule

/**
 * The whole app with 5,000 tasks. Times are printed and saved to `build/speed.txt`; the limits are loose on
 * purpose, to catch work that grows out of hand rather than to compare computers. A phone will be slower.
 */
class SpeedTest {
    @get:Rule val rule = createComposeRule()
    private val zone = ZoneId.of("Asia/Kolkata")
    private val today = LocalDate.of(2026, 3, 10)
    private val clock = TestClock(Instant.parse("2026-03-10T04:30:00Z"))
    private lateinit var file: File
    private val report = StringBuilder()

    @BeforeTest fun makeTasks() {
        file = File.createTempFile("speed", ".db").apply { delete() }
        val random = Random(7)
        val verbs = listOf("Call", "Email", "Review", "Book", "Pay", "Fix", "Plan", "Order", "Send", "Check")
        val things = listOf("invoice", "dentist", "report", "tickets", "rent", "printer", "budget", "groceries", "contract", "insurance", "slides", "passport")
        val projects = List(12) { Project("p$it", "Project $it", clock.time) }
        val tasks = List(5_000) { i ->
            val made = clock.time.minusSeconds(i * 600L)
            Task(
                id = "t$i",
                fields = TaskFields(
                    title = "${verbs.random(random)} ${things.random(random)} ${random.nextInt(400)}",
                    notes = if (i % 5 == 0) "Some notes about task $i" else "",
                    dueDate = if (i % 4 == 0) null else today.plusDays(random.nextLong(-20, 60)),
                    dueTime = if (i % 4 != 0 && i % 7 == 0) LocalTime.of(random.nextInt(24), 0) else null,
                    priority = Priority.entries.random(random),
                    projectId = if (i % 3 == 0) projects.random(random).id else null,
                ),
                createdAt = made, updatedAt = made, completedAt = if (i % 6 == 0) made else null,
            )
        }
        val repository = SqliteTaskRepository(BundledSQLiteDriver(), file.path, Dispatchers.IO)
        runBlocking {
            record("Save 5,000 tasks in one go", 20.seconds) { runBlocking { repository.insert(tasks, projects) } }
            repository.close()
        }
    }

    @AfterTest fun saveReport() {
        file.delete()
        File(System.getProperty("screenshots")).parentFile.resolve("speed.txt").writeText(report.toString())
        print(report)
    }

    private fun record(name: String, limit: Duration, work: () -> Unit) {
        val taken = measureTime(work)
        report.appendLine("$name: ${taken.inWholeMilliseconds} ms")
        assertTrue(taken < limit, "$name took $taken, more than $limit")
    }

    @Test fun `5,000 tasks open, scroll into view and search without stalling`() {
        val app = RunningApp(file, clock, zone)
        try {
            record("Open the database, group and check for duplicates", 10.seconds) { app.awaitChecked() }
            assertEquals(5_000, app.ready.tasks.size)
            record("Draw Today for the first time", 10.seconds) {
                rule.setContent { AppRoot(app.store, systemDark = false) }
                rule.waitForIdle()
            }
            record("Switch to Overview", 10.seconds) {
                rule.onNodeWithText("Overview").performClick()
                rule.waitForIdle()
            }
            record("Search Overview", 10.seconds) {
                rule.onNode(hasSetTextAction()).performTextInput("dentist 12")
                rule.waitForIdle()
            }
            val one = app.ready.groups[Group.TODAY].first()
            record("Complete one task", 5.seconds) {
                app.store.complete(one.id)
                rule.waitUntil(5_000) { app.ready.tasks.getValue(one.id).isCompleted }
            }
        } finally {
            app.stop()
        }
    }
}
