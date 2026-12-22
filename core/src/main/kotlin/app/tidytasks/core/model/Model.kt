package app.tidytasks.core.model

import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime

enum class Priority(val level: Int, val label: String) {
    NONE(0, "None"), LOW(1, "Low"), MEDIUM(2, "Medium"), HIGH(3, "High");

    companion object {
        fun of(level: Int): Priority = entries.first { it.level == level }
    }
}

/** How long before the time a task is due its reminder comes. */
enum class Lead(val minutes: Long, val label: String) {
    AT_TIME(0, "At the time"), TEN_MINUTES(10, "10 minutes before"), HOUR(60, "1 hour before"), DAY(24 * 60, "1 day before");

    companion object {
        fun of(minutes: Long): Lead = entries.first { it.minutes == minutes }
    }
}

/** A reminder that [rings] goes on like an alarm until it is answered. Otherwise it is one notification. */
data class Reminder(val lead: Lead = Lead.AT_TIME, val rings: Boolean = false)

/** What a person can edit. [dueDate] is a calendar date and [dueTime] is wall-clock time; see `Dates.kt`. */
data class TaskFields(
    val title: String,
    val notes: String = "",
    val dueDate: LocalDate? = null,
    val dueTime: LocalTime? = null,
    val priority: Priority = Priority.NONE,
    val projectId: String? = null,
    /** Null for no reminder. Only a task with a time can have one. */
    val reminder: Reminder? = null,
)

/** A task being written. [newProjectName] is given instead of `fields.projectId` to make a project while saving. */
data class TaskDraft(val fields: TaskFields, val newProjectName: String? = null)

/**
 * A stored task. Identity is [id] and never the title.
 *
 * Deleting only sets [deletedAt]. A task that was merged into another also has [mergeId], which links to
 * the record needed to undo that merge. [revision] goes up with every change.
 */
data class Task(
    val id: String,
    val fields: TaskFields,
    val createdAt: Instant,
    val updatedAt: Instant,
    val completedAt: Instant? = null,
    val deletedAt: Instant? = null,
    val mergeId: String? = null,
    val revision: Long = 1,
) {
    val title: String get() = fields.title
    val notes: String get() = fields.notes
    val dueDate: LocalDate? get() = fields.dueDate
    val dueTime: LocalTime? get() = fields.dueTime
    val priority: Priority get() = fields.priority
    val projectId: String? get() = fields.projectId
    val reminder: Reminder? get() = fields.reminder

    val isActive: Boolean get() = completedAt == null && deletedAt == null
    val isCompleted: Boolean get() = completedAt != null && deletedAt == null
    val isDeleted: Boolean get() = deletedAt != null
}

data class Project(val id: String, val name: String, val createdAt: Instant)

/** Two task ids in a fixed order, so (a, b) and (b, a) are the same pair. */
@ConsistentCopyVisibility
data class TaskPair private constructor(val first: String, val second: String) {
    companion object {
        fun of(a: String, b: String): TaskPair {
            require(a != b) { "A pair needs two different tasks" }
            return if (a < b) TaskPair(a, b) else TaskPair(b, a)
        }
    }
}

/**
 * A "keep both" decision. It holds only while both content keys still match, i.e. until the title, notes, date, time or
 * project of either task changes.
 */
data class KeptPair(val pair: TaskPair, val firstKey: String, val secondKey: String)

enum class Density { COMFORTABLE, COMPACT }
enum class ThemeChoice { SYSTEM, LIGHT, DARK }

/** Glass lets what is behind it shine through; Normal is flat and plain. The layout is the same. */
enum class Look { NORMAL, GLASS }

/** What a reminder sounds like. */
sealed interface Sound {
    data object PhoneDefault : Sound
    data object None : Sound

    /** A sound that is already on the phone. [name] is kept so that settings can show it without asking the phone. */
    data class Chosen(val address: String, val name: String) : Sound
}

/** [forNewTasks] is what a task gets when a time is first chosen for it. [againAfterMinutes] is how long "remind me again" waits. */
data class ReminderSettings(
    val on: Boolean = true,
    val sound: Sound = Sound.PhoneDefault,
    val ringtone: Sound = Sound.PhoneDefault,
    val vibrate: Boolean = true,
    val forNewTasks: Reminder? = Reminder(),
    val againAfterMinutes: Int = 10,
)

data class Settings(
    val density: Density = Density.COMFORTABLE,
    val theme: ThemeChoice = ThemeChoice.SYSTEM,
    val look: Look = Look.NORMAL,
    val reminders: ReminderSettings = ReminderSettings(),
)
