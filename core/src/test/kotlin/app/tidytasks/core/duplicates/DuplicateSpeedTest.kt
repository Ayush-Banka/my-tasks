package app.tidytasks.core.duplicates

import app.tidytasks.core.model.Task
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds
import kotlin.time.measureTimedValue

/** The bounds are generous: they catch a comparison of every pair, not a slow computer. */
class DuplicateSpeedTest {
    private val limit = 5.seconds

    private fun measure(name: String, tasks: List<Task>): List<DuplicateItem> {
        val (detector, build) = measureTimedValue { duplicateDetector(tasks) }
        val (items, review) = measureTimedValue { detector.review(emptyList()) }
        val candidates = tasks.take(1_000)
        val (_, lookups) = measureTimedValue { candidates.forEach { detector.matches(it.fields, it.id) } }
        report(name, tasks.size, build, review, lookups / candidates.size, items.size)
        assertTrue(build < limit && review < limit, "$name took $build to build and $review to review")
        assertTrue(lookups / candidates.size < 50.milliseconds, "$name took ${lookups / candidates.size} for one lookup")
        return items
    }

    private fun report(name: String, count: Int, build: Duration, review: Duration, lookup: Duration, items: Int) =
        println("$name ($count tasks): build $build, review $review, one lookup $lookup, $items items")

    private fun realistic(count: Int): List<Task> {
        val random = Random(1)
        val verbs = listOf("Buy", "Call", "Send", "Review", "Book", "Clean", "Fix", "Plan", "Order", "Pay", "Write", "Check", "Return", "Email")
        val things = listOf(
            "invoice", "groceries", "dentist appointment", "kitchen sink", "quarterly report", "train tickets", "birthday present",
            "electricity bill", "project proposal", "passport renewal", "car insurance", "laptop charger", "meeting notes", "gym membership",
        )
        val people = listOf("Rahul", "Priya", "Sam", "Maria", "Chen", "Olga", "Ahmed", "Lena")
        return List(count) { index ->
            val title = "${verbs.random(random)} ${things.random(random)} for ${people.random(random)} ${random.nextInt(60)}"
            task(
                "t$index", title, index.toLong(),
                notes = if (random.nextInt(4) == 0) "Remember the details for number ${random.nextInt(1000)}" else "",
                date = if (random.nextBoolean()) DAY.plusDays(random.nextLong(365)) else null,
                project = listOf(null, "home", "work", "club").random(random),
            )
        }
    }

    @Test fun `realistic lists`() {
        measure("Warm-up", realistic(5_000))
        measure("Realistic", realistic(5_000))
        measure("Realistic", realistic(10_000))
    }

    @Test fun `one title on thousands of dates`() {
        val dated = List(5_000) { task("t$it", "Pay rent", it.toLong(), date = DAY.plusDays(it.toLong())) }
        assertEquals(emptyList(), measure("Same title, different dates", dated))
        val undated = List(2_500) { task("u$it", "Pay rent", it.toLong(), notes = "Month $it") }
        measure("Same title, half undated with different notes", dated.take(2_500) + undated)
    }

    @Test fun `thousands of names after one word`() {
        val random = Random(5)
        fun name() = List(random.nextInt(4, 8)) { ('a'..'z').random(random) }.joinToString("")
        val capitals = List(2_000) { task("t$it", "Call R${name()}", it.toLong()) }
        assertEquals(emptyList(), measure("Call R… with capitals", capitals).filter { it.level == MatchLevel.POSSIBLE })
        measure("Call r… in lower case", List(2_000) { task("t$it", "Call r${name()}", it.toLong()) })
    }

    @Test fun `thousands of tasks that all agree or all conflict`() {
        assertEquals(1, measure("Identical", List(5_000) { task("t$it", "Buy milk", it.toLong()) }).size)
        measure("Same title, different notes", List(5_000) { task("t$it", "Follow up", it.toLong(), notes = "Client $it") })
        measure("Longest titles", List(2_000) { index -> task("t$index", List(80) { "words" }.joinToString(" ") + " $index", index.toLong()) })
    }
}
