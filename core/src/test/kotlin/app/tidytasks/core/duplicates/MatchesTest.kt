package app.tidytasks.core.duplicates

import app.tidytasks.core.model.TaskFields
import java.text.Normalizer
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull

class MatchesTest {
    private fun titles(a: String, b: String): Match? {
        val forwards = match(task("new", a), task("old", b))
        val backwards = match(task("new", b), task("old", a))
        assertEquals(forwards?.level, backwards?.level, "“$a” and “$b” must compare the same both ways")
        return forwards
    }

    private fun assertPossible(a: String, b: String, reason: String) {
        val match = assertNotNull(titles(a, b), "“$a” and “$b”")
        assertEquals(MatchLevel.POSSIBLE, match.level)
        assertEquals(listOf(reason), match.reasons)
    }

    private fun assertSeparate(vararg pairs: Pair<String, String>) =
        pairs.forEach { (a, b) -> assertNull(titles(a, b), "“$a” and “$b” must not be suggested") }

    @Test fun `casing and spacing do not matter`() {
        val match = assertNotNull(titles("Buy milk", " buy   milk "))
        assertEquals(MatchLevel.SAME, match.level)
        assertEquals(listOf("Same title", "Same project, date and time"), match.reasons)
    }

    @Test fun `notes on only one task still count as the same`() {
        val match = assertNotNull(match(task("new", "Buy milk"), task("old", "Buy milk", notes = "Two litres")))
        assertEquals(MatchLevel.SAME, match.level)
        assertEquals("Only one has notes", match.reasons.last())
        assertEquals(MatchLevel.SAME, match(task("new", "Buy milk", notes = "two  LITRES"), task("old", "Buy milk", notes = "Two\nlitres"))?.level)
    }

    @Test fun `a different project, date or time makes separate tasks`() {
        assertNull(match(task("new", "Pay rent", date = DAY), task("old", "Pay rent", date = DAY.plusMonths(1))))
        assertNull(match(task("new", "Send invoice", project = "acme"), task("old", "Send invoice", project = "globex")))
        assertNull(match(task("new", "Take tablets", date = DAY, time = NINE), task("old", "Take tablets", date = DAY, time = NINE.plusHours(12))))
    }

    @Test fun `details on only one task are reasons and not blockers`() {
        val old = task("old", "Pay rent")
        assertEquals(listOf("Same title", "Only one has a date"), match(task("new", "Pay rent", date = DAY), old)?.reasons)
        assertEquals(listOf("Same title", "Only one has a project"), match(task("new", "Pay rent", project = "home"), old)?.reasons)
        assertEquals(
            listOf("Same title", "Only one has a time"),
            match(task("new", "Pay rent", date = DAY, time = NINE), task("old", "Pay rent", date = DAY))?.reasons,
        )
        assertEquals(
            listOf("Same title", "Notes are different"),
            match(task("new", "Pay rent", notes = "By card"), task("old", "Pay rent", notes = "By transfer"))?.reasons,
        )
        assertEquals(
            listOf("Same title", "Only one has a project", "Only one has a date", "Notes are different"),
            match(task("new", "Pay rent", project = "home", date = DAY, notes = "a"), task("old", "Pay rent", notes = "b"))?.reasons,
        )
    }

    @Test fun `a similar title allows one difference in the details and no more`() {
        val old = task("old", "Buy milk!")
        assertEquals(listOf("Titles differ only in punctuation", "Only one has a date"), match(task("new", "Buy milk", date = DAY), old)?.reasons)
        assertNull(match(task("new", "Buy milk", date = DAY, project = "home"), old))
        assertNull(match(task("new", "Buy milk", date = DAY, notes = "a"), task("old", "Buy milk!", notes = "b")))
    }

    @Test fun `punctuation at the end of words`() {
        val reason = "Titles differ only in punctuation"
        assertPossible("Buy milk", "Buy milk.", reason)
        assertPossible("Buy milk, eggs", "Buy milk eggs…", reason)
        assertPossible("Buy milk", "Buy milk !", reason)
        assertPossible("Call Sam", "Call Sam?!", reason)
    }

    @Test fun `other symbols and punctuation inside a word matter`() = assertSeparate(
        "Learn C" to "Learn C#", "Learn C" to "Learn C++", "Pay 1.5" to "Pay 15", "Pay 1,500" to "Pay 1500", "Meet at 9:30" to "Meet at 930",
        "Buy 5" to "Buy 5%", "Pay 5" to "Pay $5", "Pay €5" to "Pay $5", "Well, done" to "We'll done", "Score 3 : 4" to "Score 3 4", "Pay -5" to "Pay 5",
    )

    @Test fun `short titles may have their words in another order`() {
        val reason = "Same words in a different order"
        assertPossible("Milk eggs", "Eggs milk", reason)
        assertPossible("Call Sam today", "Today call Sam", reason)
        assertPossible("Milk, eggs", "Eggs, milk", reason)
        assertPossible("3 eggs", "Eggs 3", reason)
        assertSeparate("Ask Sam to call Priya" to "Ask Priya to call Sam", "Trains 2 3" to "Trains 3 2", "Milk eggs" to "Milk milk")
    }

