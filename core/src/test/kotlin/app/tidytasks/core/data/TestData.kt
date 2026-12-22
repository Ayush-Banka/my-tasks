package app.tidytasks.core.data

import app.tidytasks.core.model.Priority
import app.tidytasks.core.model.Problem
import app.tidytasks.core.model.Project
import app.tidytasks.core.model.Task
import app.tidytasks.core.model.TaskFields
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import kotlin.test.assertFailsWith

val NOON: Instant = Instant.parse("2026-03-10T12:00:00Z")
val LATER: Instant = NOON.plusSeconds(60)
val TODAY: LocalDate = LocalDate.of(2026, 3, 10)

fun task(
    id: String,
    title: String = "Task $id",
    notes: String = "",
    due: LocalDate? = null,
    time: LocalTime? = null,
    priority: Priority = Priority.NONE,
    projectId: String? = null,
    createdAt: Instant = NOON,
) = Task(id, TaskFields(title, notes, due, time, priority, projectId), createdAt, updatedAt = createdAt)

fun project(id: String, name: String) = Project(id, name, NOON)

suspend fun TaskRepository.task(id: String): Task = load().tasks.single { it.id == id }

suspend fun assertProblem(kind: Problem.Kind, action: suspend () -> Unit): Problem {
    val problem = assertFailsWith<Problem> { action() }
    kotlin.test.assertEquals(kind, problem.kind, "Unexpected problem: ${problem.message} (${problem.cause})")
    return problem
}
