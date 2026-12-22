package app.tidytasks.core.rules

import app.tidytasks.core.model.Project
import app.tidytasks.core.model.Task

/** Everything a search found. Each task is in one list only. */
data class SearchResults(val projects: List<Project>, val toDo: List<Task>, val done: List<Task>, val deleted: List<Task>) {
    val count: Int get() = projects.size + toDo.size + done.size + deleted.size
}

/**
 * Looks through the whole app: every project, and every task whether it is still to do, done or recently deleted. Every word
 * must appear in the title, the notes or the project name. Titles that begin with what was typed come first.
 */
fun searchAll(query: String, tasks: Collection<Task>, projects: Map<String, Project>, now: Moment): SearchResults {
    val typed = normalise(query)
    if (typed.isEmpty()) return SearchResults(emptyList(), emptyList(), emptyList(), emptyList())
    val words = typed.split(' ')
    val found = tasks.filter { task ->
        val text = normalise("${task.title} ${task.notes} ${projects[task.projectId]?.name.orEmpty()}")
        words.all { it in text }
    }
    // The sorts are stable, so within each half the usual order stays.
    val best = compareByDescending<Task> { normalise(it.title).startsWith(typed) }
    val grouped = groupTasks(found, now)
    return SearchResults(
        projects = projects.values.filter { project -> normalise(project.name).let { name -> words.all { it in name } } }
            .sortedWith(compareBy({ normalise(it.name) }, { it.id })),
        toDo = Group.entries.flatMap { grouped[it] }.sortedWith(best),
        done = grouped.completed.sortedWith(best),
        deleted = found.filter { it.isDeleted }.sortedByDescending { it.deletedAt }.sortedWith(best),
    )
}
