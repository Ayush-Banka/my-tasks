package app.tidytasks.ui.overview

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import app.tidytasks.core.rules.Filters
import app.tidytasks.core.rules.Group
import app.tidytasks.core.rules.ProjectFilter
import app.tidytasks.core.rules.StatusFilter
import app.tidytasks.core.store.AppState
import app.tidytasks.core.store.TaskStore
import app.tidytasks.ui.Navigator
import app.tidytasks.ui.Screen
import app.tidytasks.ui.components.EmptyState
import app.tidytasks.ui.components.ScreenHeader
import app.tidytasks.ui.components.TidyIcons
import app.tidytasks.ui.components.count
import app.tidytasks.ui.theme.Size
import app.tidytasks.ui.theme.Space
import app.tidytasks.ui.theme.TouchTarget
import app.tidytasks.ui.theme.largeText
import app.tidytasks.ui.theme.pane
import app.tidytasks.ui.theme.skin
import app.tidytasks.ui.today.FirstTask
import app.tidytasks.ui.today.FoldedDone
import app.tidytasks.ui.today.MainActions
import app.tidytasks.ui.today.SectionHeader
import app.tidytasks.ui.today.SectionNote
import app.tidytasks.ui.today.SectionTask
import app.tidytasks.ui.today.listPadding
import app.tidytasks.ui.updates.UpdateBanner
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Above this many tasks, filtering while typing is worth moving off the main thread. */
private const val LARGE_LIST = 1_000

/** Where the counts are in the list: after the top of the screen. */
private const val COUNTS_AT = 1

private val FiltersSaver = listSaver<Filters, String>(save = { encode(it) }, restore = { decodeFilters(it) })

/** Every task in one list, or one group of them, with the size of each group above it. */
@Composable
fun OverviewScreen(state: AppState.Ready, store: TaskStore, nav: Navigator) {
    var saved by rememberSaveable(stateSaver = FiltersSaver) { mutableStateOf(Filters()) }
    // A project can be deleted while it is being filtered on.
    val project = saved.project
    val filters = if (project is ProjectFilter.Is && project.id !in state.projects) saved.copy(project = null) else saved
    // The group being looked at, or null for all of them.
    var chosen by rememberSaveable { mutableStateOf<Group?>(null) }
    var completedOpen by rememberSaveable { mutableStateOf(false) }
    var choosing by rememberSaveable { mutableStateOf(false) }
    val change = { new: Filters ->
        if (new.status != filters.status) completedOpen = new.status != StatusFilter.ACTIVE
        // A new date or status could leave nothing in the chosen group, and clearing the filters clears that choice too.
        if (new.date != filters.date || new.status != filters.status || !new.isActive) chosen = null
        saved = new
    }

    if (state.groups.activeCount == 0 && state.groups.completed.isEmpty()) {
        Column {
            ScreenHeader("Overview") { MainActions(nav, search = false) }
            UpdateBanner(Modifier.padding(horizontal = Space.l))
            Box(Modifier.padding(horizontal = Space.l)) { FirstTask(nav, null) }
        }
        return
    }

    val results = rememberResults(state, filters)
    // Four zeros say nothing that the message below them does not, and then there is no group to choose either.
    val countsShown = !filters.isActive || results.groups.activeCount > 0
    val group = chosen.takeIf { countsShown }
    val rows = remember(results, group, completedOpen) { overviewRows(results.groups, completedOpen, group) }
    val list = rememberLazyListState()
    val scope = rememberCoroutineScope()
    val show = { new: Group? ->
        chosen = new
        // From far down a long list, start again at the first task.
        if (list.firstVisibleItemIndex >= COUNTS_AT) scope.launch { list.scrollToItem(COUNTS_AT) }
    }

    LazyColumn(Modifier.fillMaxSize(), state = list, contentPadding = listPadding()) {
        item(key = "top") {
            Column {
                ScreenHeader("Overview", edge = false) { MainActions(nav, search = false) }
                UpdateBanner()
                val listed = if (group == null) results else results.copy(shown = results.groups[group].size)
                FilterBar(filters, state, listed, onChange = change, onChoose = { choosing = true })
            }
        }
        if (countsShown) item(key = "counts") { GroupCounts(results.groups, group) { show(it) } }
        val alike = state.duplicates.orEmpty().size
        if (alike > 0 && !filters.isActive) item(key = "duplicates") { DuplicatesBanner(alike, Modifier.animateItem()) { nav.open(Screen.Duplicates) } }
        if (results.shown == 0 && filters.isActive) {
            item(key = "no results") { NoResults(results.groups.completed.size, filters) { change(Filters()) } }
        }
        items(rows, key = { it.key }, contentType = { it::class }) { row ->
            val moving = Modifier.animateItem()
            when (row) {
                is OverviewRow.Header -> SectionHeader(row.group.label, row.count, moving)
                is OverviewRow.Nothing -> SectionNote(if (filters.isActive) "Nothing here matches the filters." else nothingIn(row.group), moving)
                is OverviewRow.Item -> SectionTask(row.task, state, store, nav, moving)
                is OverviewRow.Completed -> FoldedDone("${row.count} completed", row.open, { completedOpen = !completedOpen }, moving)
            }
        }
    }
    if (choosing) FilterSheet(filters, state, results.shown, change) { choosing = false }
}

