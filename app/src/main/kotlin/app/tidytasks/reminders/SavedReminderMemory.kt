package app.tidytasks.reminders

import android.content.Context
import androidx.core.content.edit
import app.tidytasks.core.reminders.ReminderMemory
import java.time.Instant

/** Kept beside the database and never backed up: after a move to another phone, old reminders must not all come at once. */
class SavedReminderMemory(context: Context) : ReminderMemory {
    private val saved = context.getSharedPreferences("reminders", Context.MODE_PRIVATE)

    override var remindedUntil: Instant?
        get() = saved.getLong(UNTIL, 0).takeIf { it > 0 }?.let(Instant::ofEpochMilli)
        set(value) = saved.edit { putLong(UNTIL, value?.toEpochMilli() ?: 0) }

    /** Each as "time id". Task titles are never written here. */
    override var again: Map<String, Instant>
        get() = saved.getStringSet(AGAIN, null).orEmpty().associate { line -> line.substringAfter(' ') to Instant.ofEpochMilli(line.substringBefore(' ').toLong()) }
        set(value) = saved.edit { putStringSet(AGAIN, value.map { (id, at) -> "${at.toEpochMilli()} $id" }.toSet()) }

    private companion object {
        const val UNTIL = "until"
        const val AGAIN = "again"
    }
}
