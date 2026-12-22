package app.tidytasks.core.store

import app.tidytasks.core.model.Problem
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.async
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** What is being done and to what. Two equal actions are the same press of the same button. */
internal data class Action(val name: String, val about: Any? = null)

/**
 * Runs changes one at a time in [scope], so a screen that goes away cannot cut one short between being
 * stored and being shown.
 */
internal class Actions(private val scope: CoroutineScope, private val turn: Mutex) {
    private val running = ConcurrentHashMap<Action, Deferred<SaveResult>>()

    /** Runs [change] after any change already waiting. If the same [action] is running, its result is shared instead. */
    fun once(action: Action, change: suspend () -> Unit): Deferred<SaveResult> {
        val mine = scope.async(start = CoroutineStart.LAZY) {
            try {
                turn.withLock { change() }
                SaveResult.Saved
            } catch (problem: Problem) {
                SaveResult.NotSaved(problem)
            } finally {
                running.remove(action)
            }
        }
        val earlier = running.putIfAbsent(action, mine)
        if (earlier != null) {
            mine.cancel()
            return earlier
        }
        mine.start()
        return mine
    }
}
