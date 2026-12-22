package app.tidytasks.ui.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import app.tidytasks.core.model.Density
import app.tidytasks.core.model.Priority
import app.tidytasks.core.model.Task
import app.tidytasks.core.rules.Moment
import app.tidytasks.core.rules.isOverdue
import app.tidytasks.ui.theme.Space
import app.tidytasks.ui.theme.TouchTarget
import app.tidytasks.ui.theme.largeText
import app.tidytasks.ui.theme.skin
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.TimeSource

/**
 * Completing a task moves the next one up under the finger, so the second half of an accidental double
 * tap would complete that one too. The gate ignores a tap that follows any other within a third of a second.
 */
class TapGate(private val time: TimeSource.WithComparableMarks = TimeSource.Monotonic) {
    private var last: kotlin.time.ComparableTimeMark? = null

    fun allow(): Boolean {
        val now = time.markNow()
        val previous = last
        last = now
        return previous == null || now - previous >= 350.milliseconds
    }
}

val LocalTapGate = staticCompositionLocalOf { TapGate() }

/** What stands beside the line: the time for today, a short date for any other day. */
private fun besideLine(task: Task, now: Moment): String {
    val date = task.dueDate
    val time = task.dueTime
    return when {
        task.isCompleted -> "Done"
        date == null -> "No date"
        date != now.date -> formatShortDate(date, now.date)
        time == null -> "Any time"
        else -> formatTime(time)
    }
}

/** A task on the day line: when it is due, a bead to complete it, and the rest opens it. */
@Composable
fun TaskRow(
    task: Task, projectName: String?, now: Moment, density: Density,
    onToggle: () -> Unit, onOpen: () -> Unit, modifier: Modifier = Modifier, line: Boolean = true,
) {
    val gate = LocalTapGate.current
    val skin = skin
    val comfortable = density == Density.COMFORTABLE
    val late = isOverdue(task, now)
    val at = lineAt()
    val stacked = largeText()
    val beside = @Composable { timeModifier: Modifier ->
        Text(
            besideLine(task, now),
            timeModifier.semantics { contentDescription = if (task.isCompleted) "Done" else if (late) "${task.dueText(now)}, overdue" else task.dueText(now) },
            style = MaterialTheme.typography.labelMedium, color = if (late) skin.red else skin.soft, maxLines = 1, softWrap = false,
        )
    }
    Row(
        modifier.fillMaxWidth().then(if (line) Modifier.dayLine(skin, at) else Modifier)
            .clickable(onClickLabel = "Edit", role = Role.Button) { if (gate.allow()) onOpen() },
        verticalAlignment = Alignment.Top,
    ) {
        val half = TouchTarget / 2
        if (!stacked) beside(Modifier.width(at - half).padding(top = Space.l - Space.xs / 2))
        CompleteButton(task, late) { if (gate.allow()) onToggle() }
        Column(
            Modifier.weight(1f).heightIn(min = TouchTarget)
                .padding(start = Space.xs, top = Space.m, bottom = if (comfortable) Space.m else Space.xs, end = Space.xs),
        ) {
            if (stacked) beside(Modifier)
            Text(
                task.title,
                style = MaterialTheme.typography.titleMedium.let { if (comfortable) it else it.merge(fontSize = MaterialTheme.typography.titleSmall.fontSize) },
                color = if (task.isCompleted) skin.soft else skin.ink, maxLines = if (comfortable) 3 else 2, overflow = TextOverflow.Ellipsis,
            )
            TaskMeta(task, projectName, now, Modifier.padding(top = Space.xs / 2))
        }
    }
}

@Composable
private fun CompleteButton(task: Task, late: Boolean, onToggle: () -> Unit) {
    Box(
        Modifier.size(TouchTarget)
            .toggleable(value = task.isCompleted, interactionSource = null, indication = null, role = Role.Checkbox, onValueChange = { onToggle() })
            .semantics { contentDescription = "Completed: ${task.title}" },
        contentAlignment = Alignment.Center,
    ) { Bead(task.isCompleted, late = late) }
}

/** What else there is to know, in words and never by colour alone. The day line itself already says when. */
@Composable
fun TaskMeta(task: Task, projectName: String?, now: Moment, modifier: Modifier = Modifier, withDate: Boolean = false) {
    val time = task.dueTime
    val parts = listOfNotNull(
        if (withDate) task.dueText(now) else null,
        if (isOverdue(task, now)) "Overdue" else null,
        if (!withDate && time != null && !task.isCompleted && task.dueDate != now.date) formatTime(time) else null,
        if (task.priority != Priority.NONE) "${task.priority.label} priority" else null,
        projectName,
    )
    if (parts.isEmpty()) return
    Text(
        parts.joinToString(), modifier, style = MaterialTheme.typography.bodyMedium, color = skin.soft,
        maxLines = if (largeText()) 4 else 2, overflow = TextOverflow.Ellipsis,
    )
}
