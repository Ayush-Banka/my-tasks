package app.tidytasks.core.data

import androidx.sqlite.SQLiteConnection
import androidx.sqlite.SQLiteStatement
import app.tidytasks.core.model.Lead
import app.tidytasks.core.model.Priority
import app.tidytasks.core.model.Reminder
import app.tidytasks.core.model.Task
import app.tidytasks.core.model.TaskFields
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.util.Locale

/** The columns a person can edit, in the order [columns] writes them and [fields] reads them. */
internal const val FIELD_COLUMNS = "title, notes, due_date, due_time, priority, project_id, remind_before, remind_rings"
internal const val FIELD_COUNT = 8

private const val TASK_COLUMNS =
    "id, $FIELD_COLUMNS, created_at, updated_at, completed_at, deleted_at, merge_id, revision"

private val HOUR_MINUTE = DateTimeFormatter.ofPattern("HH:mm", Locale.ROOT)

internal fun TaskFields.columns(): Array<Any?> =
    arrayOf(
        title, notes, dueDate?.toString(), dueTime?.format(HOUR_MINUTE), priority.level, projectId,
        reminder?.lead?.minutes, if (reminder?.rings == true) 1 else 0,
    )

/** Reads the [FIELD_COLUMNS], the first of which is column [from]. */
internal fun SQLiteStatement.fields(from: Int): TaskFields = TaskFields(
    title = getText(from),
    notes = getText(from + 1),
    dueDate = textOrNull(from + 2)?.let(LocalDate::parse),
    dueTime = textOrNull(from + 3)?.let(LocalTime::parse),
    priority = Priority.of(getLong(from + 4).toInt()),
    projectId = textOrNull(from + 5),
    reminder = longOrNull(from + 6)?.let { Reminder(Lead.of(it), rings = getLong(from + 7) == 1L) },
)

private fun SQLiteStatement.task(): Task = Task(
    id = getText(0),
    fields = fields(1),
    createdAt = Instant.ofEpochMilli(getLong(1 + FIELD_COUNT)),
    updatedAt = Instant.ofEpochMilli(getLong(2 + FIELD_COUNT)),
    completedAt = longOrNull(3 + FIELD_COUNT)?.let(Instant::ofEpochMilli),
    deletedAt = longOrNull(4 + FIELD_COUNT)?.let(Instant::ofEpochMilli),
    mergeId = textOrNull(5 + FIELD_COUNT),
    revision = getLong(6 + FIELD_COUNT),
)

internal fun SQLiteConnection.allTasks(): List<Task> = select("SELECT $TASK_COLUMNS FROM tasks") { task() }

internal fun SQLiteConnection.taskOrNull(id: String): Task? =
    select("SELECT $TASK_COLUMNS FROM tasks WHERE id = ?", id) { task() }.singleOrNull()

internal fun SQLiteConnection.tasksInProject(projectId: String): List<Task> =
    select("SELECT $TASK_COLUMNS FROM tasks WHERE project_id = ?", projectId) { task() }

internal fun SQLiteConnection.tasksInMerge(mergeId: String): List<Task> =
    select("SELECT $TASK_COLUMNS FROM tasks WHERE merge_id = ?", mergeId) { task() }

internal fun SQLiteConnection.insertTask(task: Task) = execute(
    "INSERT INTO tasks ($TASK_COLUMNS) VALUES (${placeholders(FIELD_COUNT + 7)})",
    task.id, *task.fields.columns(), task.createdAt.toEpochMilli(), task.updatedAt.toEpochMilli(),
    task.completedAt?.toEpochMilli(), task.deletedAt?.toEpochMilli(), task.mergeId, task.revision,
)

/** Stores [task] over the row with its id and returns what is now stored. */
internal fun SQLiteConnection.replaceTask(task: Task): Task {
    execute(
        """
        UPDATE tasks SET title = ?, notes = ?, due_date = ?, due_time = ?, priority = ?, project_id = ?,
            remind_before = ?, remind_rings = ?, created_at = ?, updated_at = ?, completed_at = ?, deleted_at = ?, merge_id = ?, revision = ?
        WHERE id = ?
        """,
        *task.fields.columns(), task.createdAt.toEpochMilli(), task.updatedAt.toEpochMilli(),
        task.completedAt?.toEpochMilli(), task.deletedAt?.toEpochMilli(), task.mergeId, task.revision, task.id,
    )
    return checkNotNull(taskOrNull(task.id)) { "The task being replaced is not stored" }
}
