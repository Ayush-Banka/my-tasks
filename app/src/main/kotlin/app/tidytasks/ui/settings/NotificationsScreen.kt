package app.tidytasks.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import app.tidytasks.core.model.Sound
import app.tidytasks.core.store.AppState
import app.tidytasks.core.store.TaskStore
import app.tidytasks.ui.Allowed
import app.tidytasks.ui.LocalPhone
import app.tidytasks.ui.Navigator
import app.tidytasks.ui.Phone
import app.tidytasks.ui.PhoneSetting
import app.tidytasks.ui.components.Choice
import app.tidytasks.ui.components.ChoiceRow
import app.tidytasks.ui.components.FieldRow
import app.tidytasks.ui.components.MainButton
import app.tidytasks.ui.components.MenuField
import app.tidytasks.ui.components.Page
import app.tidytasks.ui.components.Panel
import app.tidytasks.ui.components.ReminderSheet
import app.tidytasks.ui.components.RoundButton
import app.tidytasks.ui.components.RowDivider
import app.tidytasks.ui.components.SecondaryButton
import app.tidytasks.ui.components.SectionTitle
import app.tidytasks.ui.components.Sheet
import app.tidytasks.ui.components.SwitchRow
import app.tidytasks.ui.components.TextAction
import app.tidytasks.ui.components.TidyIcons
import app.tidytasks.ui.components.count
import app.tidytasks.ui.components.reminderText
import app.tidytasks.ui.theme.Size
import app.tidytasks.ui.theme.Space
import app.tidytasks.ui.theme.skin

private val AGAIN_AFTER = listOf(5, 10, 15, 30, 60)

/** Whether and how the app reminds of tasks. What the phone itself does not allow is said here, with the way to allow it. */
@Composable
fun NotificationsScreen(state: AppState.Ready, store: TaskStore, nav: Navigator) {
    val phone = LocalPhone.current
    val allowed by phone.allowed.collectAsState()
    val reminders = state.settings.reminders
    var picking by rememberSaveable { mutableStateOf<Picking?>(null) }
    val inPanel = Modifier.padding(horizontal = Space.l)

    Page("Notifications", nav::back) {
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
            Spacer(Modifier.height(Space.s))
            Panel {
                SwitchRow(
                    TidyIcons.Bell, "Remind me about tasks", reminders.on,
                    { on -> store.setReminders { it.copy(on = on) }; if (on && !allowed.notifications) phone.askToNotify() },
                    inPanel, words = "When a task's time arrives",
                )
            }
            if (reminders.on) Missing(allowed, phone)

            SectionTitle("Sound")
            Panel {
                FieldRow(TidyIcons.Tune, "Reminder sound", reminders.sound.label, { picking = Picking.SOUND }, inPanel)
                RowDivider()
                FieldRow(TidyIcons.Alarm, "Alarm ringtone", reminders.ringtone.label, { picking = Picking.RINGTONE }, inPanel)
                RowDivider()
                SwitchRow(
                    TidyIcons.Buzz, "Vibrate", reminders.vibrate, { on -> store.setReminders { it.copy(vibrate = on) } }, inPanel,
                    words = "With the sound, or on its own",
                )
            }

            SectionTitle("New tasks")
            Panel {
                FieldRow(TidyIcons.Clock, "Remind me", reminderText(reminders.forNewTasks), { picking = Picking.USUAL }, inPanel, set = reminders.forNewTasks != null)
                RowDivider()
                MenuField(
                    TidyIcons.Snooze, "Remind again after", count(reminders.againAfterMinutes, "minute"), "Remind again after",
                    AGAIN_AFTER.map { minutes ->
                        Choice(count(minutes, "minute"), minutes == reminders.againAfterMinutes) { store.setReminders { it.copy(againAfterMinutes = minutes) } }
                    },
                    inPanel,
                )
            }

            SectionTitle("Try it now")
            Row(inPanel, horizontalArrangement = Arrangement.spacedBy(Space.m)) {
                SecondaryButton({ phone.tryReminder(rings = false) }, Modifier.weight(1f)) { Text("Reminder") }
                SecondaryButton({ phone.tryReminder(rings = true) }, Modifier.weight(1f)) { Text("Alarm") }
            }
            Spacer(Modifier.height(Size.noticeRoom))
        }
    }

    val close = { picking = null }
    when (picking) {
        Picking.SOUND -> SoundSheet("Reminder sound", ringtones = false, reminders.sound, { sound -> store.setReminders { it.copy(sound = sound) }; close() }, close)
        Picking.RINGTONE ->
            SoundSheet("Alarm ringtone", ringtones = true, reminders.ringtone, { sound -> store.setReminders { it.copy(ringtone = sound) }; close() }, close)
        Picking.USUAL -> ReminderSheet(reminders.forNewTasks, { usual -> store.setReminders { it.copy(forNewTasks = usual) }; close() }, close)
        null -> Unit
    }
}

