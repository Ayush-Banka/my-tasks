package app.tidytasks.core.duplicates

import app.tidytasks.core.model.Task

/**
 * SAME: titles match apart from casing and spacing, and project, date, time and notes agree.
 * POSSIBLE: similar enough to ask about, for the reasons given. Never proof that two tasks are duplicates.
 */
enum class MatchLevel { SAME, POSSIBLE }

/** [reasons] are short sentences a person can check for themselves, such as "Only one has a date". */
data class Match(val task: Task, val level: MatchLevel, val reasons: List<String>)

/** One thing to review: a set of matching tasks (SAME, two or more) or one pair (POSSIBLE). Oldest first. */
data class DuplicateItem(val tasks: List<Task>, val level: MatchLevel, val reasons: List<String>) {
    /** Stable while the same tasks are involved, for list keys and navigation. */
    val id: String get() = tasks.joinToString("+") { it.id }
}
