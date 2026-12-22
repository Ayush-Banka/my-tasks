package app.tidytasks.core.duplicates

import java.lang.Character.UnicodeScript

internal const val SAME_TITLE = "Same title"

private const val MIN_SLIP_LETTERS = 5
private const val MIN_SLIP_LETTERS_ALONE = 7
private const val MAX_REORDERED_WORDS = 3

/**
 * Words that have a neighbour of the same kind one letter away, so a difference is never treated as a typo:
 * months and weekdays, numbers, and months and weekdays in other languages that differ by one letter.
 * Shorter ones, such as "June" and "Tue", are already ruled out by their length.
 */
private val NEVER_A_SLIP: Set<String> = """
    january february march april august september october november december
    monday tuesday wednesday thursday friday saturday sunday thurs
    three seven eight fourth fifth sixth seventh eighth ninth tenth forty fifty sixty seventy eighty ninety
    junio julio junho julho iunie iulie junij julij június július jūnijs jūlijs tirsdag torsdag
    ιούνιος ιούλιος ιουνίου ιουλίου
""".trim().split(Regex("\\s+")).toSet()

/** Why two titles look alike, as a sentence that can be checked by reading them, or null if they do not. */
internal fun titleReason(a: TitleText, b: TitleText): String? = when {
    a.normalised == b.normalised -> SAME_TITLE
    differInPunctuation(a.words, b.words) -> "Titles differ only in punctuation"
    differInOrder(a.words, b.words) -> "Same words in a different order"
    differInFillers(a.words, b.words) -> "Titles differ only in small words like “the” or “to”"
    else -> slipIndex(a.words, b.words)?.let { "One letter apart: “${a.wordAsTyped(it)}” and “${b.wordAsTyped(it)}”" }
}

private fun sameWord(a: Word, b: Word): Boolean = a.text == b.text && a.marks == b.marks

private inline fun allPairs(a: List<Word>, b: List<Word>, same: (Word, Word) -> Boolean): Boolean =
    a.size == b.size && a.indices.all { same(a[it], b[it]) }

private fun differInPunctuation(a: List<Word>, b: List<Word>): Boolean = allPairs(a, b) { x, y -> x.text == y.text }

/** The order of numbers has to agree: "2 to 3" is not "3 to 2". */
private fun differInOrder(a: List<Word>, b: List<Word>): Boolean =
    a.size in 2..MAX_REORDERED_WORDS &&
        allPairs(a, b) { x, y -> x.marks == y.marks } &&
        a.map { it.text }.sorted() == b.map { it.text }.sorted() &&
        a.map { it.text }.filter(::hasDigit) == b.map { it.text }.filter(::hasDigit)

private fun hasDigit(text: String): Boolean = text.any(Char::isDigit)

private fun differInFillers(a: List<Word>, b: List<Word>): Boolean {
    val coreA = a.filterNot { it.isFiller }
    return coreA.any { it.text !in FILLER_WORDS } && allPairs(coreA, b.filterNot { it.isFiller }, ::sameWord)
}

/** Where the only different word is, if it differs by a single slip of the finger. */
private fun slipIndex(a: List<Word>, b: List<Word>): Int? {
    if (a.size != b.size) return null
    val index = a.indices.singleOrNull { !sameWord(a[it], b[it]) } ?: return null
    val (x, y) = a[index] to b[index]
    val longEnough = a.size > 1 || minOf(x.text.length, y.text.length) >= MIN_SLIP_LETTERS_ALONE
    val isSlip = longEnough && x.marks == y.marks && !x.looksLikeName && !y.looksLikeName &&
        canHoldSlip(x.text) && canHoldSlip(y.text) && scriptOf(x.text[0]) == scriptOf(y.text[0]) && isOneSlip(x.text, y.text)
    return index.takeIf { isSlip }
}

/** Whether a word is long and plain enough for a one-letter difference to suggest a typo. */
internal fun canHoldSlip(word: String): Boolean {
    if (word.length < MIN_SLIP_LETTERS || word in NEVER_A_SLIP) return false
    val script = scriptOf(word[0])
    return script in SLIP_SCRIPTS && word.all { it.isLetter() && scriptOf(it) == script }
}

private val SLIP_SCRIPTS = setOf(UnicodeScript.LATIN, UnicodeScript.GREEK, UnicodeScript.CYRILLIC)

private fun scriptOf(c: Char): UnicodeScript = UnicodeScript.of(c.code)

/** One letter added, missing or changed, or two neighbours swapped, after the same first letter. */
internal fun isOneSlip(a: String, b: String): Boolean {
    if (a == b || a.first() != b.first()) return false
    val (short, long) = if (a.length <= b.length) a to b else b to a
    val at = short.commonPrefixWith(long).length
    fun restMatches(shortFrom: Int, longFrom: Int) = short.substring(shortFrom) == long.substring(longFrom)
    return when (long.length - short.length) {
        0 -> restMatches(at + 1, at + 1) ||
            (at + 1 < short.length && short[at] == long[at + 1] && short[at + 1] == long[at] && restMatches(at + 2, at + 2))
        1 -> restMatches(at, at + 1)
        else -> false
    }
}