private enum class Picking { SOUND, RINGTONE, USUAL }

/** What stands in the way of a reminder, most important first. */
@Composable
private fun Missing(allowed: Allowed, phone: Phone) {
    if (!allowed.notifications) {
        Hint("Your phone is not letting My Tasks show notifications yet, so no reminder can appear.", "Allow notifications") { phone.open(PhoneSetting.NOTIFICATIONS) }
        return
    }
    if (!allowed.onTime) {
        Hint("Your phone may hold reminders back for a while. Allow exact alarms to get them on time.", "Allow exact alarms") { phone.open(PhoneSetting.ON_TIME) }
    }
    if (!allowed.fullScreen) {
        Hint("To see the ringing screen while the phone is locked, allow full-screen notifications.", "Allow full screen") { phone.open(PhoneSetting.FULL_SCREEN) }
    }
}

@Composable
private fun Hint(text: String, action: String, onAction: () -> Unit) {
    Spacer(Modifier.height(Space.s))
    Panel {
        Column(Modifier.padding(start = Space.l, end = Space.l, top = Space.m, bottom = Space.xs)) {
            Text(text, style = MaterialTheme.typography.bodyMedium)
            TextAction(onAction, padding = PaddingValues()) { Text(action) }
        }
    }
}

private val Sound.label: String
    get() = when (this) {
        Sound.PhoneDefault -> "Phone's own"
        Sound.None -> "No sound"
        is Sound.Chosen -> name
    }

/** The sounds on the phone. Each can be heard before it is chosen, and nothing changes until the button is pressed. */
@Composable
private fun SoundSheet(title: String, ringtones: Boolean, current: Sound, onUse: (Sound) -> Unit, onDismiss: () -> Unit) {
    val phone = LocalPhone.current
    val playing by phone.playing.collectAsState()
    var chosen by remember { mutableStateOf(current) }
    val sounds by produceState<List<Sound.Chosen>?>(null) { value = phone.sounds(ringtones) }
    DisposableEffect(Unit) { onDispose { phone.stopPlaying() } }
    Sheet(
        title, onDismiss,
        footer = { MainButton({ onUse(chosen) }, Modifier.fillMaxWidth()) { Text(if (chosen is Sound.Chosen) "Use ${chosen.label}" else "Use this") } },
    ) {
        Text(
            "These are the sounds on your phone. Tap play to listen.", Modifier.padding(bottom = Space.s),
            style = MaterialTheme.typography.bodyMedium, color = skin.soft,
        )
        Column(Modifier.selectableGroup()) {
            // One that has been removed from the phone since it was chosen stays in the list, so the choice is still visible.
            val gone = (current as? Sound.Chosen)?.takeIf { sounds != null && it !in sounds.orEmpty() }
            for (sound in listOfNotNull(Sound.PhoneDefault, Sound.None, gone) + sounds.orEmpty()) {
                ChoiceRow(if (sound == Sound.PhoneDefault) "Phone's own sound" else sound.label, chosen == sound, { chosen = sound }) {
                    if (sound == Sound.None) return@ChoiceRow
                    val on = playing == sound
                    RoundButton(
                        if (on) TidyIcons.Pause else TidyIcons.Play, if (on) "Stop" else "Play ${sound.label}",
                        { if (on) phone.stopPlaying() else phone.play(sound, ringtones) },
                    )
                }
            }
        }
    }
}
