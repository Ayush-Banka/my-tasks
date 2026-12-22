package daily

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performImeAction
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextClearance
import androidx.compose.ui.test.performTextInput
import app.tidytasks.core.model.Priority
import app.tidytasks.core.model.Problem
import app.tidytasks.core.model.TaskDraft
import app.tidytasks.core.model.TaskFields
import app.tidytasks.ui.AppRoot
import app.tidytasks.ui.Navigator
import app.tidytasks.ui.Screen
import java.time.LocalTime
import java.util.TimeZone
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.CompletableDeferred
import org.junit.Rule

class EditorTest {
    @get:Rule val compose = createComposeRule()
    @get:Rule val locale = BritishEnglish()

    private val nav = Navigator()
    private val groceries = WEEK.first { it.id == "t3" }

    private fun open(store: FakeStore) {
        compose.setContent { AppRoot(store, systemDark = false, nav = nav) }
        compose.waitForIdle()
    }

    private fun openNew(store: FakeStore, onToday: Boolean = false) {
        open(store)
        compose.runOnIdle { nav.newTask(TODAY.takeIf { onToday }) }
        compose.waitForIdle()
    }

    private fun openExisting(store: FakeStore, id: String) {
        open(store)
        compose.runOnIdle { nav.edit(id) }
        compose.waitForIdle()
    }

    private fun press(label: String) = compose.onNode(isPrimary(label)).performClick()

    @Test fun `a title and the keyboard's Done are enough to add a task`() {
        val store = weekStore()
        openNew(store)
        compose.titleField().assertIsFocused().performTextInput("Post the parcel")
        compose.titleField().performImeAction()
        compose.waitForIdle()
        assertEquals(listOf("Post the parcel"), store.added.map { it.second.fields.title })
        assertNull(nav.editor)
        assertNull(store.draft)
    }

    @Test fun `a double tap adds one task`() {
        val store = weekStore().apply { hold = CompletableDeferred() }
        openNew(store)
        compose.titleField().performTextInput("Post the parcel")
        press("Add task").performClick()
        compose.waitForIdle()
        compose.onNode(isPrimary("Add task")).assertIsNotEnabled()
        store.hold?.complete(Unit)
        compose.waitForIdle()
        assertEquals(1, store.added.size)
        assertNull(nav.editor)
    }

    @Test fun `a failed save keeps everything typed, says why, and can be tried again`() {
        val store = weekStore().apply { failure = Problem(Problem.Kind.NO_SPACE) }
        openNew(store)
        compose.titleField().performTextInput("Post the parcel")
        press("Add task")
        compose.waitForIdle()
        compose.onNodeWithText(Problem.Kind.NO_SPACE.message).assertIsDisplayed()
        compose.titleField().assertTextContains("Post the parcel")
        press("Add task")
        compose.waitForIdle()
        assertEquals(2, store.added.size)
        assertEquals(1, store.added.map { it.first }.distinct().size, "the retry must use the same id")
        assertNull(nav.editor)
    }

    @Test fun `a task without a title is not added and the reason is shown`() {
        val store = weekStore()
        openNew(store)
        press("Add task")
        compose.waitForIdle()
        compose.onNode(hasText("title", substring = true, ignoreCase = true) and !hasSetTextAction()).assertIsDisplayed()
        assertNotNull(nav.editor)
        assertEquals(WEEK.size, store.ready.tasks.size)
    }

    @Test fun `adding a task that is already there asks first`() {
        val store = weekStore()
        openNew(store, onToday = true)
        compose.titleField().performTextInput("order  Groceries")
        press("Add task")
        compose.waitForIdle()
        compose.onNodeWithText("You already have this task").assertIsDisplayed()
        assertTrue(store.added.isEmpty())
        compose.onNodeWithText("Add anyway").performClick()
        compose.waitForIdle()
        assertEquals(1, store.added.size)
        assertNull(nav.editor)
    }

    @Test fun `opening the task that is already there adds nothing`() {
        val store = weekStore()
        openNew(store, onToday = true)
        compose.titleField().performTextInput("Order groceries")
        press("Add task")
        compose.waitForIdle()
        compose.onNodeWithText("Open existing").performClick()
        compose.waitForIdle()
        compose.onNodeWithText("Edit task").assertIsDisplayed()
        compose.titleField().assertTextContains("Order groceries")
        assertTrue(store.added.isEmpty())
        assertNull(store.draft)
    }

