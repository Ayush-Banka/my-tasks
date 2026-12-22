package app.tidytasks.ui.settings

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import app.tidytasks.core.model.Task
import app.tidytasks.core.rules.Moment
import app.tidytasks.core.store.AppState
import app.tidytasks.core.store.TaskStore
import app.tidytasks.ui.Navigator
import app.tidytasks.ui.components.EmptyState
import app.tidytasks.ui.components.LocalTapGate
import app.tidytasks.ui.components.Page
import app.tidytasks.ui.components.RowWithButtons
import app.tidytasks.ui.components.SecondaryButton
import app.tidytasks.ui.components.Tag
import app.tidytasks.ui.components.TextAction
import app.tidytasks.ui.components.count
import app.tidytasks.ui.components.formatInstant
import app.tidytasks.ui.components.inSentence
import app.tidytasks.ui.theme.Size
import app.tidytasks.ui.theme.Space
import app.tidytasks.ui.theme.pane
import app.tidytasks.ui.theme.skin

@Composable
fun RecentlyDeletedScreen(state: AppState.Ready, store: TaskStore, nav: Navigator) {
    var confirming by rememberSaveable { mutableStateOf(false) }
    val gate = LocalTapGate.current
    val deleted = state.deleted

    Page("Recently deleted", nav::back) {
        if (deleted.isEmpty()) {
            EmptyState("Nothing here", "Tasks you delete or merge into another wait here, so you can bring them back.")
        } else {
            LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(start = Space.l, end = Space.l, bottom = Size.noticeRoom)) {
                item(key = "about") {
                    Text(
                        "Tasks stay here until you delete them for good.", Modifier.padding(top = Space.s, bottom = Space.m),
                        style = MaterialTheme.typography.bodyLarge, color = skin.soft,
                    )
                }
                items(deleted, key = { it.id }) { task ->
                    val shape = MaterialTheme.shapes.large
                    Box(Modifier.animateItem().padding(bottom = Space.s).pane(skin, shape).clip(shape)) {
                        // The next row moves up under the finger, so a quick second tap must not restore that one too.
                        DeletedRow(task, state.now) { if (gate.allow()) store.restore(task.id) }
                    }
                }
                item(key = "erase") {
                    SecondaryButton({ confirming = true }, Modifier.fillMaxWidth().padding(top = Space.m), danger = true) { Text("Delete all permanently") }
                }
            }
        }
    }

    if (confirming && deleted.isNotEmpty()) {
        ConfirmAndSave(
            "Delete ${count(deleted.size, "task")} permanently?",
            "${if (deleted.size == 1) "It" else "They"} will be erased from this phone. This cannot be undone.",
            "Delete all", store::eraseDeleted,
        ) { confirming = false }
    }
}

@Composable
private fun DeletedRow(task: Task, now: Moment, onRestore: () -> Unit) {
    val muted = skin.soft
    RowWithButtons(
        buttons = {
            TextAction(onRestore, Modifier.semantics { contentDescription = "Restore ${task.title}" }) { Text("Restore") }
        },
    ) {
        Text(task.title, style = MaterialTheme.typography.titleMedium, maxLines = 3, overflow = TextOverflow.Ellipsis)
        task.deletedAt?.let { Text("Deleted ${inSentence(formatInstant(it, now))}", style = MaterialTheme.typography.bodyMedium, color = muted) }
        if (task.mergeId != null) {
            Tag("Merged")
            Text("Restoring it undoes the merge.", style = MaterialTheme.typography.bodyMedium, color = muted)
        }
    }
}
