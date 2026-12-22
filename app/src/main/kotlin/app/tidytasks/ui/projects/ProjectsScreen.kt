package app.tidytasks.ui.projects

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridItemSpanScope
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import app.tidytasks.core.model.Task
import app.tidytasks.core.rules.normalise
import app.tidytasks.core.store.AppState
import app.tidytasks.core.store.TaskStore
import app.tidytasks.ui.LocalBottomRoom
import app.tidytasks.ui.Navigator
import app.tidytasks.ui.Screen
import app.tidytasks.ui.components.AddRow
import app.tidytasks.ui.components.EmptyState
import app.tidytasks.ui.components.NavRow
import app.tidytasks.ui.components.ScreenHeader
import app.tidytasks.ui.components.TidyIcons
import app.tidytasks.ui.components.count
import app.tidytasks.ui.settings.NameDialog
import app.tidytasks.ui.theme.Radius
import app.tidytasks.ui.theme.Size
import app.tidytasks.ui.theme.Space
import app.tidytasks.ui.theme.largeText
import app.tidytasks.ui.theme.pane
import app.tidytasks.ui.theme.skin
import app.tidytasks.ui.today.MainActions
import app.tidytasks.ui.updates.UpdateBanner
import kotlinx.coroutines.isActive

/** How far a project has got. */
internal data class Progress(val toDo: Int, val done: Int) {
    val all: Int get() = toDo + done
    val share: Float get() = if (all == 0) 0f else done.toFloat() / all
}

internal fun progressByProject(tasks: Collection<Task>): Map<String?, Progress> =
    tasks.filter { !it.isDeleted }.groupBy { it.projectId }.mapValues { (_, own) -> Progress(own.count { it.isActive }, own.count { it.isCompleted }) }

/** Every project as a tile that fills up as its tasks are done. */
@Composable
fun ProjectsScreen(state: AppState.Ready, store: TaskStore, nav: Navigator) {
    var adding by rememberSaveable { mutableStateOf(false) }
    val projects = remember(state.projects) { state.projects.values.sortedWith(compareBy({ normalise(it.name) }, { it.id })) }
    val progress = remember(state.tasks) { progressByProject(state.tasks.values) }
    val without = progress[null]?.toDo ?: 0
    val columns = if (largeText()) 1 else 2

    LazyVerticalGrid(
        GridCells.Fixed(columns), Modifier.fillMaxSize(), contentPadding = PaddingValues(start = Space.l, end = Space.l, bottom = LocalBottomRoom.current),
        horizontalArrangement = Arrangement.spacedBy(Space.m), verticalArrangement = Arrangement.spacedBy(Space.m),
    ) {
        val wide: (LazyGridItemSpanScope.() -> GridItemSpan) = { GridItemSpan(maxLineSpan) }
        item(key = "header", span = wide) { Column { ScreenHeader("Projects", edge = false) { MainActions(nav) }; UpdateBanner() } }
        if (projects.isEmpty()) item(key = "empty", span = wide) {
            EmptyState("No projects yet", "Use a project to keep related tasks together, such as Home or Work.")
        }
        items(projects, key = { it.id }) { project ->
            Tile(project.name, progress[project.id] ?: Progress(0, 0)) { nav.open(Screen.OneProject(project.id)) }
        }
        if (without > 0) item(key = "without", span = wide) {
            Bar { NavRow(TidyIcons.Folder, "Tasks without a project", "$without") { nav.open(Screen.OneProject(null)) } }
        }
        item(key = "new", span = wide) { Bar { AddRow("New project") { adding = true } } }
    }

    if (adding) NameDialog("New project", "", "Add project", store::addProject) { adding = false }
}

@Composable
private fun Bar(content: @Composable () -> Unit) {
    val shape = MaterialTheme.shapes.large
    Box(Modifier.fillMaxWidth().pane(skin, shape).clip(shape)) { content() }
}

@Composable
private fun Tile(name: String, progress: Progress, onOpen: () -> Unit) {
    val skin = skin
    val shape = RoundedCornerShape(Radius.tile)
    val filled by animateFloatAsState(progress.share)
    Column(
        Modifier.fillMaxWidth().pane(skin, shape).clip(shape).drawBehind {
            if (progress.done == 0) return@drawBehind
            val height = Size.tileFill.toPx() * filled + if (progress.toDo == 0) size.height - Size.tileFill.toPx() else 0f
            val top = Offset(0f, size.height - height)
            val strong = if (skin.dark) 0.42f else 0.30f
            val weak = if (skin.dark) 0.20f else 0.14f
            drawRect(Brush.verticalGradient(listOf(skin.blue.copy(alpha = strong), skin.blue.copy(alpha = weak)), top.y, size.height), top)
            drawRect(skin.blue.copy(alpha = 0.75f), top, androidx.compose.ui.geometry.Size(size.width, Size.lineWidth.toPx()))
        }.clickable(role = Role.Button, onClick = onOpen).heightIn(min = Size.tile).padding(Space.l),
        verticalArrangement = Arrangement.spacedBy(Space.xs),
    ) {
        Text(name, style = MaterialTheme.typography.titleMedium.merge(MaterialTheme.typography.labelLarge), maxLines = 3, overflow = TextOverflow.Ellipsis)
        Text(
            if (progress.all == 0) "No tasks yet" else "${progress.toDo} to do, ${progress.done} done",
            style = MaterialTheme.typography.bodyMedium, color = skin.soft,
        )
    }
}
