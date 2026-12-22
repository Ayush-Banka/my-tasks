package app.tidytasks.ui.editor

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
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
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import app.tidytasks.core.model.Priority
import app.tidytasks.core.model.Reminder
import app.tidytasks.core.reminders.remindAt
import app.tidytasks.core.rules.normalise
import app.tidytasks.core.store.AppState
import app.tidytasks.ui.components.Choice
import app.tidytasks.ui.components.ChoiceChips
import app.tidytasks.ui.components.DateRow
import app.tidytasks.ui.components.DueDateField
import app.tidytasks.ui.components.FieldRow
import app.tidytasks.ui.components.MenuField
import app.tidytasks.ui.components.ReminderSheet
import app.tidytasks.ui.components.RoundButton
import app.tidytasks.ui.components.SecondaryButton
import app.tidytasks.ui.components.TextAction
import app.tidytasks.ui.components.TextBox
import app.tidytasks.ui.components.TidyIcons
import app.tidytasks.ui.components.TimeField
import app.tidytasks.ui.components.TimeSheet
import app.tidytasks.ui.components.formatShortDate
import app.tidytasks.ui.components.formatTime
import app.tidytasks.ui.components.reminderNote
import app.tidytasks.ui.components.reminderText
import app.tidytasks.ui.theme.Size
import app.tidytasks.ui.theme.Space
import app.tidytasks.ui.theme.largeText
import app.tidytasks.ui.theme.skin
import java.time.LocalDate
import java.time.LocalDateTime
import kotlinx.coroutines.isActive

private const val TITLE_LINES = 4
private const val NOTES_LINES = 12

@Composable
internal fun RestoredNote(onStartFresh: () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text("Restored your unfinished task", Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium, color = skin.soft)
        TextAction(onStartFresh) { Text("Start fresh") }
    }
}

/** Wraps while typing so a long title stays readable, but it is one line of text: the keyboard's Done key saves. */
@Composable
internal fun TitleField(form: EditorForm, busy: Boolean, onDone: () -> Unit) {
    val focus = remember { FocusRequester() }
    LaunchedEffect(form) { if (form.isNew && form.fields.title.isEmpty()) focus.requestFocus() }
    TextBox(
        form.fields.title, { if (!busy) form.typeTitle(it) }, "Title", Modifier.padding(bottom = Space.s).focusRequester(focus), big = true, lines = 1..TITLE_LINES,
        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Done),
        keyboardActions = KeyboardActions(onDone = { onDone() }),
    )
}

/** Everything a task can do without, one row each. */
@Composable
internal fun EditorFields(form: EditorForm, state: AppState.Ready, busy: Boolean) {
    val fields = form.fields
    val today = state.now.date
    if (form.isNew) DueDateField(fields.dueDate, today, form::setDate, label = false)
    else { DateRow(fields.dueDate, today, form::setDate); RowLine() }
    WhenFields(form, state)
    RowLine()
    if (form.isNew) {
        MenuField(
            TidyIcons.Flag, "Priority", fields.priority.label, "How important is it?",
            Priority.entries.reversed().map { choice -> Choice(choice.label, choice == fields.priority) { form.edit { copy(priority = choice) } } },
            set = fields.priority != Priority.NONE,
        )
        RowLine()
    }
    ProjectField(form, state, busy)
    RowLine()
    NotesField(form, busy)
    if (!form.isNew) ChoiceChips("Priority", Priority.entries.map { it to it.label }, fields.priority, { form.edit { copy(priority = it) } })
}

/** Starts in line with the words of the rows, not their icons. */
@Composable
private fun RowLine() = Box(Modifier.padding(start = Size.iconLarge + Space.m).fillMaxWidth().height(Size.divider).background(skin.rule))

