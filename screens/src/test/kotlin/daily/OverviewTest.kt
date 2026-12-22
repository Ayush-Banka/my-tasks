package daily

import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import app.tidytasks.core.model.Density
import app.tidytasks.core.model.Priority
import app.tidytasks.core.rules.DateFilter
import app.tidytasks.core.rules.Filters
import app.tidytasks.core.rules.Group
import app.tidytasks.core.rules.ProjectFilter
import app.tidytasks.core.rules.StatusFilter
import app.tidytasks.ui.AppRoot
import app.tidytasks.ui.Navigator
import app.tidytasks.ui.Screen
import app.tidytasks.ui.overview.OverviewRow
import app.tidytasks.ui.overview.decodeFilters
import app.tidytasks.ui.overview.encode
import app.tidytasks.ui.overview.overviewResults
import app.tidytasks.ui.overview.overviewRows
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import org.junit.Rule

class OverviewTest {
    @get:Rule val compose = createComposeRule()
    @get:Rule val locale = BritishEnglish()

    private val nav = Navigator(listOf(Screen.Overview))

    private fun open(store: FakeStore) {
        compose.setContent { AppRoot(store, systemDark = false, nav = nav) }
        compose.waitForIdle()
    }

    private fun counts() = Group.entries.map { compose.countIn(it.label) }

    private fun choose(choice: String) {
        compose.scrollTo(hasContentDescription("Filter", substring = true)).performClick()
        compose.waitForIdle()
        compose.onNode(isPrimary(choice)).performScrollTo().performClick()
        compose.waitForIdle()
        compose.onNodeWithText("Show ", substring = true).performClick()
        compose.waitForIdle()
    }

    @Test fun `each task is in exactly one group and every count is the number of rows under it`() {
        val state = weekStore().ready
        val everyFilter = listOf(
            Filters(), Filters(query = "the"), Filters(project = ProjectFilter.Is(HOME.id)), Filters(project = ProjectFilter.None),
            Filters(priority = Priority.HIGH), Filters(date = DateFilter.NEXT_7_DAYS), Filters(status = StatusFilter.ALL),
            Filters(status = StatusFilter.COMPLETED),
        )
        for (filters in everyFilter) {
            val rows = overviewRows(overviewResults(state, filters).groups, completedOpen = true)
            val ids = rows.filterIsInstance<OverviewRow.Item>().map { it.task.id }
            assertEquals(ids.distinct(), ids, "$filters")
            assertEquals(rows.size, rows.map { it.key }.distinct().size, "keys must be unique")
            var count = 0
            var under = 0
            for (row in rows + null) when (row) {
                is OverviewRow.Item -> under++
                is OverviewRow.Nothing -> error("Nothing was chosen, so no empty group is listed")
                is OverviewRow.Header, is OverviewRow.Completed, null -> {
                    assertEquals(count, under, "$filters")
                    count = (row as? OverviewRow.Header)?.count ?: (row as? OverviewRow.Completed)?.count ?: 0
                    under = 0
                }
            }
        }
    }

    @Test fun `the counts on screen match the list`() {
        open(weekStore())
        assertEquals(listOf(2, 3, 4, 2), counts())
        for (task in WEEK.filter { it.isActive }) compose.scrollTo(row(task.title)).assertIsDisplayed()
        compose.scrollTo(row("3 completed"))
        compose.onNode(row("Order printer paper")).assertDoesNotExist()
    }

    @Test fun `completing a task from the list updates the count and moves it to the completed ones`() {
        val store = weekStore()
        open(store)
        compose.scrollTo(checkbox("Order groceries")).performClick()
        compose.waitForIdle()
        assertTrue(store.ready.tasks.getValue("t3").isCompleted)
        assertEquals(listOf(2, 2, 4, 2), counts())
        compose.scrollTo(row("4 completed")).performClick()
        compose.waitForIdle()
        compose.scrollTo(checkbox("Order groceries")).assertIsDisplayed()
    }

