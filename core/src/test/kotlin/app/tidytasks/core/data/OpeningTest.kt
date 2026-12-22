package app.tidytasks.core.data

import androidx.sqlite.SQLiteConnection
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import androidx.sqlite.execSQL
import app.tidytasks.core.model.Look
import app.tidytasks.core.model.Problem
import app.tidytasks.core.model.Reminder
import app.tidytasks.core.model.Settings
import app.tidytasks.core.model.TaskDraft
import app.tidytasks.core.model.TaskFields
import app.tidytasks.core.model.ThemeChoice
import java.io.File
import java.io.RandomAccessFile
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.test.runTest
import org.junit.Rule
import org.junit.rules.TemporaryFolder

class OpeningTest {
    @get:Rule
    val folder = TemporaryFolder()

    private val file by lazy { File(folder.root, "tasks.db") }
    private val driver = ScriptedDriver()

    private fun repository(migrations: List<Migration> = MIGRATIONS) =
        SqliteTaskRepository(driver, file.path, Dispatchers.Unconfined, migrations)

    private suspend fun storeOneTask() = repository().run {
        insert(listOf(task("a", "Buy milk")))
        close()
    }

    /** Looks at the file directly, without the code being tested. */
    private fun <T> inspect(read: (SQLiteConnection) -> T): T = BundledSQLiteDriver().open(file.path).use(read)

    private fun version() = inspect { db -> db.select("PRAGMA user_version") { getLong(0) }.single() }

    private val addColour = Migration { it.execSQL("ALTER TABLE tasks ADD COLUMN colour TEXT NOT NULL DEFAULT 'none'") }

    @Test
    fun `the connection is set up to survive a crash or a flat battery`() = runTest {
        lateinit var db: SQLiteConnection
        driver.onOpen = { db = it }
        val repository = repository()
        repository.load()

        fun setting(name: String) = db.select("PRAGMA $name") { getText(0) }.single()
        assertEquals("truncate", setting("journal_mode"))
        assertEquals("2", setting("synchronous"), "2 is FULL")
        assertEquals("1", setting("foreign_keys"))
        assertEquals("1", setting("secure_delete"))
        repository.close()
    }

    @Test
    fun `an upgrade keeps the tasks already there`() = runTest {
        storeOneTask()
        assertEquals(MIGRATIONS.size.toLong(), version())

        val upgraded = repository(MIGRATIONS + addColour)

        assertEquals(listOf(task("a", "Buy milk")), upgraded.load().tasks)
        upgraded.close()
        assertEquals(MIGRATIONS.size + 1L, version())
        assertEquals(listOf("none"), inspect { db -> db.select("SELECT colour FROM tasks") { getText(0) } })
    }

    /** Written the way version 1 of the app wrote it, so this stays true whatever the code does later. */
    @Test
    fun `tasks from before there were reminders are reminded at their time, and their merges can still be undone`() = runTest {
        repository(MIGRATIONS.take(1)).run { runCatching { load() }; close() }
        assertEquals(1, version())
        inspect { db ->
            fun add(id: String, date: String, time: String, deleted: String = "NULL", merge: String = "NULL") = db.execSQL(
                "INSERT INTO tasks (id, title, notes, due_date, due_time, priority, project_id, created_at, updated_at, completed_at, deleted_at, merge_id, " +
                    "revision) VALUES ('$id', 'Call', '', $date, $time, 0, NULL, 1, 1, NULL, $deleted, $merge, 2)",
            )
            add("timed", "'2026-03-10'", "'15:00'")
            add("dated", "'2026-03-10'", "NULL")
            // The time in "timed" came from "source", which was merged into it.
            db.execSQL(
                "INSERT INTO merges (id, target_id, created_at, before_title, before_notes, before_priority, before_created_at, after_title, after_notes, " +
                    "after_due_date, after_due_time, after_priority) VALUES ('m1', 'timed', 1, 'Call', '', 0, 1, 'Call', '', '2026-03-10', '15:00', 0)",
            )
            add("source", "'2026-03-10'", "'15:00'", deleted = "1", merge = "'m1'")
            db.execSQL("INSERT INTO draft (id, title, notes, due_date, due_time, priority) VALUES (1, 'Half', '', '2026-03-10', '09:30', 0)")
        }

        val upgraded = repository()

        assertEquals(Reminder(), upgraded.task("timed").reminder)
        assertNull(upgraded.task("dated").reminder)
        assertEquals(Reminder(), upgraded.loadDraft()?.fields?.reminder)
        assertEquals(Settings(), upgraded.load().settings)

        val undone = upgraded.undoMerge("m1", LATER)
        assertTrue(undone.targetRestored)
        assertNull(upgraded.task("timed").dueTime)
        assertEquals(Reminder(), upgraded.task("source").reminder)
        upgraded.close()
    }

    @Test
    fun `the style stored by version 1_1_0 becomes the usual one, and other settings stay`() = runTest {
        repository(MIGRATIONS.take(2)).run { runCatching { load() }; close() }
        inspect { db -> db.execSQL("INSERT INTO settings (key, value) VALUES ('look', 'GLASS'), ('theme', 'DARK')") }

        val upgraded = repository()

        assertEquals(Settings(theme = ThemeChoice.DARK, look = Look.NORMAL), upgraded.load().settings)
        upgraded.close()
    }

