package app.tidytasks.core.reminders

import app.tidytasks.core.model.Lead
import app.tidytasks.core.model.Task
import app.tidytasks.core.rules.deadline
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId

/**
 * When a reminder comes for something due at [date] and [time]. One that would already be over at the moment it is
 * [setAt], such as "1 hour before" with ten minutes to go, comes at the time itself instead of never.
 */
fun remindAt(date: LocalDate, time: LocalTime, lead: Lead, setAt: Instant, zone: ZoneId): Instant {
    val due = deadline(date, time, zone)
    // A day before means the same time yesterday, also when the clocks change in between.
    val early = if (lead == Lead.DAY) deadline(date.minusDays(1), time, zone) else due.minusSeconds(lead.minutes * 60)
    return if (early <= setAt && due > setAt) due else early
}

/** Null when [task] has no reminder, or is no longer to do. */
fun remindAt(task: Task, zone: ZoneId): Instant? {
    val reminder = task.reminder?.takeIf { task.isActive } ?: return null
    return remindAt(task.dueDate ?: return null, task.dueTime ?: return null, reminder.lead, task.updatedAt, zone)
}
