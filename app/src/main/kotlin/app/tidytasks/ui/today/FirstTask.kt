package app.tidytasks.ui.today

import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import app.tidytasks.core.rules.newTask
import app.tidytasks.ui.Navigator
import app.tidytasks.ui.Screen
import app.tidytasks.ui.components.FreeDay
import app.tidytasks.ui.components.TextAction
import java.time.LocalDate

/** Shown on the main pages while there is nothing on the list at all. */
@Composable
internal fun FirstTask(nav: Navigator, today: LocalDate?) {
    FreeDay("Your day is clear", "Add a task and it takes its place on the line.", "Add a task", { nav.newTask(today) }) {
        TextAction({ nav.open(Screen.BulkPaste) }) { Text("Paste a list") }
    }
}
