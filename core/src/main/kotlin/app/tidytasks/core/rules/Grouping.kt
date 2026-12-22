package app.tidytasks.core.rules

import app.tidytasks.core.model.Task
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime

enum class Group(val label: String) { OVERDUE("Overdue"), TODAY("Today"), UPCOMING("Upcoming"), NO_DATE("No date") }

fun groupOf(task: Task, now: Moment): Group {
    val date = task.dueDate ?: return Group.NO_DATE
    return when {
        isOverdue(task, now) -> Group.OVERDUE
        date <= now.date -> Group.TODAY
        else -> Group.UPCOMING
    }
}

/** Soonest first; within a day, timed tasks by time and then untimed. Ties: priority, age, id. */
val TASK_ORDER: Comparator<Task> =
    compareBy<Task> { it.dueDate ?: LocalDate.MAX }
        .thenBy { it.dueTime == null }
        .thenBy { it.dueTime ?: LocalTime.MAX }
        .thenByDescending { it.priority.level }
        .thenBy { it.createdAt }
        .thenBy { it.id }

val COMPLETED_ORDER: Comparator<Task> = compareByDescending<Task> { it.completedAt }.thenBy { it.id }

/** Every active task in exactly one group. Counts are the sizes of these lists, so they always agree. */
data class GroupedTasks(val active: Map<Group, List<Task>>, val completed: List<Task>) {
    operator fun get(group: Group): List<Task> = active.getValue(group)
    val activeCount: Int get() = active.values.sumOf { it.size }
}

fun groupTasks(tasks: Collection<Task>, now: Moment): GroupedTasks {
    val byGroup = tasks.filter { it.isActive }.groupBy { groupOf(it, now) }
    return GroupedTasks(
        active = Group.entries.associateWith { byGroup[it].orEmpty().sortedWith(TASK_ORDER) },
        completed = tasks.filter { it.isCompleted }.sortedWith(COMPLETED_ORDER),
    )
}

/** What was finished today, latest first. */
fun GroupedTasks.doneToday(now: Moment): List<Task> = completed.filter { it.completedAt?.atZone(now.zone)?.toLocalDate() == now.date }

/** Today in a few lines, for the home screen. */
data class Glance(val date: LocalDate, val late: List<Task>, val due: List<Task>, val done: List<Task>) {
    val left: Int get() = late.size + due.size

    /** What to do now. Late tasks come after today's, because "next" is about the hours ahead. */
    val next: List<Task> get() = due + late

    /** The order they have on the Today page. */
    val whole: List<Task> get() = late + due + done
}

fun GroupedTasks.glance(now: Moment) = Glance(now.date, this[Group.OVERDUE], this[Group.TODAY], doneToday(now))

/** The next instant a task could change group: midnight, or just after a timed deadline later today. */
fun nextChange(tasks: Collection<Task>, now: Moment): Instant {
    val midnight = now.date.plusDays(1).atStartOfDay(now.zone).toInstant()
    return tasks.asSequence()
        .filter { it.isActive && it.dueDate == now.date && it.dueTime != null }
        .map { deadline(it.dueDate!!, it.dueTime!!, now.zone).plusMillis(1) }
        .filter { it > now.instant && it < midnight }
        .minOrNull() ?: midnight
}