    @Test fun `opening the task that is already there keeps notes it does not have`() {
        val store = weekStore()
        openNew(store, onToday = true)
        compose.titleField().performTextInput("Order groceries")
        compose.onNode(detail("Notes")).performScrollTo().performClick()
        compose.waitForIdle()
        compose.onNode(hasSetTextAction() and hasText("Notes")).performScrollTo().performTextInput("Ask for order 5521")
        press("Add task")
        compose.waitForIdle()
        compose.onNodeWithText("Open existing").performClick()
        compose.waitForIdle()
        compose.onNodeWithText("Edit task").assertIsDisplayed()
        assertEquals("Ask for order 5521", store.draft?.fields?.notes)

        compose.runOnIdle { nav.closeEditor() }
        compose.waitForIdle()
        compose.runOnIdle { nav.newTask() }
        compose.waitForIdle()
        compose.onNodeWithText("Restored your unfinished task").assertExists()
        compose.onNode(hasSetTextAction() and hasText("Notes")).assertTextContains("Ask for order 5521")
    }

    @Test fun `similar tasks are shown after a pause, two at most, and do not stop a save`() {
        val more = listOf(task("g2", "Order groceries", TODAY.plusDays(1)), task("g3", "Order groceries", TODAY.plusDays(2), project = HOME))
        val store = weekStore(WEEK + more)
        openNew(store)
        compose.mainClock.autoAdvance = false
        compose.titleField().performTextInput("Order grocreies")
        compose.mainClock.advanceTimeBy(300)
        assertTrue(store.lookups.isEmpty(), "still typing")
        compose.mainClock.advanceTimeBy(600)
        compose.mainClock.autoAdvance = true
        compose.waitForIdle()
        compose.onNodeWithText("Similar tasks already on your list").assertIsDisplayed()
        compose.onAllNodesWithContentDescription("Open Order groceries").assertCountEquals(2)
        press("Add task")
        compose.waitForIdle()
        assertEquals(1, store.added.size)
    }

    @Test fun `a different task is not called similar`() {
        val store = weekStore()
        openNew(store)
        compose.titleField().performTextInput("Order flowers")
        compose.mainClock.advanceTimeBy(1_000)
        compose.waitForIdle()
        assertTrue(store.lookups.isNotEmpty())
        compose.onNodeWithText("Similar", substring = true).assertDoesNotExist()
    }

    @Test fun `opening a similar task keeps what was typed for later`() {
        val store = weekStore()
        openNew(store)
        compose.titleField().performTextInput("Order grocreies")
        compose.mainClock.advanceTimeBy(1_000)
        compose.onNodeWithContentDescription("Open Order groceries").performClick()
        compose.waitForIdle()
        compose.onNodeWithText("Edit task").assertIsDisplayed()
        compose.titleField().assertTextContains(groceries.title)
        assertEquals("Order grocreies", store.draft?.fields?.title)
    }

    @Test fun `closing asks before throwing away what was typed`() {
        val store = weekStore()
        openNew(store)
        compose.titleField().performTextInput("Post the parcel")
        compose.tapOutsideSheet()
        compose.waitForIdle()
        compose.onNodeWithText("Discard changes?").assertIsDisplayed()
        compose.onNodeWithText("Keep editing").performClick()
        compose.waitForIdle()
        compose.titleField().assertTextContains("Post the parcel")
        compose.tapOutsideSheet()
        compose.waitForIdle()
        compose.onNodeWithText("Discard").performClick()
        compose.waitForIdle()
        assertNull(nav.editor)
        assertNull(store.draft)
        assertTrue(store.added.isEmpty())
    }

    @Test fun `closing an untouched sheet asks nothing`() {
        openNew(weekStore())
        compose.tapOutsideSheet()
        compose.waitForIdle()
        compose.onNodeWithText("Discard changes?").assertDoesNotExist()
        assertNull(nav.editor)
    }

    @Test fun `an unfinished task is kept while typing and offered back`() {
        val store = weekStore().apply { draft = TaskDraft(TaskFields("Post the par", notes = "Second class", priority = Priority.LOW)) }
        openNew(store)
        compose.onNodeWithText("Restored your unfinished task").assertIsDisplayed()
        compose.titleField().assertTextContains("Post the par")
        compose.titleField().performTextInput("cel")
        compose.mainClock.advanceTimeBy(1_000)
        compose.waitForIdle()
        assertEquals("Post the par".length + 3, store.draft?.fields?.title?.length)
        compose.onNodeWithText("Start fresh").performClick()
        compose.waitForIdle()
        assertNull(store.draft)
        compose.onNodeWithText("Second class").assertDoesNotExist()
    }

