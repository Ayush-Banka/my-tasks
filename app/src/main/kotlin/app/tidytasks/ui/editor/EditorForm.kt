package app.tidytasks.ui.editor

import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.setValue
import app.tidytasks.core.model.Lead
import app.tidytasks.core.model.Priority
import app.tidytasks.core.model.Project
import app.tidytasks.core.model.Reminder
import app.tidytasks.core.model.Task
import app.tidytasks.core.model.TaskDraft
import app.tidytasks.core.model.TaskFields
import app.tidytasks.core.rules.normalise
import java.time.LocalDate
import java.time.LocalTime

/**
 * Everything typed in the editor, kept through rotation by [Saver].
 *
 * [taskId] is chosen once, so saving the same new task twice cannot add it twice. [openedRevision] is the version of an
 * existing task that was opened, so changes made elsewhere since then are never overwritten; it is null for a new task.
 */
@Stable
internal class EditorForm(val taskId: String, val openedRevision: Long?, opened: TaskDraft) {
    /** What the form held when it was opened or restored. Anything different is unsaved. */
    var opened: TaskDraft by mutableStateOf(opened)
        private set
    var fields: TaskFields by mutableStateOf(opened.fields)

    /** Null unless the person is making a new project along with this task. */
    var newProjectName: String? by mutableStateOf(opened.newProjectName)

    /** Notes take one row until there is something to write. */
    var notesOpen: Boolean by mutableStateOf(opened.fields.notes.isNotEmpty())
    var restored: Boolean by mutableStateOf(false)
        private set
    var draftChecked: Boolean by mutableStateOf(openedRevision != null)

    /** The task was added or given up, so a draft that is still waiting to be saved must not be. */
    private var finished: Boolean by mutableStateOf(false)

    /** Set when text was refused, until something else is typed. */
    var refusedText: Boolean by mutableStateOf(false)
        private set

    val isNew: Boolean get() = openedRevision == null
    private val hasText: Boolean get() = fields.title.isNotBlank() || fields.notes.isNotBlank() || !newProjectName.isNullOrBlank()

    /** Whether closing would lose something. On a new task that means something typed, not just a chip tapped. */
    val hasUnsavedWork: Boolean get() = if (isNew) hasText && isChanged else isChanged
    val isChanged: Boolean get() = toDraft() != opened

    /** What to keep in case the app is closed, or null when there is nothing worth offering back. */
    val draftToKeep: TaskDraft? get() = toDraft().takeIf { hasText && !finished }

    fun edit(change: TaskFields.() -> TaskFields) { fields = fields.change() }

    fun typeTitle(text: String) = type(text) { edit { copy(title = text.replace('\n', ' ')) } }
    fun typeNotes(text: String) = type(text) { edit { copy(notes = text) } }
    fun typeProjectName(text: String) = type(text) { newProjectName = text }

    private fun type(text: String, keep: () -> Unit) {
        refusedText = text.length > LONGEST_TEXT
        if (!refusedText) keep()
    }

    fun finish() { finished = true }

    /** A time means nothing without a date, and a reminder nothing without a time. */
    fun setDate(date: LocalDate?) = edit { if (date == null) copy(dueDate = null, dueTime = null, reminder = null) else copy(dueDate = date) }

    /** The first time chosen brings the usual reminder with it, and [today] when no day was chosen. After that, both stay as they are set. */
    fun setTime(time: LocalTime?, today: LocalDate, usual: Reminder?) = edit {
        when {
            time == null -> copy(dueTime = null, reminder = null)
            dueTime == null -> copy(dueDate = dueDate ?: today, dueTime = time, reminder = usual)
            else -> copy(dueTime = time)
        }
    }

    fun restore(draft: TaskDraft) {
        opened = draft
        fields = draft.fields
        newProjectName = draft.newProjectName
        restored = true
        notesOpen = draft.fields.notes.isNotEmpty()
    }

    fun startFresh(blank: TaskFields) {
        opened = TaskDraft(blank)
        fields = blank
        newProjectName = null
        restored = false
        notesOpen = false
    }

    fun toDraft(): TaskDraft = TaskDraft(fields, newProjectName?.takeIf { it.isNotBlank() })

    /** A new project named like an existing one means that project. */
    fun projectNamed(projects: Map<String, Project>): String? =
        newProjectName?.let { name -> projects.values.firstOrNull { normalise(it.name) == normalise(name) }?.id }

    /** Whether [task] already says everything typed here. */
    fun isHeldBy(task: Task): Boolean = with(task.fields) {
        normalise(title) == normalise(fields.title) && (fields.notes.isBlank() || normalise(notes) == normalise(fields.notes)) &&
            (fields.priority == Priority.NONE || priority == fields.priority) && (fields.projectId == null || projectId == fields.projectId) &&
            (fields.dueDate == null || dueDate == fields.dueDate) && (fields.dueTime == null || dueTime == fields.dueTime) &&
            (fields.reminder == null || reminder == fields.reminder)
    }

    companion object {
        /**
         * Android keeps open screens in a small shared space, and an app that asks for too much of it is closed.
         * This is far more than can be saved, so text that is only a little too long can still be shortened here.
         */
        private const val LONGEST_TEXT = 25_000

        fun of(task: Task) = EditorForm(task.id, task.revision, TaskDraft(task.fields))

        val Saver = listSaver<EditorForm, String>(
            save = { form ->
                listOf(
                    form.taskId, form.openedRevision?.toString().orEmpty(), "${form.notesOpen}", "${form.restored}", "${form.draftChecked}",
                ) + encode(form.opened) + encode(TaskDraft(form.fields, form.newProjectName))
            },
            restore = { saved ->
                EditorForm(saved[0], saved[1].toLongOrNull(), decode(saved.subList(5, 14))).apply {
                    val typed = decode(saved.subList(14, 23))
                    fields = typed.fields
                    newProjectName = typed.newProjectName
                    notesOpen = saved[2].toBoolean()
                    restored = saved[3].toBoolean()
                    draftChecked = saved[4].toBoolean()
                }
            },
        )

        private fun encode(draft: TaskDraft): List<String> = with(draft.fields) {
            listOf(
                title, notes, dueDate?.toString().orEmpty(), dueTime?.toString().orEmpty(), priority.name, projectId.orEmpty(),
                // An empty name is different from none: its field is open and waiting.
                draft.newProjectName?.let { "=$it" }.orEmpty(),
                reminder?.lead?.name.orEmpty(), "${reminder?.rings == true}",
            )
        }

        private fun decode(s: List<String>) = TaskDraft(
            TaskFields(
                title = s[0], notes = s[1], dueDate = s[2].ifEmpty { null }?.let(LocalDate::parse), dueTime = s[3].ifEmpty { null }?.let(LocalTime::parse),
                priority = Priority.valueOf(s[4]), projectId = s[5].ifEmpty { null },
                reminder = s[7].ifEmpty { null }?.let { Reminder(Lead.valueOf(it), rings = s[8].toBoolean()) },
            ),
            newProjectName = s[6].ifEmpty { null }?.drop(1),
        )
    }
}
