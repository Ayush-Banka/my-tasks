package app.tidytasks.core.reminders

import app.tidytasks.core.model.ReminderSettings
import app.tidytasks.core.model.Task
import java.time.Clock
import java.time.Duration
import java.time.Instant
import java.time.ZoneId

/** How a reminder makes itself known. [QUIETLY] is for one that has rung long enough: it stays, without a sound. */
enum class Manner { NOTIFY, RING, QUIETLY }

/** What the phone does for reminders. */
interface ReminderPhone {
    /** Ids of the tasks being reminded of now, with the moment those that are ringing began to. */
    val showing: Map<String, Instant?>

    fun show(task: Task, manner: Manner)
    fun hide(taskId: String)

    /**
     * Asks to be woken at [at], even when the app is closed. This replaces the time asked for before; null means never. With
     * [rings] something starts to ring at that moment, so the phone must treat it as an alarm.
     */
    fun wakeAt(at: Instant?, rings: Boolean)
}

/** What must be remembered while the app is closed. */
interface ReminderMemory {
    /** Every reminder up to here has been dealt with. Null until reminders first run. */
    var remindedUntil: Instant?

    /** Ids of the tasks to be reminded of again, and when. */
    var again: Map<String, Instant>
}

/**
 * Decides which reminders to show and when to look again. Calling [sync] too often does no harm: it brings the phone in
 * line with the tasks as they are now, and each reminder is shown once.
 */
class Reminders(private val phone: ReminderPhone, private val memory: ReminderMemory, private val clock: Clock, private val zone: () -> ZoneId) {
    @Synchronized
    fun sync(tasks: Map<String, Task>, settings: ReminderSettings) {
        val now = clock.instant()
        if (!settings.on) {
            phone.showing.keys.forEach(phone::hide)
            memory.again = emptyMap()
            memory.remindedUntil = now
            phone.wakeAt(null, rings = false)
            return
        }
        val planned = tasks.values.mapNotNull { task -> remindAt(task, zone())?.let { task.id to it } }.toMap()
        // Answered elsewhere, or moved to later: what is shown or waiting is about a time that no longer counts.
        val started = planned.filterValues { it <= now }.keys
        val showing = phone.showing
        (showing.keys - started).forEach(phone::hide)
        val again = memory.again.filterKeys { it in started }

        val since = (memory.remindedUntil ?: now).coerceIn(now - TOO_OLD, now)
        val first = planned.filter { (id, at) -> at > since && at <= now && tasks.getValue(id).updatedAt < at }
        val due = first + again.filterValues { it <= now }
        val ringing = mutableListOf<Instant>()
        for ((id, at) in due) {
            val task = tasks.getValue(id)
            // Ringing is for being on time. After the phone was off for a while, a notification says enough.
            val rings = task.reminder?.rings == true && at > now - RING_FOR
            phone.show(task, if (rings) Manner.RING else Manner.NOTIFY)
            if (rings) ringing += now
        }
        for ((id, began) in showing) {
            if (began == null || id !in started || id in due) continue
            if (began <= now - RING_FOR) phone.show(tasks.getValue(id), Manner.QUIETLY) else ringing += began
        }

        val waiting = again.filterValues { it > now }
        memory.again = waiting
        memory.remindedUntil = now
        val later = planned.filterValues { it > now }.toList() + waiting.toList()
        val next = (later.map { it.second } + ringing.map { it + RING_FOR }).minOrNull()
        phone.wakeAt(next, rings = later.any { (id, at) -> at == next && tasks.getValue(id).reminder?.rings == true })
    }

    /** Hides the reminder for now and brings it back after a while. */
    @Synchronized
    fun again(taskId: String, tasks: Map<String, Task>, settings: ReminderSettings) {
        phone.hide(taskId)
        memory.again += taskId to clock.instant().plusSeconds(settings.againAfterMinutes * 60L)
        sync(tasks, settings)
    }

    /** The person has seen it. */
    fun stop(taskId: String) = phone.hide(taskId)

    companion object {
        /** How long a reminder rings before it goes quiet, and how late one can be and still ring. */
        val RING_FOR: Duration = Duration.ofMinutes(5)

        /** Reminders missed for longer than this are not brought up again; Today lists those tasks as overdue. */
        private val TOO_OLD: Duration = Duration.ofDays(1)
    }
}