    @Test
    fun `an upgrade that fails leaves the old version and the tasks as they were`() = runTest {
        storeOneTask()
        val broken = Migration { db ->
            db.execSQL("DELETE FROM tasks")
            db.execSQL("ALTER TABLE tasks DROP COLUMN no_such_column")
        }

        assertProblem(Problem.Kind.STORAGE) { repository(MIGRATIONS + addColour + broken).load() }

        // The step before the broken one was complete in itself, so it stays.
        assertEquals(MIGRATIONS.size + 1L, version())
        assertEquals(listOf(task("a", "Buy milk")), repository(MIGRATIONS + addColour).load().tasks)
    }

    @Test
    fun `a file from a newer app is refused and not touched`() = runTest {
        storeOneTask()
        inspect { it.execSQL("PRAGMA user_version = 99") }
        val before = contents()

        val repository = repository()
        assertProblem(Problem.Kind.NEWER_DATA) { repository.load() }
        assertProblem(Problem.Kind.NEWER_DATA) { repository.insert(listOf(task("b"))) }
        repository.close()

        assertUntouched(before)
    }

    @Test
    fun `a file that is not a database is refused and not touched`() = runTest {
        file.writeText("These are not tasks. ".repeat(500))
        val before = contents()

        val repository = repository()
        assertProblem(Problem.Kind.CORRUPT) { repository.load() }
        assertProblem(Problem.Kind.CORRUPT) { repository.insert(listOf(task("b"))) }
        assertProblem(Problem.Kind.CORRUPT) { repository.saveDraft(null) }
        repository.close()

        assertUntouched(before)
    }

    @Test
    fun `a file damaged past its first page is refused before anything is written`() = runTest {
        repository().run {
            insert(List(300) { task("task-$it", "A title long enough to fill several pages, number $it") })
            close()
        }
        RandomAccessFile(file, "rw").use {
            it.seek(4096 * 3)
            it.write(ByteArray(4096 * 4) { 0x5A })
        }
        val before = contents()

        // Neither of these would come across the damage by itself.
        assertProblem(Problem.Kind.CORRUPT) { repository().saveDraft(TaskDraft(TaskFields("Half"))) }
        assertProblem(Problem.Kind.CORRUPT) { repository().loadDraft() }

        assertUntouched(before)
    }

    /** Every file beside the tasks and all its bytes, so a stray new file counts as a change too. */
    private fun contents(): Map<String, List<Byte>> =
        folder.root.listFiles().orEmpty().associate { it.name to it.readBytes().toList() }

    private fun assertUntouched(before: Map<String, List<Byte>>) = assertEquals(before, contents())

    @Test
    fun `a folder that is not there is a problem, and opening works once it is`() = runTest {
        val folder = File(folder.root, "later")
        val repository = SqliteTaskRepository(driver, File(folder, "tasks.db").path, Dispatchers.Unconfined)
        assertProblem(Problem.Kind.STORAGE) { repository.load() }
        folder.mkdir()
        assertEquals(emptyList(), repository.load().tasks)
    }

    @Test
    fun `a full phone stores nothing, says so, and works again once there is space`() = runTest {
        storeOneTask()
        // SQLite's own "full" error, from a file that is not allowed to grow.
        var pages = 1L
        driver.onOpen = { db -> pages = db.select("PRAGMA page_count") { getLong(0) }.single(); db.execSQL("PRAGMA max_page_count = $pages") }
        val repository = repository()

        val problem = assertProblem(Problem.Kind.NO_SPACE) {
            repository.insert(List(500) { task("t$it", "Zanzibar $it", "x".repeat(500)) })
        }

        assertFalse("Zanzibar" in problem.message)
        assertNotNull(problem.cause)
        assertEquals(listOf("a"), repository.load().tasks.map { it.id })
        repository.close()
        driver.onOpen = {}
        assertEquals(500, repository.insert(List(500) { task("t$it", "Zanzibar $it", "x".repeat(500)) }).size)
    }

    @Test
    fun `result codes become problems a person can act on`() = runTest {
        val kinds = mapOf(
            13 to Problem.Kind.NO_SPACE,
            11 to Problem.Kind.CORRUPT,
            267 to Problem.Kind.CORRUPT,
            26 to Problem.Kind.CORRUPT,
            19 to Problem.Kind.INVALID,
            275 to Problem.Kind.INVALID,
            10 to Problem.Kind.STORAGE,
            8 to Problem.Kind.STORAGE,
        )
        val repository = repository()
        repository.insert(listOf(task("a")))
        kinds.forEach { (code, kind) ->
            driver.failAlways("UPDATE tasks", code)
            val problem = assertProblem(kind) { repository.complete("a", LATER) }
            assertEquals(kind.message, problem.message)
            assertEquals("Error code: $code, message: scripted failure", problem.cause?.message)
        }
        driver.succeed()
        assertEquals(LATER, repository.complete("a", LATER).completedAt)
    }

    @Test
    fun `a failure that cannot even be rolled back does not block the next change`() = runTest {
        val repository = repository()
        repository.insert(listOf(task("a")))
        driver.failure = { sql -> if (sql.trim().startsWith("UPDATE tasks") || sql == "ROLLBACK") 10 else null }
        assertProblem(Problem.Kind.STORAGE) { repository.complete("a", LATER) }

        driver.succeed()
        assertEquals(listOf(task("a")), repository.load().tasks)
        assertEquals(LATER, repository.complete("a", LATER).completedAt)
    }

    @Test
    fun `a failure while saving the last step also changes nothing`() = runTest {
        val repository = repository()
        repository.insert(listOf(task("a")))
        driver.failOnce("COMMIT")
        assertProblem(Problem.Kind.STORAGE) { repository.complete("a", LATER) }
        assertEquals(listOf(task("a")), repository.load().tasks)
    }
}
