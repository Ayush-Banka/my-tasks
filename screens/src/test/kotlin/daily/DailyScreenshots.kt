package daily

import androidx.compose.runtime.Composable
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.toAwtImage
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SkikoComposeUiTest
import androidx.compose.ui.test.hasScrollToKeyAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.v2.runSkikoComposeUiTest
import androidx.compose.ui.unit.Density
import app.tidytasks.core.model.Density as RowDensity
import app.tidytasks.core.model.Problem
import app.tidytasks.core.model.TaskDraft
import app.tidytasks.core.store.TaskStore
import app.tidytasks.ui.AppRoot
import app.tidytasks.ui.Navigator
import app.tidytasks.ui.Screen
import java.io.File
import javax.imageio.ImageIO
import kotlin.test.Test
import org.junit.Rule

/** Draws each daily screen inside the real app shell and saves it as a picture to look at. */
@OptIn(ExperimentalTestApi::class)
class DailyScreenshots {
    @get:Rule val locale = BritishEnglish()

    /** With the keyboard up, only what is left above it is drawn. */
    private enum class Phone(val width: Int, val height: Int) {
        SMALL(320, 568), MEDIUM(360, 640), LARGE(412, 915), KEYBOARD_UP(320, 300), SIDEWAYS_KEYBOARD_UP(640, 150)
    }

    private fun shoot(
        name: String, phone: Phone, store: TaskStore, screen: Screen = Screen.Today, dark: Boolean = false, text: Float = 1f,
        steps: SkikoComposeUiTest.(Navigator) -> Unit = {},
    ) = runSkikoComposeUiTest(Size(phone.width * 2f, phone.height * 2f), Density(2f, text)) {
        val nav = Navigator(listOf(screen))
        val app: @Composable () -> Unit = { AppRoot(store, dark, nav) }
        setContent(app)
        waitForIdle()
        steps(nav)
        waitForIdle()
        val folder = File(System.getProperty("screenshots"), "daily").apply { mkdirs() }
        ImageIO.write(captureToImage().toAwtImage(), "png", File(folder, "$name.png"))
    }

    private val large = 2f

    @Test fun `today`() {
        shoot("today-412", Phone.LARGE, weekStore())
        shoot("today-360", Phone.MEDIUM, weekStore()) {
            scrollTo(row("2 finished today")).performClick()
        }
        shoot("today-320", Phone.SMALL, weekStore())
        shoot("today-dark-412", Phone.LARGE, weekStore(), dark = true)
        shoot("today-compact-360", Phone.MEDIUM, weekStore().apply { setDensity(RowDensity.COMPACT) })
        shoot("today-text200-320", Phone.SMALL, weekStore(), text = large)
        shoot("today-text200-412", Phone.LARGE, weekStore(), text = large)
        shoot("today-first-use-360", Phone.MEDIUM, FakeStore())
        shoot("today-nothing-due-360", Phone.MEDIUM, weekStore(WEEK.filter { it.id.first() in "un" }))
        shoot("today-all-done-360", Phone.MEDIUM, weekStore(WEEK.filter { it.isCompleted }))
        shoot("today-first-use-text200-320", Phone.SMALL, FakeStore(), text = large)
    }

    @Test fun `overview`() {
        shoot("overview-412", Phone.LARGE, weekStore(), Screen.Overview)
        shoot("overview-360", Phone.MEDIUM, weekStore(), Screen.Overview)
        shoot("overview-320", Phone.SMALL, weekStore(), Screen.Overview)
        shoot("overview-dark-412", Phone.LARGE, weekStore(), Screen.Overview, dark = true)
        shoot("overview-compact-412", Phone.LARGE, weekStore().apply { setDensity(RowDensity.COMPACT) }, Screen.Overview)
        shoot("overview-text200-320", Phone.SMALL, weekStore(), Screen.Overview, text = large)
        shoot("overview-text200-412", Phone.LARGE, weekStore(), Screen.Overview, text = large)
        shoot("overview-first-use-360", Phone.MEDIUM, FakeStore(), Screen.Overview)
        shoot("overview-upcoming-360", Phone.MEDIUM, weekStore(), Screen.Overview) { countTab("Upcoming").performClick() }
        shoot("overview-empty-groups-360", Phone.MEDIUM, weekStore(WEEK.filter { it.id.first() in "un" }), Screen.Overview)
    }

