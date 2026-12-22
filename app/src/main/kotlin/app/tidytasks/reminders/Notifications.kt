package app.tidytasks.reminders

import android.app.AlarmManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.media.RingtoneManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.SystemClock
import android.provider.Settings
import androidx.core.net.toUri
import app.tidytasks.R
import app.tidytasks.Taps
import app.tidytasks.core.model.ReminderSettings
import app.tidytasks.core.model.Sound
import app.tidytasks.core.model.Task
import app.tidytasks.core.reminders.Manner
import app.tidytasks.core.reminders.ReminderPhone
import app.tidytasks.ui.ringing.reminderWords
import java.io.IOException
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId

/** Stands in for a task when a reminder is only tried out. Real ids are longer. */
const val TRY = "try"

private const val SINCE = "ringing since"
private const val COMMON_ID = 1

/** Long enough for Android to list a notification that was just shown, or to stop listing one that was just hidden. */
private const val SETTLING_MILLIS = 3_000L

/** Shows reminders as Android's notifications and is woken by its alarm clock, so neither needs the app to be running. */
class Notifications(private val context: Context, private val settings: () -> ReminderSettings) : ReminderPhone {
    private val notifications = context.getSystemService(NotificationManager::class.java)
    private val alarms = context.getSystemService(AlarmManager::class.java)
    private val taps = Taps(context)

    /** What was changed a moment ago, which Android may not list yet: since when it rings, or that it is gone. */
    private class Just(val at: Long, val shown: Boolean, val since: Instant?)
    private val just = HashMap<String, Just>()

    /** Everything showing now with when it began to ring, tried ones included. */
    @Synchronized
    private fun all(): Map<String, Instant?> {
        val listed = notifications.activeNotifications.filter { it.tag != null && it.id == COMMON_ID }.associateTo(mutableMapOf()) { shown ->
            shown.tag to shown.notification.extras.getLong(SINCE).takeIf { it > 0 }?.let(Instant::ofEpochMilli)
        }
        just.values.removeAll { SystemClock.elapsedRealtime() - it.at > SETTLING_MILLIS }
        for ((tag, change) in just) if (change.shown) listed[tag] = change.since else listed -= tag
        return listed
    }

    override val showing: Map<String, Instant?> get() = all() - TRY

    /** Ids of what is ringing, the longest first. */
    fun ringing(): List<String> = all().toList().mapNotNull { (id, since) -> since?.let { id to it } }.sortedBy { it.second }.map { it.first }

    override fun show(task: Task, manner: Manner) {
        val date = task.dueDate ?: return
        val time = task.dueTime ?: return
        val zone = ZoneId.systemDefault()
        show(task.id, task.title, reminderWords(date, time, LocalDateTime.now(zone)), manner, date.atTime(time).atZone(zone).toInstant())
    }

    /** Shows a reminder now, exactly as a real one would come. */
    fun tryOut(rings: Boolean) {
        val words = if (rings) "This is how an alarm rings" else "This is how a reminder looks"
        show(TRY, words, "Nothing on your list was changed", if (rings) Manner.RING else Manner.NOTIFY, Instant.now())
    }

    private fun show(id: String, title: String, words: String, manner: Manner, due: Instant) {
        val rings = manner == Manner.RING
        val now = Instant.now()
        val tap = if (rings) taps.open(Intent(context, RingingActivity::class.java)) else if (id == TRY) taps.app() else taps.task(id)
        val builder = Notification.Builder(context, channel(manner))
            .setSmallIcon(R.drawable.ic_reminder)
            .setColor(context.getColor(R.color.brand))
            .setContentTitle(title).setContentText(words)
            .setWhen(due.toEpochMilli()).setShowWhen(true)
            .setCategory(if (rings) Notification.CATEGORY_ALARM else Notification.CATEGORY_REMINDER)
            .setContentIntent(tap).setAutoCancel(!rings).setOngoing(rings)
            // On a locked phone that hides private things, only this is shown.
            .setVisibility(Notification.VISIBILITY_PRIVATE)
            .setPublicVersion(
                Notification.Builder(context, channel(manner)).setSmallIcon(R.drawable.ic_reminder).setContentTitle("A task is due").build(),
            )
            .addAction(action("Mark as done", ReminderReceiver.DONE, id))
            .addAction(action("In ${settings().againAfterMinutes} minutes", ReminderReceiver.AGAIN, id))
        if (rings) {
            builder.addAction(action("Stop", ReminderReceiver.STOP, id)).setFullScreenIntent(tap, true)
                .addExtras(Bundle().apply { putLong(SINCE, now.toEpochMilli()) })
        }
        if (id == TRY) builder.setTimeoutAfter(TRY_MILLIS)
        val notification = builder.build()
        // Repeats the sound until it is answered.
        if (rings) notification.flags = notification.flags or Notification.FLAG_INSISTENT
        // A notification keeps the sound it came with, so one that must go quiet is taken away and shown again.
        if (manner == Manner.QUIETLY) notifications.cancel(id, COMMON_ID)
        notifications.notify(id, COMMON_ID, notification)
        remember(id, Just(SystemClock.elapsedRealtime(), shown = true, now.takeIf { rings }))
    }

