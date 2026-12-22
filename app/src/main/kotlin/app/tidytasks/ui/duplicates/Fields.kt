package app.tidytasks.ui.duplicates

import app.tidytasks.core.duplicates.Due
import app.tidytasks.core.duplicates.MergeField
import app.tidytasks.core.model.Task
import app.tidytasks.core.rules.Moment
import app.tidytasks.ui.components.formatDue

val MergeField.label: String
    get() = when (this) {
        MergeField.TITLE -> "Title"
        MergeField.DUE -> "Due"
        MergeField.PRIORITY -> "Priority"
        MergeField.PROJECT -> "Project"
        MergeField.NOTES -> "Notes"
    }

/** The field's name inside a sentence. */
val MergeField.inSentence: String get() = if (this == MergeField.DUE) "due date" else label.lowercase()

val Task.due: Due get() = Due(dueDate, dueTime)

fun Due.text(now: Moment): String = formatDue(date, time, now.date)

/** The fields that are not exactly the same in all of [tasks]. */
fun differences(tasks: List<Task>): Set<MergeField> = MergeField.entries.filterTo(mutableSetOf()) { field ->
    tasks.distinctBy { task ->
        when (field) {
            MergeField.TITLE -> task.title
            MergeField.DUE -> task.due
            MergeField.PRIORITY -> task.priority
            MergeField.PROJECT -> task.projectId
            MergeField.NOTES -> task.notes
        }
    }.size > 1
}
