package secondary

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import app.tidytasks.core.model.Density
import app.tidytasks.core.model.Problem
import app.tidytasks.core.model.ThemeChoice
import app.tidytasks.core.store.AppState
import app.tidytasks.ui.Screen
import org.junit.Rule
import org.junit.Test
import kotlin.test.assertEquals

class SettingsTest {
    @get:Rule val locale = BritishEnglish()
    @get:Rule val rule = createComposeRule()

    private val store = FakeStore(DELETED + ALIKE, PROJECTS)
    private val state get() = store.state.value as AppState.Ready

    private fun open(screen: Screen): OpenApp = OpenApp(store, screen).also { app -> rule.setContent { app.Content() } }
    private fun dialogIsOpen() = rule.onAllNodes(isDialog()).fetchSemanticsNodes().isNotEmpty()

    @Test fun `appearance and list size are set at once`() {
        open(Screen.Settings)
        rule.choice("System").assertIsSelected()
        rule.choice("Dark").performScrollTo().performClick()
        rule.choice("Compact").performScrollTo().performClick()
        rule.waitForIdle()
        assertEquals(ThemeChoice.DARK, state.settings.theme)
        assertEquals(Density.COMPACT, state.settings.density)
        rule.choice("Dark").assertIsSelected()
        rule.choice("Compact").assertIsSelected()
    }

    @Test fun `settings lead to the other screens and never call the storage encrypted by the app`() {
        val app = open(Screen.Settings)
        rule.onNode(hasText("Recently deleted") and hasText("4")).performClick()
        rule.waitForIdle()
        assertEquals(Screen.RecentlyDeleted, app.nav.current)
        app.nav.back()
        rule.waitForIdle()
        rule.button("Notifications").performClick()
        rule.waitForIdle()
        assertEquals(Screen.Notifications, app.nav.current)
        app.nav.back()
        rule.waitForIdle()
        val encrypted = rule.onAllNodes(hasText("encrypted", substring = true)).fetchSemanticsNodes()
            .flatMap { it.config.getOrNull(SemanticsProperties.Text).orEmpty() }.map { it.text }
        assertEquals(listOf("Android may include them in its own encrypted backup, or when you move to a new phone."), encrypted)
    }

    @Test fun `deleting permanently asks first and says how many`() {
        open(Screen.RecentlyDeleted)
        rule.button("Delete all permanently").performClick()
        rule.waitForIdle()
        assertEquals(0, store.erased)
        rule.text("Delete 4 tasks permanently?").assertExists()
        rule.text("They will be erased from this phone. This cannot be undone.").assertExists()

        rule.dialogButton("Cancel").performClick()
        rule.waitForIdle()
        assertEquals(0, store.erased)
        assertEquals(4, state.deleted.size)

        rule.button("Delete all permanently").performClick()
        rule.waitForIdle()
        rule.dialogButton("Delete all").performClick()
        rule.waitForIdle()
        assertEquals(1, store.erased)
        rule.text("Nothing here").assertExists()
    }

    @Test fun `a permanent delete that fails says why and can be tried again`() {
        open(Screen.RecentlyDeleted)
        store.failure = Problem(Problem.Kind.NO_SPACE)
        rule.button("Delete all permanently").performClick()
        rule.waitForIdle()
        rule.dialogButton("Delete all").performClick()
        rule.waitForIdle()
        rule.onNode(hasText(store.failure!!.message, substring = true)).assertExists()
        store.failure = null
        rule.dialogButton("Delete all").performClick()
        rule.waitForIdle()
        assertEquals(1, store.erased)
    }

    @Test fun `deleted tasks are newest first, and a quick second tap restores only one`() {
        open(Screen.RecentlyDeleted)
        rule.text("Deleted today, 09:40").assertExists()
        rule.onNode(hasText("Merged")).assertExists()
        rule.icon("Restore Renew the library card").performClick()
        rule.icon("Restore Call the bank").performClick()
        rule.waitForIdle()
        assertEquals(listOf("gone-1"), store.restored)
        assertEquals(listOf("gone-2", "gone-3", "gone-4"), state.deleted.map { it.id })
    }

    @Test fun `a rename that fails keeps the typed name and shows the reason`() {
        open(Screen.OneProject("home"))
        rule.changeProject("Rename")
        rule.waitForIdle()
        store.failure = Problem(Problem.Kind.INVALID, "You already have a project with that name.")
        rule.field("Project name").performTextReplacement("Work")
        rule.dialogButton("Rename").performClick()
        rule.waitForIdle()
        rule.onNode(hasText("You already have a project with that name.")).assertExists()
        assertEquals("Work", rule.field("Project name").fetchSemanticsNode().config.getOrNull(SemanticsProperties.EditableText)!!.text)
        assertEquals("Home", state.projects.getValue("home").name)

        store.failure = null
        rule.field("Project name").performTextReplacement("House")
        rule.dialogButton("Rename").performClick()
        rule.waitForIdle()
        assertEquals("House", state.projects.getValue("home").name)
        assertEquals(false, dialogIsOpen())
    }

    @Test fun `deleting a project says what happens to its tasks and keeps them`() {
        val app = open(Screen.OneProject("home"))
        rule.changeProject("Delete project")
        rule.waitForIdle()
        rule.text("Its 4 tasks stay in the app, without a project.").assertExists()
        assertEquals(3, state.projects.size)
        rule.dialogButton("Delete project").performClick()
        rule.waitForIdle()
        assertEquals(setOf("work", "long"), state.projects.keys)
        assertEquals(null, state.tasks.getValue("bank-1").projectId)
        assertEquals(Screen.Today, app.nav.current, "the page of a project that is gone closes")
    }

    @Test fun `the first project can be added from the empty screen`() {
        val app = OpenApp(FakeStore(), Screen.Projects)
        rule.setContent { app.Content() }
        rule.button("New project").performClick()
        rule.waitForIdle()
        rule.field("Project name").performTextReplacement("Garden")
        rule.dialogButton("Add project").performClick()
        rule.waitForIdle()
        rule.onNode(hasText("Garden") and hasText("No tasks yet")).assertExists()
    }
}
