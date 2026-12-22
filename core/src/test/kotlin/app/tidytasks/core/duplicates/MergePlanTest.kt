package app.tidytasks.core.duplicates

import app.tidytasks.core.model.Priority
import app.tidytasks.core.model.Task
import app.tidytasks.core.rules.Limits
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class MergePlanTest {
    private fun plan(vararg tasks: Task, target: String = tasks[0].id) = mergePlan(tasks.toList(), target)

    @Test fun `identical tasks need no choices`() {
        val a = task("a", "Buy milk", 5, notes = "Oat", date = DAY, time = NINE, priority = Priority.LOW, project = "home")
        val plan = plan(a, a.copy(id = "b", createdAt = task("b", "x", 1).createdAt))
        assertEquals(emptyList(), plan.unresolved)
        assertEquals(a.fields, plan.result)
        assertEquals(listOf("b"), plan.sources.map { it.id })
        assertEquals(task("b", "x", 1).createdAt, plan.createdAt, "The earliest creation time is kept")
        assertEquals(listOf("Oat"), plan.notes.options)
    }

    @Test fun `with nothing set the result has nothing set`() {
        val plan = plan(task("a", "Buy milk"), task("b", "Buy milk"))
        assertEquals(FieldChoice(emptyList(), Due(null, null), false), plan.due)
        assertEquals(FieldChoice(emptyList(), Priority.NONE, false), plan.priority)
        assertEquals(FieldChoice(emptyList<String>(), null, false), plan.project)
        assertEquals(FieldChoice(emptyList(), "", false), plan.notes)
        assertEquals(task("a", "Buy milk").fields, plan.result)
    }

    @Test fun `a value found on one task is filled in and never dropped`() {
        val plan = plan(task("a", "Buy milk"), task("b", "Buy milk", notes = "Oat", date = DAY, time = NINE, priority = Priority.HIGH, project = "home"))
        assertEquals(emptyList(), plan.unresolved)
        assertEquals(task("a", "Buy milk", notes = "Oat", date = DAY, time = NINE, priority = Priority.HIGH, project = "home").fields, plan.result)
    }

    @Test fun `the same day with and without a time suggests the time`() {
        val plan = plan(task("a", "Buy milk", date = DAY), task("b", "Buy milk", date = DAY, time = NINE), task("c", "Buy milk"))
        assertEquals(FieldChoice(listOf(Due(DAY, null), Due(DAY, NINE)), Due(DAY, NINE), false), plan.due)
        assertNull(plan.withDue(Due(DAY, null)).result!!.dueTime)
    }

    @Test fun `conflicting dates, times, priorities and projects must be chosen`() {
        val plan = plan(
            task("a", "Buy milk", date = DAY, priority = Priority.LOW, project = "home"),
            task("b", "Buy milk", date = DAY.plusDays(1), priority = Priority.HIGH, project = "work"),
        )
        assertEquals(listOf(MergeField.DUE, MergeField.PRIORITY, MergeField.PROJECT), plan.unresolved)
        assertNull(plan.result)
        assertNull(plan.due.chosen)
        val done = plan.withDue(Due(DAY.plusDays(1), null)).withPriority(Priority.LOW).withProject("work")
        assertEquals(emptyList(), done.unresolved)
        assertEquals(task("a", "Buy milk", date = DAY.plusDays(1), priority = Priority.LOW, project = "work").fields, done.result)
        assertTrue(done.due.needsChoice, "The choice stays open to change")
        assertNull(plan.result, "The first plan is unchanged")

        val times = plan(task("a", "Buy milk", date = DAY, time = NINE), task("b", "Buy milk", date = DAY, time = NINE.plusHours(1)), task("c", "Buy milk", date = DAY))
        assertEquals(listOf(MergeField.DUE), times.unresolved)
        assertEquals(3, times.due.options.size)
    }

    @Test fun `the title starts as the target's and others are offered`() {
        val plan = plan(task("a", "Buy milk"), task("b", "Buy the milk"), task("c", "Buy milk"), target = "b")
        assertEquals(FieldChoice(listOf("Buy milk", "Buy the milk"), "Buy the milk", false), plan.title)
        assertEquals("Buy milk", plan.withTitle("Buy milk").result?.title)
    }

    @Test fun `different notes are joined with the target's first`() {
        val plan = plan(
            task("a", "Buy milk", notes = "Oat"), task("b", "Buy milk", notes = "Two litres"),
            task("c", "Buy milk", notes = "OAT"), task("d", "Buy milk"), target = "b",
        )
        assertEquals(listOf("Two litres\n\nOat", "Two litres", "Oat"), plan.notes.options)
        assertEquals("Two litres\n\nOat", plan.result?.notes)
        assertEquals("Oat", plan.withNotes("Oat").result?.notes)
    }

    @Test fun `notes too long to join must be chosen`() {
        val long = "a".repeat(Limits.NOTES - 3)
        val fits = plan(task("a", "Buy milk", notes = long), task("b", "Buy milk", notes = "b"))
        assertEquals(Limits.NOTES, fits.result?.notes?.length)
        val tooLong = plan(task("a", "Buy milk", notes = long), task("b", "Buy milk", notes = "bb"))
        assertEquals(FieldChoice(listOf(long, "bb"), null, true), tooLong.notes)
        assertEquals(listOf(MergeField.NOTES), tooLong.unresolved)
        assertNull(tooLong.result)
        assertEquals("bb", tooLong.withNotes("bb").result?.notes)
    }

    @Test fun `changing the target keeps choices still on offer`() {
        val plan = plan(
            task("a", "Buy milk", notes = "Oat", priority = Priority.LOW), task("b", "Buy the milk", notes = "Two litres", priority = Priority.HIGH),
        )
        assertEquals("Buy the milk", plan.withTarget("b").title.chosen, "A default follows the target")
        assertEquals("Two litres\n\nOat", plan.withNotes("Oat\n\nTwo litres").withTarget("b").notes.chosen, "Joined notes follow the target")
        val chosen = plan.withTitle("Buy milk").withPriority(Priority.LOW).withNotes("Oat").withTarget("b")
        assertEquals("b", chosen.target.id)
        assertEquals(listOf("a"), chosen.sources.map { it.id })
        assertEquals(task("x", "Buy milk", notes = "Oat", priority = Priority.LOW).fields, chosen.result)
    }

    @Test fun `only real merges of active tasks can be planned`() {
        val a = task("a", "Buy milk")
        val b = task("b", "Buy milk")
        assertFailsWith<IllegalArgumentException> { mergePlan(listOf(a), "a") }
        assertFailsWith<IllegalArgumentException> { mergePlan(listOf(a, a), "a") }
        assertFailsWith<IllegalArgumentException> { mergePlan(listOf(a, b), "c") }
        assertFailsWith<IllegalArgumentException> { mergePlan(listOf(a, b.completed()), "a") }
        assertFailsWith<IllegalArgumentException> { mergePlan(listOf(a, b.deleted()), "a") }
        assertFailsWith<IllegalArgumentException> { mergePlan(listOf(a, b), "a").withDue(Due(DAY, null)) }
        assertFailsWith<IllegalArgumentException> { mergePlan(listOf(a, b), "a").withTarget("c") }
    }

    @Test fun `keeping one task lists what the other had`() {
        val keep = task("a", "Buy milk", date = DAY, priority = Priority.LOW)
        assertEquals(emptyList(), lostByKeeping(keep, listOf(task("b", "buy  milk"), keep)))
        assertEquals(
            listOf(
                "The other task is called “Buy the milk”", "The other task is due 2026-03-11 at 09:00", "The other task has high priority",
                "The other task is in a project", "The other task has notes",
            ),
            lostByKeeping(keep, listOf(task("b", "Buy the milk", notes = "Oat", date = DAY.plusDays(1), time = NINE, priority = Priority.HIGH, project = "home"))),
        )
        assertEquals(listOf("The other task is due at 09:00"), lostByKeeping(keep, listOf(task("b", "Buy milk", date = DAY, time = NINE))))
        assertEquals(
            listOf("The other task is in a different project", "The other task has different notes"),
            lostByKeeping(task("a", "Buy milk", notes = "Oat", project = "home"), listOf(task("b", "Buy milk", notes = "Soy", project = "work"))),
        )
    }

    @Test fun `several other tasks are counted`() {
        val others = listOf(task("b", "Buy milk", notes = "Oat"), task("c", "Buy milk", notes = "Soy", date = DAY), task("d", "Buy milk"))
        assertEquals(listOf("2 of the other tasks have notes", "One of the other tasks is due 2026-03-10"), lostByKeeping(task("a", "Buy milk"), others))
    }

    @Test fun `nothing is lost silently whatever the mix`() {
        val dates = listOf(null, DAY, DAY.plusDays(1))
        val priorities = listOf(Priority.NONE, Priority.LOW, Priority.HIGH)
        for (dateA in dates) for (dateB in dates) for (a in priorities) for (b in priorities) {
            val plan = plan(task("a", "Buy milk", date = dateA, priority = a), task("b", "Buy milk", date = dateB, priority = b))
            val dateConflict = dateA != null && dateB != null && dateA != dateB
            val priorityConflict = a != Priority.NONE && b != Priority.NONE && a != b
            assertEquals(dateConflict, MergeField.DUE in plan.unresolved)
            assertEquals(priorityConflict, MergeField.PRIORITY in plan.unresolved)
            if (dateConflict || priorityConflict) assertNull(plan.result) else {
                val result = assertNotNull(plan.result)
                assertEquals(dateA ?: dateB, result.dueDate)
                assertEquals(if (a == Priority.NONE) b else a, result.priority)
            }
            assertFalse(plan.title.needsChoice)
        }
    }
}
