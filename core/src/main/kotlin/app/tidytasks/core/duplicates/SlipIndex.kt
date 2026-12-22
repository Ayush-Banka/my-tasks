package app.tidytasks.core.duplicates

import java.util.concurrent.ConcurrentHashMap

/**
 * Finds titles that may be one slip apart without comparing every title with every other.
 *
 * Each title is filed once per word that could hold a typo, under a hash of its other words and that word's
 * first letter. The hash and the title's number share one Long, so a sorted array is the whole table. A hash can
 * collide, so results are only suggestions; [titleReason] decides.
 */
internal class SlipIndex(private val titles: List<TitleText>) {
    private val keys: LongArray = titles.flatMapIndexed { number, title ->
        slipPositions(title).map { key(title, it) or number.toLong() }
    }.toLongArray().apply { sort() }

    private val crowded = ConcurrentHashMap<Long, Map<String, List<Int>>>()

    /** The numbers of titles worth comparing with [title]. */
    fun near(title: TitleText): List<Int> = slipPositions(title).flatMap { position ->
        val key = key(title, position)
        val range = firstAtLeast(key) until firstAtLeast(key + NUMBERS)
        if (range.count() <= CROWD) range.map(::numberAt) else nearInCrowd(key, range, position, title.words[position].text)
    }

    /** Many titles can differ in the same word ("Call …"). They are then also filed by that word's near spellings. */
    private fun nearInCrowd(key: Long, range: IntRange, position: Int, word: String): List<Int> {
        val bySpelling = crowded.getOrPut(key) {
            range.map(::numberAt)
                .flatMap { number -> nearSpellings(titles[number].words.getOrNull(position)?.text.orEmpty()).map { it to number } }
                .groupBy({ it.first }, { it.second })
        }
        return nearSpellings(word).flatMap { bySpelling[it].orEmpty() }
    }

    private fun numberAt(index: Int): Int = (keys[index] and (NUMBERS - 1)).toInt()

    private fun firstAtLeast(key: Long): Int {
        val found = keys.binarySearch(key)
        return if (found >= 0) found else -found - 1
    }

    private companion object {
        /** The low 24 bits hold the title's number, which allows 16 million titles. */
        const val NUMBERS = 1L shl 24
        const val CROWD = 16

        fun slipPositions(title: TitleText): List<Int> = title.words.indices.filter { canHoldSlip(title.words[it].text) }

        fun key(title: TitleText, position: Int): Long {
            var hash = position.toLong()
            title.words.forEachIndexed { index, word ->
                hash = mix(hash, if (index == position) word.text[0].code else word.text.hashCode())
                hash = mix(hash, word.marks.hashCode())
            }
            return hash and (NUMBERS - 1).inv()
        }

        fun mix(hash: Long, value: Int): Long {
            val mixed = (hash xor value.toLong()) * -0x61c8864680b583ebL
            return mixed xor (mixed ushr 32)
        }

        /** Two words one slip apart always share an entry: either word itself, or both with one letter left out. */
        fun nearSpellings(word: String): Set<String> = word.indices.mapTo(hashSetOf(word)) { word.removeRange(it, it + 1) }
    }
}
