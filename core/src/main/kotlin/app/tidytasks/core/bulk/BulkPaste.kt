package app.tidytasks.core.bulk

import app.tidytasks.core.duplicates.DuplicateDetector
import app.tidytasks.core.duplicates.Match
import app.tidytasks.core.duplicates.MatchLevel
import app.tidytasks.core.model.Priority
import app.tidytasks.core.model.Problem
import app.tidytasks.core.model.TaskFields
import app.tidytasks.core.rules.Limits
import app.tidytasks.core.rules.cleanLine
import app.tidytasks.core.rules.normalise
import app.tidytasks.core.rules.validated
import java.time.LocalDate

/** Applied to every pasted line. */
data class BulkOptions(val dueDate: LocalDate? = null, val priority: Priority = Priority.NONE, val projectId: String? = null)

/**
 * One pasted line, ready to preview.
 *
 * [id] becomes the task id, so saving the same preview twice cannot add it twice.
 * [error] is set when the line cannot be a task (for example, too long) and it can then never be selected.
 * [sameAsLine] is the earlier line number (from 1) this one repeats.
 * [selected] starts false for lines that repeat an existing task or an earlier line, and true otherwise.
 */
data class BulkLine(
    val id: String,
    val number: Int,
    val fields: TaskFields,
    val error: String?,
    val match: Match?,
    val sameAsLine: Int?,
    val selected: Boolean,
)

/** [ignoredLines] counts lines beyond the limit; blank lines are skipped without being counted. */
data class BulkPreview(val lines: List<BulkLine>, val ignoredLines: Int) {
    val selectedCount: Int get() = lines.count { it.selected }
}

/** Reads one task per line. Only list markers ("-", "*", "•", "[ ]") are removed; numbers are kept. */
fun previewBulk(text: String, options: BulkOptions, detector: DuplicateDetector, newId: () -> String): BulkPreview {
    val titles = titlesIn(text).iterator()
    val lines = mutableListOf<BulkLine>()
    val firstLineWith = HashMap<String, Int>()
    while (titles.hasNext() && lines.size < Limits.BULK_LINES) {
        val number = lines.size + 1
        val typed = TaskFields(titles.next(), dueDate = options.dueDate, priority = options.priority, projectId = options.projectId)
        lines += try {
            val fields = validated(typed)
            // The options are the same for every line, so equal titles make equal tasks.
            val earlier = firstLineWith.putIfAbsent(normalise(fields.title), number)
            val match = if (earlier == null) detector.matches(fields).firstOrNull() else lines[earlier - 1].match
            BulkLine(newId(), number, fields, error = null, match, earlier, selected = earlier == null && match?.level != MatchLevel.SAME)
        } catch (problem: Problem) {
            BulkLine(newId(), number, typed, problem.message, match = null, sameAsLine = null, selected = false)
        }
    }
    return BulkPreview(lines, ignoredLines = titles.asSequence().count())
}

private val LINE_BREAK = Regex("\r\n|[\n\r\u0085\u2028\u2029]")
private val LIST_MARKER = Regex("^(?:[-*•] )?\\[ \\] |^[-*•] ")
private val MARKER_ALONE = Regex("(?:[-*•] )?\\[ \\]|[-*•]")

private fun titlesIn(text: String): Sequence<String> = text.splitToSequence(LINE_BREAK)
    .map(::cleanLine)
    .filterNot { it.isEmpty() || it.matches(MARKER_ALONE) }
    .map { it.replaceFirst(LIST_MARKER, "") }
