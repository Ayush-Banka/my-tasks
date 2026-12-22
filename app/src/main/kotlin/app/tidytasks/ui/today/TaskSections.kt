package app.tidytasks.ui.today

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import app.tidytasks.core.model.Task
import app.tidytasks.core.store.AppState
import app.tidytasks.core.store.TaskStore
import app.tidytasks.ui.LocalBottomRoom
import app.tidytasks.ui.Navigator
import app.tidytasks.ui.components.Bead
import app.tidytasks.ui.components.TaskRow
import app.tidytasks.ui.components.TidyIcons
import app.tidytasks.ui.components.dayLine
import app.tidytasks.ui.components.lineAt
import app.tidytasks.ui.theme.Size
import app.tidytasks.ui.theme.Space
import app.tidytasks.ui.theme.TouchTarget
import app.tidytasks.ui.theme.largeText
import app.tidytasks.ui.theme.skin

/** Leaves room to scroll the last task clear of the tabs and of a notice. */
@Composable
internal fun listPadding() = PaddingValues(start = Space.l, end = Space.l, bottom = LocalBottomRoom.current)

@Composable
internal fun SectionHeader(label: String, count: Int, modifier: Modifier = Modifier) {
    Row(
        modifier.fillMaxWidth().padding(top = Space.l, bottom = Space.xs).semantics(mergeDescendants = true) { heading() },
        horizontalArrangement = Arrangement.spacedBy(Space.s),
    ) {
        Text(label, style = MaterialTheme.typography.titleSmall)
        Text("$count", style = MaterialTheme.typography.titleSmall, color = skin.soft)
    }
}

/** Finished work, which takes one place on the line and stays folded away until it is asked for. */
@Composable
internal fun FoldedDone(words: String, open: Boolean, onToggle: () -> Unit, modifier: Modifier = Modifier) {
    val at = lineAt()
    Row(
        modifier.fillMaxWidth().dayLine(skin, at).clickable(onClickLabel = if (open) "Hide" else "Show", role = Role.Button, onClick = onToggle)
            .heightIn(min = TouchTarget).semantics(mergeDescendants = true) { heading(); stateDescription = if (open) "Shown" else "Hidden" },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (!largeText()) Text("Done", Modifier.width(at - Size.bead / 2), style = MaterialTheme.typography.labelMedium, color = skin.soft)
        else Spacer(Modifier.width(at - Size.bead / 2))
        Bead(on = true)
        Text(words, Modifier.weight(1f).padding(start = (TouchTarget - Size.bead) / 2 + Space.xs), style = MaterialTheme.typography.titleMedium, color = skin.soft)
        Icon(TidyIcons.Down, contentDescription = null, Modifier.size(Size.icon).rotate(if (open) 180f else 0f), tint = skin.soft)
    }
}

/** One task on the line. */
@Composable
internal fun SectionTask(task: Task, state: AppState.Ready, store: TaskStore, nav: Navigator, modifier: Modifier = Modifier, showProject: Boolean = true) {
    TaskRow(
        task, task.projectId?.takeIf { showProject }?.let { state.projects[it]?.name }, state.now, state.settings.density,
        onToggle = { if (task.isCompleted) store.reopen(task.id) else store.complete(task.id) }, onOpen = { nav.edit(task.id) }, modifier,
    )
}

/** What an empty section says in place of its tasks. */
@Composable
internal fun SectionNote(text: String, modifier: Modifier = Modifier) {
    Text(text, modifier.fillMaxWidth().padding(vertical = Space.s), style = MaterialTheme.typography.bodyLarge, color = skin.soft)
}