/** The time and its reminder. Without a time there is nothing to remind of, so the reminder asks for one first. */
@Composable
private fun WhenFields(form: EditorForm, state: AppState.Ready) {
    val fields = form.fields
    val now = state.now
    val reminders = state.settings.reminders
    val usual = reminders.forNewTasks.takeIf { reminders.on }
    val note = reminderNote(if (fields.dueTime == null) usual else fields.reminder.takeIf { reminders.on })
    var choosing by rememberSaveable { mutableStateOf(false) }

    TimeField(fields.dueTime, { form.setTime(it, now.date, usual) }, note = note)
    RowLine()
    val date = fields.dueDate
    val time = fields.dueTime
    FieldRow(
        if (fields.reminder?.rings == true) TidyIcons.Alarm else TidyIcons.Bell, "Reminder",
        if (time == null) "Needs a time" else reminderText(fields.reminder, time), { choosing = true }, set = fields.reminder != null,
    )
    if (!choosing) return
    if (date == null || time == null) {
        val reminder = usual ?: Reminder()
        TimeSheet(null, onPick = { choosing = false; form.setTime(it, now.date, reminder) }, onDismiss = { choosing = false }, reminderNote(reminder))
    } else {
        ReminderSheet(
            fields.reminder, onSet = { choosing = false; form.edit { copy(reminder = it) } }, onDismiss = { choosing = false },
            comesAt = { lead -> momentText(remindAt(date, time, lead, now.instant, now.zone).atZone(now.zone).toLocalDateTime(), date, now.date) },
        )
    }
}

/** Only the time when it is on the task's own day, and otherwise the day as well. */
private fun momentText(at: LocalDateTime, date: LocalDate, today: LocalDate): String {
    val time = formatTime(at.toLocalTime())
    return if (at.toLocalDate() == date) time else "${formatShortDate(at.toLocalDate(), today)}, $time"
}

@Composable
private fun ProjectField(form: EditorForm, state: AppState.Ready, busy: Boolean) {
    val name = form.newProjectName
    if (name != null) {
        val focus = remember { FocusRequester() }
        LaunchedEffect(Unit) { if (name.isEmpty()) focus.requestFocus() }
        Row(Modifier.padding(vertical = Space.s), verticalAlignment = Alignment.CenterVertically) {
            TextBox(
                name, { if (!busy) form.typeProjectName(it) }, "New project name", Modifier.weight(1f).focusRequester(focus),
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Done),
            )
            RoundButton(TidyIcons.Close, "Do not make a project", { form.newProjectName = null }, bare = true)
        }
        return
    }
    val chosen = form.fields.projectId
    fun choose(id: String?) = form.edit { copy(projectId = id) }
    val toDo = remember(state.tasks) { state.tasks.values.filter { it.isActive }.groupingBy { it.projectId }.eachCount() }
    val existing = state.projects.values.sortedBy { normalise(it.name) }.map { Choice(it.name, it.id == chosen, "${toDo[it.id] ?: 0} to do") { choose(it.id) } }
    MenuField(
        TidyIcons.Folder, "Project", state.projects[chosen]?.name ?: "No project", "Which project?",
        listOf(Choice("No project", chosen == null) { choose(null) }) + existing, set = chosen != null,
        last = "New project" to { choose(null); form.newProjectName = "" },
    )
}

@Composable
private fun NotesField(form: EditorForm, busy: Boolean) {
    val notes = form.fields.notes
    if (!form.notesOpen) {
        FieldRow(TidyIcons.Notes, "Notes", "Add", { form.notesOpen = true }, set = false)
        return
    }
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { if (notes.isEmpty()) focus.requestFocus() }
    TextBox(
        notes, { if (!busy) form.typeNotes(it) }, "Notes", Modifier.padding(vertical = Space.s).focusRequester(focus), lines = 1..NOTES_LINES, minHeight = Size.textArea,
        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
    )
}

@Composable
internal fun EditorActions(completed: Boolean, busy: Boolean, onToggle: () -> Unit, onDelete: () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(top = Space.l), horizontalArrangement = Arrangement.spacedBy(Space.m)) {
        SecondaryButton(onToggle, Modifier.weight(1f), enabled = !busy) { Text(if (completed) "Reopen" else "Mark as done") }
        SecondaryButton(onDelete, Modifier.weight(if (largeText()) 1f else 0.5f), enabled = !busy, danger = true) { Text("Delete") }
    }
}
