package app.tidytasks.ui.search

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import app.tidytasks.core.model.Task
import app.tidytasks.core.rules.SearchResults
import app.tidytasks.core.rules.searchAll
import app.tidytasks.core.store.AppState
import app.tidytasks.core.store.TaskStore
import app.tidytasks.ui.Navigator
import app.tidytasks.ui.Screen
import app.tidytasks.ui.components.EmptyState
import app.tidytasks.ui.components.NavRow
import app.tidytasks.ui.components.Page
import app.tidytasks.ui.components.SearchBox
import app.tidytasks.ui.components.TextAction
import app.tidytasks.ui.components.TidyIcons
import app.tidytasks.ui.components.count
import app.tidytasks.ui.theme.Space
import app.tidytasks.ui.theme.skin
import app.tidytasks.ui.today.SectionHeader
import app.tidytasks.ui.today.SectionTask
import app.tidytasks.ui.today.listPadding
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Above this many tasks, looking while someone types is worth moving off the main thread. */
private const val LARGE_LIST = 1_000

/** Looks through everything at once: tasks to do, done and recently deleted, their notes, and projects. */
@Composable
fun SearchScreen(state: AppState.Ready, store: TaskStore, nav: Navigator) {
    var query by rememberSaveable { mutableStateOf("") }
    val focus = remember { FocusRequester() }
    val keyboard = LocalFocusManager.current
    LaunchedEffect(Unit) { if (query.isEmpty()) focus.requestFocus() }
    val results = rememberResults(query, state)

    Page("Search", nav::back) {
        SearchBox(
            query, { query = it }, "Search everything", "Tasks, notes and projects",
            Modifier.fillMaxWidth().padding(horizontal = Space.l).focusRequester(focus), onSearch = { keyboard.clearFocus() },
        )
        when {
            query.isBlank() -> EmptyState("Find anything", "Search looks through your tasks, their notes and your projects, including what is done or recently deleted.")
            results.count == 0 -> EmptyState("Nothing found", "Try fewer letters, or another word from the task.")
            else -> LazyColumn(Modifier.weight(1f), contentPadding = listPadding()) {
                item(key = "count") {
                    Text(
                        count(results.count, "result"), Modifier.padding(top = Space.m).semantics { liveRegion = LiveRegionMode.Polite },
                        style = MaterialTheme.typography.titleSmall, color = skin.soft,
                    )
                }
                if (results.projects.isNotEmpty()) item(key = "projects") { SectionHeader("Projects", results.projects.size) }
                items(results.projects, key = { "project ${it.id}" }) { project ->
                    NavRow(TidyIcons.Folder, project.name, null) { nav.open(Screen.OneProject(project.id)) }
                }
                tasks("To do", results.toDo, state, store, nav)
                tasks("Done", results.done, state, store, nav)
                if (results.deleted.isNotEmpty()) item(key = "deleted") { SectionHeader("Recently deleted", results.deleted.size) }
                items(results.deleted, key = { it.id }) { task -> DeletedTask(task) { store.restore(task.id) } }
            }
        }
    }
}

private fun LazyListScope.tasks(label: String, tasks: List<Task>, state: AppState.Ready, store: TaskStore, nav: Navigator) {
    if (tasks.isEmpty()) return
    item(key = label) { SectionHeader(label, tasks.size) }
    items(tasks, key = { it.id }) { SectionTask(it, state, store, nav, Modifier.animateItem()) }
}

@Composable
private fun DeletedTask(task: Task, onRestore: () -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.s)) {
        Text(task.title, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium, color = skin.soft, maxLines = 3, overflow = TextOverflow.Ellipsis)
        TextAction(onRestore, Modifier.semantics { contentDescription = "Restore ${task.title}" }) { Text("Restore") }
    }
}

/** The last results stay until the new ones are ready, so a long list never flashes empty. */
@Composable
private fun rememberResults(query: String, state: AppState.Ready): SearchResults {
    if (state.tasks.size <= LARGE_LIST) {
        return remember(query, state.tasks, state.projects, state.now) { searchAll(query, state.tasks.values, state.projects, state.now) }
    }
    var results by remember { mutableStateOf(searchAll(query, state.tasks.values, state.projects, state.now)) }
    LaunchedEffect(query, state.tasks, state.projects, state.now) {
        results = withContext(Dispatchers.Default) { searchAll(query, state.tasks.values, state.projects, state.now) }
    }
    return results
}
