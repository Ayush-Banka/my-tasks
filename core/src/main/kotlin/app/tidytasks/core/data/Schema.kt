package app.tidytasks.core.data

import androidx.sqlite.SQLiteConnection
import androidx.sqlite.SQLiteDriver
import androidx.sqlite.execSQL
import app.tidytasks.core.model.Problem

/** One step from a schema version to the next. Once released, a step is never edited; add another instead. */
fun interface Migration {
    fun apply(connection: SQLiteConnection)
}

/**
 * Step n takes the file from version n - 1 to version n.
 *
 * Titles are deliberately not unique: two tasks may share one. Project names are, ignoring case and spacing.
 * Merges and tasks refer to each other: a merge to the task that was kept, a merged task to its merge.
 */
val MIGRATIONS: List<Migration> = listOf(
    Migration { db ->
        db.execSQL(
            """
            CREATE TABLE projects (
                id TEXT NOT NULL PRIMARY KEY,
                name TEXT NOT NULL CHECK (trim(name) <> ''),
                name_key TEXT NOT NULL UNIQUE,
                created_at INTEGER NOT NULL
            ) STRICT
            """,
        )
        db.execSQL(
            """
            CREATE TABLE tasks (
                id TEXT NOT NULL PRIMARY KEY,
                title TEXT NOT NULL CHECK (trim(title) <> ''),
                notes TEXT NOT NULL,
                due_date TEXT,
                due_time TEXT CHECK (due_time IS NULL OR due_date IS NOT NULL),
                priority INTEGER NOT NULL CHECK (priority BETWEEN 0 AND 3),
                project_id TEXT REFERENCES projects (id),
                created_at INTEGER NOT NULL,
                updated_at INTEGER NOT NULL,
                completed_at INTEGER,
                deleted_at INTEGER,
                merge_id TEXT REFERENCES merges (id) CHECK (merge_id IS NULL OR deleted_at IS NOT NULL),
                revision INTEGER NOT NULL
            ) STRICT
            """,
        )
        db.execSQL("CREATE INDEX tasks_by_project ON tasks (project_id)")
        db.execSQL("CREATE INDEX tasks_by_merge ON tasks (merge_id)")
        db.execSQL(
            """
            CREATE TABLE merges (
                id TEXT NOT NULL PRIMARY KEY,
                target_id TEXT NOT NULL REFERENCES tasks (id) ON DELETE CASCADE,
                created_at INTEGER NOT NULL,
                before_title TEXT NOT NULL,
                before_notes TEXT NOT NULL,
                before_due_date TEXT,
                before_due_time TEXT,
                before_priority INTEGER NOT NULL,
                before_project_id TEXT REFERENCES projects (id) ON DELETE SET NULL,
                before_created_at INTEGER NOT NULL,
                after_title TEXT NOT NULL,
                after_notes TEXT NOT NULL,
                after_due_date TEXT,
                after_due_time TEXT,
                after_priority INTEGER NOT NULL,
                after_project_id TEXT REFERENCES projects (id) ON DELETE SET NULL
            ) STRICT
            """,
        )
        db.execSQL("CREATE INDEX merges_by_target ON merges (target_id)")
        db.execSQL(
            """
            CREATE TABLE kept_pairs (
                first_id TEXT NOT NULL REFERENCES tasks (id) ON DELETE CASCADE,
                second_id TEXT NOT NULL REFERENCES tasks (id) ON DELETE CASCADE,
                first_key TEXT NOT NULL,
                second_key TEXT NOT NULL,
                created_at INTEGER NOT NULL,
                PRIMARY KEY (first_id, second_id),
                CHECK (first_id < second_id)
            ) STRICT
            """,
        )
        db.execSQL("CREATE INDEX kept_pairs_by_second ON kept_pairs (second_id)")
        db.execSQL("CREATE TABLE settings (key TEXT NOT NULL PRIMARY KEY, value TEXT NOT NULL) STRICT")
        db.execSQL(
            """
            CREATE TABLE draft (
                id INTEGER PRIMARY KEY CHECK (id = 1),
                title TEXT NOT NULL,
                notes TEXT NOT NULL,
                due_date TEXT,
                due_time TEXT,
                priority INTEGER NOT NULL,
                project_id TEXT REFERENCES projects (id) ON DELETE SET NULL,
                new_project_name TEXT
            ) STRICT
            """,
        )
    },
    // Reminders. Tasks that already had a time are reminded at that time, and merges of them still match their tasks.
    Migration { db ->
        for ((table, prefix) in listOf("tasks" to "", "merges" to "before_", "merges" to "after_", "draft" to "")) {
            // Names from the list above, not stored or typed text.
            db.execSQL("ALTER TABLE $table ADD COLUMN ${prefix}remind_before INTEGER CHECK (${prefix}remind_before >= 0)")
            db.execSQL("ALTER TABLE $table ADD COLUMN ${prefix}remind_rings INTEGER NOT NULL DEFAULT 0 CHECK (${prefix}remind_rings IN (0, 1))")
            db.execSQL("UPDATE $table SET ${prefix}remind_before = 0 WHERE ${prefix}due_time IS NOT NULL")
        }
    },
    // Normal became the usual style. Version 1.1.0 stored Glass along with any other setting, so it does not mean that it was chosen.
    Migration { db -> db.execSQL("DELETE FROM settings WHERE key = 'look' AND value = 'GLASS'") },
)

/**
 * Opens the file at [path] and brings it up to date. A file that is damaged or from a newer app is only ever
 * read, so the checks come before the first statement that could write.
 */
internal fun SQLiteDriver.openTasks(path: String, migrations: List<Migration>): SQLiteConnection {
    val db = open(path)
    try {
        val version = db.select("PRAGMA user_version") { getLong(0).toInt() }.single()
        if (version > migrations.size) throw Problem(Problem.Kind.NEWER_DATA)
        if (db.select("PRAGMA quick_check(1)") { getText(0) } != listOf("ok")) throw Problem(Problem.Kind.CORRUPT)

        db.execSQL("PRAGMA foreign_keys = ON")
        db.execSQL("PRAGMA journal_mode = TRUNCATE")
        db.execSQL("PRAGMA synchronous = FULL")
        db.execSQL("PRAGMA secure_delete = ON")
        for (next in version until migrations.size) {
            db.transaction {
                migrations[next].apply(db)
                // PRAGMA takes no parameters. This is a number from the loop, not stored or typed text.
                db.execSQL("PRAGMA user_version = ${next + 1}")
            }
        }
        return db
    } catch (failure: Throwable) {
        db.close()
        throw failure
    }
}
