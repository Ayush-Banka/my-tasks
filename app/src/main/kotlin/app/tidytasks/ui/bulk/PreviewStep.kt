package app.tidytasks.ui.bulk

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import app.tidytasks.core.bulk.BulkLine
import app.tidytasks.core.bulk.BulkPreview
import app.tidytasks.core.model.Priority
import app.tidytasks.core.store.AppState
import app.tidytasks.core.store.TaskStore
import app.tidytasks.ui.components.ActionPage
import app.tidytasks.ui.components.Bead
import app.tidytasks.ui.components.MainButton
import app.tidytasks.ui.components.ProblemText
import app.tidytasks.ui.components.Saving
import app.tidytasks.ui.components.TextEdge
import app.tidytasks.ui.components.count
import app.tidytasks.ui.components.formatDate
import app.tidytasks.ui.components.inSentence
import app.tidytasks.ui.components.inWords
import app.tidytasks.ui.theme.Radius
import app.tidytasks.ui.theme.Space
import app.tidytasks.ui.theme.TouchTarget
import app.tidytasks.ui.theme.skin

@Composable
fun PreviewStep(
    preview: BulkPreview, form: BulkForm, state: AppState.Ready, store: TaskStore, saving: Saving,
    onBack: () -> Unit, onToggle: (String) -> Unit, onAdd: () -> Unit,
) {
    val selected = preview.selectedCount
    ActionPage(
        "Check the list", onBack, store, saving.problem,
        actions = {
            MainButton(onAdd, Modifier.fillMaxWidth(), enabled = selected > 0 && !saving.running) {
                Text(if (selected == 0) "Add tasks" else "Add ${count(selected, "task")}")
            }
        },
    ) { tail ->
        LazyColumn(contentPadding = PaddingValues(bottom = Space.l)) {
            item(key = "summary") { Summary(preview, form, state) }
            items(preview.lines, key = { it.id }) { line -> LineRow(line, enabled = line.error == null && !saving.running) { onToggle(line.id) } }
            item(key = "tail") { tail() }
        }
    }
}

@Composable
private fun Summary(preview: BulkPreview, form: BulkForm, state: AppState.Ready) {
    val muted = skin.soft
    val reasons = remember(preview) { leftOut(preview) }
    Column(Modifier.fillMaxWidth().padding(top = Space.s, bottom = Space.m)) {
        Column(Modifier.padding(horizontal = TextEdge), verticalArrangement = Arrangement.spacedBy(Space.xs)) {
            Text("${preview.selectedCount} to add", Modifier.semantics { heading() }, style = MaterialTheme.typography.titleMedium)
            detailsForAll(form, state)?.let { Text(it, style = MaterialTheme.typography.bodyMedium, color = muted) }
            reasons.forEach { Text(it, style = MaterialTheme.typography.bodyMedium, color = muted) }
        }
        ignoredNote(preview)?.let { note ->
            Text(
                note,
                Modifier.fillMaxWidth().padding(start = Space.l, end = Space.l, top = Space.m).background(skin.well, RoundedCornerShape(Radius.field))
                    .padding(horizontal = Space.l, vertical = Space.m),
                style = MaterialTheme.typography.bodyMedium,
            )
        }
    }
}

/** The options from the first step in one sentence, or null if there are none. */
private fun detailsForAll(form: BulkForm, state: AppState.Ready): String? {
    val project = form.newProjectName?.trim() ?: state.projects[form.projectId]?.name
    val details = listOfNotNull(
        form.date?.let { "due ${inSentence(formatDate(it, state.now.date))}" },
        if (form.priority == Priority.NONE) null else "${form.priority.label.lowercase()} priority",
        project?.let { "in “$it”" },
    )
    return if (details.isEmpty()) null else "Each task: ${inWords(details)}"
}

@Composable
private fun LineRow(line: BulkLine, enabled: Boolean, onToggle: () -> Unit) {
    val muted = skin.soft
    Row(
        Modifier.fillMaxWidth().toggleable(line.selected, enabled = enabled, role = Role.Checkbox, onValueChange = { onToggle() })
            .heightIn(min = TouchTarget).padding(horizontal = Space.l, vertical = Space.m),
        horizontalArrangement = Arrangement.spacedBy(Space.m), verticalAlignment = Alignment.Top,
    ) {
        Bead(line.selected, Modifier.alpha(if (line.error == null) 1f else 0.45f))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(Space.xs)) {
            Text(line.fields.title, style = MaterialTheme.typography.bodyLarge, maxLines = 3, overflow = TextOverflow.Ellipsis)
            if (line.error != null) ProblemText("Cannot be added. ${line.error}")
            whyAsk(line).forEach { Text(it, style = MaterialTheme.typography.bodySmall, color = muted) }
        }
        Text("${line.number}", style = MaterialTheme.typography.bodySmall, color = muted)
    }
}

private fun whyAsk(line: BulkLine): List<String> {
    val match = line.match
    return buildList {
        if (match != null && line.isOnList) add("Already on your list: ${match.task.title}")
        if (line.sameAsLine != null) add("Same as line ${line.sameAsLine}")
        if (match != null && !line.isOnList) {
            add("Possible duplicate: ${match.task.title}")
            addAll(match.reasons)
        }
    }
}
