package app.tidytasks.core.updates

import java.io.StringReader
import java.util.Properties

/** A version of the app that can be downloaded. [sha256] is what its file must add up to, in lower-case hex. */
data class Release(val code: Long, val name: String, val size: Long, val sha256: String, val notes: String = "") {
    /** Made from the version itself and never read from the internet, so a changed answer cannot point somewhere else. */
    val file: String get() = "my-tasks-$name.apk"
}

/** Nothing the app could need is larger, so a wrong answer cannot fill up the phone. */
const val LARGEST_UPDATE = 100L * 1024 * 1024

private val NAME = Regex("""\d{1,4}(\.\d{1,4}){1,3}""")
private val HASH = Regex("[0-9a-f]{64}")

/** Reads the few lines that describe the newest version. Null when anything about them is not as it should be. */
fun parseRelease(text: String): Release? {
    val lines = Properties()
    try {
        lines.load(StringReader(text))
    } catch (_: IllegalArgumentException) {
        return null
    }
    val code = lines.getProperty("versionCode")?.trim()?.toLongOrNull()?.takeIf { it > 0 } ?: return null
    val name = lines.getProperty("versionName")?.trim()?.takeIf(NAME::matches) ?: return null
    val size = lines.getProperty("size")?.trim()?.toLongOrNull()?.takeIf { it in 1..LARGEST_UPDATE } ?: return null
    val hash = lines.getProperty("sha256")?.trim()?.lowercase()?.takeIf(HASH::matches) ?: return null
    return Release(code, name, size, hash, lines.getProperty("notes").orEmpty().trim().take(300))
}
