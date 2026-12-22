package daily

import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.v2.runSkikoComposeUiTest
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import app.tidytasks.core.model.Priority
import app.tidytasks.core.rules.Group
import app.tidytasks.ui.AppRoot
import app.tidytasks.ui.Navigator
import app.tidytasks.ui.Screen
import app.tidytasks.ui.rememberNavigator
import kotlinx.coroutines.CompletableDeferred
import org.junit.Rule
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

@OptIn(ExperimentalTestApi::class)
class SmallPhoneTest {
    @get:Rule val locale = BritishEnglish()

    private val smallPhone = Size(640f, 1136f)

    @Test fun `at double text size the main button is in view and works`() = runSkikoComposeUiTest(smallPhone, Density(2f, 2f)) {
        val store = weekStore()
        val nav = Navigator()
        setContent { AppRoot(store, systemDark = false, nav = nav) }
        waitForIdle()
        runOnIdle { nav.newTask() }
        waitForIdle()
        titleField().performTextInput("Post the parcel")
        onNode(detail("Priority")).performScrollTo().performClick()
        waitForIdle()
        onNodeWithText("High").performScrollTo().performClick()
        waitForIdle()
        val button = onNode(isPrimary("Add task")).assertIsDisplayed()
        assertTrue(button.getBoundsInRoot().let { it.bottom <= 568.dp && it.bottom - it.top >= 48.dp })
        button.performClick()
        waitForIdle()
        assertEquals(Priority.HIGH, store.added.single().second.fields.priority)
    }

    @Test fun `at double text size all the counts are in view on Overview`() = runSkikoComposeUiTest(smallPhone, Density(2f, 2f)) {
        val nav = Navigator()
        setContent { AppRoot(weekStore(), systemDark = false, nav = nav) }
        waitForIdle()
        runOnIdle { nav.showMain(Screen.Overview) }
        waitForIdle()
        for (label in listOf("All") + Group.entries.map { it.label }) {
            val tab = countTab(label)
            assertEquals(tab.getUnclippedBoundsInRoot(), tab.getBoundsInRoot(), "$label is cut off")
        }
    }

    @Test fun `turning the phone keeps the open form and everything in it`() = runSkikoComposeUiTest(smallPhone, Density(2f)) {
        val store = weekStore()
        val phone = TurningPhone(this)
        phone.setContent { AppRoot(store, systemDark = false, nav = rememberNavigator()) }
        waitForIdle()
        onNode(addButton()).performClick()
        waitForIdle()
        titleField().performTextInput("Post the parcel")
        onNodeWithText("Tomorrow").performClick()
        onNode(detail("Priority")).performScrollTo().performClick()
        waitForIdle()
        onNodeWithText("Medium").performScrollTo().performClick()
        waitForIdle()
        phone.turn()
        waitForIdle()
        titleField().assertTextContains("Post the parcel")
        onNode(isPrimary("Add task")).performClick()
        waitForIdle()
        val (id, draft) = store.added.single()
        assertEquals("new-1", id, "the id is chosen once, before turning")
        assertEquals("Post the parcel" to TODAY.plusDays(1), draft.fields.title to draft.fields.dueDate)
        assertEquals(Priority.MEDIUM, draft.fields.priority)
    }

    @Test fun `turning the phone while a task is being added never offers it again`() {
        // Before it is stored, as the form starts to close, and part of the way through.
        for (frames in listOf(null, 0, 1, 4, 8)) runSkikoComposeUiTest(smallPhone, Density(2f)) {
            val store = weekStore()
            val phone = TurningPhone(this)
            lateinit var nav: Navigator
            var closed = 0
            phone.setContent {
                nav = rememberNavigator()
                DisposableEffect(Unit) { onDispose { closed++ } }
                AppRoot(store, systemDark = false, nav = nav)
            }
            waitForIdle()
            onNode(addButton()).performClick()
            waitForIdle()
            titleField().performTextInput("Post the parcel")
            mainClock.advanceTimeBy(1_000)
            waitForIdle()
            assertEquals("Post the parcel", store.draft?.fields?.title)
            if (frames == null) store.hold = CompletableDeferred()

            mainClock.autoAdvance = false
            onNode(isPrimary("Add task")).performClick()
            var waited = 0
            while (store.added.isEmpty() && waited++ < 50) mainClock.advanceTimeByFrame()
            repeat(frames ?: 3) { mainClock.advanceTimeByFrame() }
            assertNotNull(nav.editor, "the form had already closed, so this tests nothing")
            phone.turnMidway()
            assertEquals(1, closed, "the phone was not really turned")
            store.hold?.complete(Unit)
            mainClock.autoAdvance = true
            mainClock.advanceTimeBy(2_000)
            waitForIdle()

            assertNull(nav.editor, "turned after $frames frames")
            assertNull(store.draft, "turned after $frames frames")
            assertEquals(WEEK.size + 1, store.ready.tasks.size)
        }
    }

    @Test fun `turning the phone keeps the search and filters`() = runSkikoComposeUiTest(smallPhone, Density(2f)) {
        val phone = TurningPhone(this)
        val store = weekStore()
        val nav = Navigator(listOf(Screen.Overview))
        phone.setContent { AppRoot(store, systemDark = false, nav = nav) }
        waitForIdle()
        searchField().performTextInput("the")
        waitForIdle()
        val before = countIn("Today")
        phone.turn()
        waitForIdle()
        searchField().assertTextContains("the")
        assertEquals(before, countIn("Today"))
    }
}
