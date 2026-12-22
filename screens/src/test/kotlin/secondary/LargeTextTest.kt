package secondary

import androidx.compose.ui.test.DesktopComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isHeading
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.unit.dp
import app.tidytasks.ui.Screen
import org.junit.Rule
import org.junit.Test
import kotlin.test.assertEquals

/** A small phone with text at twice the usual size: every main button can still be reached and used. */
@OptIn(ExperimentalTestApi::class)
class LargeTextTest {
    @get:Rule val locale = BritishEnglish()

    private fun smallPhone(screen: Screen, store: FakeStore = FakeStore(ALIKE + DELETED, PROJECTS), test: suspend DesktopComposeUiTest.(OpenApp) -> Unit) =
        onPhone(320, 568, fontScale = 2f) {
            val app = OpenApp(store, screen)
            setContent { app.Content() }
            test(app)
        }

    private fun SemanticsNodeInteraction.use() { assertIsDisplayed().assertHeightIsAtLeast(48.dp).performClick() }

    @Test fun `compare and merge`() = smallPhone(Screen.Compare(listOf("bank-1", "bank-2"))) { app ->
        button("Keep both").performScrollTo().assertIsDisplayed()
        button("Merge").performScrollTo().use()
        waitForIdle()
        choice("Yesterday").performScrollTo().performClick()
        choice("High").performScrollTo().performClick()
        button("Merge tasks").performScrollTo().use()
        waitForIdle()
        assertEquals(1, app.store.merged.size)
    }

    @Test fun `long and unicode titles`() = smallPhone(Screen.Compare(listOf("long-1", "long-2", "rent-1"))) { app ->
        onNode(hasText(UNICODE) and isHeading()).performScrollTo().assertIsDisplayed()
        button("Merge").performScrollTo().use()
        waitForIdle()
        choice("Fri 20 Mar").performScrollTo().performClick()
        button("Merge tasks").performScrollTo().assertIsDisplayed()
        assertEquals(0, app.store.merged.size)
    }

    @Test fun `what would be lost`() = smallPhone(Screen.Compare(listOf("bank-1", "bank-2"))) {
        onAllNodes(keepOnlyButton())[0].performScrollTo().performClick()
        waitForIdle()
        for (label in listOf("Merge instead", "Keep only this one", "Cancel")) dialogButton(label).assertIsDisplayed()
        dialogButton("Merge instead").use()
        waitForIdle()
        text("After merging").assertExists()
    }

    @Test fun `paste and add`() = smallPhone(Screen.BulkPaste) { app ->
        field("One task per line").performTextInput(PASTED)
        button("Preview").performScrollTo().use()
        waitForIdle()
        onNode(hasScrollToNodeAction()).performScrollToNode(hasText("Add 6 tasks") and hasClickAction())
        button("Add 6 tasks").use()
        waitForIdle()
        assertEquals(listOf("Buy milk", "Water the plants", "Book the dentist", "Send signed lease form today", UNICODE, "Post the parcel"),
            app.store.added.single().map { it.fields.title })
    }

    @Test fun `projects and recently deleted`() {
        smallPhone(Screen.Projects) {
            onNode(hasScrollToNodeAction()).performScrollToNode(hasText("New project"))
            button("New project").use()
            waitForIdle()
            dialogButton("Add project").assertIsDisplayed()
            dialogButton("Cancel").use()
        }
        smallPhone(Screen.OneProject("home")) {
            icon("Change project").use()
            button("Delete project").use()
            waitForIdle()
            dialogButton("Delete project").assertIsDisplayed()
            dialogButton("Keep it").assertIsDisplayed()
        }
        smallPhone(Screen.RecentlyDeleted) { app ->
            onNode(hasScrollToNodeAction()).performScrollToNode(hasText("Delete all permanently"))
            button("Delete all permanently").use()
            waitForIdle()
            dialogButton("Delete all").assertIsDisplayed()
            dialogButton("Cancel").assertIsDisplayed()
            dialogButton("Delete all").performClick()
            waitForIdle()
            assertEquals(1, app.store.erased)
        }
    }
}
