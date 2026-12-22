package app.tidytasks.core.duplicates

import app.tidytasks.core.model.Priority
import app.tidytasks.core.model.Task
import app.tidytasks.core.model.TaskFields
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime

data class Due(val date: LocalDate?, val time: LocalTime?)

/**
 * How one field of the merged task is decided.
 *
 * [options] holds every different value found, in task order. [chosen] is null when the person must pick,
 * which is always the case for conflicting dates, priorities or projects.
 */
data class FieldChoice<T>(val options: List<T>, val chosen: T?, val needsChoice: Boolean)

enum class MergeField { TITLE, DUE, PRIORITY, PROJECT, NOTES }

/**
 * A merge being reviewed. Immutable: each `with…` call returns an updated plan.
 * Nothing is stored until [result] is confirmed.
 */
interface MergePlan {
    val target: Task
    val sources: List<Task>
    val title: FieldChoice<String>
    val due: FieldChoice<Due>
    val priority: FieldChoice<Priority>
    /** Options are project ids. Having no project is not an option when another task has one. */
    val project: FieldChoice<String>
    /** The first option is all the different notes joined together, whenever there is more than one. */
    val notes: FieldChoice<String>
    val createdAt: Instant

    /** Fields still waiting for a choice. The merge button stays off until this is empty. */
    val unresolved: List<MergeField>

    /** The merged task, or null while anything is [unresolved]. */
    val result: TaskFields?

    fun withTarget(id: String): MergePlan
    fun withTitle(value: String): MergePlan
    fun withDue(value: Due): MergePlan
    fun withPriority(value: Priority): MergePlan
    fun withProject(value: String): MergePlan
    fun withNotes(value: String): MergePlan
}

/** Plans merging [tasks] into the one with id [targetId]. */
fun mergePlan(tasks: List<Task>, targetId: String): MergePlan {
    val different = tasks.distinctBy { it.id }
    require(different.size >= 2) { "A merge needs at least two different tasks" }
    require(different.all { it.isActive }) { "Only active tasks can be merged" }
    return ReviewedMerge(different, targetId, Picks())
}

/** What would be lost by keeping only [keep] and deleting [others], as short sentences. Empty if nothing would be. */
fun lostByKeeping(keep: Task, others: List<Task>): List<String> = factsLost(keep, others.filter { it.id != keep.id }.distinctBy { it.id })
