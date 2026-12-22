package app.tidytasks.core.store

import app.tidytasks.core.duplicates.DuplicateDetector
import app.tidytasks.core.duplicates.DuplicateItem
import app.tidytasks.core.model.KeptPair
import app.tidytasks.core.model.Task
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Looks for duplicates off the main thread. Tasks are never held back while it works. */
internal class DuplicateChecks(
    private val scope: CoroutineScope,
    private val compute: CoroutineDispatcher,
    private val detectorFor: (Collection<Task>) -> DuplicateDetector,
) {
    private var version: Map<String, Task>? = null
    private var detector: Deferred<DuplicateDetector>? = null
    private var checking: Job? = null

    /** One detector is built per version of the tasks. A version is one map object: every change makes a new map. */
    suspend fun <T> ask(tasks: Map<String, Task>, question: (DuplicateDetector) -> T): T {
        val detector = detector(tasks).await()
        return withContext(compute) { question(detector) }
    }

    /** Replaces any check still going on, so only the latest one reports to [found]. */
    @Synchronized
    fun review(tasks: Map<String, Task>, kept: Collection<KeptPair>, found: suspend (List<DuplicateItem>) -> Unit) {
        checking?.cancel()
        checking = scope.launch { found(ask(tasks) { it.review(kept) }) }
    }

    @Synchronized
    private fun detector(tasks: Map<String, Task>): Deferred<DuplicateDetector> {
        detector?.takeIf { version === tasks }?.let { return it }
        return scope.async(compute) { detectorFor(tasks.values) }.also {
            version = tasks
            detector = it
        }
    }
}
