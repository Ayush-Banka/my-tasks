package app.tidytasks.ui.bulk

import app.tidytasks.core.bulk.BulkLine
import app.tidytasks.core.bulk.BulkPreview
import app.tidytasks.core.duplicates.MatchLevel
import app.tidytasks.ui.components.count

val BulkLine.isOnList: Boolean get() = match?.level == MatchLevel.SAME

/** Accounts for every line that will not be added, and says why. */
fun leftOut(preview: BulkPreview): List<String> {
    val rest = preview.lines.filter { !it.selected }
    val broken = rest.count { it.error != null }
    val known = rest.count { it.error == null && it.isOnList }
    val repeated = rest.count { it.error == null && !it.isOnList && it.sameAsLine != null }
    val unticked = rest.size - broken - known - repeated
    return buildList {
        if (known > 0) add("$known left out because ${if (known == 1) "it is" else "they are"} already on your list")
        if (repeated > 0) add("$repeated left out because ${if (repeated == 1) "it repeats another line" else "they repeat other lines"}")
        if (unticked > 0) add("$unticked not selected")
        if (broken > 0) add("$broken cannot be added")
    }
}

/** Lines past the limit are not in the preview at all, so they need saying separately. */
fun ignoredNote(preview: BulkPreview): String? {
    val ignored = preview.ignoredLines
    if (ignored == 0) return null
    return "Only the first ${preview.lines.size} lines are here. " +
        "The last ${count(ignored, "line")} ${if (ignored == 1) "was" else "were"} not read. Add these first, then paste the rest."
}
