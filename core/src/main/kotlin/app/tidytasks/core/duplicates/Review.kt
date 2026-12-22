package app.tidytasks.core.duplicates

import app.tidytasks.core.model.KeptPair
import app.tidytasks.core.model.TaskPair

/** An undated task that matches more dated tasks than this belongs to a repeating series, not to one of them. */
private const val SERIES = 3

/** How many newer tasks one task is paired with. More of them appear once these have been dealt with. */
private const val PARTNERS = 10

/** Works out the review list for one [index]. Used once and then thrown away. */
internal class Review(private val index: TaskIndex, kept: Collection<KeptPair>) {
    private val sets: List<List<Entry>> = index.groups.flatMap { it.allSlots }.flatMap { it.sets }
    private val kept: Set<TaskPair> = stillKept(kept)
    private val seriesByUndated = HashMap<Pair<Int, Int>, Boolean>()

    fun items(): List<DuplicateItem> {
        val found = sameItems() + possibleItems()
        val rank = index.entries.associate { it.task.id to it.rank }
        return found.sortedWith(
            compareBy<DuplicateItem> { it.level }.thenBy { rank.getValue(it.tasks[0].id) }.thenBy { rank.getValue(it.tasks[1].id) },
        )
    }

    /** A decision counts only while both tasks still say what they said when it was made. */
    private fun stillKept(kept: Collection<KeptPair>): Set<TaskPair> {
        if (kept.isEmpty()) return emptySet()
        val tasks = index.entries.associate { it.task.id to it.task }
        val keys = HashMap<String, String?>()
        fun keyOf(id: String) = keys.getOrPut(id) { tasks[id]?.let(::contentKey) }
        return kept.filter { it.firstKey == keyOf(it.pair.first) && it.secondKey == keyOf(it.pair.second) }.mapTo(HashSet()) { it.pair }
    }

    private fun isKept(a: Entry, b: Entry) = kept.isNotEmpty() && TaskPair.of(a.task.id, b.task.id) in kept

    private fun sameItems(): List<DuplicateItem> {
        val setOf = HashMap<String, Int>()
        if (kept.isNotEmpty()) sets.forEachIndexed { number, set -> set.forEach { setOf[it.task.id] = number } }
        val touched = kept.mapNotNullTo(HashSet()) { pair -> setOf[pair.first]?.takeIf { it == setOf[pair.second] } }
        return sets.withIndex().filter { it.value.size > 1 }.flatMap { (number, set) ->
            if (number in touched) undecidedPairs(set) else listOf(item(set, Verdict(MatchLevel.SAME, sameReasons(set))))
        }
    }

    private fun undecidedPairs(set: List<Entry>): List<DuplicateItem> = set.flatMapIndexed { at, entry ->
        set.asSequence().drop(at + 1).filter { !isKept(entry, it) }.take(PARTNERS)
            .map { item(listOf(entry, it), Verdict(MatchLevel.SAME, sameReasons(listOf(entry, it)))) }.toList()
    }

    /** Each set is represented by its oldest task, so a set and a lookalike give one item and not many. */
    private fun possibleItems(): List<DuplicateItem> {
        val near = HashMap<Int, Collection<TitleGroup>>()
        return sets.map { it.first() }.flatMap { entry ->
            val own = index.groupOf(entry.title)!!
            near.getOrPut(own.number) { index.near(entry.title) }.asSequence()
                .flatMap { group -> newerPartners(entry, own, group) }
                .take(PARTNERS)
                .toList()
        }
    }

    private fun newerPartners(entry: Entry, own: TitleGroup, group: TitleGroup): Sequence<DuplicateItem> =
        slotsToCheck(entry, own, group).filter { entry.context.allows(it.context) }.flatMap { slot ->
            newerThan(entry, slot.sets).mapNotNull { set ->
                val other = set.first()
                val verdict = verdictBetweenSets(entry, other)
                if (verdict == null || isKept(entry, other) || isSeriesPair(entry, own, other, group)) null
                else item(listOf(entry, other), verdict)
            }
        }

    private fun slotsToCheck(entry: Entry, own: TitleGroup, group: TitleGroup): Sequence<Slot> = when {
        entry.context.date == null && isSeries(entry, own, group) -> group.undated.asSequence()
        // Under one title every undated task in a slot meets the same dated ones, so one answer covers the slot.
        entry.context.date != null && own === group ->
            group.slotsNear(entry.context.date).filterNot { it.context.date == null && isSeries(it.entries.first(), own, own) }
        else -> group.slotsNear(entry.context.date)
    }

    /** Sets are in order of their oldest task, so the ones to skip are found without looking at each. */
    private fun newerThan(entry: Entry, sets: List<List<Entry>>): Sequence<List<Entry>> {
        val from = sets.binarySearch { it.first().rank.compareTo(entry.rank + 1) }.let { if (it >= 0) it else -it - 1 }
        return sets.subList(from, sets.size).asSequence()
    }

    /** Two sets only share a slot when its notes conflict, and then empty notes no longer make a task "the same". */
    private fun verdictBetweenSets(a: Entry, b: Entry): Verdict? =
        compare(a, b)?.let { if (it.level == MatchLevel.SAME) Verdict(MatchLevel.POSSIBLE, listOf(SAME_TITLE, NOTES_DIFFER)) else it }

    private fun isSeriesPair(a: Entry, groupA: TitleGroup, b: Entry, groupB: TitleGroup): Boolean =
        a.context.date != null && b.context.date == null && isSeries(b, groupB, groupA)

    /** Whether the [undated] task of group [own] matches too many dated tasks that share the title of [dated]. */
    private fun isSeries(undated: Entry, own: TitleGroup, dated: TitleGroup): Boolean =
        seriesByUndated.getOrPut(undated.rank to dated.number) {
            dated.dated.filter { undated.context.allows(it.context) }
                .flatMap { it.sets }
                .filter { own === dated || compare(undated, it.first()) != null }
                .take(SERIES + 1).count() > SERIES
        }

    private fun item(entries: List<Entry>, verdict: Verdict) = DuplicateItem(entries.map { it.task }, verdict.level, verdict.reasons)
}
