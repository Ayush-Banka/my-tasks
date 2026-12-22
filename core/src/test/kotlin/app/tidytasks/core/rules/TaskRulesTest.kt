package app.tidytasks.core.rules

import app.tidytasks.core.data.NOON
import app.tidytasks.core.data.TODAY
import app.tidytasks.core.data.task
import app.tidytasks.core.model.Problem
import app.tidytasks.core.model.TaskFields
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class TaskRulesTest {
    private val delhi = ZoneId.of("Asia/Kolkata")
    private val london = ZoneId.of("Europe/London")

    private fun assertInvalid(fields: TaskFields, says: String) {
        val problem = assertFailsWith<Problem> { validated(fields) }
        assertEquals(Problem.Kind.INVALID, problem.kind)
        assertTrue(says in problem.message, problem.message)
    }

    @Test
    fun `what was typed is cleaned before it is kept`() {
        val clean = validated(TaskFields("  Buy   milk ", " Two pints \n", TODAY, LocalTime.of(9, 5, 59, 7)))
        assertEquals(TaskFields("Buy milk", "Two pints", TODAY, LocalTime.of(9, 5)), clean)
    }

    @Test
    fun `a title is needed and has a limit counted in characters`() {
        assertInvalid(TaskFields(" \n "), "title")
        assertInvalid(TaskFields("\u200B"), "title")
        assertEquals("😀".repeat(Limits.TITLE), validated(TaskFields("😀".repeat(Limits.TITLE))).title)
        assertInvalid(TaskFields("😀".repeat(Limits.TITLE + 1)), "${Limits.TITLE + 1}")
    }

    @Test
    fun `notes have a limit and a time needs a date`() {
        assertEquals(Limits.NOTES, validated(TaskFields("a", "n".repeat(Limits.NOTES))).notes.length)
        assertInvalid(TaskFields("a", "n".repeat(Limits.NOTES + 1)), "Notes")
        assertInvalid(TaskFields("a", dueTime = LocalTime.NOON), "date")
    }

    @Test
    fun `project names are cleaned, needed and limited`() {
        assertEquals("Home office", validatedProjectName("  Home \n office "))
        assertFailsWith<Problem> { validatedProjectName("  ") }
        assertFailsWith<Problem> { validatedProjectName("\u200B") }
        assertFailsWith<Problem> { validatedProjectName("p".repeat(Limits.PROJECT + 1)) }
    }

    @Test
    fun `an untimed task is overdue only when its day is over where the phone is`() {
        val task = task("a", due = TODAY)
        val lastMoment = Instant.parse("2026-03-10T18:29:59.999Z")
        assertFalse(isOverdue(task, Moment(lastMoment, delhi)))
        assertTrue(isOverdue(task, Moment(lastMoment.plusMillis(1), delhi)))
        assertFalse(isOverdue(task, Moment(lastMoment.plusMillis(1), london)))
    }

    @Test
    fun `a timed task is overdue once its time has passed on the wall clock`() {
        val task = task("a", due = TODAY, time = LocalTime.of(17, 30))
        assertFalse(isOverdue(task, Moment(NOON, delhi)), "12:00 UTC is exactly 17:30 in Delhi")
        assertTrue(isOverdue(task, Moment(NOON.plusMillis(1), delhi)))
        assertFalse(isOverdue(task, Moment(NOON.plusMillis(1), london)))
    }

    @Test
    fun `undated, completed and deleted tasks are never overdue`() {
        val now = Moment(NOON, london)
        val old = task("a", due = TODAY.minusDays(1))
        assertTrue(isOverdue(old, now))
        assertFalse(isOverdue(task("b"), now))
        assertFalse(isOverdue(old.copy(completedAt = NOON), now))
        assertFalse(isOverdue(old.copy(deletedAt = NOON), now))
    }

    @Test
    fun `a time that a clock change skips moves forward`() {
        val clocksGoForward = LocalDate.of(2026, 3, 29)
        assertEquals(Instant.parse("2026-03-29T01:30:00Z"), deadline(clocksGoForward, LocalTime.of(1, 30), london))
    }
}