    @Test fun `small filler words may differ`() {
        val reason = "Titles differ only in small words like “the” or “to”"
        assertPossible("Call the bank", "Call bank", reason)
        assertPossible("Please call my mom", "Call mom", reason)
        assertPossible("Book a table", "Book the table", reason)
        assertPossible("Call Sam please", "Call Sam", reason)
    }

    @Test fun `negations and lone letters are not filler`() = assertSeparate(
        "Do not call Sam" to "Call Sam", "Do not call Sam" to "Do call Sam", "Don't call Sam" to "Call Sam", "Never call Sam" to "Call Sam",
        "Coffee without sugar" to "Coffee sugar", "No meeting" to "Meeting", "Finish plan A" to "Finish plan", "Finish plan a" to "Finish plan",
        "Buy vitamin A tablets" to "Buy vitamin tablets", "To the" to "A", "The" to "My",
    )

    @Test fun `one slip in one longer word`() {
        assertPossible("Buy grocery", "Buy grocrey", "One letter apart: “grocery” and “grocrey”")
        assertPossible("Send invoice to Sam", "Send invoce to Sam", "One letter apart: “invoice” and “invoce”")
        assertPossible("Book dentist", "Book dentost", "One letter apart: “dentist” and “dentost”")
        assertPossible("Groceries", "groceriees", "One letter apart: “Groceries” and “groceriees”")
        assertPossible("Купить молоко", "Купить молкоо", "One letter apart: “молоко” and “молкоо”")
        assertPossible("Buy grocery, milk", "Buy grocrey, milk", "One letter apart: “grocery” and “grocrey”")
    }

    @Test fun `a slip is not assumed where the difference could be meant`() = assertSeparate(
        "Call Rahul" to "Call Rohit", "Call Rahul" to "Call Rahil", "Call rahul" to "Call Rahil",
        "Pay 500" to "Pay 5000", "Ship order12" to "Ship order13", "Buy 12345" to "Buy 12346",
        "Increase price" to "Decrease price", "June report" to "July report", "Report march" to "Report marsh", "Plan tuesday" to "Plan tuesdya",
        "Read page eighty" to "Read page eighth", "Informe junio" to "Informe julio", "Møte tirsdag" to "Møte torsdag",
        "Call mom" to "Call mum", "Garden" to "Gardon", "Buy bread" to "Buy tread",
        "Buy grocery milk" to "Buy grocrey silk", "Buy grocery" to "Buy grcrey", "Buy pасta" to "Buy pasta",
    )

    @Test fun `accents, scripts, emoji and right-to-left text are compared safely`() {
        val decomposed = Normalizer.normalize("Café crème", Normalizer.Form.NFD)
        assertEquals(MatchLevel.SAME, titles("Café crème", decomposed)?.level)
        listOf("दूध खरीदें", "买牛奶", "🛒 Buy milk 👨‍👩‍👧", "شراء الحليب", "לקנות חלב", "ΟΔΟΣ", "\uD83D broken", "!!!", "?").forEach {
            assertEquals(MatchLevel.SAME, titles(it, " $it ")?.level, it)
        }
        assertSeparate(
            "दूध खरीदें" to "दूध खरीदे", "买牛奶" to "买牛肉", "🛒 Buy milk" to "🎁 Buy milk", "Area m²" to "Area m2",
            "شراء الحليب" to "شراء الحليم", "Resume" to "Résumé", "!!!" to "?",
        )
    }

    @Test fun `only active tasks are compared`() {
        val stored = listOf(task("done", "Buy milk").completed(), task("gone", "Buy milk").deleted())
        assertEquals(emptyList(), duplicateDetector(stored).matches(TaskFields("Buy milk")))
        assertEquals(emptyList(), duplicateDetector(stored).review(emptyList()))
    }

    @Test fun `the task being edited does not match itself`() {
        val detector = duplicateDetector(listOf(task("a", "Buy milk"), task("b", "Buy milk", age = 1)))
        assertEquals(listOf("b"), detector.matches(TaskFields("Buy milk"), ignoreId = "a").map { it.task.id })
    }

    @Test fun `an empty title or an empty list matches nothing`() {
        assertEquals(emptyList(), duplicateDetector(listOf(task("a", "Buy milk"))).matches(TaskFields("  ")))
        assertEquals(emptyList(), duplicateDetector(emptyList()).matches(TaskFields("Buy milk")))
    }

    @Test fun `best match comes first`() {
        val detector = duplicateDetector(
            listOf(
                task("punctuation", "Buy milk!", age = 0),
                task("dated", "Buy milk", age = 1, date = DAY),
                task("newer same", "Buy milk", age = 3),
                task("older same", "buy milk", age = 2),
            ),
        )
        assertEquals(listOf("older same", "newer same", "dated", "punctuation"), detector.matches(TaskFields("Buy milk")).map { it.task.id })
    }
}
