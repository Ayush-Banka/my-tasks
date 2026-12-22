package app.tidytasks.core.rules

import app.tidytasks.core.data.NOON
import app.tidytasks.core.data.TODAY
import app.tidytasks.core.data.task
import app.tidytasks.core.model.Priority
import app.tidytasks.core.model.Task
import java.time.Instant
import java.time.LocalTime
import java.time.ZoneId
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class GroupingTest {
    private val london = ZoneId.of("Europe/London")
    private val now = Moment(NOON, london)
    private val nine = LocalTime.of(9, 0)
    private val three = LocalTime.of(15, 0)

    private fun ids(tasks: List<Task>) = tasks.map { it.id }

    @Test
    fun `every active task is in exactly one group and completed tasks are apart`() {
        val tasks = listOf(
            task("yesterday", due = TODAY.minusDays(1)),
            task("missed", due = TODAY, time = nine),
            task("today", due = TODAY),
            task("later today", due = TODAY, time = three),
            task("tomorrow", due = TODAY.plusDays(1)),
            task("someday"),
            task("done", due = TODAY.minusDays(3)).copy(completedAt = NOON),
            task("deleted", due = TODAY).copy(deletedAt = NOON),
        )

        val groups = groupTasks(tasks, now)

        assertEquals(listOf("yesterday", "missed"), ids(groups[Group.OVERDUE]))
        assertEquals(listOf("later today", "today"), ids(groups[Group.TODAY]))
        assertEquals(listOf("tomorrow"), ids(groups[Group.UPCOMING]))
        assertEquals(listOf("someday"), ids(groups[Group.NO_DATE]))
        assertEquals(listOf("done"), ids(groups.completed))
        assertEquals(6, groups.activeCount)
    }

    @Test
    fun `an empty list still has every group`() {
        assertTrue(Group.entries.all { groupTasks(emptyList(), now)[it].isEmpty() })
    }

    @Test
    fun `order is by day, then time, then priority, then age, then id`() {
        val expected = listOf(
            task("day 1", due = TODAY),
            task("day 2 at 9", due = TODAY.plusDays(1), time = nine),
            task("day 2 at 15", due = TODAY.plusDays(1), time = three, priority = Priority.LOW),
            task("day 2 high", due = TODAY.plusDays(1), priority = Priority.HIGH),
            task("day 2 older", due = TODAY.plusDays(1), createdAt = NOON.minusSeconds(1)),
            task("day 2 x", due = TODAY.plusDays(1)),
            task("day 2 y", due = TODAY.plusDays(1)),
            task("no day, high", priority = Priority.HIGH),
            task("no day"),
        )
        assertEquals(ids(expected), ids(expected.reversed().sortedWith(TASK_ORDER)))
    }

    @Test
    fun `the last completed task comes first`() {
        val done = (1L..3L).map { task("$it").copy(completedAt = NOON.plusSeconds(it)) }
        assertEquals(listOf("3", "2", "1"), ids(groupTasks(done, now).completed))
    }

    @Test
    fun `the next change is midnight where the phone is, or just after an earlier deadline`() {
        val midnight = Instant.parse("2026-03-11T00:00:00Z")
        assertEquals(midnight, nextChange(emptyList(), now))
        assertEquals(Instant.parse("2026-03-10T18:30:00Z"), nextChange(emptyList(), Moment(NOON, ZoneId.of("Asia/Kolkata"))))

        val timed = task("a", due = TODAY, time = three)
        assertEquals(Instant.parse("2026-03-10T15:00:00.001Z"), nextChange(listOf(timed, task("b", due = TODAY, time = nine)), now))
        assertEquals(midnight, nextChange(listOf(timed.copy(completedAt = NOON)), now))
        assertEquals(midnight, nextChange(listOf(task("c", due = TODAY.plusDays(1), time = nine)), now))
    }

    @Test
    fun `a task changes group at exactly the next change and not before`() {
        val timed = task("a", due = TODAY, time = three)
        val change = nextChange(listOf(timed), now)
        assertEquals(Group.TODAY, groupOf(timed, Moment(change.minusMillis(1), london)))
        assertEquals(Group.OVERDUE, groupOf(timed, Moment(change, london)))
    }

    @Test
    fun `midnight comes an hour later on the day the clocks go back`() {
        val clocksGoBack = Moment(Instant.parse("2026-10-24T23:30:00Z"), london)
        assertEquals(Instant.parse("2026-10-26T00:00:00Z"), nextChange(emptyList(), clocksGoBack))
    }

    @Test
    fun `a glance at today has what is late, what is due and what is done, and nothing else`() {
        val tasks = listOf(
            task("late", due = TODAY.minusDays(1)), task("later today", due = TODAY, time = three), task("any time", due = TODAY),
            task("tomorrow", due = TODAY.plusDays(1)), task("someday"), task("done", due = TODAY.minusDays(3)).copy(completedAt = NOON),
            task("done before", due = TODAY).copy(completedAt = NOON.minusSeconds(200_000)),
        )
        val glance = groupTasks(tasks, now).glance(now)
        assertEquals(3, glance.left)
        assertEquals(listOf("later today", "any time", "late"), ids(glance.next))
        assertEquals(listOf("late", "later today", "any time", "done"), ids(glance.whole))
        assertEquals(TODAY, glance.date)
    }
}