    @Test fun `overview filters`() {
        val filter: SkikoComposeUiTest.(Navigator) -> Unit = {
            onNodeWithContentDescription("Filter").performClick()
            onNodeWithText("High").performScrollTo().performClick()
            onNode(hasText("Show ", substring = true)).performClick()
        }
        shoot("overview-filtered-412", Phone.LARGE, weekStore(), Screen.Overview, steps = filter)
        shoot("overview-filtered-320", Phone.SMALL, weekStore(), Screen.Overview, steps = filter)
        shoot("overview-filtered-text200-320", Phone.SMALL, weekStore(), Screen.Overview, text = large, steps = filter)
        shoot("overview-no-results-360", Phone.MEDIUM, weekStore(), Screen.Overview) { onNode(hasSetTextAction()).performTextInput("umbrella") }
        shoot("overview-only-completed-360", Phone.MEDIUM, weekStore(), Screen.Overview) { onNode(hasSetTextAction()).performTextInput("printer paper") }
        shoot("filter-sheet-412", Phone.LARGE, weekStore(), Screen.Overview) { onNodeWithContentDescription("Filter").performClick() }
        shoot("filter-sheet-320", Phone.SMALL, weekStore(), Screen.Overview) { onNodeWithContentDescription("Filter").performClick() }
        shoot("filter-sheet-dark-360", Phone.MEDIUM, weekStore(), Screen.Overview, dark = true) { onNodeWithContentDescription("Filter").performClick() }
        shoot("filter-sheet-text200-320", Phone.SMALL, weekStore(), Screen.Overview, text = large) { onNodeWithContentDescription("Filter").performClick() }
    }

    @Test fun `editor`() {
        val new: SkikoComposeUiTest.(Navigator) -> Unit = { it.newTask(TODAY) }
        val more: SkikoComposeUiTest.(Navigator) -> Unit = {
            it.newTask(TODAY)
            waitForIdle()
            onNode(detail("Notes")).performScrollTo().performClick()
        }
        shoot("editor-new-412", Phone.LARGE, weekStore(), steps = new)
        shoot("editor-new-320", Phone.SMALL, weekStore(), steps = new)
        shoot("editor-new-dark-360", Phone.MEDIUM, weekStore(), dark = true, steps = new)
        shoot("editor-new-text200-320", Phone.SMALL, weekStore(), text = large, steps = new)
        shoot("editor-new-keyboard-320", Phone.KEYBOARD_UP, weekStore(), steps = new)
        shoot("editor-new-keyboard-text200-320", Phone.KEYBOARD_UP, weekStore(), text = large, steps = new)
        shoot("editor-new-keyboard-sideways", Phone.SIDEWAYS_KEYBOARD_UP, weekStore(), steps = new)
        shoot("editor-details-412", Phone.LARGE, weekStore(), steps = more)
        shoot("editor-details-320", Phone.SMALL, weekStore(), steps = more)
        shoot("editor-details-text200-412", Phone.LARGE, weekStore(), text = large, steps = more)
        shoot("editor-edit-412", Phone.LARGE, weekStore()) { it.edit("t2") }
        shoot("editor-edit-dark-360", Phone.MEDIUM, weekStore(), dark = true) { it.edit("o1") }
        shoot("editor-restored-360", Phone.MEDIUM, weekStore().apply { draft = TaskDraft(WEEK[5].fields) }) { it.newTask() }
        shoot("editor-similar-360", Phone.MEDIUM, weekStore()) {
            it.newTask()
            waitForIdle()
            titleField().performTextInput("Order grocreies")
            mainClock.advanceTimeBy(1_000)
        }
        shoot("editor-similar-text200-320", Phone.SMALL, weekStore(), text = large) {
            it.newTask()
            waitForIdle()
            titleField().performTextInput("Order grocreies")
            mainClock.advanceTimeBy(1_000)
        }
        shoot("editor-already-there-360", Phone.MEDIUM, weekStore()) {
            it.newTask(TODAY)
            waitForIdle()
            titleField().performTextInput("Order groceries")
            onNode(isPrimary("Add task")).performClick()
        }
        shoot("editor-not-saved-360", Phone.MEDIUM, weekStore().apply { failure = Problem(Problem.Kind.NO_SPACE) }) {
            it.newTask(TODAY)
            waitForIdle()
            titleField().performTextInput("Post the parcel")
            onNode(isPrimary("Add task")).performClick()
        }
        shoot("editor-discard-360", Phone.MEDIUM, weekStore()) {
            it.newTask(TODAY)
            waitForIdle()
            onNode(hasSetTextAction()).performTextInput("Call the plumber")
            tapOutsideSheet()
        }
    }

    @Test fun `date and time pickers`() {
        for ((phone, text) in listOf(Phone.LARGE to 1f, Phone.SMALL to 1f, Phone.SMALL to large)) {
            val size = "${phone.width}" + if (text > 1f) "-text200" else ""
            shoot("pick-date-$size", phone, weekStore(), text = text) {
                it.newTask(TODAY)
                waitForIdle()
                onNodeWithText("Pick a date").performScrollTo().performClick()
            }
            shoot("pick-time-$size", phone, weekStore(), text = text) {
                it.newTask(TODAY)
                waitForIdle()
                onNode(detail("Time")).performScrollTo().performClick()
            }
        }
    }
}
