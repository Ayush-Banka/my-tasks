package app.tidytasks.core.duplicates

import app.tidytasks.core.model.Task
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** The lookup tables only save time: they must find exactly what comparing every pair would find. */
class IndexAgreesWithRuleTest {
    private val words = listOf(
        "Buy", "buy", "milk", "milk,", "Milk", "the", "a", "A", "to", "please", "grocery", "grocrey", "grocerys", "Grocery", "groceri",
        "not", "3", "4", "report", "reporr", "!", "rahul", "rahil", "Rahul", "молоко", "молкоо", "买", "🛒",
    )

    private fun randomTask(random: Random, id: Int): Task = task(
        id = "t$id",
        title = List(random.nextInt(1, 5)) { words.random(random) }.joinToString(" "),
        age = random.nextLong(50),
        notes = listOf("", "", "", "x", "y").random(random),
        date = listOf(null, null, DAY, DAY.plusDays(1)).random(random),
        time = listOf(null, null, NINE).random(random),
        project = listOf(null, null, "p", "q").random(random),
    ).let { if (it.dueDate == null) it.copy(fields = it.fields.copy(dueTime = null)) else it }

    private fun verdict(a: Task, b: Task) = compare(Subject(a.fields, TitleText(a.title)), Subject(b.fields, TitleText(b.title)))

    @Test fun `matches finds every pair the rule accepts and no other`() {
        val random = Random(7)
        var pairs = 0
        repeat(20) {
            val tasks = List(400) { randomTask(random, it) }
            val detector = duplicateDetector(tasks)
            tasks.take(60).forEach { candidate ->
                val expected = tasks.filter { it.id != candidate.id }.mapNotNull { other -> verdict(candidate, other)?.let { other.id to it.level } }.toSet()
                val found = detector.matches(candidate.fields, ignoreId = candidate.id)
                assertEquals(expected, found.map { it.task.id to it.level }.toSet(), candidate.title)
                assertEquals(found.size, found.distinctBy { it.task.id }.size)
                pairs += found.size
            }
        }
        assertTrue(pairs > 1_000, "Only $pairs pairs were compared")
    }

    @Test fun `a crowded word finds every slip too`() {
        val random = Random(11)
        val names = List(600) { "r" + List(random.nextInt(4, 6)) { "aeh".random(random) }.joinToString("") }.distinct()
        val tasks = names.mapIndexed { index, name -> task("t$index", "call $name", index.toLong()) }
        val detector = duplicateDetector(tasks)
        tasks.forEach { candidate ->
            val expected = tasks.filter { it.id != candidate.id && isOneSlip(it.title, candidate.title) }.map { it.id }
            assertEquals(expected, detector.matches(candidate.fields, ignoreId = candidate.id).map { it.task.id })
        }
    }

    @Test fun `review reports every pair of representatives the rule accepts`() {
        val random = Random(3)
        var pairs = 0
        repeat(30) {
            // Few enough tasks that neither the series rule nor the limit of ten partners applies.
            val tasks = List(40) { randomTask(random, it) }.distinctBy { listOf(it.title.lowercase(), it.dueDate, it.dueTime, it.projectId) }
            val series = tasks.filter { it.dueDate == null }.any { undated ->
                tasks.filter { it.dueDate != null && verdict(undated, it) != null }.groupBy { it.title.lowercase() }.any { it.value.size > 3 }
            }
            if (series) return@repeat
            val expected = tasks.flatMap { a -> tasks.filter { a.id < it.id && verdict(a, it) != null }.map { setOf(a.id, it.id) } }.toSet()
            assertEquals(expected, duplicateDetector(tasks).review(emptyList()).map { item -> item.tasks.map { it.id }.toSet() }.toSet())
            pairs += expected.size
        }
        assertTrue(pairs > 50, "Only $pairs pairs were compared")
    }
}
