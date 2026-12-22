package secondary

import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isToggleable
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
import app.tidytasks.core.model.Priority
import app.tidytasks.core.model.Problem
import app.tidytasks.ui.Screen
import app.tidytasks.ui.bulk.BulkForm
import kotlinx.coroutines.CompletableDeferred
import org.junit.Rule
import org.junit.Test
import java.time.LocalDate
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class BulkTest {
    @get:Rule val locale = BritishEnglish()
    @get:Rule val rule = createComposeRule()

    private val store = FakeStore(ALIKE, PROJECTS)

    private fun open(): OpenApp = OpenApp(store, Screen.BulkPaste).also { app -> rule.setContent { app.Content() } }
    private fun type(text: String = PASTED) = rule.field("One task per line").performTextInput(text)
    private fun preview() { rule.button("Preview").performClick(); rule.waitForIdle() }
    private fun typed(): String = rule.field("One task per line").fetchSemanticsNode().config.getOrNull(SemanticsProperties.EditableText)!!.text

    /** The row of the preview that shows [text], scrolled into view. */
    private fun line(text: String) = (hasText(text) and isToggleable()).let { row ->
        rule.onNode(hasScrollToNodeAction()).performScrollToNode(row)
        rule.onNode(row)
    }

    @Test fun `every line is accounted for, with the reason it is left out`() {
        open()
        type("Buy milk\nWater the plants\nwater the plants\n$TOO_LONG\nPost the parcel")
        rule.choice("Today").performClick()
        rule.button("No project").performClick()
        rule.waitForIdle()
        rule.button("Home").performClick()
        rule.waitForIdle()
        preview()

        rule.text("2 to add").assertExists()
        rule.text("1 left out because it is already on your list").assertExists()
        rule.text("1 left out because it repeats another line").assertExists()
        rule.text("1 cannot be added").assertExists()
        rule.text("Each task: due today and in “Home”").assertExists()
        line("Already on your list: Buy milk").assertIsOff()
        line("Same as line 2").assertIsOff()
        line("Post the parcel").assertIsOn()
        rule.button("Add 2 tasks").assertIsEnabled()
    }

    @Test fun `tasks for a project that does not exist yet are not already on the list`() {
        val store = FakeStore(listOf(task("m", "Buy milk")), PROJECTS)
        rule.setContent { OpenApp(store, Screen.BulkPaste).Content() }
        type("Buy milk\nWater the plants")
        rule.button("No project").performClick()
        rule.waitForIdle()
        rule.button("New project").performClick()
        rule.waitForIdle()
        rule.field("Name of the new project").performScrollTo().performTextInput("Garden party")
        preview()
        rule.text("2 to add").assertExists()
        rule.button("Add 2 tasks").performClick()
        rule.waitForIdle()
        assertEquals(listOf<String?>("Garden party"), store.newProjectNames)
    }

    @Test fun `a line with an error cannot be ticked, others can`() {
        open()
        type("Water the plants\nwater the plants\n$TOO_LONG")
        preview()
        line(TOO_LONG).assertIsNotEnabled().performClick()
        line("Same as line 1").performClick()
        rule.waitForIdle()
        line(TOO_LONG).assertIsOff()
        rule.button("Add 2 tasks").assertExists()

        line("Water the plants").performClick()
        line("Same as line 1").performClick()
        rule.waitForIdle()
        rule.button("Add tasks").assertIsNotEnabled()
        rule.text("0 to add").assertExists()
    }

    @Test fun `lines past the limit are mentioned`() {
        open()
        type((1..512).joinToString("\n") { "Label box $it" })
        preview()
        rule.text("Only the first 500 lines are here. The last 12 lines were not read. Add these first, then paste the rest.").assertExists()
        rule.button("Add 500 tasks").assertExists()
    }

    @Test fun `tapping add twice adds once and goes back`() {
        val app = open()
        type("Water the plants\nPost the parcel")
        rule.choice("Tomorrow").performClick()
        rule.choice("High").performScrollTo().performClick()
        preview()
        store.hold = CompletableDeferred()
        rule.button("Add 2 tasks").performClick()
        rule.waitForIdle()
        rule.button("Add 2 tasks").assertIsNotEnabled().performClick()
        store.hold!!.complete(Unit)
        rule.waitForIdle()

        val lines = store.added.single()
        assertEquals(listOf("Water the plants", "Post the parcel"), lines.map { it.fields.title })
        assertTrue(lines.all { it.fields.dueDate == LocalDate.parse("2026-03-11") && it.fields.priority == Priority.HIGH })
        assertEquals(Screen.Today, app.nav.current)

        app.nav.open(Screen.BulkPaste)
        rule.waitForIdle()
        assertEquals("", typed())
    }

    @Test fun `a failed add keeps the lines, their ids and the text`() {
        val app = open()
        type("Water the plants\nPost the parcel\nBook the dentist")
        preview()
        line("Post the parcel").performClick()
        store.failure = Problem(Problem.Kind.NO_SPACE)
        rule.button("Add 2 tasks").performClick()
        rule.waitForIdle()
        rule.text(store.failure!!.message).assertIsDisplayed()
        line("Post the parcel").assertIsOff()

        app.back.press()
        rule.waitForIdle()
        assertEquals("Water the plants\nPost the parcel\nBook the dentist", typed())

        preview()
        store.failure = null
        rule.button("Add 3 tasks").performClick()
        rule.waitForIdle()
        assertEquals(3, store.added.single().size)
        assertEquals(Screen.Today, app.nav.current)
    }

    @Test fun `trying again after a failure sends the same task ids`() {
        open()
        type("Water the plants\nPost the parcel")
        preview()
        store.failure = Problem(Problem.Kind.NO_SPACE)
        rule.button("Add 2 tasks").performClick()
        rule.waitForIdle()
        store.failure = null
        rule.button("Add 2 tasks").performClick()
        rule.waitForIdle()
        val (first, second) = store.sent.map { lines -> lines.map { it.id } }
        assertEquals(first, second)
    }

    @Test fun `a new project is passed on, and a known name uses the project that exists`() {
        open()
        type("Water the plants")
        rule.button("No project").performClick()
        rule.waitForIdle()
        rule.button("New project").performClick()
        rule.waitForIdle()
        preview()
        rule.text("Check the list").assertDoesNotExist()

        rule.field("Name of the new project").performScrollTo().performTextInput("Garden")
        preview()
        rule.text("Each task: in “Garden”").assertExists()
        rule.button("Add 1 task").performClick()
        rule.waitForIdle()
        assertEquals(listOf<String?>("Garden"), store.newProjectNames)
    }

    @Test fun `a name that already exists does not make a second project`() {
        open()
        type("Water the plants")
        rule.button("No project").performClick()
        rule.waitForIdle()
        rule.button("New project").performClick()
        rule.waitForIdle()
        rule.field("Name of the new project").performScrollTo().performTextInput("home ")
        preview()
        rule.button("Add 1 task").performClick()
        rule.waitForIdle()
        assertEquals(listOf<String?>(null), store.newProjectNames)
        assertEquals("home", store.added.single().single().fields.projectId)
    }

    @Test fun `text with no tasks in it says so and stays`() {
        open()
        type("-\n  \n-")
        preview()
        rule.text("There are no tasks in this text. Put one task on each line.").assertIsDisplayed()
        assertEquals("-\n  \n-", typed())
    }

    @Test fun `far too much text is refused in words, not cut short`() {
        open()
        type("Water the plants")
        type("x".repeat(BulkForm.MAX_TEXT))
        rule.waitForIdle()
        rule.onNode(hasText("That is too much text", substring = true)).assertIsDisplayed()
        assertEquals("Water the plants", typed())
    }

    @OptIn(ExperimentalTestApi::class)
    @Test fun `turning the phone keeps the text, the options, the ticks and the task ids`() = onPhone(360, 640) {
        val app = OpenApp(store, Screen.BulkPaste)
        val phone = TurningPhone(this)
        phone.setContent { app.Content() }
        field("One task per line").performTextInput("Water the plants\nPost the parcel\nBook the dentist")
        choice("Tomorrow").performClick()
        phone.turn()
        choice("Tomorrow").assertIsSelected()

        button("Preview").performClick()
        waitForIdle()
        onNode(hasText("Post the parcel") and isToggleable()).performClick()
        waitForIdle()
        phone.turn()
        waitForIdle()

        onNode(hasText("Post the parcel") and isToggleable()).assertIsOff()
        button("Add 2 tasks").performClick()
        waitForIdle()
        val added = store.added.single()
        assertEquals(listOf("Water the plants", "Book the dentist"), added.map { it.fields.title })
        // The first preview made ids 1 to 3; reading the text again makes new ones, which must not be used.
        assertEquals(listOf("new-1", "new-3"), added.map { it.id })
        assertTrue(added.all { it.fields.dueDate == LocalDate.parse("2026-03-11") })
    }
}
