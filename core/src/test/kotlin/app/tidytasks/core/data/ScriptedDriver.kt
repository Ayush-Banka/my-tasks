package app.tidytasks.core.data

import androidx.sqlite.SQLiteConnection
import androidx.sqlite.SQLiteDriver
import androidx.sqlite.SQLiteStatement
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import androidx.sqlite.throwSQLiteException

/** The real SQLite, with a record of what was run and a way to make chosen statements fail as a phone would. */
class ScriptedDriver : SQLiteDriver {
    val statements = mutableListOf<String>()
    var unclosedStatements = 0
        private set

    /** Runs right after the file is opened. */
    var onOpen: (SQLiteConnection) -> Unit = {}

    /** Returns the SQLite result code to fail with, or null to run the statement for real. */
    var failure: (sql: String) -> Int? = { null }

    /** Fails the [count]th run of statements starting with [start], counted from now, once. */
    fun failOnce(start: String, count: Int = 1, code: Int = 10) {
        var left = count
        failure = { sql -> if (sql.trim().startsWith(start) && --left == 0) code else null }
    }

    fun failAlways(start: String, code: Int = 10) {
        failure = { sql -> code.takeIf { sql.trim().startsWith(start) } }
    }

    fun succeed() {
        failure = { null }
    }

    fun count(start: String): Int = statements.count { it.trim().startsWith(start) }

    override fun open(fileName: String): SQLiteConnection {
        val real = BundledSQLiteDriver().open(fileName)
        onOpen(real)
        return object : SQLiteConnection by real {
            override fun prepare(sql: String): SQLiteStatement = scripted(real.prepare(sql), sql)
        }
    }

    private fun scripted(real: SQLiteStatement, sql: String): SQLiteStatement {
        unclosedStatements++
        var started = false
        return object : SQLiteStatement by real {
            override fun step(): Boolean {
                if (!started) {
                    started = true
                    statements += sql
                    failure(sql)?.let { throwSQLiteException(it, "scripted failure") }
                }
                return real.step()
            }

            override fun close() {
                unclosedStatements--
                real.close()
            }
        }
    }
}
