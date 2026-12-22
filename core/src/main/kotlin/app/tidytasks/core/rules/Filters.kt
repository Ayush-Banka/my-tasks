package app.tidytasks.core.rules

import app.tidytasks.core.model.Priority
import app.tidytasks.core.model.Project
import app.tidytasks.core.model.Task

enum class DateFilter(val label: String) {
    OVERDUE("Overdue"), TODAY("Due today"), NEXT_7_DAYS("Next 7 days"), UPCOMING("After today"), NO_DATE("No date")
}

enum class StatusFilter(val label: String) { ACTIVE("To do"), COMPLETED("Completed"), ALL("To do and completed") }

sealed interface ProjectFilter {
    data object None : ProjectFilter
    data class Is(val id: String) : ProjectFilter
}

data class Filters(
    val query: String = "",
    val project: ProjectFilter? = null,
    val priority: Priority? = null,
    val date: DateFilter? = null,
    val status: StatusFilter = StatusFilter.ACTIVE,
) {
    val isActive: Boolean get() = copy(query = query.trim()) != Filters()
}

private fun matchesDate(task: Task, filter: DateFilter, now: Moment): Boolean {
    val due = task.dueDate
    if (filter == DateFilter.NO_DATE) return due == null
    if (filter == DateFilter.OVERDUE) return isOverdue(task, now)
    if (due == null || isOverdue(task, now)) return false
    return when (filter) {
        DateFilter.TODAY -> due == now.date
        DateFilter.NEXT_7_DAYS -> due >= now.date && due <= now.date.plusDays(6)
        else -> due > now.date
    }
}

/** Every word of the query must appear in the title, the notes or the project name. */
fun applyFilters(tasks: Collection<Task>, filters: Filters, projects: Map<String, Project>, now: Moment): List<Task> {
    val words = normalise(filters.query).split(' ').filter { it.isNotEmpty() }
    return tasks.filter { task ->
        when (filters.status) {
            StatusFilter.ACTIVE -> task.isActive
            StatusFilter.COMPLETED -> task.isCompleted
            StatusFilter.ALL -> !task.isDeleted
        } &&
            when (val p = filters.project) {
                null -> true
                ProjectFilter.None -> task.projectId == null
                is ProjectFilter.Is -> task.projectId == p.id
            } &&
            (filters.priority == null || task.priority == filters.priority) &&
            (filters.date == null || matchesDate(task, filters.date, now)) &&
            (words.isEmpty() || run {
                val text = normalise("${task.title} ${task.notes} ${projects[task.projectId]?.name.orEmpty()}")
                words.all { it in text }
            })
    }
}
