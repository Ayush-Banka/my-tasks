package app.tidytasks.reminders

import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import app.tidytasks.PhoneParts
import app.tidytasks.TidyTasksApp
import app.tidytasks.core.model.Settings
import app.tidytasks.core.store.AppState
import app.tidytasks.matchSystemBars
import app.tidytasks.ui.ringing.Ringing
import app.tidytasks.ui.ringing.RingingRoot
import java.time.LocalDateTime
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Lights up the phone while a reminder rings, over the lock screen too. The sound belongs to the notification, so this page
 * can come and go without it stopping; it closes by itself once nothing rings any more.
 */
class RingingActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setShowWhenLocked(true)
        setTurnScreenOn(true)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        enableEdgeToEdge()
        val app = application as TidyTasksApp
        setContent {
            val state by app.store.state.collectAsState()
            var now by remember { mutableStateOf(LocalDateTime.now()) }
            // When two ring at once, the next one follows when the first is answered.
            var id by remember { mutableStateOf(app.notifications.ringing().firstOrNull()) }
            LaunchedEffect(Unit) {
                while (true) {
                    now = LocalDateTime.now()
                    id = app.notifications.ringing().firstOrNull()
                    if (id == null) finishAndRemoveTask()
                    delay(LOOK_AGAIN_MILLIS)
                }
            }
            val ready = state as? AppState.Ready
            val task = ready?.tasks?.get(id)
            val project = ready?.projects?.get(task?.projectId)?.name
            val ringing = if (id == TRY) Ringing("This is how an alarm rings", null) else Ringing(task?.title ?: "A task is due", project)
            fun answer(action: String) {
                val about = id ?: return finishAndRemoveTask()
                app.scope.launch { app.answer(action, about) }
                id = app.notifications.ringing().firstOrNull { it != about }
                if (id == null) finishAndRemoveTask()
            }
            PhoneParts(app.phone) {
                RingingRoot(
                    ringing, now, ready?.settings ?: Settings(), isSystemInDarkTheme(),
                    onDone = { answer(ReminderReceiver.DONE) }, onAgain = { answer(ReminderReceiver.AGAIN) }, onStop = { answer(ReminderReceiver.STOP) },
                    onDarkChange = ::matchSystemBars,
                )
            }
        }
    }

    private companion object { const val LOOK_AGAIN_MILLIS = 500L }
}
