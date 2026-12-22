package app.tidytasks.core.rules

import java.text.Normalizer
import java.util.Locale

private val WHITESPACE = Regex("[\\s\\p{Z}]+")
private val CONTROL = Regex("[\\u0000-\\u0008\\u000B\\u000C\\u000E-\\u001F\\u007F]")

/** Half of a broken emoji cannot be stored as UTF-8, so it becomes the standard replacement character. */
private fun String.withoutBrokenEmoji(): String {
    if (none { it.isSurrogate() }) return this
    val out = StringBuilder(length)
    var i = 0
    while (i < length) {
        val c = this[i]
        when {
            c.isHighSurrogate() && i + 1 < length && this[i + 1].isLowSurrogate() -> { out.append(c).append(this[i + 1]); i++ }
            c.isSurrogate() -> out.append('\uFFFD')
            else -> out.append(c)
        }
        i++
    }
    return out.toString()
}

private fun safe(text: String): String =
    Normalizer.normalize(text.replace("\r\n", "\n").replace('\r', '\n').withoutBrokenEmoji().replace(CONTROL, ""), Normalizer.Form.NFC)

/** One line as it is stored. Casing, punctuation and words are kept exactly as typed. */
fun cleanLine(text: String): String = safe(text).replace(WHITESPACE, " ").trim()

/** Several lines as they are stored: trailing blanks go, line breaks stay. */
fun cleanBlock(text: String): String = safe(text).lines().joinToString("\n") { it.trimEnd() }.trim()

/**
 * The form used to compare text. Only casing and repeated whitespace are ignored; numbers, punctuation,
 * accents and every word stay. NFC rather than NFKC, so "m²" never turns into "m2".
 */
fun normalise(text: String): String = cleanLine(text).lowercase(Locale.ROOT)

/** Length in characters (code points), so an emoji does not count twice. */
fun charCount(text: String): Int = text.codePointCount(0, text.length)

/** Characters that take up space but draw nothing, although Unicode counts them as letters or symbols. */
private val BLANKS = setOf(0x115F, 0x1160, 0x2800, 0x3164, 0xFFA0)

/**
 * Whether there is anything to see. A pasted zero-width space on its own would otherwise make a task that looks
 * empty. Only used to refuse such text: inside real text, invisible joiners hold emoji and some scripts together.
 */
fun hasVisibleText(text: String): Boolean = text.codePoints().anyMatch { code ->
    code !in BLANKS && when (Character.getType(code).toByte()) {
        Character.FORMAT, Character.CONTROL, Character.SPACE_SEPARATOR, Character.LINE_SEPARATOR,
        Character.PARAGRAPH_SEPARATOR, Character.NON_SPACING_MARK, Character.ENCLOSING_MARK,
        -> false
        // Mostly emoji newer than this phone's Unicode tables. The rest is set aside to never be drawn.
        Character.UNASSIGNED -> code != 0x2065 && code !in 0xFDD0..0xFDEF && code !in 0xFFF0..0xFFFF && code !in 0xE0000..0xE0FFF && code and 0xFFFE != 0xFFFE
        else -> true
    }
}
