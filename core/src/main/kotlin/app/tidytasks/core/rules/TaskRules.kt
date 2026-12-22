package app.tidytasks.core.rules

import app.tidytasks.core.model.Problem
import app.tidytasks.core.model.Task
import app.tidytasks.core.model.TaskFields
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId

/*
 * Dates follow three rules:
 *  1. A due date is a calendar date, never an instant. 10 March stays 10 March in every timezone.
 *  2. A due time is wall-clock time wherever the phone is now. A 09:00 task made in Delhi is due at
 *     09:00 in London once the phone is in London.
 *  3. Created, updated, completed and deleted are instants.
 */

object Limits {
    const val TITLE = 500
    const val NOTES = 10_000
    const val PROJECT = 60
    const val BULK_LINES = 500
}

/** The moment "now" and the timezone it is read in. */
data class Moment(val instant: Instant, val zone: ZoneId) {
    val date: LocalDate = instant.atZone(zone).toLocalDate()
}

/** Cleans and checks what was typed. Throws a [Problem] with a message the editor can show. */
fun validated(input: TaskFields): TaskFields {
    val title = cleanLine(input.title)
    if (!hasVisibleText(title)) throw Problem(Problem.Kind.INVALID, "Give the task a title.")
    if (charCount(title) > Limits.TITLE) {
        throw Problem(Problem.Kind.INVALID, "Titles can be up to ${Limits.TITLE} characters. This one is ${charCount(title)}. Move the detail into notes.")
    }
    val notes = cleanBlock(input.notes)
    if (charCount(notes) > Limits.NOTES) {
        throw Problem(Problem.Kind.INVALID, "Notes can be up to ${Limits.NOTES} characters. These are ${charCount(notes)}.")
    }
    if (input.dueTime != null && input.dueDate == null) throw Problem(Problem.Kind.INVALID, "Pick a date to go with the time.")
    // Deadlines are to the minute; dropping seconds keeps comparisons and storage exact.
    return input.copy(
        title = title, notes = notes, dueTime = input.dueTime?.let { LocalTime.of(it.hour, it.minute) },
        reminder = input.reminder.takeIf { input.dueTime != null },
    )
}

fun validatedProjectName(name: String): String {
    val clean = cleanLine(name)
    if (!hasVisibleText(clean)) throw Problem(Problem.Kind.INVALID, "Give the project a name.")
    if (charCount(clean) > Limits.PROJECT) throw Problem(Problem.Kind.INVALID, "Project names can be up to ${Limits.PROJECT} characters.")
    return clean
}

fun newTask(id: String, fields: TaskFields, now: Instant): Task = Task(id, validated(fields), createdAt = now, updatedAt = now)

/** The instant a timed deadline falls on. A time skipped by a clock change moves forward, as clocks do. */
fun deadline(date: LocalDate, time: LocalTime, zone: ZoneId): Instant = date.atTime(time).atZone(zone).toInstant()

/** Date-only tasks are overdue once their day has ended; timed ones as soon as their time has passed. */
fun isOverdue(task: Task, now: Moment): Boolean {
    val date = task.dueDate ?: return false
    if (!task.isActive) return false
    val time = task.dueTime ?: return date < now.date
    return now.instant > deadline(date, time, now.zone)
}