    @Test fun `a task that was just added is not offered back as unfinished`() {
        val store = weekStore()
        openNew(store)
        compose.titleField().performTextInput("Post the parcel")
        // Drafts are saved a moment after typing stops, which can fall while the sheet is closing.
        compose.mainClock.advanceTimeBy(300)
        press("Add task")
        compose.mainClock.advanceTimeBy(1_000)
        compose.waitForIdle()
        assertEquals(1, store.added.size)
        assertNull(store.draft, "saved as: ${store.drafts}")
    }

    @Test fun `a task that was just discarded is not offered back`() {
        val store = weekStore()
        openNew(store)
        compose.titleField().performTextInput("Post the parcel")
        compose.tapOutsideSheet()
        compose.waitForIdle()
        compose.mainClock.autoAdvance = false
        compose.onNodeWithText("Discard").performClick()
        repeat(100) { compose.mainClock.advanceTimeBy(16) }
        compose.mainClock.autoAdvance = true
        compose.waitForIdle()
        assertNull(nav.editor)
        assertNull(store.draft, "saved as: ${store.drafts}")
    }

    @Test fun `an unfinished task remembers the project it was going to make`() {
        val store = weekStore().apply { draft = TaskDraft(TaskFields("Prune the roses"), newProjectName = "Garden") }
        openNew(store)
        compose.onNode(hasSetTextAction() and hasText("New project name")).assertTextContains("Garden")
        // Nothing was changed, so closing asks nothing and keeps it.
        compose.tapOutsideSheet()
        compose.waitForIdle()
        assertNull(nav.editor)
        assertEquals("Garden", store.draft?.newProjectName)
    }

    @Test fun `a paste too long to keep is refused with the reason, and what was there stays`() {
        val store = weekStore()
        openExisting(store, groceries.id)
        val notes = hasSetTextAction() and hasText("Notes")
        if (compose.onAllNodes(notes).fetchSemanticsNodes().isEmpty()) compose.onNode(detail("Notes")).performScrollTo().performClick()
        compose.waitForIdle()
        compose.onNode(notes).performScrollTo().performTextInput("a".repeat(300_000))
        compose.waitForIdle()
        compose.onNodeWithText("too much text", substring = true).assertIsDisplayed()
        press("Save changes")
        compose.waitForIdle()
        assertEquals(groceries.fields, store.ready.tasks.getValue(groceries.id).fields)
    }

    @Test fun `closing a restored task without touching it keeps it for next time`() {
        val store = weekStore().apply { draft = TaskDraft(TaskFields("Post the parcel")) }
        openNew(store)
        compose.tapOutsideSheet()
        compose.waitForIdle()
        assertNull(nav.editor)
        assertEquals("Post the parcel", store.draft?.fields?.title)
    }

    @Test fun `editing saves against the version that was opened`() {
        val store = weekStore()
        openExisting(store, "t2")
        compose.onNodeWithText("Medium").performScrollTo().performClick()
        press("Save changes")
        compose.waitForIdle()
        val (original, draft) = store.edited.single()
        assertEquals(WEEK.first { it.id == "t2" }, original)
        assertEquals(original.fields.copy(priority = Priority.MEDIUM), draft.fields)
        assertNull(nav.editor)
    }

    @Test fun `saving without changes just closes`() {
        val store = weekStore()
        openExisting(store, "t2")
        press("Save changes")
        compose.waitForIdle()
        assertTrue(store.edited.isEmpty())
        assertNull(nav.editor)
    }

    @Test fun `completing a task saves its changes first`() {
        val store = weekStore()
        openExisting(store, "t3")
        compose.titleField().performTextClearance()
        compose.titleField().performTextInput("Order the big shop")
        compose.onNodeWithText("Mark as done").performScrollTo().performClick()
        compose.waitForIdle()
        val task = store.ready.tasks.getValue("t3")
        assertEquals("Order the big shop", task.title)
        assertTrue(task.isCompleted)
        assertNull(nav.editor)
    }

    @Test fun `deleting a task saves its changes first, so undo brings them back`() {
        val store = weekStore()
        openExisting(store, "t3")
        compose.titleField().performTextClearance()
        compose.titleField().performTextInput("Order the big shop")
        store.failure = Problem(Problem.Kind.NO_SPACE)
        compose.onNodeWithText("Delete").performScrollTo().performClick()
        compose.waitForIdle()
        compose.onNodeWithText(Problem.Kind.NO_SPACE.message).assertExists()
        compose.titleField().assertTextContains("Order the big shop")
        assertFalse(store.ready.tasks.getValue("t3").isDeleted)

        compose.onNodeWithText("Delete").performScrollTo().performClick()
        compose.waitForIdle()
        val task = store.ready.tasks.getValue("t3")
        assertEquals("Order the big shop", task.title)
        assertTrue(task.isDeleted)
        assertNull(nav.editor)
    }

