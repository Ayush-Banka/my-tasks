package app.tidytasks.ui.duplicates

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import app.tidytasks.core.duplicates.DuplicateItem
import app.tidytasks.core.duplicates.MatchLevel
import app.tidytasks.core.store.AppState
import app.tidytasks.core.store.TaskStore
import app.tidytasks.ui.Navigator
import app.tidytasks.ui.Screen
import app.tidytasks.ui.components.EmptyState
import app.tidytasks.ui.components.Intro
import app.tidytasks.ui.components.Page
import app.tidytasks.ui.components.Panel
import app.tidytasks.ui.components.SectionTitle
import app.tidytasks.ui.components.TaskMeta
import app.tidytasks.ui.components.count
import app.tidytasks.ui.theme.Size
import app.tidytasks.ui.theme.Space
import app.tidytasks.ui.theme.largeText
import app.tidytasks.ui.theme.skin

private const val EXPLANATION = "Titles and details are compared on this phone. Nothing changes until you choose."

/** More tasks than this in one item would push the next item far away; the rest are on the compare screen. */
private const val SHOWN_TASKS = 3

@Composable
fun DuplicatesScreen(state: AppState.Ready, store: TaskStore, nav: Navigator) {
    Page("Duplicates", nav::back) {
        val items = state.duplicates
        when {
            items == null -> EmptyState("Checking your tasks", "This only takes a moment.")
            items.isEmpty() -> EmptyState(
                "No duplicates to review",
                "When two tasks look alike, they appear here so you can merge them or keep both. $EXPLANATION",
            )
            else -> LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(bottom = Size.noticeRoom)) {
                item(key = "about") { Intro(EXPLANATION) }
                section("Same task", items.filter { it.level == MatchLevel.SAME }, state, nav)
                section("Possible duplicates", items.filter { it.level == MatchLevel.POSSIBLE }, state, nav)
            }
        }
    }
}

private fun LazyListScope.section(title: String, items: List<DuplicateItem>, state: AppState.Ready, nav: Navigator) {
    if (items.isEmpty()) return
    item(key = title) { SectionTitle(title) }
    items(items, key = { it.id }) { item ->
        Panel(Modifier.animateItem().padding(bottom = Space.m)) { DuplicateRow(item, state) { nav.open(Screen.Compare(item.tasks.map { it.id })) } }
    }
}

@Composable
private fun DuplicateRow(item: DuplicateItem, state: AppState.Ready, onCompare: () -> Unit) {
    val muted = skin.soft
    Column(
        Modifier.fillMaxWidth().clickable(onClickLabel = "Compare", role = Role.Button, onClick = onCompare).padding(Space.l),
        verticalArrangement = Arrangement.spacedBy(Space.m),
    ) {
        item.tasks.take(SHOWN_TASKS).forEach { task ->
            Column(verticalArrangement = Arrangement.spacedBy(Space.xs)) {
                Text(task.title, style = MaterialTheme.typography.titleMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
                TaskMeta(task, state.projects[task.projectId]?.name, state.now, withDate = true)
            }
        }
        val more = item.tasks.size - SHOWN_TASKS
        if (more > 0) Text("And ${count(more, "more task")}", style = MaterialTheme.typography.bodySmall, color = muted)
        val reasons = @Composable { modifier: Modifier ->
            Column(modifier, verticalArrangement = Arrangement.spacedBy(Space.xs)) {
                item.reasons.forEach { Text(it, style = MaterialTheme.typography.bodySmall, color = muted) }
            }
        }
        if (largeText()) {
            reasons(Modifier)
            CompareLabel(Modifier.align(Alignment.End))
        } else {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Space.m), verticalAlignment = Alignment.Bottom) {
                reasons(Modifier.weight(1f))
                CompareLabel()
            }
        }
    }
}

/** The whole row is the button; this says so. */
@Composable
private fun CompareLabel(modifier: Modifier = Modifier) {
    Text("Compare", modifier, style = MaterialTheme.typography.labelLarge, color = skin.blue)
}
