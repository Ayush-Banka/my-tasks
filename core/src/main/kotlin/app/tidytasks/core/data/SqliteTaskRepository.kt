package app.tidytasks.core.data

import androidx.sqlite.SQLiteConnection
import androidx.sqlite.SQLiteDriver
import androidx.sqlite.execSQL
import app.tidytasks.core.model.KeptPair
import app.tidytasks.core.model.Problem
import app.tidytasks.core.model.Project
import app.tidytasks.core.model.Settings
import app.tidytasks.core.model.Task
import app.tidytasks.core.model.TaskDraft
import app.tidytasks.core.model.TaskFields
import app.tidytasks.core.model.TaskPair
import app.tidytasks.core.rules.normalise
import java.time.Instant
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/**
 * Stores tasks in one SQLite file at [path], through one connection that is opened on first use.
 * Calls take turns, so each sees the result of the one before it.
 */
class SqliteTaskRepository(
    private val driver: SQLiteDriver,
    private val path: String,
    private val dispatcher: CoroutineDispatcher,
    private val migrations: List<Migration> = MIGRATIONS,
) : TaskRepository {
    private val turn = Mutex()
    private var connection: SQLiteConnection? = null

    override suspend fun load(): StoredData = access(otherwise = NOT_OPENED) { db ->
        StoredData(
            tasks = db.allTasks(),
            projects = db.allProjects(),
            keptPairs = db.select("SELECT first_id, second_id, first_key, second_key FROM kept_pairs") {
                KeptPair(TaskPair.of(getText(0), getText(1)), getText(2), getText(3))
            },
            settings = db.settings(),
        )
    }

    override suspend fun insert(tasks: List<Task>, newProjects: List<Project>, finishesDraft: Boolean): List<Task> = change { db ->
        val missing = tasks.distinctBy { it.id }.filter { db.taskOrNull(it.id) == null }
        if (missing.isNotEmpty()) {
            val stored = newProjects.associate { it.id to db.findOrAddProject(it).id }
            missing.forEach { task ->
                val fields = task.fields.copy(projectId = task.projectId?.let { stored[it] ?: it })
                db.requireProject(fields.projectId)
                db.insertTask(task.copy(fields = fields))
            }
        }
        if (finishesDraft) db.execSQL("DELETE FROM draft")
        tasks.map { it.id }.distinct().map(db::requireTask)
    }

    override suspend fun update(
        id: String,
        fields: TaskFields,
        expectedRevision: Long,
        at: Instant,
        newProject: Project?,
    ): Task = change { db ->
        val task = db.requireTask(id)
        if (task.revision != expectedRevision || task.isDeleted) throw Problem(Problem.Kind.CONFLICT)
        val projectId = if (newProject != null && fields.projectId == newProject.id) {
            db.findOrAddProject(newProject).id
        } else {
            fields.projectId
        }
        db.requireProject(projectId)
        val wanted = fields.copy(projectId = projectId)
        if (wanted == task.fields) task else db.replaceTask(task.changed(at).copy(fields = wanted))
    }

    override suspend fun complete(id: String, at: Instant): Task = change { db ->
        val task = db.requireNotDeleted(id)
        if (task.isCompleted) task else db.replaceTask(task.changed(at).copy(completedAt = at))
    }

    override suspend fun reopen(id: String, at: Instant): Task = change { db ->
        val task = db.requireNotDeleted(id)
        if (task.isActive) task else db.replaceTask(task.changed(at).copy(completedAt = null))
    }

    override suspend fun delete(ids: List<String>, at: Instant): List<Task> = change { db ->
        ids.distinct().mapNotNull(db::taskOrNull).map { task ->
            if (task.isDeleted) task else db.replaceTask(task.changed(at).copy(deletedAt = at))
        }
    }

    override suspend fun restore(ids: List<String>, at: Instant): List<Task> = change { db ->
        ids.distinct().map(db::requireTask).map { task ->
            if (task.mergeId != null) {
                throw Problem(Problem.Kind.INVALID, "This task was merged into another one. Undo the merge to bring it back.")
            }
            if (task.isDeleted) db.replaceTask(task.changed(at).copy(deletedAt = null)) else task
        }
    }

    override suspend fun merge(command: MergeCommand): List<Task> = change { db ->
        val sourceIds = command.sources.map { it.id }
        if (sourceIds.isEmpty() || command.target.id in sourceIds || sourceIds.distinct() != sourceIds) {
            throw Problem(Problem.Kind.INVALID, "Choose at least two different tasks to merge.")
        }
        val target = db.requireUnchanged(command.target)
        val sources = command.sources.map { db.requireUnchanged(it) }
        db.requireProject(command.result.projectId)

        db.insertMerge(
            command.mergeId,
            MergeRecord(target.id, before = target.fields, createdBefore = target.createdAt, after = command.result),
            command.at,
        )
        val merged = target.changed(command.at).copy(fields = command.result, createdAt = command.createdAt)
        listOf(db.replaceTask(merged)) + sources.map {
            db.replaceTask(it.changed(command.at).copy(deletedAt = command.at, mergeId = command.mergeId))
        }
    }

    override suspend fun undoMerge(mergeId: String, at: Instant): UndoneMerge = change { db ->
        val merge = db.mergeOrNull(mergeId)
            ?: throw Problem(Problem.Kind.CONFLICT, "That merge can no longer be undone. Nothing was changed.")
        val target = db.requireTask(merge.targetId)
        // Merged again since: that later merge now holds the way back, so undoing them in any order returns the original.
        val next = db.mergeAfter(mergeId, merge.targetId)
        if (next != null && next.second.before == merge.after) db.passOnOriginal(from = mergeId, to = next.first)
        val untouched = next == null && target.fields == merge.after
        val restoredTarget = if (untouched) {
            db.replaceTask(target.changed(at).copy(fields = merge.before, createdAt = merge.createdBefore))
        } else {
            target
        }
        val sources = db.tasksInMerge(mergeId).map {
            db.replaceTask(it.changed(at).copy(deletedAt = null, mergeId = null))
        }
        db.execute("DELETE FROM merges WHERE id = ?", mergeId)
        UndoneMerge(listOf(restoredTarget) + sources, targetRestored = untouched)
    }

    override suspend fun keepBoth(pairs: List<KeptPair>, at: Instant) = change { db ->
        pairs.flatMap { listOf(it.pair.first, it.pair.second) }.distinct().forEach(db::requireNotDeleted)
        pairs.forEach {
            db.execute(
                """
                INSERT INTO kept_pairs (first_id, second_id, first_key, second_key, created_at) VALUES (${placeholders(5)})
                ON CONFLICT (first_id, second_id) DO UPDATE SET
                    first_key = excluded.first_key, second_key = excluded.second_key, created_at = excluded.created_at
                """,
                it.pair.first, it.pair.second, it.firstKey, it.secondKey, at.toEpochMilli(),
            )
        }
    }

    override suspend fun forgetKeepBoth(pairs: List<TaskPair>) = change { db ->
        pairs.forEach { db.execute("DELETE FROM kept_pairs WHERE first_id = ? AND second_id = ?", it.first, it.second) }
    }

    override suspend fun eraseDeleted(): Set<String> = change { db ->
        val ids = db.select("SELECT id FROM tasks WHERE deleted_at IS NOT NULL") { getText(0) }.toSet()
        // Kept pairs, and merges into an erased task, go with their tasks (ON DELETE CASCADE).
        db.execSQL("DELETE FROM tasks WHERE deleted_at IS NOT NULL")
        db.execSQL("DELETE FROM merges WHERE id NOT IN (SELECT merge_id FROM tasks WHERE merge_id IS NOT NULL)")
        ids
    }

    override suspend fun addProject(project: Project): Project = change { it.findOrAddProject(project) }

    override suspend fun renameProject(id: String, name: String): Project = change { db ->
        val project = db.projectOrNull(id)
            ?: throw Problem(Problem.Kind.CONFLICT, "That project is no longer here, so nothing was changed.")
        val sameName = db.projectNamed(name)
        if (sameName != null && sameName.id != id) {
            throw Problem(Problem.Kind.INVALID, "You already have a project with that name. Choose another one.")
        }
        db.execute("UPDATE projects SET name = ?, name_key = ? WHERE id = ?", name, normalise(name), id)
        project.copy(name = name)
    }

    override suspend fun deleteProject(id: String, at: Instant): List<Task> = change { db ->
        val tasks = db.tasksInProject(id).map {
            db.replaceTask(it.changed(at).copy(fields = it.fields.copy(projectId = null)))
        }
        db.execute("DELETE FROM projects WHERE id = ?", id)
        tasks
    }

    override suspend fun saveSettings(settings: Settings) = change { it.storeSettings(settings) }

    override suspend fun saveDraft(draft: TaskDraft?) = change { db ->
        db.execSQL("DELETE FROM draft")
        if (draft != null) {
            val project = draft.fields.projectId?.takeIf { db.projectOrNull(it) != null }
            db.execute(
                "INSERT INTO draft (id, $FIELD_COLUMNS, new_project_name) VALUES (1, ${placeholders(FIELD_COUNT + 1)})",
                *draft.fields.copy(projectId = project).columns(), draft.newProjectName,
            )
        }
    }

    override suspend fun loadDraft(): TaskDraft? = access(otherwise = NOT_OPENED) { db ->
        db.select("SELECT $FIELD_COLUMNS, new_project_name FROM draft") { TaskDraft(fields(0), textOrNull(FIELD_COUNT)) }.singleOrNull()
    }

    /** Lets go of the file. The next call opens it again. */
    suspend fun close() = turn.withLock { withContext(dispatcher) { disconnect() } }

    private suspend fun <T> change(block: (SQLiteConnection) -> T): T =
        access(otherwise = Problem.Kind.STORAGE.message) { db -> db.transaction { block(db) } }

    /** [otherwise] is what to say when the failure is not one of the known kinds. */
    private suspend fun <T> access(otherwise: String, block: (SQLiteConnection) -> T): T = turn.withLock {
        withContext(dispatcher) {
            try {
                block(connection ?: driver.openTasks(path, migrations).also { connection = it })
            } catch (problem: Problem) {
                throw problem
            } catch (failure: RuntimeException) {
                // Start again from the file next time instead of trusting a connection that just failed.
                disconnect()
                throw explain(failure, otherwise)
            }
        }
    }

    private fun disconnect() {
        val open = connection
        connection = null
        open?.close()
    }

    private companion object {
        const val NOT_OPENED = "Your tasks could not be opened. Nothing was changed. Try again."
    }
}

private fun Task.changed(at: Instant): Task = copy(updatedAt = at, revision = revision + 1)

private fun SQLiteConnection.requireTask(id: String): Task = taskOrNull(id)
    ?: throw Problem(Problem.Kind.CONFLICT, "That task is no longer here, so nothing was changed.")

private fun SQLiteConnection.requireNotDeleted(id: String): Task = requireTask(id).also {
    if (it.isDeleted) throw Problem(Problem.Kind.CONFLICT, "That task was deleted, so nothing was changed.")
}

/** The stored task, provided it is still to do and has not changed since [seen] was read. */
private fun SQLiteConnection.requireUnchanged(seen: Task): Task = requireTask(seen.id).also {
    if (!it.isActive || it.revision != seen.revision) {
        throw Problem(Problem.Kind.CONFLICT, "One of these tasks changed while you were looking, so nothing was changed. Go back and try again.")
    }
}

private fun SQLiteConnection.requireProject(id: String?) {
    if (id != null && projectOrNull(id) == null) {
        throw Problem(Problem.Kind.INVALID, "That project was deleted. Choose another one and try again.")
    }
}
