package app.tidytasks.core.data

import androidx.sqlite.SQLiteConnection
import androidx.sqlite.SQLiteStatement
import androidx.sqlite.execSQL
import app.tidytasks.core.model.Problem
import java.time.DateTimeException

/** Runs one statement. Values only ever travel as [args], never inside [sql]. */
internal fun SQLiteConnection.execute(sql: String, vararg args: Any?) {
    prepare(sql).use { statement ->
        statement.bind(args)
        statement.step()
    }
}

internal fun <T> SQLiteConnection.select(sql: String, vararg args: Any?, read: SQLiteStatement.() -> T): List<T> =
    prepare(sql).use { statement ->
        statement.bind(args)
        buildList { while (statement.step()) add(statement.read()) }
    }

private fun SQLiteStatement.bind(args: Array<out Any?>) = args.forEachIndexed { index, value ->
    when (value) {
        null -> bindNull(index + 1)
        is String -> bindText(index + 1, value)
        is Long -> bindLong(index + 1, value)
        is Int -> bindLong(index + 1, value.toLong())
        else -> error("Cannot store a ${value::class.simpleName}")
    }
}

internal fun placeholders(count: Int): String = List(count) { "?" }.joinToString()

internal fun SQLiteStatement.textOrNull(index: Int): String? = if (isNull(index)) null else getText(index)
internal fun SQLiteStatement.longOrNull(index: Int): Long? = if (isNull(index)) null else getLong(index)

/** Everything in [block] is stored, or none of it is. */
internal fun <T> SQLiteConnection.transaction(block: () -> T): T {
    execSQL("BEGIN IMMEDIATE")
    try {
        val result = block()
        execSQL("COMMIT")
        return result
    } catch (failure: Throwable) {
        // After some failures, such as a full disk, SQLite has already rolled back and this fails too.
        try {
            execSQL("ROLLBACK")
        } catch (alsoFailed: RuntimeException) {
            failure.addSuppressed(alsoFailed)
        }
        throw failure
    }
}

private val RESULT_CODE = Regex("^Error code: (\\d+)")

/**
 * Says what a storage failure means. SQLite's exception is a different class on Android and on a computer,
 * and neither has a field for the result code, so the code is read from the start of its message.
 */
internal fun explain(failure: RuntimeException, otherwise: String): Problem {
    val code = RESULT_CODE.find(failure.message.orEmpty())?.groupValues?.get(1)?.toIntOrNull()
    // The low byte is the basic code; the rest is detail about it.
    val kind = when (code?.and(0xFF)) {
        SQLITE_FULL -> Problem.Kind.NO_SPACE
        SQLITE_CORRUPT, SQLITE_NOTADB -> Problem.Kind.CORRUPT
        SQLITE_CONSTRAINT -> Problem.Kind.INVALID
        else -> if (failure is DateTimeException) Problem.Kind.CORRUPT else Problem.Kind.STORAGE
    }
    return Problem(kind, if (kind == Problem.Kind.STORAGE) otherwise else kind.message, failure)
}

private const val SQLITE_CORRUPT = 11
private const val SQLITE_FULL = 13
private const val SQLITE_CONSTRAINT = 19
private const val SQLITE_NOTADB = 26
