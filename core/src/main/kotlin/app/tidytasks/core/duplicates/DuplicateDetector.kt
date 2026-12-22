package app.tidytasks.core.duplicates

import app.tidytasks.core.model.KeptPair
import app.tidytasks.core.model.Task
import app.tidytasks.core.model.TaskFields
import app.tidytasks.core.rules.normalise
import java.security.MessageDigest

/** Finds duplicates by comparing text and context on the phone. It has no notion of meaning. */
interface DuplicateDetector {
    /** Active tasks that look like [candidate], best match first. [ignoreId] is the task being edited. */
    fun matches(candidate: TaskFields, ignoreId: String? = null): List<Match>

    /** Everything worth reviewing, leaving out pairs the person chose to keep while their content is unchanged. */
    fun review(kept: Collection<KeptPair>): List<DuplicateItem>
}

/** The content a "keep both" decision depends on. It changes when the title, notes, date, time or project does. */
fun contentKey(task: Task): String {
    val context = Context(task.fields)
    val parts = listOf(normalise(task.title), normalise(task.notes), context.date, context.time, context.projectId)
    // Each part carries its length, so text cannot move from one field to the next and give the same key.
    val content = parts.joinToString("") { part -> part?.toString()?.let { "${it.length}:$it" } ?: "-" }
    return MessageDigest.getInstance("SHA-256").digest(content.toByteArray()).joinToString("") { byte ->
        (byte.toInt() and 0xff).toString(16).padStart(2, '0')
    }
}

/** Builds a detector over the active tasks in [tasks]; completed and deleted ones are ignored. */
fun duplicateDetector(tasks: Collection<Task>): DuplicateDetector = IndexedDetector(TaskIndex(tasks))

private class IndexedDetector(private val index: TaskIndex) : DuplicateDetector {
    override fun matches(candidate: TaskFields, ignoreId: String?): List<Match> {
        val title = TitleText(candidate.title)
        if (title.normalised.isEmpty()) return emptyList()
        val subject = Subject(candidate, title)
        return index.near(title).asSequence()
            .flatMap { it.slotsNear(subject.context.date) }
            .filter { it.context.allows(subject.context) }
            .flatMap { it.entries }
            .filter { it.task.id != ignoreId }
            .mapNotNull { entry -> compare(subject, entry)?.let { entry to it } }
            .sortedWith(BEST_FIRST)
            .map { (entry, verdict) -> Match(entry.task, verdict.level, verdict.reasons) }
            .toList()
    }

    override fun review(kept: Collection<KeptPair>): List<DuplicateItem> = Review(index, kept).items()
}

private val BEST_FIRST: Comparator<Pair<Entry, Verdict>> =
    compareBy<Pair<Entry, Verdict>> { it.second.level }
        .thenBy { SAME_TITLE !in it.second.reasons }
        .thenBy { it.second.reasons.size }
        .thenBy { it.first.rank }
