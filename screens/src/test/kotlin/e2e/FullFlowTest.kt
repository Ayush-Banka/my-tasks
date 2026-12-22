package e2e

import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import app.tidytasks.core.rules.Group
import app.tidytasks.ui.AppRoot
import daily.BritishEnglish
import daily.addButton
import daily.checkbox
import daily.countIn
import daily.isPrimary
import daily.row
import daily.scrollTo
import daily.titleField
import java.io.File
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.runBlocking
import org.junit.Rule

/**
 * The real app with its real database, used only through what is on the screen. Nothing here is a stand-in except the
 * clock and the phone itself.
 */
class FullFlowTest {
    @get:Rule val rule = createComposeRule()
    @get:Rule val locale = BritishEnglish()

    private val clock = TestClock(Instant.parse("2026-03-10T04:30:00Z"))
    private val zone = ZoneId.of("Asia/Kolkata")
    private val file = File.createTempFile("flow", ".db").apply { delete() }
    private var app by mutableStateOf<RunningApp?>(null)
    private val running get() = checkNotNull(app)

    @BeforeTest fun open() {
        app = RunningApp(file, clock, zone)
        rule.setContent { app?.let { key(it) { AppRoot(it.store, systemDark = false) } } }
        see(addButton())
    }

    @AfterTest fun close() {
        app?.stop()
        file.delete()
    }

    /** Closes the app completely, then opens it again on the same file. */
    private fun restart() {
        running.stop()
        app = null
        rule.waitForIdle()
        app = RunningApp(file, clock, zone).also { it.awaitChecked() }
        rule.waitForIdle()
    }

    private fun see(what: SemanticsMatcher) =
        rule.waitUntil("${what.description} to appear", 10_000) { rule.onAllNodes(what).fetchSemanticsNodes().isNotEmpty() }

    private fun tap(what: SemanticsMatcher) {
        see(what)
        rule.onNode(what).performClick()
        rule.waitForIdle()
    }

    private fun tap(label: String) = tap(hasText(label) and hasClickAction() and !hasSetTextAction())

    private fun waitFor(what: String, condition: RunningApp.() -> Boolean) {
        rule.waitUntil(what, 10_000) { running.condition() }
        rule.waitForIdle()
    }

    private fun add(title: String) {
        val before = running.ready.tasks.size
        tap(addButton())
        see(hasSetTextAction() and hasText("Title"))
        rule.titleField().performTextInput(title)
        tap(isPrimary("Add task"))
        waitFor("“$title” to be saved") { ready.tasks.size == before + 1 }
        rule.waitUntil("the form to close", 10_000) { rule.onAllNodes(isPrimary("Add task")).fetchSemanticsNodes().isEmpty() }
    }

    @Test fun `add, spot a duplicate, merge it, complete the task, and find it all there after a restart`() {
        // Added from Today, so it is due today. Added from Overview, so it has no date.
        add("Pay the electricity bill")
        tap("Overview")
        add("Pay the electricity bill")
        waitFor("the duplicate to be found") { ready.duplicates?.size == 1 }
        assertEquals(1, rule.countIn("Today"))
        assertEquals(1, rule.countIn("No date"))

        tap("Review")
        tap("Compare")
        tap("Merge")
        // Only one of the two has a date, so there is nothing to choose.
        tap(hasText("Merge tasks") and hasClickAction())
        waitFor("the merge to be saved") { ready.duplicates?.isEmpty() == true }
        see(hasText("No duplicates to review"))
        tap(hasContentDescription("Back"))

        // One task is left, and it kept its date.
        assertEquals(1, rule.countIn("Today"))
        assertEquals(0, rule.countIn("No date"))
        rule.scrollTo(checkbox("Pay the electricity bill")).performClick()
        waitFor("the task to be completed") { ready.groups.activeCount == 0 }
        assertEquals(0, rule.countIn("Today"))

        val before = running.ready
        restart()
        assertEquals(before.tasks, running.ready.tasks, "every task must be exactly as it was")
        val task = running.ready.groups.completed.single()
        assertEquals("Pay the electricity bill" to LocalDate.of(2026, 3, 10), task.title to task.dueDate)
        assertEquals(1, running.ready.deleted.size, "the merged task must still be recoverable")

        tap("Overview")
        rule.scrollTo(hasText("1 completed") and hasClickAction()).performClick()
        rule.waitForIdle()
        rule.scrollTo(row("Pay the electricity bill")).assertIsDisplayed()
    }

    @Test fun `paste a list, keep two alike, delete and undo, and find the same after a restart`() {
        tap(hasContentDescription("Settings"))
        tap("Paste a list")
        rule.onNode(hasSetTextAction() and hasText("One task per line")).performTextInput("Order groceries\n\nOrder grocreies\nCall the bank\ncall the bank")
        tap("Preview")
        // The last line repeats the one before, so it is shown but not ticked.
        see(hasText("3 to add"))
        tap("Add 3 tasks")
        waitFor("the list to be saved") { ready.groups[Group.NO_DATE].size == 3 }
        tap(hasContentDescription("Back"))

        waitFor("the similar pair to be found") { ready.duplicates?.size == 1 }
        tap("Overview")
        tap("Review")
        tap("Compare")
        tap("Keep both")
        see(hasText("No duplicates to review"))
        tap(hasContentDescription("Back"))

        tap(hasContentDescription("Dismiss"))
        rule.scrollTo(row("Call the bank")).performClick()
        see(hasText("Edit task"))
        tap("Delete")
        waitFor("the task to be deleted") { ready.deleted.size == 1 }
        tap("Undo")
        waitFor("the task to come back") { ready.deleted.isEmpty() }

        restart()
        assertEquals(setOf("Order groceries", "Order grocreies", "Call the bank"), running.ready.groups[Group.NO_DATE].map { it.title }.toSet())
        assertTrue(running.ready.duplicates!!.isEmpty(), "“Keep both” must be remembered")
    }

    @Test fun `an unfinished task survives the app being closed`() {
        tap(addButton())
        see(hasSetTextAction() and hasText("Title"))
        rule.titleField().performTextInput("Book the den")
        rule.mainClock.advanceTimeBy(1_000)
        rule.waitUntil("the draft to be saved", 10_000) {
            runBlocking { running.store.loadDraft() } != null
        }
        restart()
        assertTrue(running.ready.tasks.isEmpty())
        tap(addButton())
        see(hasText("Restored your unfinished task"))
        rule.titleField().performTextInput("")
        tap(isPrimary("Add task"))
        waitFor("the task to be saved") { ready.tasks.values.singleOrNull()?.title == "Book the den" }
        restart()
        assertNull(runBlocking { running.store.loadDraft() })
    }

    @Test fun `tasks become overdue at midnight without anyone touching the app`() {
        add("Post the parcel")
        tap("Overview")
        assertEquals(1, rule.countIn("Today"))
        clock.time = Instant.parse("2026-03-10T18:30:00Z") // Midnight in Kolkata.
        running.store.refreshNow()
        waitFor("the day to change") { ready.groups[Group.OVERDUE].size == 1 }
        assertEquals(1, rule.countIn("Overdue"))
        assertEquals(0, rule.countIn("Today"))
        rule.onNodeWithContentDescription("Yesterday, overdue").assertExists()
        rule.onNodeWithContentDescription("Completed: Post the parcel").assertExists()
    }
}
