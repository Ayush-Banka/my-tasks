package app.tidytasks.core.data

import androidx.sqlite.SQLiteConnection
import app.tidytasks.core.model.Density
import app.tidytasks.core.model.Lead
import app.tidytasks.core.model.Look
import app.tidytasks.core.model.Reminder
import app.tidytasks.core.model.ReminderSettings
import app.tidytasks.core.model.Settings
import app.tidytasks.core.model.Sound
import app.tidytasks.core.model.ThemeChoice

private const val DENSITY = "density"
private const val THEME = "theme"
private const val LOOK = "look"
private const val REMINDERS = "reminders"
private const val SOUND = "reminder_sound"
private const val RINGTONE = "reminder_ringtone"
private const val VIBRATE = "reminder_vibrate"
private const val NEW_TASKS = "reminder_new_tasks"
private const val AGAIN_AFTER = "reminder_again_after"

internal fun SQLiteConnection.storeSettings(settings: Settings) = with(settings.reminders) {
    mapOf(
        DENSITY to settings.density.name, THEME to settings.theme.name, LOOK to settings.look.name, REMINDERS to "$on",
        SOUND to encode(sound), RINGTONE to encode(ringtone), VIBRATE to "$vibrate", NEW_TASKS to encode(forNewTasks), AGAIN_AFTER to "$againAfterMinutes",
    ).forEach { (key, value) ->
        execute("INSERT INTO settings (key, value) VALUES (?, ?) ON CONFLICT (key) DO UPDATE SET value = excluded.value", key, value)
    }
}

/** A setting that is missing or not understood falls back to its default, so an odd value never stops the app from opening. */
internal fun SQLiteConnection.settings(): Settings {
    val saved = select("SELECT key, value FROM settings") { getText(0) to getText(1) }.toMap()
    val defaults = Settings()
    val usual = defaults.reminders
    return Settings(
        density = Density.entries.find { it.name == saved[DENSITY] } ?: defaults.density,
        theme = ThemeChoice.entries.find { it.name == saved[THEME] } ?: defaults.theme,
        look = Look.entries.find { it.name == saved[LOOK] } ?: defaults.look,
        reminders = ReminderSettings(
            on = saved[REMINDERS]?.toBooleanStrictOrNull() ?: usual.on,
            sound = saved[SOUND]?.let(::decodeSound) ?: usual.sound,
            ringtone = saved[RINGTONE]?.let(::decodeSound) ?: usual.ringtone,
            vibrate = saved[VIBRATE]?.toBooleanStrictOrNull() ?: usual.vibrate,
            forNewTasks = if (saved[NEW_TASKS] == NONE) null else saved[NEW_TASKS]?.let(::decodeReminder) ?: usual.forNewTasks,
            againAfterMinutes = saved[AGAIN_AFTER]?.toIntOrNull()?.takeIf { it > 0 } ?: usual.againAfterMinutes,
        ),
    )
}

private const val NONE = "none"
private const val PHONE_DEFAULT = "default"
private const val RINGS = " rings"

private fun encode(sound: Sound): String = when (sound) {
    Sound.PhoneDefault -> PHONE_DEFAULT
    Sound.None -> NONE
    is Sound.Chosen -> "${sound.address}\n${sound.name}"
}

private fun decodeSound(text: String): Sound? = when {
    text == PHONE_DEFAULT -> Sound.PhoneDefault
    text == NONE -> Sound.None
    '\n' in text -> Sound.Chosen(text.substringBefore('\n'), text.substringAfter('\n'))
    else -> null
}

private fun encode(reminder: Reminder?): String = if (reminder == null) NONE else reminder.lead.name + if (reminder.rings) RINGS else ""

private fun decodeReminder(text: String): Reminder? =
    Lead.entries.find { it.name == text.removeSuffix(RINGS) }?.let { Reminder(it, rings = text.endsWith(RINGS)) }