    @Synchronized
    private fun remember(id: String, change: Just) { just[id] = change }

    override fun hide(taskId: String) {
        notifications.cancel(taskId, COMMON_ID)
        remember(taskId, Just(SystemClock.elapsedRealtime(), shown = false, null))
    }

    override fun wakeAt(at: Instant?, rings: Boolean) {
        val wake = taps.act(ReminderReceiver.WAKE)
        val millis = at?.toEpochMilli() ?: return alarms.cancel(wake)
        when {
            // Without the permission Android may hold it back for some minutes. Settings says so.
            Build.VERSION.SDK_INT >= 31 && !alarms.canScheduleExactAlarms() -> alarms.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, millis, wake)
            rings -> alarms.setAlarmClock(AlarmManager.AlarmClockInfo(millis, taps.app()), wake)
            else -> alarms.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, millis, wake)
        }
    }

    private fun action(label: String, action: String, id: String) = Notification.Action.Builder(null, label, taps.act(action, id)).build()

    /**
     * Android fixes the sound of a channel once it exists, so every combination has its own and the ones no longer used go.
     * What the person changes about a channel in the phone's settings stays, because Android remembers it.
     */
    private fun channel(manner: Manner): String {
        val chosen = settings()
        val rings = manner == Manner.RING
        val sound = address(if (rings) chosen.ringtone else chosen.sound, rings)
        val kind = when (manner) { Manner.RING -> "ring"; Manner.NOTIFY -> "remind"; Manner.QUIETLY -> "quiet" }
        val id = if (manner == Manner.QUIETLY) kind else "$kind ${Integer.toHexString("${chosen.vibrate} $sound".hashCode())}"
        if (notifications.getNotificationChannel(id) == null) {
            val (name, importance) = when (manner) {
                Manner.RING -> "Alarms" to NotificationManager.IMPORTANCE_HIGH
                Manner.NOTIFY -> "Reminders" to NotificationManager.IMPORTANCE_HIGH
                Manner.QUIETLY -> "Alarms that rang long enough" to NotificationManager.IMPORTANCE_LOW
            }
            notifications.createNotificationChannel(
                NotificationChannel(id, name, importance).apply {
                    if (manner != Manner.QUIETLY) {
                        val usage = if (rings) AudioAttributes.USAGE_ALARM else AudioAttributes.USAGE_NOTIFICATION
                        setSound(sound, AudioAttributes.Builder().setUsage(usage).setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build())
                        enableVibration(chosen.vibrate)
                        if (rings && chosen.vibrate) vibrationPattern = RINGING_PATTERN
                    }
                },
            )
        }
        // Deleting a channel takes its notifications away, so one that still shows something waits for the next time.
        val used = notifications.activeNotifications.map { it.notification.channelId }
        notifications.notificationChannels.map { it.id }.filter { it.startsWith("$kind ") && it != id && it !in used }.forEach(notifications::deleteNotificationChannel)
        return id
    }

    /** Null for no sound. A chosen sound that is no longer on the phone gives way to the phone's own. */
    private fun address(sound: Sound, rings: Boolean): Uri? = when (sound) {
        Sound.None -> null
        Sound.PhoneDefault -> phoneDefault(context, rings)
        is Sound.Chosen -> sound.address.toUri().takeIf(::isThere) ?: phoneDefault(context, rings)
    }

    private fun isThere(sound: Uri): Boolean = try {
        context.contentResolver.openAssetFileDescriptor(sound, "r").use { it != null }
    } catch (_: IOException) {
        false
    } catch (_: SecurityException) {
        false
    }

    private companion object {
        const val TRY_MILLIS = 60_000L
        val RINGING_PATTERN = longArrayOf(0, 700, 500)
    }
}

/** Identifies a task to Android, which tells two waiting intents apart by this. */
fun taskAddress(id: String): Uri = Uri.fromParts("task", id, null)

/** The phone's own sound. One without an alarm sound falls back to its ringtone. */
fun phoneDefault(context: Context, rings: Boolean): Uri = when {
    !rings -> Settings.System.DEFAULT_NOTIFICATION_URI
    RingtoneManager.getActualDefaultRingtoneUri(context, RingtoneManager.TYPE_ALARM) != null -> Settings.System.DEFAULT_ALARM_ALERT_URI
    else -> Settings.System.DEFAULT_RINGTONE_URI
}
