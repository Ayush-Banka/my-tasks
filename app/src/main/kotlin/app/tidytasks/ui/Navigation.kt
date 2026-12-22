package app.tidytasks.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import app.tidytasks.core.model.Settings
import app.tidytasks.core.rules.newTask
import app.tidytasks.ui.theme.Size
import java.time.LocalDate
import kotlinx.coroutines.flow.first

/** Where the person is. Today, Overview and Projects are the main destinations; the rest open on top of them. */
sealed interface Screen {
    data object Today : Screen
    data object Overview : Screen
    data object Projects : Screen
    /** The tasks of one project, or those without a project when [id] is null. */
    data class OneProject(val id: String?) : Screen
    data object Search : Screen
    data object Duplicates : Screen
    /** Compare and resolve one item, found by the ids of its tasks. */
    data class Compare(val taskIds: List<String>) : Screen
    data object BulkPaste : Screen
    data object Settings : Screen
    data object Notifications : Screen
    data object RecentlyDeleted : Screen
}

/** The main destinations, in the order of the tabs. */
val MainScreens = listOf(Screen.Today, Screen.Overview, Screen.Projects)

/** An editor waiting to be shown. A new task starts with [newDueDate] and [newProjectId]; [taskId] edits an existing one. */
data class EditorRequest(val taskId: String? = null, val newDueDate: LocalDate? = null, val newProjectId: String? = null)

/** A back stack that always starts with a main destination, plus the editor that opens over any screen. */
class Navigator(start: List<Screen> = listOf(Screen.Today), editing: EditorRequest? = null, day: LocalDate? = null) {
    private val stack = mutableStateListOf<Screen>().apply { addAll(start) }

    val current: Screen get() = stack.last()
    val canGoBack: Boolean get() = stack.size > 1
    var editor: EditorRequest? by mutableStateOf(editing)
        private set

    /** The day that Today is showing, or null for today itself, so that it moves on at midnight. */
    var day: LocalDate? by mutableStateOf(day)

    fun showMain(screen: Screen) {
        stack.clear()
        // Back from the others returns to Today, then leaves the app.
        if (screen != Screen.Today) stack.add(Screen.Today) else day = null
        stack.add(screen)
    }

    fun open(screen: Screen) { if (current != screen) stack.add(screen) }
    fun back() { if (canGoBack) stack.removeAt(stack.lastIndex) }

    fun newTask(dueDate: LocalDate? = null, projectId: String? = null) { editor = EditorRequest(newDueDate = dueDate, newProjectId = projectId) }
    fun edit(taskId: String) { editor = EditorRequest(taskId = taskId) }
    fun closeEditor() { editor = null }

    companion object {
        val Saver = listSaver<Navigator, String>(
            save = { nav -> listOf(nav.editor?.let(::encode).orEmpty(), nav.day?.toString().orEmpty()) + nav.stack.map(::encode) },
            restore = { saved ->
                Navigator(saved.drop(2).map(::decode), saved[0].ifEmpty { null }?.let(::decodeEditor), saved[1].ifEmpty { null }?.let(LocalDate::parse))
            },
        )

        private fun encode(editor: EditorRequest): String = "${editor.taskId.orEmpty()}|${editor.newDueDate ?: ""}|${editor.newProjectId.orEmpty()}"

        private fun decodeEditor(text: String): EditorRequest {
            val (taskId, date, project) = text.split("|")
            return EditorRequest(taskId.ifEmpty { null }, date.ifEmpty { null }?.let(LocalDate::parse), project.ifEmpty { null })
        }

        private fun encode(screen: Screen): String = when (screen) {
            is Screen.Compare -> "Compare:" + screen.taskIds.joinToString(",")
            is Screen.OneProject -> "Project:" + screen.id.orEmpty()
            else -> screen.toString()
        }

        private fun decode(text: String): Screen = when {
            text.startsWith("Compare:") -> Screen.Compare(text.removePrefix("Compare:").split(","))
            text.startsWith("Project:") -> Screen.OneProject(text.removePrefix("Project:").ifEmpty { null })
            else -> SIMPLE.first { it.toString() == text }
        }

        private val SIMPLE = MainScreens + listOf(
            Screen.Search, Screen.Duplicates, Screen.BulkPaste, Screen.Settings, Screen.Notifications, Screen.RecentlyDeleted,
        )
    }
}

@Composable
fun rememberNavigator(): Navigator = rememberSaveable(saver = Navigator.Saver) { Navigator() }

/** Handles the system back action. The phone provides the real one; screen tests need none. */
val LocalBackHandler = staticCompositionLocalOf<@Composable (enabled: Boolean, onBack: () -> Unit) -> Unit> { { _, _ -> } }

/** Room to leave at the end of a page, so that its last thing can be scrolled clear of the tabs and of a notice. */
val LocalBottomRoom = compositionLocalOf { Size.noticeRoom }
