package app.tidytasks.core.bulk

import app.tidytasks.core.duplicates.MatchLevel
import app.tidytasks.core.duplicates.duplicateDetector
import app.tidytasks.core.model.Priority
import app.tidytasks.core.model.Task
import app.tidytasks.core.model.TaskFields
import app.tidytasks.core.rules.Limits
import app.tidytasks.core.rules.newTask
import java.time.Instant
import java.time.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class BulkPasteTest {
    private val now = Instant.parse("2026-03-10T08:00:00Z")
    private val options = BulkOptions(LocalDate.of(2026, 3, 12), Priority.HIGH, "home")

    private fun preview(text: String, options: BulkOptions = BulkOptions(), stored: List<Task> = emptyList()): BulkPreview {
        var next = 0
        return previewBulk(text, options, duplicateDetector(stored)) { "id${next++}" }
    }

    private fun titles(text: String) = preview(text).lines.map { it.fields.title }

    @Test fun `each line that is not blank becomes a task with the options`() {
        val preview = preview("Buy milk\r\n\r\n   \n Call   Sam \rPay rent\n", options)
        assertEquals(listOf("Buy milk", "Call Sam", "Pay rent"), preview.lines.map { it.fields.title })
        assertEquals(listOf(1, 2, 3), preview.lines.map { it.number })
        assertEquals(listOf("id0", "id1", "id2"), preview.lines.map { it.id })
        assertEquals(TaskFields("Buy milk", dueDate = options.dueDate, priority = Priority.HIGH, projectId = "home"), preview.lines[0].fields)
        assertEquals(3, preview.selectedCount)
        assertEquals(0, preview.ignoredLines)
        assertEquals(emptyList(), preview("").lines)
    }

    @Test fun `one list marker is removed`() {
        assertEquals(
            listOf("Milk", "Eggs", "Bread", "Tea", "Rice", "Salt", "- Nested"),
            titles("- Milk\n* Eggs\n•\tBread\n[ ] Tea\n- [ ] Rice\n  - Salt\n- - Nested"),
        )
        assertEquals(emptyList(), titles("-\n* \n- [ ]\n[ ]\n•"), "A marker with nothing after it is a blank line")
    }

    @Test fun `numbers and other text are kept`() {
        val kept = listOf("3 eggs", "1. Intro", "2) Outline", "-5 degrees", "*urgent* call", "[x] Done", "#1 fan", "🛒 दूध", "شراء الحليب")
        assertEquals(kept, titles(kept.joinToString("\n")))
    }

    @Test fun `a line that cannot be a task explains why and cannot be selected`() {
        val preview = preview("Buy milk\n${"x".repeat(Limits.TITLE + 1)}\n${"👍".repeat(Limits.TITLE)}")
        val line = preview.lines[1]
        assertTrue(assertNotNull(line.error).startsWith("Titles can be up to 500 characters. This one is 501."))
        assertEquals(false, line.selected)
        assertNull(line.match)
        assertNull(preview.lines[2].error, "Emoji count once")
        assertEquals(2, preview.selectedCount)
    }

    @Test fun `lines beyond the limit are counted and not added`() {
        val preview = preview((1..Limits.BULK_LINES + 3).joinToString("\n\n") { "Task $it" })
        assertEquals(Limits.BULK_LINES, preview.lines.size)
        assertEquals(3, preview.ignoredLines)
    }

    @Test fun `a repeated line points to the first one and starts unselected`() {
        val preview = preview("Buy milk\nCall Sam\n- buy  MILK\nBuy milk\nBuy milk.")
        assertEquals(listOf(null, null, 1, 1, null), preview.lines.map { it.sameAsLine })
        assertEquals(listOf(true, true, false, false, true), preview.lines.map { it.selected })
    }

    @Test fun `a line that is already a task starts unselected and a similar one stays selected`() {
        val stored = listOf(newTask("milk", TaskFields("Buy milk"), now), newTask("sam", TaskFields("Call Sam", dueDate = options.dueDate), now))
        val (same, similar, new) = preview("buy milk\nCall Sam\nPay rent", stored = stored).lines
        assertEquals("milk" to MatchLevel.SAME, same.match?.task?.id to same.match?.level)
        assertEquals(false, same.selected)
        assertEquals("sam" to MatchLevel.POSSIBLE, similar.match?.task?.id to similar.match?.level)
        assertEquals(true, similar.selected)
        assertNull(new.match)
        assertEquals(true, new.selected)
    }

    @Test fun `pasting the same text again finds every line`() {
        val text = "- Buy milk\nCall Sam!\n3 eggs\nदूध खरीदें\nBUY MILK\n1. Intro\n🛒"
        val saved = preview(text, options).lines.filter { it.selected }.map { newTask(it.id, it.fields, now) }
        assertEquals(6, saved.size)
        val again = preview(text, options, saved)
        assertTrue(again.lines.all { it.match?.level == MatchLevel.SAME })
        assertEquals(0, again.selectedCount)
    }
}