    @Test fun `delete needs no confirmation because it can be undone`() {
        val store = weekStore()
        openExisting(store, "t3")
        compose.onNodeWithText("Delete").performScrollTo().performClick()
        compose.waitForIdle()
        assertTrue(store.ready.tasks.getValue("t3").isDeleted)
        assertNull(nav.editor)
    }

    @Test fun `a completed task can be reopened`() {
        val store = weekStore()
        openExisting(store, "c1")
        compose.onNodeWithText("Reopen").performScrollTo().performClick()
        compose.waitForIdle()
        assertTrue(store.ready.tasks.getValue("c1").isActive)
    }

    @Test fun `a picked date is the date that is saved, on either side of the date line`() {
        val before = TimeZone.getDefault()
        val store = weekStore()
        openNew(store)
        try {
            for ((zone, chip, day) in listOf(Triple("Pacific/Kiritimati", "Pick a date", 17), Triple("America/Los_Angeles", "Tue 17 Mar", 24))) {
                TimeZone.setDefault(TimeZone.getTimeZone(zone))
                compose.onNodeWithText(chip).performClick()
                compose.waitForIdle()
                compose.onNode(hasContentDescription("$day March 2026", substring = true)).performClick()
                compose.onNodeWithText("Set Tuesday, $day March").performClick()
                compose.waitForIdle()
                compose.onNodeWithText("Tue $day Mar").assertIsSelected()
            }
        } finally {
            TimeZone.setDefault(before)
        }
        compose.titleField().performTextInput("Post the parcel")
        press("Add task")
        compose.waitForIdle()
        assertEquals(TODAY.plusDays(14), store.added.single().second.fields.dueDate)
    }

    @Test fun `a time picked without a date is for today, and goes away with it`() {
        val store = weekStore()
        openNew(store)
        compose.onNodeWithContentDescription("Time: Any time").performScrollTo().performClick()
        compose.waitForIdle()
        compose.onNodeWithText("Set 09:00").performClick()
        compose.waitForIdle()
        compose.onNodeWithContentDescription("Time: 09:00").assertExists()
        compose.onNodeWithText("Today").assertIsSelected()
        // Tapping the chosen day again takes it away, and the time goes with it.
        compose.onNodeWithText("Today").performClick()
        compose.waitForIdle()
        compose.onNodeWithContentDescription("Time: Any time").assertExists()
        compose.onNodeWithContentDescription("Reminder: Needs a time").assertExists()
        compose.titleField().performTextInput("Post the parcel")
        press("Add task")
        compose.waitForIdle()
        assertNull(store.added.single().second.fields.dueTime)
    }

    @Test fun `a picked time is saved`() {
        val store = weekStore()
        openExisting(store, "t3")
        compose.onNode(detail("Time")).performScrollTo().performClick()
        compose.waitForIdle()
        compose.onNodeWithText("Set 09:00").performClick()
        compose.waitForIdle()
        press("Save changes")
        compose.waitForIdle()
        assertEquals(LocalTime.of(9, 0), store.edited.single().second.fields.dueTime)
    }

    @Test fun `a project can be made while adding a task`() {
        val store = weekStore()
        openNew(store)
        compose.titleField().performTextInput("Prune the roses")
        compose.onNodeWithContentDescription("Project: No project").performScrollTo().performClick()
        compose.waitForIdle()
        compose.onNodeWithText("New project").performClick()
        compose.waitForIdle()
        compose.onNode(hasSetTextAction() and hasText("New project name")).performTextInput("Garden")
        press("Add task")
        compose.waitForIdle()
        assertEquals("Garden", store.added.single().second.newProjectName)
    }

    @Test fun `going to paste a list keeps what was typed`() {
        val store = weekStore()
        openNew(store)
        compose.titleField().performTextInput("Post the parcel")
        compose.onNodeWithText("Paste a list").performClick()
        compose.waitForIdle()
        assertEquals(Screen.BulkPaste, nav.current)
        assertNull(nav.editor)
        assertEquals("Post the parcel", store.draft?.fields?.title)
    }

    @Test fun `long and unusual titles are kept exactly`() {
        val store = weekStore()
        val title = "Résumé für Zoë 👩‍👩‍👧 שלום " + "a very long title ".repeat(24).trim()
        openNew(store)
        compose.titleField().performTextInput(title)
        press("Add task")
        compose.waitForIdle()
        assertEquals(title, store.added.single().second.fields.title)
        compose.runOnIdle { nav.showMain(Screen.Overview) }
        compose.waitForIdle()
        compose.scrollTo(row(title)).assertIsDisplayed()
        compose.onAllNodes(checkbox(title)).assertCountEquals(1)
    }
}
