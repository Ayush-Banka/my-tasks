package app.tidytasks.ui.projects

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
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
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.semantics
import app.tidytasks.core.rules.Group
import app.tidytasks.core.rules.groupTasks
import app.tidytasks.core.rules.newTask
import app.tidytasks.core.store.AppState
import app.tidytasks.core.store.TaskStore
import app.tidytasks.ui.Navigator
import app.tidytasks.ui.components.ActionRow
import app.tidytasks.ui.components.EmptyState
import app.tidytasks.ui.components.RoundButton
import app.tidytasks.ui.components.ScreenHeader
import app.tidytasks.ui.components.Sheet
import app.tidytasks.ui.components.TidyIcons
import app.tidytasks.ui.settings.ConfirmAndSave
import app.tidytasks.ui.settings.NameDialog
import app.tidytasks.ui.theme.Pill
import app.tidytasks.ui.theme.Size
import app.tidytasks.ui.theme.Space
import app.tidytasks.ui.theme.lit
import app.tidytasks.ui.theme.pane
import app.tidytasks.ui.theme.skin
import app.tidytasks.ui.today.SectionTask
import app.tidytasks.ui.today.listPadding

/** The tasks of one project on the line: what is still to do, then what is done. With no [id], the tasks that are in none. */
@Composable
fun OneProjectScreen(id: String?, state: AppState.Ready, store: TaskStore, nav: Navigator) {
    val project = state.projects[id]
    if (id != null && project == null) {
        // It was deleted, from here or by undoing the change that made it.
        LaunchedEffect(Unit) { nav.back() }
        return
    }
    val own = remember(state.tasks, state.now, id) { groupTasks(state.tasks.values.filter { it.projectId == id }, state.now) }
    val toDo = Group.entries.flatMap { own[it] }
    var choosing by rememberSaveable { mutableStateOf(false) }
    var renaming by rememberSaveable { mutableStateOf(false) }
    var deleting by rememberSaveable { mutableStateOf(false) }

    LazyColumn(Modifier.fillMaxSize(), contentPadding = listPadding()) {
        item(key = "header") {
            ScreenHeader(project?.name ?: "No project", onBack = nav::back, edge = false) {
                if (project != null) RoundButton(TidyIcons.More, "Change project", { choosing = true })
            }
        }
        if (toDo.isEmpty() && own.completed.isEmpty()) {
            item(key = "empty") { EmptyState("Nothing here yet", "Add a task and it joins this project.", actionLabel = "Add a task") { nav.newTask(projectId = id) } }
        } else item(key = "progress") { ProgressPane(Progress(toDo.size, own.completed.size)) }
        items(toDo + own.completed, key = { it.id }) { SectionTask(it, state, store, nav, Modifier.animateItem(), showProject = false) }
    }

    if (project == null) return
    if (choosing) Sheet(project.name, { choosing = false }) {
        ActionRow(TidyIcons.Edit, "Rename") { choosing = false; renaming = true }
        ActionRow(TidyIcons.Delete, "Delete project", danger = true) { choosing = false; deleting = true }
    }
    if (renaming) NameDialog("Rename project", project.name, "Rename", { store.renameProject(project.id, it) }) { renaming = false }
    if (deleting) {
        ConfirmAndSave(
            "Delete “${project.name}”?", whatHappensToTasks(toDo.size + own.completed.size), "Delete project",
            { store.deleteProject(project.id) }, dismissLabel = "Keep it",
        ) { deleting = false }
    }
}

private fun whatHappensToTasks(tasks: Int): String = when (tasks) {
    0 -> "No tasks use this project."
    1 -> "Its task stays in the app, without a project."
    else -> "Its $tasks tasks stay in the app, without a project."
}

@Composable
private fun ProgressPane(progress: Progress) {
    val filled by animateFloatAsState(progress.share)
    val shape = MaterialTheme.shapes.large
    Column(Modifier.fillMaxWidth().padding(vertical = Space.s).pane(skin, shape).semantics(mergeDescendants = true) { }.padding(Space.l)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(if (progress.toDo == 0) "All done" else "${progress.toDo} to do", style = MaterialTheme.typography.labelLarge)
            Text("${progress.done} of ${progress.all} done", style = MaterialTheme.typography.titleSmall, color = skin.soft)
        }
        Box(Modifier.padding(top = Space.m).fillMaxWidth().height(Size.progressBar).background(skin.well, Pill)) {
            if (filled > 0f) Box(Modifier.fillMaxWidth(filled).fillMaxHeight().lit(skin))
        }
    }
}
