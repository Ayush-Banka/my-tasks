package daily

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import app.tidytasks.ui.AppRoot
import app.tidytasks.ui.Navigator
import app.tidytasks.ui.Screen
import kotlin.test.Test
import kotlin.test.assertEquals
import org.junit.Rule

class TodayTest {
    @get:Rule val compose = createComposeRule()
    @get:Rule val locale = BritishEnglish()

    private val nav = Navigator()

    private fun open(store: FakeStore) {
        compose.setContent { AppRoot(store, systemDark = false, nav = nav) }
        compose.waitForIdle()
    }

    @Test fun `shows what is overdue and due today, and nothing else`() {
        open(weekStore())
        compose.onNodeWithText("Tuesday, 10 March").assertIsDisplayed()
        compose.onNodeWithContentDescription("Now, 09:30").assertIsDisplayed()
        compose.scrollTo(row("Renew the car insurance")).assertIsDisplayed()
        compose.scrollTo(row("Order groceries")).assertIsDisplayed()
        compose.onNode(row("Book train to Leeds")).assertDoesNotExist()
    }

    @Test fun `finished tasks from today are folded away until asked for`() {
        open(weekStore())
        compose.onNode(row("Pay the electricity bill")).assertDoesNotExist()
        compose.scrollTo(row("2 finished today")).performClick()
        compose.waitForIdle()
        compose.scrollTo(row("Pay the electricity bill")).assertIsDisplayed()
        compose.onNode(row("Order printer paper")).assertDoesNotExist()
    }

    @Test fun `completing a task moves it to what is finished today`() {
        open(weekStore())
        compose.scrollTo(checkbox("Renew the car insurance")).performClick()
        compose.waitForIdle()
        compose.onNode(row("Renew the car insurance")).assertDoesNotExist()
        compose.scrollTo(row("3 finished today")).performClick()
        compose.waitForIdle()
        compose.scrollTo(row("Renew the car insurance")).assertIsDisplayed()
    }

    @Test fun `a quiet day points to the other tasks`() {
        open(weekStore(WEEK.filter { it.id.first() in "un" }))
        compose.onNodeWithText("with no date", substring = true).assertIsDisplayed()
        compose.onNode(row("Go to Overview")).performClick()
        compose.waitForIdle()
        assertEquals(Screen.Overview, nav.current)
    }

    @Test fun `an empty list offers a way to start`() {
        open(FakeStore())
        compose.onNodeWithText("Your day is clear").assertIsDisplayed()
        compose.onNodeWithText("Paste a list").performClick()
        compose.waitForIdle()
        assertEquals(Screen.BulkPaste, nav.current)
    }

    @Test fun `another day of the week shows its own tasks and new ones go there`() {
        open(weekStore())
        compose.onNodeWithContentDescription("Wednesday, 11 March, has tasks").performClick()
        compose.waitForIdle()
        compose.onNodeWithText("Wednesday, 11 March").assertIsDisplayed()
        compose.scrollTo(row("Book train to Leeds")).assertIsDisplayed()
        compose.onNode(row("Renew the car insurance")).assertDoesNotExist()
        compose.onNodeWithContentDescription("Now", substring = true).assertDoesNotExist()
        compose.onNode(addButton()).performClick()
        compose.waitForIdle()
        assertEquals(TODAY.plusDays(1), nav.editor?.newDueDate)
        compose.onNodeWithText("Tomorrow").assertIsSelected()
    }

    @Test fun `a free day says so`() {
        open(weekStore())
        compose.onNodeWithContentDescription("Friday, 13 March").performClick()
        compose.waitForIdle()
        compose.onNodeWithText("Nothing planned").assertIsDisplayed()
        compose.onNode(row("Add a task")).performClick()
        compose.waitForIdle()
        assertEquals(TODAY.plusDays(3), nav.editor?.newDueDate)
    }

    @Test fun `settings has a name for screen readers`() {
        open(weekStore())
        compose.onNodeWithContentDescription("Settings").performClick()
        compose.waitForIdle()
        assertEquals(Screen.Settings, nav.current)
    }
}
