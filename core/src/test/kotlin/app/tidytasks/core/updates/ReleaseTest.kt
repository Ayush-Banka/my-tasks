package app.tidytasks.core.updates

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class ReleaseTest {
    private val hash = "0123456789abcdef".repeat(4)
    private fun lines(vararg changed: Pair<String, String?>) =
        (mapOf("versionCode" to "4", "versionName" to "1.1.1", "size" to "8000000", "sha256" to hash, "notes" to "Small fixes.") + changed)
            .filterValues { it != null }.map { (name, value) -> "$name=$value" }.joinToString("\n")

    @Test
    fun `a complete description is read`() {
        val release = parseRelease("# newest version\r\n" + lines("sha256" to hash.uppercase()))
        assertEquals(Release(4, "1.1.1", 8_000_000, hash, "Small fixes."), release)
        assertEquals("my-tasks-1.1.1.apk", release?.file)
        assertEquals("", parseRelease(lines("notes" to null))?.notes)
    }

    @Test
    fun `anything that is not as it should be is refused`() {
        for (name in listOf("versionCode", "versionName", "size", "sha256")) assertNull(parseRelease(lines(name to null)), "without $name")
        val wrong = listOf(
            "versionCode" to "0", "versionCode" to "-3", "versionCode" to "four", "versionName" to "../../other", "versionName" to "1.1.1/x", "versionName" to "1",
            "size" to "0", "size" to "-1", "size" to "${LARGEST_UPDATE + 1}", "size" to "99999999999999999999", "sha256" to "abc", "sha256" to "${hash}0",
        )
        for (change in wrong) assertNull(parseRelease(lines(change)), "$change")
        assertNull(parseRelease(""))
        assertNull(parseRelease("<html><body>Not found</body></html>"))
        assertNull(parseRelease("versionCode=\\u00zz"), "a broken escape")
    }

    @Test
    fun `long notes are cut`() = assertEquals(300, parseRelease(lines("notes" to "a".repeat(5_000)))?.notes?.length)
}
