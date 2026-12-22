package app.tidytasks.core.store

import app.tidytasks.core.data.TaskRepository
import app.tidytasks.core.model.Problem
import app.tidytasks.core.model.TaskDraft
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.launch

/** Saves the unfinished task as it is typed. When typing is faster than saving, only the latest text is saved. */
internal class Drafts(private val repository: TaskRepository, scope: CoroutineScope) {
    /** Null once there is nothing unfinished. */
    private class Unfinished(val draft: TaskDraft?)

    private val waiting = Channel<Unfinished>(Channel.CONFLATED)

    @Volatile
    private var latest: Unfinished? = null

    init {
        scope.launch { for (unfinished in waiting) write(unfinished.draft) }
    }

    fun save(draft: TaskDraft?) {
        val unfinished = Unfinished(draft)
        latest = unfinished
        waiting.trySend(unfinished)
    }

    suspend fun load(): TaskDraft? {
        latest?.let { return it.draft }
        return try {
            repository.loadDraft()
        } catch (_: Problem) {
            // Opening the tasks fails for the same reason, and that is already on the screen.
            null
        }
    }

    private suspend fun write(draft: TaskDraft?) {
        try {
            repository.saveDraft(draft)
        } catch (_: Problem) {
            // Not worth interrupting anyone's typing: the text is still on the screen, and saving the task will say so.
        }
    }
}
