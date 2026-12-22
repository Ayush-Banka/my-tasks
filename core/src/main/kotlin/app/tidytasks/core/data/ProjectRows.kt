package app.tidytasks.core.data

import androidx.sqlite.SQLiteConnection
import androidx.sqlite.SQLiteStatement
import app.tidytasks.core.model.Project
import app.tidytasks.core.rules.normalise
import java.time.Instant

private fun SQLiteStatement.project() = Project(getText(0), getText(1), Instant.ofEpochMilli(getLong(2)))

internal fun SQLiteConnection.allProjects(): List<Project> =
    select("SELECT id, name, created_at FROM projects") { project() }

internal fun SQLiteConnection.projectOrNull(id: String): Project? =
    select("SELECT id, name, created_at FROM projects WHERE id = ?", id) { project() }.singleOrNull()

/** Names are compared the way a person reads them, so "Home" and "home " are one project. */
internal fun SQLiteConnection.projectNamed(name: String): Project? =
    select("SELECT id, name, created_at FROM projects WHERE name_key = ?", normalise(name)) { project() }.singleOrNull()

/** The stored project with this id or name, made now if there is none. */
internal fun SQLiteConnection.findOrAddProject(project: Project): Project {
    projectOrNull(project.id)?.let { return it }
    projectNamed(project.name)?.let { return it }
    execute(
        "INSERT INTO projects (id, name, name_key, created_at) VALUES (${placeholders(4)})",
        project.id, project.name, normalise(project.name), project.createdAt.toEpochMilli(),
    )
    return checkNotNull(projectOrNull(project.id)) { "The new project is not stored" }
}
