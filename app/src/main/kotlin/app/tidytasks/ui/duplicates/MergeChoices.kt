package app.tidytasks.ui.duplicates

import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.listSaver
import app.tidytasks.core.duplicates.Due
import app.tidytasks.core.duplicates.MergePlan
import app.tidytasks.core.duplicates.mergePlan
import app.tidytasks.core.model.Priority
import app.tidytasks.core.model.Task
import java.time.LocalDate
import java.time.LocalTime
import kotlinx.coroutines.flow.first

/**
 * What has been picked so far; null means nothing yet. The plan itself is always built from the tasks as they are now.
 * Choices are kept by value, so one that no longer exists is dropped instead of quietly turning into another.
 */
data class MergeChoices(
    val targetId: String,
    val title: String? = null,
    val due: Due? = null,
    val priority: Priority? = null,
    val projectId: String? = null,
    val notes: String? = null,
) {
    fun plan(tasks: List<Task>): MergePlan {
        var plan = mergePlan(tasks, (tasks.find { it.id == targetId } ?: tasks.first()).id)
        if (title != null && title in plan.title.options) plan = plan.withTitle(title)
        if (due != null && due in plan.due.options) plan = plan.withDue(due)
        if (priority != null && priority in plan.priority.options) plan = plan.withPriority(priority)
        if (projectId != null && projectId in plan.project.options) plan = plan.withProject(projectId)
        if (notes != null && notes in plan.notes.options) plan = plan.withNotes(notes)
        return plan
    }

    companion object {
        val Saver: Saver<MergeChoices, Any> = listSaver<MergeChoices, String?>(
            save = {
                val due = it.due
                listOf(it.targetId, it.title, due?.date?.toString(), due?.time?.toString(), due?.let { "chosen" }, it.priority?.name, it.projectId, it.notes)
            },
            restore = {
                MergeChoices(
                    targetId = it[0]!!, title = it[1],
                    due = if (it[4] == null) null else Due(it[2]?.let(LocalDate::parse), it[3]?.let(LocalTime::parse)),
                    priority = it[5]?.let(Priority::valueOf), projectId = it[6], notes = it[7],
                )
            },
        )
    }
}
