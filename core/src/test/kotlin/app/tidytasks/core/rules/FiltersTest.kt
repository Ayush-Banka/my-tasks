package app.tidytasks.core.rules

import app.tidytasks.core.data.NOON
import app.tidytasks.core.data.TODAY
import app.tidytasks.core.data.project
import app.tidytasks.core.data.task
import app.tidytasks.core.model.Priority
import java.time.LocalTime
import java.time.ZoneOffset
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class FiltersTest {
    private val now = Moment(NOON, ZoneOffset.UTC)
    private val projects = mapOf("h" to project("h", "Home"), "w" to project("w", "Work"))
    private val tasks = listOf(
        task("late", "Pay rent", due = TODAY.minusDays(1), projectId = "h", priority = Priority.HIGH),
        task("missed", "Call bank", due = TODAY, time = LocalTime.of(9, 0)),
        task("today", "Buy milk", "from the CORNER\nshop", due = TODAY, projectId = "h"),
        task("day 6", "Send report", due = TODAY.plusDays(6), projectId = "w"),
        task("day 7", "Book train", due = TODAY.plusDays(7)),
        task("someday", "Learn piano"),
        task("done", "Buy stamps", due = TODAY).copy(completedAt = NOON),
        task("deleted", "Buy nothing", due = TODAY).copy(deletedAt = NOON),
    )

    private fun found(filters: Filters) = applyFilters(tasks, filters, projects, now).map { it.id }

    @Test
    fun `with no filters every task to do is listed`() {
        assertEquals(listOf("late", "missed", "today", "day 6", "day 7", "someday"), found(Filters()))
    }

    @Test
    fun `each date filter lists just its tasks`() {
        assertEquals(listOf("late", "missed"), found(Filters(date = DateFilter.OVERDUE)))
        assertEquals(listOf("today"), found(Filters(date = DateFilter.TODAY)))
        assertEquals(listOf("today", "day 6"), found(Filters(date = DateFilter.NEXT_7_DAYS)))
        assertEquals(listOf("day 6", "day 7"), found(Filters(date = DateFilter.UPCOMING)))
        assertEquals(listOf("someday"), found(Filters(date = DateFilter.NO_DATE)))
    }

    @Test
    fun `status never brings back deleted tasks`() {
        assertEquals(listOf("done"), found(Filters(status = StatusFilter.COMPLETED)))
        assertEquals(7, found(Filters(status = StatusFilter.ALL)).size)
        assertEquals(emptyList(), found(Filters(query = "nothing", status = StatusFilter.ALL)))
    }

    @Test
    fun `search needs every word, in the title, notes or project name`() {
        assertEquals(listOf("today"), found(Filters(query = " MILK  corner ")))
        assertEquals(listOf("today"), found(Filters(query = "corner shop home")))
        assertEquals(listOf("late", "today"), found(Filters(query = "home")))
        assertEquals(emptyList(), found(Filters(query = "milk piano")))
    }

    @Test
    fun `filters narrow each other`() {
        assertEquals(listOf("late", "today"), found(Filters(project = ProjectFilter.Is("h"))))
        assertEquals(listOf("missed", "day 7", "someday"), found(Filters(project = ProjectFilter.None)))
        assertEquals(listOf("late"), found(Filters(project = ProjectFilter.Is("h"), priority = Priority.HIGH)))
        assertEquals(emptyList(), found(Filters(project = ProjectFilter.Is("w"), date = DateFilter.TODAY)))
    }

    @Test
    fun `a blank search is not a filter`() {
        assertFalse(Filters(query = "  ").isActive)
        assertTrue(Filters(query = "a").isActive)
        assertTrue(Filters(status = StatusFilter.ALL).isActive)
    }
}
