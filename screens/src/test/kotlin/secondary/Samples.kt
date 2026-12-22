package secondary

import app.tidytasks.core.model.Priority
import app.tidytasks.core.model.Project
import app.tidytasks.core.model.Task
import app.tidytasks.core.model.TaskFields
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime

val HOME = Project("home", "Home", Instant.parse("2026-01-01T09:00:00Z"))
val WORK = Project("work", "Work", Instant.parse("2026-01-02T09:00:00Z"))
val LONG_PROJECT = Project("long", "Kitchen renovation and the garden wall, spring to autumn", Instant.parse("2026-01-03T09:00:00Z"))
val PROJECTS = listOf(HOME, WORK, LONG_PROJECT)

fun task(
    id: String, title: String, due: String? = null, time: String? = null, priority: Priority = Priority.NONE,
    project: Project? = null, notes: String = "", created: String = "2026-03-01T09:15:00Z", deleted: String? = null, mergeId: String? = null,
) = Task(
    id, TaskFields(title, notes, due?.let(LocalDate::parse), time?.let(LocalTime::parse), priority, project?.id),
    createdAt = Instant.parse(created), updatedAt = Instant.parse(created), deletedAt = deleted?.let(Instant::parse), mergeId = mergeId,
)

/** Titles match; the date, the priority and the notes do not. */
val BANK_MONDAY = task(
    "bank-1", "Call the bank", due = "2026-03-09", priority = Priority.HIGH, project = HOME, notes = "Ask about the card fee.\nReference 4471.",
)
val BANK_FRIDAY = task(
    "bank-2", "Call the bank", due = "2026-03-13", time = "09:30", priority = Priority.LOW, project = HOME, notes = "Bring the new address.",
    created = "2026-03-08T18:40:00Z",
)

/** Alike in every way that matters. */
val MILK = task("milk-1", "Buy milk", due = "2026-03-10", project = HOME)
val MILK_AGAIN = task("milk-2", "buy Milk", due = "2026-03-10", project = HOME, created = "2026-03-10T08:05:00Z")

const val LONG = "Prepare the quarterly report for the regional sales meeting, including last year's comparison, the revised forecast and a short summary"
const val UNICODE = "घर का किराया देना 🏠 قائمة المشتريات 買い物リスト"

val ALIKE = listOf(
    MILK, MILK_AGAIN, BANK_MONDAY, BANK_FRIDAY,
    task("form-1", "Send the signed lease form", due = "2026-03-12", priority = Priority.MEDIUM, project = WORK),
    task("form-2", "Send signed lease form", project = WORK, created = "2026-03-05T11:20:00Z"),
    task("long-1", LONG, due = "2026-03-20", project = LONG_PROJECT, notes = UNICODE),
    task("long-2", LONG, due = "2026-03-20", project = LONG_PROJECT, created = "2026-03-06T10:00:00Z"),
    task("rent-1", UNICODE, due = "2026-03-31"),
)

val DELETED = listOf(
    task("gone-1", "Renew the library card", deleted = "2026-03-10T09:40:00Z"),
    task("gone-2", "Call the bank", deleted = "2026-03-09T17:05:00Z", mergeId = "merge-1"),
    task("gone-3", LONG, deleted = "2026-02-27T08:00:00Z"),
    task("gone-4", UNICODE, deleted = "2025-12-30T08:00:00Z"),
)

val TOO_LONG = "Write to the council about the parking permit ".repeat(12).trim()

val PASTED = """
    - Buy milk
    - Water the plants
    - Book the dentist
    - water the plants
    - Send signed lease form today
    - $TOO_LONG
    - $UNICODE
    - Post the parcel
""".trimIndent()
