package secondary

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.filterToOne
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import app.tidytasks.core.duplicates.MatchLevel
import app.tidytasks.core.model.Priority
import app.tidytasks.core.model.Problem
import app.tidytasks.ui.Screen
import kotlinx.coroutines.CompletableDeferred
import org.junit.Rule
import org.junit.Test
import java.time.LocalDate
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class CompareTest {
    @get:Rule val locale = BritishEnglish()
    @get:Rule val rule = createComposeRule()

    private fun open(vararg ids: String, store: FakeStore = FakeStore(ALIKE, PROJECTS)): OpenApp {
        val app = OpenApp(store, Screen.Compare(ids.toList()))
        app.nav.back()
        app.nav.open(Screen.Duplicates)
        app.nav.open(Screen.Compare(ids.toList()))
        rule.setContent { app.Content() }
        return app
    }

    private fun startMerge(app: OpenApp = open("bank-1", "bank-2")): OpenApp {
        rule.button("Merge").performClick()
        rule.waitForIdle()
        return app
    }

    private fun choose(option: String) = rule.choice(option).performScrollTo().performClick()
    private fun save() = rule.button("Merge tasks").performClick()

    @Test fun `conflicting dates and priorities start with nothing chosen and block the merge`() {
        startMerge()
        for (option in listOf("Yesterday", "Fri 13 Mar, 09:30", "High", "Low")) rule.choice(option).assertIsNotSelected()
        rule.onAllNodes(hasText("Choose one")).assertCountEquals(2)
        rule.button("Merge tasks").assertIsNotEnabled()
        rule.text("Still to choose: due date and priority.").assertExists()

        choose("Fri 13 Mar, 09:30")
        rule.button("Merge tasks").assertIsNotEnabled()
        rule.text("Still to choose: priority.").assertExists()

        choose("Low")
        rule.button("Merge tasks").assertIsEnabled()
        rule.text("The other task moves to Recently deleted. You can undo this.").assertExists()
    }

    @Test fun `the chosen values are the ones merged, then the list comes back`() {
        val app = startMerge()
        rule.choice("Added Sun 8 Mar, 18:40").performClick()
        choose("Yesterday")
        choose("Low")
        save()
        rule.waitForIdle()

        val plan = app.store.merged.single()
        assertEquals("bank-2", plan.target.id)
        assertEquals(listOf("bank-1"), plan.sources.map { it.id })
        val result = plan.result!!
        assertEquals(LocalDate.parse("2026-03-09"), result.dueDate)
        assertEquals(null, result.dueTime)
        assertEquals(Priority.LOW, result.priority)
        assertTrue("Ask about the card fee." in result.notes && "Bring the new address." in result.notes)
        assertEquals(Screen.Duplicates, app.nav.current)
    }

    @Test fun `only one version of the notes can be kept`() {
        val app = startMerge()
        choose("Yesterday")
        choose("High")
        rule.onAllNodes(hasText("Only these notes")).filterToOne(hasText("Bring the new address.")).performScrollTo().performClick()
        save()
        rule.waitForIdle()
        assertEquals("Bring the new address.", app.store.merged.single().result!!.notes)
    }

    @Test fun `a merge that is not saved says why and keeps every choice`() {
        val app = startMerge()
        app.store.failure = Problem(Problem.Kind.NO_SPACE)
        choose("Yesterday")
        choose("Low")
        save()
        rule.waitForIdle()

        rule.text(app.store.failure!!.message).assertIsDisplayed()
        rule.choice("Yesterday").assertIsSelected()
        rule.choice("Low").assertIsSelected()
        assertEquals(0, app.store.merged.size)

        app.store.failure = null
        save()
        rule.waitForIdle()
        assertEquals(LocalDate.parse("2026-03-09") to null, app.store.merged.single().result!!.let { it.dueDate to it.dueTime })
        assertEquals(Screen.Duplicates, app.nav.current)
    }

    @Test fun `tapping merge twice merges once`() {
        val app = startMerge()
        choose("Yesterday")
        choose("Low")
        app.store.hold = CompletableDeferred()
        save()
        rule.waitForIdle()
        rule.button("Merge tasks").assertIsNotEnabled()
        rule.choice("High").assertIsNotEnabled()
        app.back.press()
        rule.waitForIdle()
        rule.button("Merge tasks").assertExists()

        app.store.hold!!.complete(Unit)
        rule.waitForIdle()
        assertEquals(1, app.store.merged.size)
        assertEquals(Screen.Duplicates, app.nav.current)
    }

    @Test fun `back from the merge step returns to comparing and keeps the choices`() {
        val app = startMerge()
        choose("Low")
        app.back.press()
        rule.waitForIdle()
        rule.text("Compare tasks").assertExists()
        assertTrue(app.nav.current is Screen.Compare)

        startMerge(app)
        rule.choice("Low").assertIsSelected()
        app.back.press()
        rule.waitForIdle()
        app.back.press()
        rule.waitForIdle()
        assertEquals(Screen.Duplicates, app.nav.current)
    }

    @OptIn(ExperimentalTestApi::class)
    @Test fun `turning the phone keeps the merge step and every choice`() = onPhone(360, 640) {
        val app = OpenApp(FakeStore(ALIKE, PROJECTS), Screen.Compare(listOf("bank-1", "bank-2")))
        val phone = TurningPhone(this)
        phone.setContent { app.Content() }
        button("Merge").performClick()
        waitForIdle()
        choice("Added Sun 8 Mar, 18:40").performScrollTo().performClick()
        choice("Fri 13 Mar, 09:30").performScrollTo().performClick()
        choice("High").performScrollTo().performClick()
        phone.turn()
        choice("Added Sun 8 Mar, 18:40").assertIsSelected()
        choice("Fri 13 Mar, 09:30").assertIsSelected()
        choice("High").assertIsSelected()
        button("Merge tasks").assertIsEnabled()
    }

    @Test fun `keeping one asks first when the other knows something more`() {
        val app = open("bank-1", "bank-2")
        rule.onAllNodes(keepOnlyButton()).onFirst().performClick()
        rule.waitForIdle()
        assertEquals(0, app.store.keptOnly.size)
        rule.text("The other task is due Fri 13 Mar at 09:30").assertExists()
        rule.text("The other task has low priority").assertExists()
        rule.text("The other task has different notes").assertExists()

        rule.dialogButton("Keep only this one").performClick()
        rule.waitForIdle()
        val (kept, others) = app.store.keptOnly.single()
        assertEquals("bank-1", kept.id)
        assertEquals(listOf("bank-2"), others.map { it.id })
        assertEquals(Screen.Duplicates, app.nav.current)
    }

    @Test fun `merging instead starts from the task that was going to be kept`() {
        val app = open("bank-1", "bank-2")
        rule.onAllNodes(keepOnlyButton())[1].performScrollTo().performClick()
        rule.waitForIdle()
        rule.dialogButton("Merge instead").performClick()
        rule.waitForIdle()
        rule.choice("Added Sun 8 Mar, 18:40").assertIsSelected()
        assertEquals(0, app.store.keptOnly.size)
    }

    @Test fun `keeping one happens at once when nothing would be lost`() {
        val app = open("milk-1", "milk-2")
        rule.onAllNodes(keepOnlyButton()).onFirst().performClick()
        rule.waitForIdle()
        assertEquals("milk-1", app.store.keptOnly.single().first.id)
        assertEquals(Screen.Duplicates, app.nav.current)
    }

    @Test fun `keep both passes on the item from the list and explains what follows`() {
        val app = open("milk-1", "milk-2")
        rule.text("If you keep both, this pair is not suggested again unless one of them changes.").assertExists()
        rule.button("Keep both").performClick()
        rule.waitForIdle()
        val item = app.store.keptBoth.single()
        assertEquals(setOf("milk-1", "milk-2"), item.tasks.map { it.id }.toSet())
        assertEquals(MatchLevel.SAME, item.level)
        assertTrue(item.reasons.isNotEmpty())
        assertEquals(Screen.Duplicates, app.nav.current)
    }

    @Test fun `keep all works for tasks the list does not know as a group`() {
        val app = open("bank-1", "bank-2", "milk-1")
        rule.button("Keep all").performClick()
        rule.waitForIdle()
        assertEquals(listOf("bank-1", "bank-2", "milk-1"), app.store.keptBoth.single().tasks.map { it.id })
    }

    @Test fun `a failure while keeping both stays on the screen`() {
        val app = open("milk-1", "milk-2")
        app.store.failure = Problem(Problem.Kind.NO_SPACE)
        rule.button("Keep both").performClick()
        rule.waitForIdle()
        rule.text(app.store.failure!!.message).assertIsDisplayed()
        rule.button("Keep both").assertIsEnabled()
    }

    @Test fun `tasks that are no longer there are said to be resolved`() {
        val app = open("bank-1", "gone")
        rule.text("This is already resolved").assertExists()
        rule.button("Go back").performClick()
        rule.waitForIdle()
        assertEquals(Screen.Duplicates, app.nav.current)
    }

    @Test fun `the list opens the right comparison and separates same from possible`() {
        val app = OpenApp(FakeStore(ALIKE, PROJECTS), Screen.Duplicates)
        rule.setContent { app.Content() }
        rule.text("Same task").assertExists()
        rule.onNode(hasText("Compare") and hasText("Buy milk")).performScrollTo().performClick()
        rule.waitForIdle()
        assertEquals(setOf("milk-1", "milk-2"), (app.nav.current as Screen.Compare).taskIds.toSet())
    }

    @Test fun `the list says when it is still checking and when there is nothing`() {
        val app = OpenApp(FakeStore(ALIKE, checked = false), Screen.Duplicates)
        rule.setContent { app.Content() }
        rule.text("Checking your tasks").assertExists()
        rule.runOnIdle { app.store.state.value = FakeStore(listOf(MILK)).state.value }
        rule.text("Checking your tasks").assertDoesNotExist()
        rule.text("No duplicates to review").assertExists()
    }
}
