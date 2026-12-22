package app.tidytasks

import android.app.Application
import android.content.res.Configuration
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import app.tidytasks.core.data.SqliteTaskRepository
import app.tidytasks.core.model.ReminderSettings
import app.tidytasks.core.reminders.Reminders
import app.tidytasks.core.store.AppState
import app.tidytasks.core.store.DefaultTaskStore
import app.tidytasks.core.store.TaskStore
import app.tidytasks.core.updates.Updates
import app.tidytasks.reminders.Notifications
import app.tidytasks.reminders.SavedReminderMemory
import app.tidytasks.updates.Download
import app.tidytasks.updates.Installer
import app.tidytasks.updates.SavedUpdateMemory
import app.tidytasks.updates.updateFolder
import app.tidytasks.widgets.Widgets
import java.time.Clock
import java.time.ZoneId
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.distinctUntilChangedBy
import kotlinx.coroutines.flow.filterIsInstance
import kotlinx.coroutines.launch

/** Puts the pieces together once per process, so rotating the screen never reopens the database. */
class TidyTasksApp : Application() {
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val clock = Clock.systemUTC()

    // Read each time rather than once: Android updates this when the phone changes timezone.
    private val zone = { ZoneId.systemDefault() }

    val store: TaskStore by lazy {
        val file = getDatabasePath("tasks.db").apply { parentFile?.mkdirs() }
        DefaultTaskStore(SqliteTaskRepository(BundledSQLiteDriver(), file.path, Dispatchers.IO), clock, zone, scope).also { it.start() }
    }

    private val ready: AppState.Ready? get() = store.state.value as? AppState.Ready

    val notifications by lazy { Notifications(this) { ready?.settings?.reminders ?: ReminderSettings() } }
    val reminders by lazy { Reminders(notifications, SavedReminderMemory(this), clock, zone) }
    val updates: Updates by lazy {
        val current = packageManager.getPackageInfo(packageName, 0).longVersionCode
        Updates(current, Download(this), Installer(this) { phone.show(it) }, SavedUpdateMemory(this), clock, scope)
    }
    val phone: AndroidPhone by lazy { AndroidPhone(this, scope, notifications, updates) }
    private val widgets by lazy { Widgets(this) }

    /** Runs for every way the app is started: opened, woken by a reminder, or because a widget was put on the home screen. */
    override fun onCreate() {
        super.onCreate()
        scope.launch {
            store.state.filterIsInstance<AppState.Ready>().distinctUntilChangedBy { listOf(it.tasks, it.projects, it.settings, it.now) }.collect { catchUp() }
        }
        // Left over from the update that brought this version, or from one that was never installed.
        scope.launch(Dispatchers.IO) { updateFolder(this@TidyTasksApp).listFiles()?.forEach { if (it.lastModified() < clock.millis() - OLD_MILLIS) it.delete() } }
    }

    /** Brings reminders and widgets in line with the tasks and the time. */
    fun catchUp() {
        val now = ready ?: return
        reminders.sync(now.tasks, now.settings.reminders)
        widgets.show(now)
    }

    /** Phones before Android 12 cannot change the colours of a widget by themselves, and the size of text changes what fits. */
    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        drawWidgets()
    }

    fun drawWidgets() { ready?.let(widgets::show) }

    private companion object { const val OLD_MILLIS = 24 * 60 * 60 * 1000L }
}
