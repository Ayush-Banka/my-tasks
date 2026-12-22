package app.tidytasks.ui.components

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import app.tidytasks.core.model.Lead
import app.tidytasks.core.model.Reminder
import app.tidytasks.ui.theme.Space
import app.tidytasks.ui.theme.skin
import java.time.LocalTime

/** A reminder in a few words, such as "1 hour before". */
fun reminderText(reminder: Reminder?, time: LocalTime? = null): String {
    if (reminder == null) return "None"
    val words = if (reminder.lead == Lead.AT_TIME && time != null) "At ${formatTime(time)}" else reminder.lead.label
    return if (reminder.rings) "Rings ${words.replaceFirstChar { it.lowercase() }}" else words
}

/** What "we will remind you" comes down to, under the time being picked. */
fun reminderNote(reminder: Reminder?): String? = when {
    reminder == null -> null
    reminder.lead == Lead.AT_TIME -> "We'll remind you at this time"
    else -> "We'll remind you ${reminder.lead.label}"
}

/** When a task's reminder comes and how. [comesAt] writes out the moment for each choice once the task has a time. */
@Composable
fun ReminderSheet(initial: Reminder?, onSet: (Reminder?) -> Unit, onDismiss: () -> Unit, comesAt: (Lead) -> String? = { null }) {
    var lead by rememberSaveable { mutableStateOf(initial?.lead) }
    var rings by rememberSaveable { mutableStateOf(initial?.rings ?: false) }
    Sheet(
        "Remind me", onDismiss,
        footer = {
            MainButton({ onSet(lead?.let { Reminder(it, rings) }) }, Modifier.fillMaxWidth()) { Text(if (lead == null) "No reminder" else "Set reminder") }
        },
    ) {
        Column(Modifier.selectableGroup()) {
            for (choice in Lead.entries) {
                ChoiceRow(choice.label, lead == choice, { lead = choice }) {
                    comesAt(choice)?.let { Text(it, style = MaterialTheme.typography.bodyMedium, color = skin.soft) }
                }
            }
            ChoiceRow("Don't remind me", lead == null, { lead = null })
        }
        if (lead != null) {
            RowDivider(Modifier.padding(vertical = Space.xs))
            SwitchRow(TidyIcons.Alarm, "Ring like an alarm", rings, { rings = it }, words = "Keeps ringing until you stop it")
        }
    }
}
