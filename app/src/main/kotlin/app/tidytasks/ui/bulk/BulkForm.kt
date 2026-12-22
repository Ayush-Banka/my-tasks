package app.tidytasks.ui.bulk

import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.listSaver
import app.tidytasks.core.bulk.BulkOptions
import app.tidytasks.core.bulk.BulkPreview
import app.tidytasks.core.model.Priority
import app.tidytasks.core.model.Project
import app.tidytasks.core.rules.normalise
import java.time.LocalDate

/** Everything typed or chosen before the preview. [newProjectName] is null unless a new project was asked for. */
data class BulkForm(
    val text: String = "",
    val date: LocalDate? = null,
    val priority: Priority = Priority.NONE,
    val projectId: String? = null,
    val newProjectName: String? = null,
) {
    val options: BulkOptions get() = BulkOptions(date, priority, if (newProjectName != null) NOT_MADE_YET else projectId)

    /** Uses the project that already has the typed name, rather than making a second one. */
    fun withKnownProject(projects: Collection<Project>): BulkForm {
        val typed = newProjectName?.let(::normalise) ?: return this
        val known = projects.find { normalise(it.name) == typed } ?: return this
        return copy(projectId = known.id, newProjectName = null)
    }

    companion object {
        /** No project has this id, so nothing on the list is taken to be in a project that is only made when the tasks are added. */
        private const val NOT_MADE_YET = "not made yet"

        /** Android keeps saved screens in a small shared space. More text than this could not be kept while the app is in the background. */
        const val MAX_TEXT = 100_000

        val Saver: Saver<BulkForm, Any> = listSaver<BulkForm, String?>(
            save = { listOf(it.text, it.date?.toString(), it.priority.name, it.projectId, it.newProjectName) },
            restore = { BulkForm(it[0]!!, it[1]?.let(LocalDate::parse), Priority.valueOf(it[2]!!), it[3], it[4]) },
        )
    }
}

/**
 * What must outlive a rotation: the task id made for each line, so nothing can be added twice, and which lines are
 * ticked. The rest of the preview is worked out again from the same text.
 */
data class LineChoices(val ids: List<String>, val ticked: List<Boolean>) {
    constructor(preview: BulkPreview) : this(preview.lines.map { it.id }, preview.lines.map { it.selected })

    fun applyTo(preview: BulkPreview): BulkPreview = preview.copy(
        lines = preview.lines.mapIndexed { index, line ->
            if (index >= ids.size) line else line.copy(id = ids[index], selected = ticked[index] && line.error == null)
        },
    )

    companion object {
        val Saver: Saver<LineChoices?, Any> = listSaver<LineChoices?, String>(
            save = { choices -> choices?.ids.orEmpty().zip(choices?.ticked.orEmpty()) { id, ticked -> (if (ticked) "+" else "-") + id } },
            restore = { saved -> LineChoices(saved.map { it.drop(1) }, saved.map { it.startsWith("+") }) },
        )
    }
}
