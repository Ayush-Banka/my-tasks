package app.tidytasks.core.updates

import java.time.Clock
import java.time.Duration
import java.time.Instant
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

/** Why a check or a download did not work out. */
enum class UpdateProblem(val message: String) {
    OFFLINE("There is no internet connection. Connect and try again."),
    SERVER("The update could not be reached just now. Try again in a while."),
    NO_SPACE("The phone is full. Free some space, then try again."),
    NOT_GENUINE("The download was not right, so it was thrown away. Try again."),
    NOT_INSTALLED("The update was not installed. You can try again."),
}

class UpdateException(val problem: UpdateProblem) : Exception(problem.message)

sealed interface UpdateState {
    /** Nothing newer is known. [checked] says that this was just looked up. */
    data class None(val checked: Boolean = false) : UpdateState
    data object Checking : UpdateState
    data class Available(val release: Release) : UpdateState
    data class Downloading(val release: Release, val done: Long) : UpdateState
    /** Downloaded and checked. Android must first be told that this app may install updates. */
    data class NeedsPermission(val release: Release) : UpdateState
    /** Android is showing its own question. */
    data class Installing(val release: Release) : UpdateState
    /** [release] is null when the check itself failed. */
    data class Failed(val problem: UpdateProblem, val release: Release?) : UpdateState
}

/** Where updates come from. Both throw [UpdateException]. */
interface UpdateSource {
    /** The newest version there is, or null when nothing has been put there yet. */
    suspend fun newest(): Release?

    /** Fetches the file and keeps it only if it is the right one for this app: complete, newer and signed by the same key. */
    suspend fun download(release: Release, onProgress: (Long) -> Unit)
}

/** Hands a downloaded file to Android, which asks the person before it changes anything. */
interface UpdateInstaller {
    fun mayInstall(): Boolean
    fun openPermission()

    /** Throws [UpdateException]. How it ended comes back through [Updates.installFailed]; success restarts the app. */
    suspend fun install(release: Release)
}

/** What must be remembered between days. */
interface UpdateMemory {
    var checkedAt: Instant?
    /** "Later" was pressed for this version at this moment. */
    var laterCode: Long
    var laterAt: Instant?
}

/**
 * Looks for a newer version when the app is opened and takes it as far as Android's own question.
 *
 * Nothing is downloaded until the person asks for it, and nothing about them or their tasks is ever sent.
 */
class Updates(
    private val current: Long, private val source: UpdateSource, private val installer: UpdateInstaller,
    private val memory: UpdateMemory, private val clock: Clock, private val scope: CoroutineScope,
) {
    private val _state = MutableStateFlow<UpdateState>(UpdateState.None())
    val state: StateFlow<UpdateState> get() = _state

    private val _banner = MutableStateFlow(false)

    /** Whether to offer the update on the main pages. "Later" puts it away for a day; Settings always shows it. */
    val banner: StateFlow<Boolean> get() = _banner

    private var work: Job? = null

    /** Call when the app comes to the front. Quiet about problems, because nobody asked, and not more than once an hour. */
    fun checkQuietly() {
        if (_state.value is UpdateState.NeedsPermission || _state.value is UpdateState.Installing) return
        val last = memory.checkedAt
        val now = clock.instant()
        // A clock that was set back must not stop the checks for good.
        if (last != null && last <= now && last > now - PAUSE) return
        check(asked = false)
    }

    fun check(asked: Boolean = true) {
        if (busy) return
        val before = _state.value
        if (asked) _state.value = UpdateState.Checking
        work = scope.launch {
            _state.value = try {
                val release = source.newest()
                val newer = release != null && release.code > current
                val offered = newer && (asked || !putAway(release))
                // Until it is installed or put away, every new start of the app looks again, so that the offer comes back.
                memory.checkedAt = if (offered) null else clock.instant()
                _banner.value = offered
                if (newer) {
                    UpdateState.Available(release)
                } else {
                    UpdateState.None(checked = asked)
                }
            } catch (e: UpdateException) {
                if (asked) UpdateState.Failed(e.problem, null) else before
            }
        }
    }

    private val busy: Boolean get() = work?.isActive == true

    private fun putAway(release: Release): Boolean {
        val at = memory.laterAt ?: return false
        val now = clock.instant()
        return memory.laterCode == release.code && at <= now && at > now - DAY
    }

    /** Downloads what is on offer, then installs it. */
    fun update() {
        val release = release() ?: return
        if (busy) return
        _banner.value = true
        _state.value = UpdateState.Downloading(release, 0)
        work = scope.launch {
            try {
                source.download(release) { _state.value = UpdateState.Downloading(release, it) }
                if (installer.mayInstall()) install(release) else _state.value = UpdateState.NeedsPermission(release)
            } catch (e: UpdateException) {
                _state.value = UpdateState.Failed(e.problem, release)
            } catch (e: CancellationException) {
                _state.value = UpdateState.Available(release)
                throw e
            }
        }
    }

    /** Android may answer before this returns, so its answer must find the state already in place. */
    private suspend fun install(release: Release) {
        _state.value = UpdateState.Installing(release)
        installer.install(release)
    }

    fun openPermission() = installer.openPermission()

    /** Call when the app comes to the front: the person may be back from allowing it. */
    fun resume() {
        val waiting = _state.value as? UpdateState.NeedsPermission ?: return
        if (busy || !installer.mayInstall()) return
        work = scope.launch {
            try { install(waiting.release) } catch (e: UpdateException) { _state.value = UpdateState.Failed(e.problem, waiting.release) }
        }
    }

    /** Android did not install it, because the person said no or because something was wrong. */
    fun installFailed(problem: UpdateProblem = UpdateProblem.NOT_INSTALLED) {
        val release = release() ?: return
        _state.value = UpdateState.Failed(problem, release)
    }

    fun cancel() { work?.cancel() }

    fun later() {
        val release = release() ?: return
        memory.laterCode = release.code
        memory.laterAt = clock.instant()
        memory.checkedAt = clock.instant()
        _banner.value = false
    }

    private fun release(): Release? = when (val s = _state.value) {
        is UpdateState.Available -> s.release
        is UpdateState.Downloading -> s.release
        is UpdateState.NeedsPermission -> s.release
        is UpdateState.Installing -> s.release
        is UpdateState.Failed -> s.release
        else -> null
    }

    private companion object {
        val PAUSE: Duration = Duration.ofHours(1)
        val DAY: Duration = Duration.ofHours(24)
    }
}