    @Test fun `searching and filtering say how much is shown, and clear together`() {
        open(weekStore())
        choose("High")
        compose.onNodeWithText("Showing 2 of 11 tasks").assertIsDisplayed()
        assertEquals(listOf(1, 1, 0, 0), counts())
        compose.onNodeWithContentDescription("Filter, 1 filter on").assertIsDisplayed()
        compose.searchField().performTextInput("car")
        compose.waitForIdle()
        compose.onNodeWithText("Showing 1 of 11 tasks").assertIsDisplayed()
        compose.onNodeWithText("Clear all").performClick()
        compose.waitForIdle()
        assertEquals(listOf(2, 3, 4, 2), counts())
        compose.onNodeWithText("Showing ", substring = true).assertDoesNotExist()
        compose.onNodeWithContentDescription("Remove filter: High priority").assertDoesNotExist()
    }

    @Test fun `one filter can be removed by its chip`() {
        open(weekStore())
        choose("High")
        choose("Due today")
        compose.onNodeWithText("Showing 1 of 11 tasks").assertIsDisplayed()
        compose.onNodeWithContentDescription("Remove filter: High priority").performClick()
        compose.waitForIdle()
        compose.onNodeWithContentDescription("Remove filter: High priority").assertDoesNotExist()
        compose.onNodeWithContentDescription("Remove filter: Due today").assertIsDisplayed()
        assertEquals(0, counts()[2] + counts()[3])
    }

    @Test fun `no results explains itself and offers a way out`() {
        open(weekStore())
        compose.searchField().performTextInput("umbrella")
        compose.waitForIdle()
        compose.onNodeWithText("No tasks match").assertIsDisplayed()
        compose.onAllNodes(row("Clear all")).assertCountEquals(1)
        compose.onNodeWithText("Clear all").performClick()
        compose.waitForIdle()
        assertEquals(listOf(2, 3, 4, 2), counts())
    }

    @Test fun `asking for completed tasks opens them`() {
        open(weekStore())
        choose("Completed")
        compose.onNodeWithText("Showing 3 of 14 tasks").assertIsDisplayed()
        compose.scrollTo(row("Order printer paper")).assertIsDisplayed()
        compose.onNodeWithContentDescription("Remove filter: Completed").performClick()
        compose.waitForIdle()
        assertEquals(listOf(2, 3, 4, 2), counts())
        compose.onNode(row("Order printer paper")).assertDoesNotExist()
    }

    @Test fun `an empty group is only mentioned when it was chosen`() {
        open(weekStore(WEEK.filter { it.id.startsWith("n") }))
        compose.onNodeWithText("Nothing is overdue.").assertDoesNotExist()
        compose.countTab("Upcoming").performClick()
        compose.waitForIdle()
        compose.onNodeWithText("Nothing is coming up.").assertIsDisplayed()
    }

    @Test fun `every count can be tapped, even at zero, and shows only its own tasks`() {
        open(weekStore(listOf(task("u", "Book train to Leeds", TODAY.plusDays(1)))))
        assertEquals(listOf(0, 0, 1, 0), counts())
        compose.countTab("All").assertIsSelected()

        val empty = mapOf("Overdue" to "Nothing is overdue.", "Today" to "Nothing is due today.", "No date" to "Every task has a date.")
        for (group in listOf("Upcoming", "Overdue", "Upcoming", "Today", "No date", "Overdue")) {
            compose.countTab(group).assertIsEnabled().performClick()
            compose.waitForIdle()
            compose.countTab(group).assertIsSelected()
            compose.countTab("All").assertIsNotSelected()
            compose.onAllNodes(row("Book train to Leeds")).assertCountEquals(if (group == "Upcoming") 1 else 0)
            for ((name, words) in empty) compose.onAllNodes(hasText(words)).assertCountEquals(if (name == group) 1 else 0)
            assertEquals(listOf(0, 0, 1, 0), counts(), "the counts stay the same whichever is chosen")
        }
        compose.countTab("All").performClick()
        compose.waitForIdle()
        compose.countTab("All").assertIsSelected()
        compose.onNode(row("Book train to Leeds")).assertIsDisplayed()
    }

