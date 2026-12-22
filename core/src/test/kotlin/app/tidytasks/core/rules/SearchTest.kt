package app.tidytasks.core.rules

import app.tidytasks.core.data.NOON
import app.tidytasks.core.data.TODAY
import app.tidytasks.core.data.project
import app.tidytasks.core.data.task
import app.tidytasks.core.model.Task
import java.time.ZoneOffset
import kotlin.test.Test
import kotlin.test.assertEquals

class SearchTest {
    private val now = Moment(NOON, ZoneOffset.UTC)
    private val projects = mapOf("h" to project("h", "Home"), "g" to project("g", "Garden at home"), "w" to project("w", "Work"))
    private val tasks = listOf(
        task("late", "Pay the rent", due = TODAY.minusDays(1), projectId = "h"),
        task("notes", "Call bank", "about the RENT account", due = TODAY),
        task("first", "Rent a van", due = TODAY.plusDays(9)),
        task("done", "Rent deposit").copy(completedAt = NOON),
        task("gone", "Rent bikes").copy(deletedAt = NOON),
        task("gone too", "Rent boats", projectId = "w").copy(deletedAt = NOON.plusSeconds(60)),
        task("other", "Learn piano"),
    )

    private fun search(query: String) = searchAll(query, tasks, projects, now)
    private fun List<Task>.ids() = map { it.id }

    @Test
    fun `tasks to do, done and deleted are all found, each once`() {
        val found = search("rent")
        assertEquals(listOf("first", "late", "notes"), found.toDo.ids(), "titles that begin with it come first, then the usual order")
        assertEquals(listOf("done"), found.done.ids())
        assertEquals(listOf("gone too", "gone"), found.deleted.ids(), "last deleted first")
        assertEquals(6, found.count)
    }

    @Test
    fun `projects are found by name and tasks by the project they are in`() {
        val found = search("home")
        assertEquals(listOf("Garden at home", "Home"), found.projects.map { it.name })
        assertEquals(listOf("late"), found.toDo.ids())
    }

    @Test
    fun `every word must be there, in any order and any letter case`() {
        assertEquals(listOf("late"), search("  HOME   rent ").toDo.ids())
        assertEquals(0, search("rent spaceship").count)
    }

    @Test
    fun `an empty search finds nothing`() {
        assertEquals(0, search("").count)
        assertEquals(0, search("   ").count)
    }
}
