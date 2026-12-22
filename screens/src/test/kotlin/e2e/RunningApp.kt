package e2e

import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import app.tidytasks.core.data.SqliteTaskRepository
import app.tidytasks.core.store.AppState
import app.tidytasks.core.store.DefaultTaskStore
import java.io.File
import java.time.Clock
import java.time.Instant
import java.time.ZoneId
import java.time.ZoneOffset
import java.util.concurrent.Executors
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking

/** A clock the test sets by hand. */
class TestClock(var time: Instant) : Clock() {
    override fun instant(): Instant = time
    override fun getZone(): ZoneId = ZoneOffset.UTC
    override fun withZone(zone: ZoneId): Clock = this
}

/**
 * One run of the app: the same storage, rules and state holder the phone uses, on a real database file.
 * [stop] ends it the way closing the app does, so a second [RunningApp] on the same file is a restart.
 */
class RunningApp(file: File, clock: Clock, zone: ZoneId) {
    private val thread = Executors.newSingleThreadExecutor().asCoroutineDispatcher()
    private val scope = CoroutineScope(SupervisorJob() + thread)
    private val repository = SqliteTaskRepository(BundledSQLiteDriver(), file.path, Dispatchers.IO)
    val store = DefaultTaskStore(repository, clock, { zone }, scope).also { it.start() }

    val ready: AppState.Ready get() = store.state.value as AppState.Ready

    /** Waits until the tasks are loaded and the duplicate check has finished. */
    fun awaitChecked(): AppState.Ready = runBlocking {
        store.state.first { it is AppState.Failed || it is AppState.Ready && it.duplicates != null }
        ready
    }

    fun stop() {
        scope.cancel()
        runBlocking { repository.close() }
        thread.close()
    }
}
