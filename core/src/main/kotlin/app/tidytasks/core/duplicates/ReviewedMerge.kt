package app.tidytasks.core.duplicates

import app.tidytasks.core.model.Priority
import app.tidytasks.core.model.Reminder
import app.tidytasks.core.model.Task
import app.tidytasks.core.model.TaskFields
import app.tidytasks.core.rules.Limits
import app.tidytasks.core.rules.charCount
import app.tidytasks.core.rules.cleanBlock
import app.tidytasks.core.rules.normalise
import app.tidytasks.core.rules.validated
import java.time.Instant

/** What the person chose themselves. Anything else falls back to the default for the current target. */
internal data class Picks(
    val title: String? = null,
    val due: Due? = null,
    val priority: Priority? = null,
    val project: String? = null,
    val notes: String? = null,
)

internal class ReviewedMerge(private val tasks: List<Task>, targetId: String, private val picks: Picks) : MergePlan {
    override val target: Task = requireNotNull(tasks.find { it.id == targetId }) { "The target must be one of the tasks" }
    override val sources: List<Task> = tasks.filter { it.id != targetId }

    override val title: FieldChoice<String> =
        FieldChoice(tasks.map { it.title }.distinct(), target.title, needsChoice = false).picking(picks.title)
    override val due: FieldChoice<Due> = dueChoice(tasks).picking(picks.due)
    override val priority: FieldChoice<Priority> =
        settled(tasks.map { it.priority }.filter { it != Priority.NONE }, whenNone = Priority.NONE).picking(picks.priority)
    override val project: FieldChoice<String> = settled(tasks.mapNotNull { it.projectId }, whenNone = null).picking(picks.project)
    override val notes: FieldChoice<String> = notesChoice(listOf(target) + sources).picking(picks.notes)
    override val createdAt: Instant = tasks.minOf { it.createdAt }

    override val unresolved: List<MergeField> = listOf(
        MergeField.TITLE to title, MergeField.DUE to due, MergeField.PRIORITY to priority,
        MergeField.PROJECT to project, MergeField.NOTES to notes,
    ).filter { (_, choice) -> choice.needsChoice && choice.chosen == null }.map { it.first }

    override val result: TaskFields? = if (unresolved.isNotEmpty()) null else validated(
        TaskFields(
            title = title.chosen ?: target.title,
            notes = notes.chosen.orEmpty(),
            dueDate = due.chosen?.date,
            dueTime = due.chosen?.time,
            priority = priority.chosen ?: Priority.NONE,
            projectId = project.chosen,
            reminder = reminderFor(due.chosen),
        ),
    )

    /** A reminder belongs to a date and time, so it comes from a task that has the chosen one, the kept task first. */
    private fun reminderFor(due: Due?): Reminder? =
        (listOf(target) + sources).filter { Due(it.dueDate, it.dueTime) == due }.firstNotNullOfOrNull { it.reminder }

    override fun withTarget(id: String): MergePlan = ReviewedMerge(tasks, id, picks)
    override fun withTitle(value: String): MergePlan = picked(title, value, picks.copy(title = value))
    override fun withDue(value: Due): MergePlan = picked(due, value, picks.copy(due = value))
    override fun withPriority(value: Priority): MergePlan = picked(priority, value, picks.copy(priority = value))
    override fun withProject(value: String): MergePlan = picked(project, value, picks.copy(project = value))
    override fun withNotes(value: String): MergePlan = picked(notes, value, picks.copy(notes = value))

    private fun <T> picked(field: FieldChoice<T>, value: T, next: Picks): MergePlan {
        require(value in field.options) { "Only a value found in one of the tasks can be chosen" }
        return ReviewedMerge(tasks, target.id, next)
    }
}

/** Keeps the person's pick while it is still on offer. */
private fun <T> FieldChoice<T>.picking(value: T?): FieldChoice<T> = if (value != null && value in options) copy(chosen = value) else this

/** One value found anywhere is filled in; two or more have to be decided by the person. */
private fun <T> settled(values: List<T>, whenNone: T?): FieldChoice<T> {
    val options = values.distinct()
    return FieldChoice(options, if (options.isEmpty()) whenNone else options.singleOrNull(), needsChoice = options.size > 1)
}

private fun dueChoice(tasks: List<Task>): FieldChoice<Due> {
    val choice = settled(tasks.filter { it.dueDate != null }.map { Due(it.dueDate, it.dueTime) }, whenNone = Due(null, null))
    if (!choice.needsChoice || choice.options.distinctBy { it.date }.size > 1) return choice
    // The same day with and without a time is not a conflict: the time only adds detail.
    val timed = choice.options.filter { it.time != null }.singleOrNull() ?: return choice
    return choice.copy(chosen = timed, needsChoice = false)
}

private fun notesChoice(targetFirst: List<Task>): FieldChoice<String> {
    val different = targetFirst.map { it.notes }.distinctBy(::normalise).filter { normalise(it).isNotEmpty() }
    if (different.size < 2) return settled(different, whenNone = "")
    val joined = different.joinToString("\n\n")
    if (charCount(cleanBlock(joined)) > Limits.NOTES) return settled(different, whenNone = "")
    return FieldChoice(listOf(joined) + different, joined, needsChoice = false)
}
