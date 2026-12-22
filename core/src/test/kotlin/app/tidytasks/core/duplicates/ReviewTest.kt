package app.tidytasks.core.duplicates

import app.tidytasks.core.duplicates.MatchLevel.POSSIBLE
import app.tidytasks.core.duplicates.MatchLevel.SAME
import app.tidytasks.core.model.KeptPair
import app.tidytasks.core.model.Priority
import app.tidytasks.core.model.Task
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue

class ReviewTest {
    private fun review(vararg tasks: Task, kept: List<KeptPair> = emptyList()) = duplicateDetector(tasks.toList()).review(kept)

    @Test fun `matching tasks form one set, oldest first`() {
        val items = review(task("c", "Buy milk", 2), task("a", "BUY  milk", 1), task("b", "Buy milk", 0, notes = "Two litres"))
        assertEquals(listOf(listOf("b", "a", "c")), items.ids(SAME))
        assertEquals(1, items.size)
        assertEquals(listOf("Same title", "Same project, date and time", "Some have no notes"), items[0].reasons)
    }

    @Test fun `a set and a lookalike give one pair with the oldest task`() {
        val items = review(task("a", "Buy milk", 0), task("b", "Buy milk", 1), task("c", "Buy milk!", 2))
        assertEquals(listOf(listOf("a", "b")), items.ids(SAME))
        assertEquals(listOf(listOf("a", "c")), items.ids(POSSIBLE))
    }

    @Test fun `conflicting notes split a set into groups that are compared with each other`() {
        val items = review(
            task("a", "Call bank", 0, notes = "About the card"), task("b", "Call bank", 1, notes = "About the loan"),
            task("c", "Call bank", 2, notes = "about the CARD"), task("d", "Call bank", 3),
        )
        assertEquals(listOf(listOf("a", "c")), items.ids(SAME))
        assertEquals(listOf(listOf("a", "b"), listOf("a", "d"), listOf("b", "d")), items.ids(POSSIBLE))
        assertTrue(items.filter { it.level == POSSIBLE }.all { it.reasons == listOf("Same title", "Notes are different") })
    }

    @Test fun `an undated task next to a few dated ones is reported`() {
        val dated = (0..2).map { task("d$it", "Pay rent", age = it + 1L, date = DAY.plusMonths(it.toLong())) }
        val items = review(task("u", "Pay rent", 0), *dated.toTypedArray())
        assertEquals(listOf(listOf("u", "d0"), listOf("u", "d1"), listOf("u", "d2")), items.ids(POSSIBLE))
    }

    @Test fun `an undated task next to a repeating series is not reported`() {
        val dated = (0..3).map { task("d$it", "Pay rent", age = it + 1L, date = DAY.plusMonths(it.toLong())) }.toTypedArray()
        assertEquals(emptyList(), review(task("u", "Pay rent", 0), *dated))
        assertEquals(emptyList(), review(task("u", "Pay rent", 99), *dated), "The order of creation must not matter")
        assertEquals(emptyList(), review(task("u", "Pay rent.", 99), *dated), "Nor a full stop")
    }

    @Test fun `keeping one of a series does not bring the others up`() {
        val undated = task("u", "Pay rent", 0)
        val dated = (0..3).map { task("d$it", "Pay rent", age = it + 1L, date = DAY.plusMonths(it.toLong())) }
        assertEquals(emptyList(), review(undated, *dated.toTypedArray(), kept = listOf(keep(undated, dated[0]))))
    }

    @Test fun `a kept pair is left out until either task changes`() {
        val a = task("a", "Buy milk", 0)
        val b = task("b", "Buy milk", 1, date = DAY)
        val kept = listOf(keep(b, a))
        assertEquals(emptyList(), review(a, b, kept = kept))
        assertEquals(emptyList(), review(a.copy(fields = a.fields.copy(priority = Priority.HIGH)), b, kept = kept))
        assertEquals(1, review(a.copy(fields = a.fields.copy(notes = "Oat")), b, kept = kept).size)
        assertEquals(1, review(a, b.copy(fields = b.fields.copy(dueDate = DAY.plusDays(1))), kept = kept).size)
    }

    @Test fun `a set that is partly kept shows only the undecided pairs`() {
        val (a, b, c) = listOf("a", "b", "c").mapIndexed { age, id -> task(id, "Buy milk", age.toLong()) }
        assertEquals(listOf(listOf("a", "c"), listOf("b", "c")), review(a, b, c, kept = listOf(keep(a, b))).ids(SAME))
        assertEquals(emptyList(), review(a, b, c, kept = listOf(keep(a, b), keep(b, c), keep(a, c), keep(c, a))))
    }

    @Test fun `kept pairs of missing or finished tasks are ignored`() {
        val (a, b, c) = listOf("a", "b", "c").mapIndexed { age, id -> task(id, "Buy milk", age.toLong()) }
        assertEquals(listOf(listOf("a", "b")), review(a, b, c.completed(), kept = listOf(keep(b, c), keep(a, task("x", "Buy milk")))).ids(SAME))
    }

    @Test fun `the order is fixed and nothing is listed twice`() {
        val tasks = listOf(
            task("z", "Book dentist", 0), task("y", "Book dentost", 0), task("b", "Buy milk", 5), task("a", "Buy milk", 5),
            task("m", "Buy the milk", 1), task("n", "Milk buy", 2), task("p", "Buy milk", 6, project = "home"),
        )
        val expected = review(*tasks.toTypedArray())
        assertEquals(listOf(listOf("a", "b")), expected.ids(SAME))
        assertEquals(listOf(listOf("y", "z"), listOf("m", "a"), listOf("m", "p"), listOf("n", "a"), listOf("n", "p"), listOf("a", "p")), expected.ids(POSSIBLE))
        assertEquals(SAME, expected.first().level)
        assertEquals(expected.size, expected.map { it.id }.toSet().size)
        assertEquals(expected, review(*tasks.reversed().toTypedArray()))
    }

    @Test fun `one task is paired with at most ten newer ones at a time`() {
        val tasks = (0 until 40).map { task("t%02d".format(java.util.Locale.ROOT, it), "Follow up", it.toLong(), notes = "Client $it") }
        val items = review(*tasks.toTypedArray())
        assertEquals((1..10).map { listOf("t00", "t%02d".format(java.util.Locale.ROOT, it)) }, items.ids(POSSIBLE).take(10))
        val afterKeeping = review(*tasks.toTypedArray(), kept = items.take(10).map { keep(it.tasks[0], it.tasks[1]) })
        assertEquals(listOf("t00", "t11"), afterKeeping.ids(POSSIBLE).first(), "The next ones follow once those are settled")
    }

    @Test fun `the content key covers what is compared and shows no text`() {
        val base = task("a", "Buy milk", notes = "Oat", date = DAY, time = NINE, project = "home")
        val key = contentKey(base)
        assertTrue(Regex("[0-9a-f]{64}").matches(key))
        assertEquals(key, contentKey(task("other", " buy  MILK", 9, notes = "oat", date = DAY, time = NINE, priority = Priority.HIGH, project = "home")))
        val changed = listOf(
            base.fields.copy(title = "Buy milk."), base.fields.copy(notes = ""), base.fields.copy(dueDate = DAY.plusDays(1)),
            base.fields.copy(dueTime = null), base.fields.copy(projectId = null),
        )
        changed.forEach { assertNotEquals(key, contentKey(base.copy(fields = it))) }
        assertNotEquals(contentKey(task("a", "ab", notes = "c")), contentKey(task("a", "a", notes = "bc")))
    }
}
