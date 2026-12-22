package secondary

import androidx.compose.ui.graphics.toAwtImage
import androidx.compose.ui.test.DesktopComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeUp
import app.tidytasks.core.model.Problem
import app.tidytasks.ui.Screen
import java.io.File
import javax.imageio.ImageIO
import kotlin.test.assertTrue
import org.junit.Rule
import org.junit.Test

private data class Look(val name: String, val width: Int, val height: Int, val dark: Boolean = false, val fontScale: Float = 1f)

private val LOOKS = listOf(
    Look("320-light", 320, 568), Look("360-dark", 360, 640, dark = true), Look("412-light", 412, 915), Look("320-light-200", 320, 568, fontScale = 2f),
)

/** Draws every screen and state of these screens to build/screenshots/secondary, to be looked at. */
@OptIn(ExperimentalTestApi::class)
class ScreenshotTest {
    @get:Rule val locale = BritishEnglish()

    private fun shoot(name: String, screen: Screen, store: () -> FakeStore, steps: DesktopComposeUiTest.(OpenApp) -> Unit = {}) {
        for (look in LOOKS) {
            onPhone(look.width, look.height, look.fontScale) {
                val app = OpenApp(store(), screen)
                setContent { app.Content(look.dark) }
                steps(app)
                waitForIdle()
                val file = File(System.getProperty("screenshots"), "secondary/$name-${look.name}.png")
                file.parentFile.mkdirs()
                assertTrue(ImageIO.write(captureToImage().toAwtImage(), "png", file))
            }
        }
    }

    private fun DesktopComposeUiTest.scrollToEnd() = repeat(6) { onAllNodes(hasScrollAction()).onFirst().performTouchInput { swipeUp() } }

    private val alike = { FakeStore(ALIKE, PROJECTS) }
    private val bank = Screen.Compare(listOf("bank-1", "bank-2"))

    @Test fun duplicates() {
        shoot("duplicates", Screen.Duplicates, alike)
        shoot("duplicates-end", Screen.Duplicates, alike) { scrollToEnd() }
        shoot("duplicates-none", Screen.Duplicates, { FakeStore(listOf(MILK)) })
        shoot("duplicates-checking", Screen.Duplicates, { FakeStore(ALIKE, PROJECTS, checked = false) })
    }

    @Test fun compare() {
        shoot("compare", bank, alike)
        shoot("compare-end", bank, alike) { scrollToEnd() }
        shoot("compare-long", Screen.Compare(listOf("long-1", "long-2")), alike)
        shoot("compare-resolved", Screen.Compare(listOf("milk-1", "gone")), alike)
        shoot("compare-loss", bank, alike) { onAllNodes(keepOnlyButton()).onFirst().performScrollTo().performClick() }
    }

    @Test fun merge() {
        val open: DesktopComposeUiTest.() -> Unit = { button("Merge").reveal().performClick(); waitForIdle() }
        shoot("merge", bank, alike) { open() }
        shoot("merge-end", bank, alike) { open(); scrollToEnd() }
        shoot("merge-failed", bank, alike) { app ->
            open()
            app.store.failure = Problem(Problem.Kind.NO_SPACE)
            choice("Yesterday").performScrollTo().performClick()
            choice("High").performScrollTo().performClick()
            button("Merge tasks").reveal().performClick()
        }
    }

    @Test fun bulk() {
        shoot("paste-empty", Screen.BulkPaste, alike)
        val type: DesktopComposeUiTest.() -> Unit = { field("One task per line").performTextInput(PASTED) }
        shoot("paste-typed", Screen.BulkPaste, alike) { type(); choice("Tomorrow").performScrollTo().performClick() }
        shoot("paste-options", Screen.BulkPaste, alike) { type(); scrollToEnd() }
        val preview: DesktopComposeUiTest.() -> Unit = {
            type(); choice("Today").performScrollTo().performClick(); button("Preview").reveal().performClick(); waitForIdle()
        }
        shoot("preview", Screen.BulkPaste, alike) { preview() }
        shoot("preview-end", Screen.BulkPaste, alike) { preview(); scrollToEnd() }
        shoot("preview-ignored", Screen.BulkPaste, alike) {
            field("One task per line").performTextInput((1..512).joinToString("\n") { "Label box $it" })
            button("Preview").reveal().performClick()
        }
    }

    @Test fun settings() {
        val deleted = { FakeStore(DELETED + ALIKE, PROJECTS) }
        shoot("settings", Screen.Settings, deleted)
        shoot("settings-end", Screen.Settings, deleted) { scrollToEnd() }
        shoot("projects", Screen.Projects, deleted)
        shoot("projects-none", Screen.Projects, { FakeStore() })
        shoot("project", Screen.OneProject("home"), deleted)
        shoot("project-rename-failed", Screen.OneProject("home"), deleted) { app ->
            app.store.failure = Problem(Problem.Kind.INVALID, "You already have a project with that name.")
            changeProject("Rename")
            waitForIdle()
            dialogButton("Rename").performClick()
        }
        shoot("project-delete", Screen.OneProject("home"), deleted) { changeProject("Delete project") }
        shoot("deleted", Screen.RecentlyDeleted, deleted)
        shoot("deleted-none", Screen.RecentlyDeleted, { FakeStore() })
        shoot("deleted-confirm", Screen.RecentlyDeleted, deleted) {
            onNode(hasScrollToNodeAction()).performScrollToNode(hasText("Delete all permanently"))
            button("Delete all permanently").performClick()
        }
    }
}
