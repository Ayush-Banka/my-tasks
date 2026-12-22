package app.tidytasks.core.duplicates

import app.tidytasks.core.model.KeptPair
import app.tidytasks.core.model.Priority
import app.tidytasks.core.model.Task
import app.tidytasks.core.model.TaskFields
import app.tidytasks.core.model.TaskPair
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime

internal val DAY: LocalDate = LocalDate.of(2026, 3, 10)
internal val NINE: LocalTime = LocalTime.of(9, 0)
private val START: Instant = Instant.parse("2026-01-01T00:00:00Z")

/** A task created [age] minutes after a fixed start, so a lower [age] is an older task. */
internal fun task(
    id: String,
    title: String,
    age: Long = 0,
    notes: String = "",
    date: LocalDate? = null,
    time: LocalTime? = null,
    priority: Priority = Priority.NONE,
    project: String? = null,
): Task {
    val created = START.plusSeconds(age * 60)
    return Task(id, TaskFields(title, notes, date, time, priority, project), createdAt = created, updatedAt = created)
}

internal fun Task.completed() = copy(completedAt = START)
internal fun Task.deleted() = copy(deletedAt = START)

internal fun keep(a: Task, b: Task): KeptPair {
    val pair = TaskPair.of(a.id, b.id)
    val (first, second) = if (pair.first == a.id) a to b else b to a
    return KeptPair(pair, contentKey(first), contentKey(second))
}

internal fun match(candidate: Task, vararg stored: Task): Match? = duplicateDetector(stored.toList()).matches(candidate.fields).firstOrNull()

/** Ids of each item, for short assertions. */
internal fun List<DuplicateItem>.ids(level: MatchLevel): List<List<String>> = filter { it.level == level }.map { item -> item.tasks.map { it.id } }
