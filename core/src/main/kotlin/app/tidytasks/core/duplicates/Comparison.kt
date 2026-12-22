package app.tidytasks.core.duplicates

import app.tidytasks.core.model.Task
import app.tidytasks.core.model.TaskFields
import app.tidytasks.core.rules.normalise
import java.time.LocalDate
import java.time.LocalTime

internal const val NOTES_DIFFER = "Notes are different"

/** Where and when a task belongs. A time without a date means nothing, so it is dropped. */
internal data class Context(val projectId: String?, val date: LocalDate?, val time: LocalTime?) {
    constructor(fields: TaskFields) : this(fields.projectId, fields.dueDate, fields.dueTime?.takeIf { fields.dueDate != null }?.withSecond(0)?.withNano(0))

    /** False when both say something and it differs: that makes two tasks separate, however alike their titles are. */
    fun allows(other: Context): Boolean =
        agree(projectId, other.projectId) && agree(date, other.date) && (date != other.date || agree(time, other.time))

    private fun agree(a: Any?, b: Any?): Boolean = a == null || b == null || a == b
}

/** One side of a comparison. Notes can be long, so they are only read once two titles already look alike. */
internal open class Subject(private val fields: TaskFields, val title: TitleText) {
    val context = Context(fields)
    val notes: String by lazy(LazyThreadSafetyMode.PUBLICATION) { if (fields.notes.isEmpty()) "" else normalise(fields.notes) }
}

/** A stored active task. [rank] is its place from oldest to newest, with ties settled by id. */
internal class Entry(val task: Task, val rank: Int, title: TitleText) : Subject(task.fields, title)

internal data class Verdict(val level: MatchLevel, val reasons: List<String>)

/** The whole rule for one pair. Everything else in this package only avoids calling it for hopeless pairs. */
internal fun compare(a: Subject, b: Subject): Verdict? {
    if (!a.context.allows(b.context)) return null
    val titleReason = titleReason(a.title, b.title) ?: return null
    val sameTitle = titleReason == SAME_TITLE
    val differences = differences(a, b)
    return when {
        sameTitle && differences.isEmpty() -> Verdict(MatchLevel.SAME, sameReasons(listOf(a, b)))
        // A title that is only similar needs the rest to agree almost completely.
        !sameTitle && differences.size > 1 -> null
        else -> Verdict(MatchLevel.POSSIBLE, listOf(titleReason) + differences)
    }
}

private fun differences(a: Subject, b: Subject): List<String> = buildList {
    if ((a.context.projectId == null) != (b.context.projectId == null)) add("Only one has a project")
    if ((a.context.date == null) != (b.context.date == null)) add("Only one has a date")
    if ((a.context.time == null) != (b.context.time == null)) add("Only one has a time")
    if (a.notes.isNotEmpty() && b.notes.isNotEmpty() && a.notes != b.notes) add(NOTES_DIFFER)
}

internal fun sameReasons(subjects: List<Subject>): List<String> = buildList {
    add(SAME_TITLE)
    add("Same project, date and time")
    val withNotes = subjects.count { it.notes.isNotEmpty() }
    if (withNotes in 1 until subjects.size) add(if (subjects.size == 2) "Only one has notes" else "Some have no notes")
}
