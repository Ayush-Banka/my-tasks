package app.tidytasks.core.duplicates

import app.tidytasks.core.rules.cleanLine
import app.tidytasks.core.rules.normalise

/** Marks that carry no meaning at the end of a word. Any other symbol does: "C" and "C#" are different. */
private const val END_MARKS = ".,;:!?…"

/** Words that can be left out without changing a task. Never a negation such as "not", "never" or "without". */
internal val FILLER_WORDS = setOf("a", "an", "the", "to", "please", "my", "some")

/**
 * One word of a title, compared without casing.
 *
 * [marks] is the punctuation at its end. [looksLikeName] means it was written with a capital letter
 * somewhere other than the very start of the title.
 */
internal class Word(val text: String, val marks: String, val isFiller: Boolean, val looksLikeName: Boolean)

/** A title taken apart once, so it can be compared many times. */
internal class TitleText(title: String) {
    private val shown = cleanLine(title)

    val normalised: String = normalise(title)
    val words: List<Word> = readWords()

    /** The word as it was typed, for showing in a reason. */
    fun wordAsTyped(index: Int): String = shown.split(' ')[index].trimEnd { it in END_MARKS }

    private fun readWords(): List<Word> {
        val plain = normalised.split(' ')
        val typed = shown.split(' ')
        // "Buy milk !" ends in a mark that stands alone; it belongs to "milk". Elsewhere, as in "3 : 4", it stays a word.
        val closing = plain.takeLastWhile(::isOnlyMarks).takeIf { it.size < plain.size }.orEmpty()
        val last = plain.size - closing.size - 1
        return (0..last).map { index ->
            val token = plain[index]
            val text = if (isOnlyMarks(token)) token else token.trimEnd { it in END_MARKS }
            val marks = token.substring(text.length) + if (index == last) closing.joinToString("") else ""
            Word(
                text = text,
                marks = marks,
                isFiller = text in FILLER_WORDS && marks.isEmpty() && !isMeaningful(index, last, text, typed[index]),
                looksLikeName = typed[index].withIndex().any { (at, c) -> (c.isUpperCase() || c.isTitleCase()) && (index > 0 || at > 0) },
            )
        }
    }

    /** "Plan A" and "vitamin A tablets" name something, unlike the "a" in "book a table". */
    private fun isMeaningful(index: Int, last: Int, text: String, typed: String): Boolean =
        (index == last && text != "please") || (index > 0 && typed == "A")
}

private fun isOnlyMarks(token: String): Boolean = token.all { it in END_MARKS }