    @Test fun `choosing a group far down a long list starts at its first task`() {
        val many = WEEK + (1..60).map { task("x$it", "Later task $it", TODAY.plusDays(it.toLong())) }
        open(weekStore(many))
        for ((group, first) in listOf("Upcoming" to "Book train to Leeds", "All" to "Renew the car insurance")) {
            compose.scrollTo(row("Later task 60"))
            compose.scrollTo(hasText(group) and SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Tab) and hasAnyAncestor(mainList())).performClick()
            compose.waitForIdle()
            compose.countTab(group).assertIsSelected().assertIsDisplayed()
            compose.onNode(row(first)).assertIsDisplayed()
        }
    }

    @Test fun `a chosen group and the filters work together`() {
        open(weekStore())
        compose.countTab("Today").performClick()
        choose("High")
        assertEquals(listOf(1, 1, 0, 0), counts())
        compose.onNodeWithText("Showing 1 of 11 tasks").assertIsDisplayed()
        compose.onNode(row("Renew the car insurance")).assertDoesNotExist()

        compose.countTab("Upcoming").performClick()
        compose.waitForIdle()
        compose.onNodeWithText("Showing 0 of 11 tasks").assertIsDisplayed()
        compose.onNodeWithText("Nothing here matches the filters.").assertIsDisplayed()

        // A date chosen in the filters would otherwise be hidden behind the group.
        choose("Overdue")
        compose.countTab("All").assertIsSelected()
        compose.onNode(row("Renew the car insurance")).assertIsDisplayed()

        compose.countTab("Overdue").performClick()
        compose.waitForIdle()
        compose.onNodeWithText("Clear all").performClick()
        compose.waitForIdle()
        compose.countTab("All").assertIsSelected()
        assertEquals(listOf(2, 3, 4, 2), counts())
    }

    @Test fun `filters survive switching tabs`() {
        open(weekStore())
        choose("High")
        compose.runOnIdle { nav.showMain(Screen.Today) }
        compose.waitForIdle()
        compose.onNodeWithText("Showing ", substring = true).assertDoesNotExist()
        compose.runOnIdle { nav.showMain(Screen.Overview) }
        compose.waitForIdle()
        compose.onNodeWithText("Showing 2 of 11 tasks").assertIsDisplayed()
    }

    @Test fun `every filter can be saved and read back`() {
        for (project in listOf(null, ProjectFilter.None, ProjectFilter.Is("none"))) {
            val filters = Filters("two words", project, Priority.NONE, DateFilter.NO_DATE, StatusFilter.ALL)
            assertEquals(filters, decodeFilters(encode(filters)))
        }
        assertEquals(Filters(), decodeFilters(encode(Filters())))
    }

    @Test fun `compact rows are shorter`() {
        val store = weekStore()
        open(store)
        fun height() = compose.onNode(row("Renew the car insurance")).fetchSemanticsNode().size.height
        val before = height()
        compose.runOnIdle { store.setDensity(Density.COMPACT) }
        compose.waitForIdle()
        assertTrue(height() < before)
    }

    @Test fun `possible duplicates show how many there are`() {
        open(weekStore())
        compose.onNode(row("1 possible duplicate")).assertTextContains("Review").performClick()
        compose.waitForIdle()
        assertEquals(Screen.Duplicates, nav.current)
    }

    @Test fun `searching five thousand tasks finds the right one`() {
        val many = (1..5_000).map { task("x$it", "Task number $it", TODAY.plusDays(it % 300L)) }
        open(FakeStore(many))
        assertEquals(5_000, counts().sum())
        compose.searchField().performTextInput("number 4999")
        compose.waitUntil(10_000) { compose.onAllNodes(row("Task number 4999")).fetchSemanticsNodes().size == 1 }
        compose.onNodeWithText("Showing 1 of 5000 tasks").assertIsDisplayed()
    }
}
