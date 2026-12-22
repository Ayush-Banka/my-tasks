package app.tidytasks.core.store

import app.tidytasks.core.model.Problem
import app.tidytasks.core.model.Task
import java.text.BreakIterator
import java.util.Locale
import java.util.concurrent.atomic.AtomicLong
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/** The latest thing the store has to say. A new notice replaces the one before it. */
internal class Notices {
    private val ids = AtomicLong()
    private val current = MutableStateFlow<Notice?>(null)
    val latest: StateFlow<Notice?> = current.asStateFlow()

    fun say(text: String, undo: Undo? = null) {
        current.value = Notice(ids.incrementAndGet(), text, undo)
    }

    /** With [undo] when that is what failed and it can be tried again. */
    fun report(problem: Problem, undo: Undo? = null) {
        current.value = Notice(ids.incrementAndGet(), problem.message, undo, isProblem = true)
    }

    fun dismiss(id: Long) = current.update { if (it?.id == id) null else it }
}

private const val LONGEST_TITLE = 40

internal fun quoted(title: String): String = "“${shortened(title)}”"

/** Cut between whole characters as a person sees them, so an emoji made of several parts is never split. */
internal fun shortened(title: String): String {
    val characters = BreakIterator.getCharacterInstance(Locale.ROOT).apply { setText(title) }
    var cut = 0
    repeat(LONGEST_TITLE - 1) {
        val next = characters.next()
        if (next == BreakIterator.DONE) return title
        cut = next
    }
    // There is room for exactly one more: the last character, or the mark that says something was left out.
    val last = characters.next()
    return if (last == BreakIterator.DONE || last == title.length) title else title.substring(0, cut).trimEnd() + "…"
}

internal fun taskCount(count: Int): String = if (count == 1) "1 task" else "$count tasks"

/** The title when there is one task, otherwise how many there are. */
internal fun named(tasks: List<Task>): String = tasks.singleOrNull()?.let { quoted(it.title) } ?: taskCount(tasks.size)