/** Says that some tasks look alike. Nothing happens to them until the person has compared them. */
@Composable
private fun DuplicatesBanner(count: Int, modifier: Modifier, onReview: () -> Unit) {
    val shape = MaterialTheme.shapes.large
    val whole = modifier.fillMaxWidth().padding(vertical = Space.xs).pane(skin, shape).clip(shape).clickable(role = Role.Button, onClick = onReview)
        .heightIn(min = TouchTarget).padding(horizontal = Space.l, vertical = Space.s)
    val review = @Composable { Text("Review", style = MaterialTheme.typography.titleSmall, color = skin.blue) }
    if (largeText()) {
        Column(whole) { Text(count(count, "possible duplicate"), style = MaterialTheme.typography.titleSmall); review() }
        return
    }
    Row(whole, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.m)) {
        Icon(TidyIcons.Duplicates, contentDescription = null, Modifier.size(Size.icon), tint = skin.blue)
        Text(count(count, "possible duplicate"), Modifier.weight(1f), style = MaterialTheme.typography.titleSmall)
        review()
    }
}

@Composable
private fun NoResults(completed: Int, filters: Filters, onClear: () -> Unit) {
    val body = when {
        completed > 0 && filters.status == StatusFilter.ACTIVE -> "Only completed tasks match. They are listed below."
        filters.query.isNotBlank() -> "Try another word, or clear the filters to see every task."
        else -> "Clear the filters to see every task."
    }
    EmptyState(if (completed > 0) "Nothing to do matches" else "No tasks match", body, actionLabel = "Clear all", onAction = onClear)
}

private fun nothingIn(group: Group): String = when (group) {
    Group.OVERDUE -> "Nothing is overdue."
    Group.TODAY -> "Nothing is due today."
    Group.UPCOMING -> "Nothing is coming up."
    Group.NO_DATE -> "Every task has a date."
}

/** The previous results stay on screen until the new ones are ready, so a long list never flashes empty. */
@Composable
private fun rememberResults(state: AppState.Ready, filters: Filters): OverviewResults {
    if (!filters.isActive || state.tasks.size <= LARGE_LIST) {
        return remember(state.tasks, state.projects, state.now, filters) { overviewResults(state, filters) }
    }
    var results by remember { mutableStateOf(overviewResults(state, filters)) }
    LaunchedEffect(state.tasks, state.projects, state.now, filters) {
        results = withContext(Dispatchers.Default) { overviewResults(state, filters) }
    }
    return results
}
