package app.tidytasks.core.duplicates

import app.tidytasks.core.model.Task
import java.time.LocalDate

/** Tasks that agree on title, project, date and time, oldest first. */
internal class Slot(val group: TitleGroup, val context: Context) {
    val entries = mutableListOf<Entry>()

    /** Tasks that count as the same. With conflicting notes, only tasks with identical notes do. */
    val sets: List<List<Entry>> by lazy {
        if (entries.size == 1) return@lazy listOf(entries)
        val differentNotes = entries.mapNotNullTo(mutableSetOf()) { entry -> entry.notes.ifEmpty { null } }.size
        if (differentNotes < 2) listOf(entries) else entries.groupBy { it.notes }.values.toList()
    }
}

/** Every active task with one title, filed by date so that a title used on many days stays cheap to look up. */
internal class TitleGroup(val number: Int, val title: TitleText) {
    private val slots = LinkedHashMap<Context, Slot>()
    private val byDate = LinkedHashMap<LocalDate?, MutableList<Slot>>()

    fun add(entry: Entry) {
        slots.getOrPut(entry.context) {
            Slot(this, entry.context).also { byDate.getOrPut(entry.context.date) { mutableListOf() }.add(it) }
        }.entries.add(entry)
    }

    val allSlots: Collection<Slot> get() = slots.values
    val undated: List<Slot> get() = byDate[null].orEmpty()
    val dated: Sequence<Slot> get() = byDate.asSequence().filter { it.key != null }.flatMap { it.value }

    /** Slots whose date does not rule out [date]: the same day and undated, or everything when [date] is null. */
    fun slotsNear(date: LocalDate?): Sequence<Slot> =
        undated.asSequence() + if (date == null) dated else byDate[date].orEmpty().asSequence()
}

/** Lookup tables over the active tasks, built once and never changed. */
internal class TaskIndex(tasks: Collection<Task>) {
    /** Oldest first. */
    val entries: List<Entry>
    val groups: List<TitleGroup>

    private val byTitle = HashMap<String, TitleGroup>()
    private val byCore: Map<String, List<TitleGroup>>
    private val slips: SlipIndex

    init {
        val titles = HashMap<String, TitleText>()
        entries = tasks.filter { it.isActive }.distinctBy { it.id }
            .sortedWith(compareBy<Task> { it.createdAt }.thenBy { it.id })
            .mapIndexed { rank, task -> Entry(task, rank, titles.getOrPut(task.title) { TitleText(task.title) }) }
        val found = mutableListOf<TitleGroup>()
        for (entry in entries) {
            byTitle.getOrPut(entry.title.normalised) { TitleGroup(found.size, entry.title).also(found::add) }.add(entry)
        }
        groups = found
        byCore = groups.groupBy { coreWords(it.title) }
        slips = SlipIndex(groups.map { it.title })
    }

    fun groupOf(title: TitleText): TitleGroup? = byTitle[title.normalised]

    /** Groups worth comparing with [title]: its own first, then those that may be similar. */
    fun near(title: TitleText): Collection<TitleGroup> = LinkedHashSet<TitleGroup>().apply {
        groupOf(title)?.let(::add)
        addAll(byCore[coreWords(title)].orEmpty())
        slips.near(title).mapTo(this) { groups[it] }
    }

    /** Equal for titles that differ in punctuation, order or small words, so one lookup covers those rules. */
    private fun coreWords(title: TitleText): String {
        val all = title.words.map { it.text }
        return all.filter { it !in FILLER_WORDS }.ifEmpty { all }.sorted().joinToString(" ")
    }
}
