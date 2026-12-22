package app.tidytasks.reminders

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import app.tidytasks.TidyTasksApp
import app.tidytasks.core.store.AppState
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Woken by the alarm clock, by an answer to a reminder, and by whatever makes Android forget its alarms or changes what time
 * it is. Only this app and Android itself can reach it.
 */
class ReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val app = context.applicationContext as TidyTasksApp
        val finished = goAsync()
        app.scope.launch {
            // Android allows about ten seconds. What is not done by then is caught up on the next time.
            try { withTimeoutOrNull(LONGEST_MILLIS) { app.answer(intent.action, intent.data?.schemeSpecificPart) } } finally { finished.finish() }
        }
    }

    companion object {
        const val WAKE = "app.tidytasks.WAKE"

        /** The time has changed what widgets should show. */
        const val LOOK = "app.tidytasks.LOOK"
        const val DONE = "app.tidytasks.DONE"
        const val NOT_DONE = "app.tidytasks.NOT_DONE"
        const val AGAIN = "app.tidytasks.AGAIN"
        const val STOP = "app.tidytasks.STOP"
        private const val LONGEST_MILLIS = 9_000L
    }
}

/** Carries out an answer to a reminder, or without one just brings everything in line with the time. */
suspend fun TidyTasksApp.answer(action: String?, id: String?) {
    if (id == TRY) return notifications.hide(TRY)
    val ready = store.state.first { it is AppState.Ready } as AppState.Ready
    when (action.takeIf { id != null }) {
        ReminderReceiver.DONE -> {
            notifications.hide(id.orEmpty())
            store.complete(id.orEmpty())
            store.state.first { it is AppState.Ready && it.tasks[id]?.isActive != true }
            catchUp()
        }
        ReminderReceiver.NOT_DONE -> {
            store.reopen(id.orEmpty())
            store.state.first { it is AppState.Ready && it.tasks[id]?.isCompleted != true }
            catchUp()
        }
        ReminderReceiver.AGAIN -> reminders.again(id.orEmpty(), ready.tasks, ready.settings.reminders)
        ReminderReceiver.STOP -> reminders.stop(id.orEmpty())
        else -> {
            // Waits for it, because Android may put the app to sleep as soon as this returns.
            store.refresh()
            catchUp()
        }
    }
}
