package app.tidytasks.ui.today

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import app.tidytasks.core.model.Task
import app.tidytasks.core.rules.Group
import app.tidytasks.core.rules.GroupedTasks
import app.tidytasks.core.rules.doneToday
import app.tidytasks.core.rules.newTask
import app.tidytasks.core.store.AppState
import app.tidytasks.core.store.TaskStore
import app.tidytasks.ui.Navigator
import app.tidytasks.ui.Screen
import app.tidytasks.ui.components.FreeDay
import app.tidytasks.ui.components.LocalBusyDays
import app.tidytasks.ui.components.NowRow
import app.tidytasks.ui.components.ScreenHeader
import app.tidytasks.ui.components.WeekStrip
import app.tidytasks.ui.components.count
import app.tidytasks.ui.components.formatLongDate
import app.tidytasks.ui.theme.Space
import app.tidytasks.ui.updates.UpdateBanner
import java.time.LocalDate

/** One day on the line. Today starts with anything overdue, marks where the day has got to, and ends with what is done. */
@Composable
fun TodayScreen(state: AppState.Ready, store: TaskStore, nav: Navigator) {
    val today = state.now.date
    val day = nav.day ?: today
    val busy = LocalBusyDays.current
    var showDone by rememberSaveable { mutableStateOf(false) }
    val overdue = if (day == today) state.groups[Group.OVERDUE] else emptyList()
    val due = remember(state.groups, day) {
        if (day == today) state.groups[Group.TODAY] else (state.groups[Group.OVERDUE] + state.groups[Group.UPCOMING]).filter { it.dueDate == day }
    }
    val done = remember(state.groups, state.now, day) {
        if (day == today) state.groups.doneToday(state.now) else state.groups.completed.filter { it.dueDate == day }
    }

    LazyColumn(Modifier.fillMaxSize(), contentPadding = listPadding()) {
        item(key = "header") {
            Column {
                // The page already has its side edges here.
                ScreenHeader(formatLongDate(day), edge = false, lines = 1) { MainActions(nav) }
                UpdateBanner()
                WeekStrip(today, day, busy, { nav.day = it.takeIf { chosen -> chosen != today } }, Modifier.padding(vertical = Space.s))
            }
        }
        tasks(overdue, state, store, nav)
        if (day == today) item(key = "now") { NowRow(state.now, Modifier.animateItem()) }
        if (overdue.isEmpty() && due.isEmpty()) item(key = "empty") { NothingDue(state, day, nav) }
        tasks(due, state, store, nav)
        if (done.isNotEmpty()) {
            item(key = "done") {
                FoldedDone(if (day == today) "${done.size} finished today" else "${done.size} finished", showDone, { showDone = !showDone }, Modifier.animateItem())
            }
            if (showDone) tasks(done, state, store, nav)
        }
    }
}

private fun LazyListScope.tasks(tasks: List<Task>, state: AppState.Ready, store: TaskStore, nav: Navigator) {
    items(tasks, key = { it.id }, contentType = { "task" }) { SectionTask(it, state, store, nav, Modifier.animateItem()) }
}

@Composable
private fun NothingDue(state: AppState.Ready, day: LocalDate, nav: Navigator) {
    when {
        day != state.now.date -> FreeDay("Nothing planned", "This day is still free.", "Add a task", { nav.newTask(day) })
        state.groups.activeCount > 0 ->
            FreeDay("Nothing due today", waitingText(state.groups), "Go to Overview", { nav.showMain(Screen.Overview) })
        state.groups.completed.isNotEmpty() ->
            FreeDay("Everything is done", "Add a task when something new comes up.", "Add a task", { nav.newTask(day) })
        else -> FirstTask(nav, day)
    }
}

/** Says where the other tasks are, so an empty Today never looks like lost tasks. */
private fun waitingText(groups: GroupedTasks): String {
    val later = groups[Group.UPCOMING].size
    val undated = groups[Group.NO_DATE].size
    val parts = listOfNotNull(
        count(later, "task").plus(" coming up").takeIf { later > 0 },
        (if (later > 0) "$undated with no date" else count(undated, "task") + " with no date").takeIf { undated > 0 },
    )
    return "You have ${parts.joinToString(" and ")}."
}
