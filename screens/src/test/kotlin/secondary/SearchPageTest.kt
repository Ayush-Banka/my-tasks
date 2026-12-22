package secondary

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextClearance
import androidx.compose.ui.test.performTextInput
import app.tidytasks.core.model.Project
import app.tidytasks.ui.Screen
import kotlin.test.assertEquals
import org.junit.Rule
import org.junit.Test

@OptIn(ExperimentalTestApi::class)
class SearchPageTest {
    @get:Rule val locale = BritishEnglish()

    private val garden = Project("garden", "Garden", NOW.instant)
    private val store = FakeStore(
        listOf(
            task("a", "Buy garden gloves"), task("b", "Call Sam", notes = "about the garden fence"), task("c", "Order groceries"),
            task("d", "Paint the garden gate").copy(completedAt = NOW.instant), task("e", "Old garden list").copy(deletedAt = NOW.instant),
        ),
        listOf(garden),
    )

    @Test
    fun `one word finds tasks, notes, finished and deleted tasks and projects`() = onPhone(390, 844) {
        val app = OpenApp(store, Screen.Search)
        setContent { app.Content() }
        onNode(hasSetTextAction()).assertIsFocused().performTextInput("garden")
        waitForIdle()
        for (found in listOf("5 results", "Garden", "Buy garden gloves", "Call Sam", "Paint the garden gate", "Old garden list")) text(found).assertIsDisplayed()
        onNodeWithText("Order groceries").assertDoesNotExist()

        icon("Restore Old garden list").performClick()
        assertEquals(listOf("e"), store.restored)
        text("Garden").performClick()
        waitForIdle()
        assertEquals(Screen.OneProject("garden"), app.nav.current)
        app.back.press()
        waitForIdle()
        text("5 results").assertIsDisplayed()
    }

    @Test
    fun `it says so when nothing is found, and a result opens its task`() = onPhone(320, 568, fontScale = 2f) {
        val app = OpenApp(store, Screen.Search)
        setContent { app.Content() }
        onNode(hasSetTextAction()).performTextInput("zebra")
        waitForIdle()
        text("Nothing found").reveal().assertIsDisplayed()
        onNode(hasSetTextAction()).performTextClearance()
        onNode(hasSetTextAction()).performTextInput("gloves")
        waitForIdle()
        text("Buy garden gloves").performClick()
        waitForIdle()
        assertEquals("a", app.nav.editor?.taskId)
    }
}
