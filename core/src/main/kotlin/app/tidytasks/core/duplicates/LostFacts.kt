package app.tidytasks.core.duplicates

import app.tidytasks.core.model.Priority
import app.tidytasks.core.model.Task
import app.tidytasks.core.rules.normalise

/** The end of a sentence about one task, and about several. */
private data class Fact(val one: String, val several: String)

internal fun factsLost(keep: Task, others: List<Task>): List<String> {
    val counts = LinkedHashMap<Fact, Int>()
    others.forEach { other -> factsMissing(keep, other).forEach { counts[it] = (counts[it] ?: 0) + 1 } }
    return counts.map { (fact, count) ->
        when {
            others.size == 1 -> "The other task ${fact.one}"
            count == 1 -> "One of the other tasks ${fact.one}"
            else -> "$count of the other tasks ${fact.several}"
        }
    }
}

private fun factsMissing(keep: Task, other: Task): List<Fact> = buildList {
    if (normalise(keep.title) != normalise(other.title)) add(Fact("is called “${other.title}”", "are called “${other.title}”"))
    missingDue(keep, other)?.let { add(Fact("is due $it", "are due $it")) }
    if (other.reminder != null && keep.reminder == null) add(Fact("has a reminder", "have a reminder"))
    if (other.priority != Priority.NONE && other.priority != keep.priority) {
        val priority = "${other.priority.label.lowercase()} priority"
        add(Fact("has $priority", "have $priority"))
    }
    if (other.projectId != null && other.projectId != keep.projectId) {
        val project = if (keep.projectId == null) "in a project" else "in a different project"
        add(Fact("is $project", "are $project"))
    }
    val notes = normalise(other.notes)
    if (notes.isNotEmpty() && notes != normalise(keep.notes)) {
        val what = if (normalise(keep.notes).isEmpty()) "notes" else "different notes"
        add(Fact("has $what", "have $what"))
    }
}

/** ISO dates read the same in every language. Only what [keep] does not already say is mentioned. */
private fun missingDue(keep: Task, other: Task): String? {
    val date = other.dueDate ?: return null
    val time = other.dueTime
    return when {
        date != keep.dueDate -> if (time == null) "$date" else "$date at $time"
        time != null && time != keep.dueTime -> "at $time"
        else -> null
    }
}
