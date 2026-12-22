package app.tidytasks.core.rules

import java.util.Locale
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue

class TextTest {
    @Test
    fun `a line keeps its words and capitals but not stray spaces`() {
        assertEquals("Buy MILK, 2 l!", cleanLine("\t Buy \u00A0 MILK,\r\n2 l!  "))
        assertEquals("", cleanLine(" \n\t\u2003 "))
    }

    @Test
    fun `characters that cannot be shown or stored are removed or replaced`() {
        assertEquals("ab", cleanLine("a\u0000\u0007b"))
        assertEquals("a\uFFFDb", cleanLine("a\uD83Db"))
        assertEquals("\uFFFD", cleanLine("\uDE00"))
        assertEquals("a😀b", cleanLine("a😀b"))
    }

    @Test
    fun `notes keep their line breaks`() {
        assertEquals("One\n\n  two\nthree", cleanBlock("\n One  \r\n\r\n  two\t\rthree \n\n"))
    }

    @Test
    fun `comparing ignores only capitals and spacing`() {
        assertEquals(normalise("Buy  Milk "), normalise("buy milk"))
        assertEquals(normalise("Cafe\u0301"), normalise("CAFÉ"))
        assertNotEquals(normalise("Cafe"), normalise("Café"))
        assertNotEquals(normalise("Pay invoice 1"), normalise("Pay invoice 2"))
        assertNotEquals(normalise("10 m²"), normalise("10 m2"))
        assertNotEquals(normalise("Call Sam?"), normalise("Call Sam"))
    }

    @Test
    fun `comparing does not depend on the phone's language`() {
        val before = Locale.getDefault()
        try {
            Locale.setDefault(Locale.forLanguageTag("tr"))
            assertEquals("title", normalise("TITLE"))
        } finally {
            Locale.setDefault(before)
        }
    }

    @Test
    fun `an emoji counts as one character`() = assertEquals(3, charCount("a😀b"))

    @Test
    fun `text that shows nothing is recognised, and real text in any script is not mistaken for it`() {
        listOf("", " ", "\u200B", "\u200D\uFE0F", "\u2060 \uFEFF", "\u3164", "\u2800", "\u0301", "\uFFFF", "\uDB43\uDFFF").forEach { assertFalse(hasVisibleText(it), it) }
        // The last one is an emoji newer than Java 21 knows.
        listOf("a", "1", "!", "👨‍👩‍👧", "☎️", "घर", "買", "قائمة", "\u200Bmilk", "\uD83E\uDEE9").forEach { assertTrue(hasVisibleText(it), it) }
    }
}
