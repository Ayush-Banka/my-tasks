package app.tidytasks

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import app.tidytasks.reminders.ReminderReceiver
import app.tidytasks.reminders.taskAddress

/**
 * What a tap on a notification or a widget does. Each names the part of this app it goes to and cannot be changed by whoever
 * holds it.
 */
class Taps(private val context: Context) {
    fun open(intent: Intent): PendingIntent = PendingIntent.getActivity(context, 0, intent, FLAGS)
    fun app(): PendingIntent = open(Intent(context, MainActivity::class.java))
    fun today(): PendingIntent = open(MainActivity.openToday(context))
    fun add(): PendingIntent = open(MainActivity.addTask(context))
    fun task(id: String): PendingIntent = open(MainActivity.openTask(context, id))

    /** One of the actions of [ReminderReceiver], about the task with [id] or about none. */
    fun act(action: String, id: String? = null): PendingIntent {
        val intent = Intent(context, ReminderReceiver::class.java).setAction(action).setData(id?.let(::taskAddress))
        return PendingIntent.getBroadcast(context, 0, intent, FLAGS)
    }

    private companion object { const val FLAGS = PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT }
}
