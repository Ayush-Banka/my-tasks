package app.tidytasks.ui.overview

import app.tidytasks.core.model.Priority
import app.tidytasks.core.model.Task
import app.tidytasks.core.rules.DateFilter
import app.tidytasks.core.rules.Filters
import app.tidytasks.core.rules.Group
import app.tidytasks.core.rules.GroupedTasks
import app.tidytasks.core.rules.ProjectFilter
import app.tidytasks.core.rules.StatusFilter
import app.tidytasks.core.rules.applyFilters
import app.tidytasks.core.rules.groupTasks
import app.tidytasks.core.store.AppState
import app.tidytasks.ui.components.count
import kotlinx.coroutines.isActive

/** The tasks that pass the filters. [shown] of [total] is what the screen says in words. */
internal data class OverviewResults(val groups: GroupedTasks, val shown: Int, val total: Int)

/**
 * Status is left at "To do" until someone changes it. Matching completed tasks are then still offered in their folded
 * section, but they are not part of [OverviewResults.shown], so that number always equals the four counts together.
 */
internal fun overviewResults(state: AppState.Ready, filters: Filters): OverviewResults {
    val toDo = state.groups.activeCount
    if (!filters.isActive) return OverviewResults(state.groups, toDo, toDo)
    val everyStatus = if (filters.status == StatusFilter.ACTIVE) filters.copy(status = StatusFilter.ALL) else filters
    val groups = groupTasks(applyFilters(state.tasks.values, everyStatus, state.projects, state.now), state.now)
    return when (filters.status) {
        StatusFilter.ACTIVE -> OverviewResults(groups, groups.activeCount, toDo)
        else -> OverviewResults(groups, groups.activeCount + groups.completed.size, toDo + state.groups.completed.size)
    }
}

/** One line of the list, so a position in the list always matches what is drawn there. */
internal sealed interface OverviewRow {
    val key: String

    data class Header(val group: Group, val count: Int) : OverviewRow { override val key get() = "group ${group.name}" }
    data class Nothing(val group: Group) : OverviewRow { override val key get() = "nothing ${group.name}" }
    data class Item(val task: Task) : OverviewRow { override val key get() = task.id }
    data class Completed(val count: Int, val open: Boolean) : OverviewRow { override val key get() = "completed" }
}

/** With [only], just that group. Completed tasks are in no group, so they are listed only among all tasks. */
internal fun overviewRows(groups: GroupedTasks, completedOpen: Boolean, only: Group? = null): List<OverviewRow> = buildList {
    for (group in Group.entries) {
        if (only != null && group != only) continue
        val tasks = groups[group]
        // One line runs through all of them, and the counts above already say how many are in each group. An empty group is only
        // worth a line of its own when it was asked for.
        if (only == null && tasks.isEmpty()) continue
        if (only == null) add(OverviewRow.Header(group, tasks.size))
        if (tasks.isEmpty()) add(OverviewRow.Nothing(group)) else addTasks(tasks)
    }
    if (groups.completed.isNotEmpty() && only == null) {
        add(OverviewRow.Completed(groups.completed.size, completedOpen))
        if (completedOpen) addTasks(groups.completed)
    }
}

private fun MutableList<OverviewRow>.addTasks(tasks: List<Task>) {
    tasks.forEach { add(OverviewRow.Item(it)) }
}

/** The search is not counted here, because it is always visible in its own field. */
internal val Filters.sheetCount: Int get() = listOf(project != null, priority != null, date != null, status != StatusFilter.ACTIVE).count { it }

internal fun encode(filters: Filters): List<String> = listOf(
    filters.query,
    when (val p = filters.project) { null -> ""; ProjectFilter.None -> "none"; is ProjectFilter.Is -> "is ${p.id}" },
    filters.priority?.name.orEmpty(), filters.date?.name.orEmpty(), filters.status.name,
)

internal fun decodeFilters(saved: List<String>): Filters = Filters(
    query = saved[0],
    project = when (saved[1]) { "" -> null; "none" -> ProjectFilter.None; else -> ProjectFilter.Is(saved[1].removePrefix("is ")) },
    priority = saved[2].ifEmpty { null }?.let(Priority::valueOf),
    date = saved[3].ifEmpty { null }?.let(DateFilter::valueOf),
    status = StatusFilter.valueOf(saved[4]),
)
