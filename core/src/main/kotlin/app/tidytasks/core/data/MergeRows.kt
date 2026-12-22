package app.tidytasks.core.data

import androidx.sqlite.SQLiteConnection
import androidx.sqlite.SQLiteStatement
import app.tidytasks.core.model.TaskFields
import java.time.Instant

/** What is needed to undo a merge: the kept task as it was, and as the merge left it. */
internal class MergeRecord(
    val targetId: String,
    val before: TaskFields,
    val createdBefore: Instant,
    val after: TaskFields,
)

private val BEFORE = FIELD_COLUMNS.split(", ").joinToString { "before_$it" }
private val AFTER = FIELD_COLUMNS.split(", ").joinToString { "after_$it" }

internal fun SQLiteConnection.insertMerge(id: String, record: MergeRecord, at: Instant) = execute(
    """
    INSERT INTO merges (id, target_id, created_at, $BEFORE, before_created_at, $AFTER)
    VALUES (${placeholders(2 * FIELD_COUNT + 4)})
    """,
    id, record.targetId, at.toEpochMilli(),
    *record.before.columns(), record.createdBefore.toEpochMilli(), *record.after.columns(),
)

private val RECORD = "target_id, $BEFORE, before_created_at, $AFTER"

private fun SQLiteStatement.mergeRecord() = MergeRecord(
    targetId = getText(0),
    before = fields(1),
    createdBefore = Instant.ofEpochMilli(getLong(1 + FIELD_COUNT)),
    after = fields(2 + FIELD_COUNT),
)

internal fun SQLiteConnection.mergeOrNull(id: String): MergeRecord? =
    select("SELECT $RECORD FROM merges WHERE id = ?", id) { mergeRecord() }.singleOrNull()

/** The next merge into the same task, with its id. Rows are numbered in the order they were added. */
internal fun SQLiteConnection.mergeAfter(id: String, targetId: String): Pair<String, MergeRecord>? = select(
    """
    SELECT $RECORD, id FROM merges
    WHERE target_id = ? AND rowid > (SELECT rowid FROM merges WHERE id = ?) ORDER BY rowid LIMIT 1
    """,
    targetId, id,
) { getText(2 + 2 * FIELD_COUNT) to mergeRecord() }.singleOrNull()

/** Makes undoing the merge [to] go back to what the task was before the merge [from]. */
internal fun SQLiteConnection.passOnOriginal(from: String, to: String) = execute(
    "UPDATE merges SET ($BEFORE, before_created_at) = (SELECT $BEFORE, before_created_at FROM merges WHERE id = ?) WHERE id = ?",
    from, to,
)
