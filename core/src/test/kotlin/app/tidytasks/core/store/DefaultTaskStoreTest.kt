package app.tidytasks.core.store

import app.tidytasks.core.bulk.BulkLine
import app.tidytasks.core.data.NOON
import app.tidytasks.core.data.TODAY
import app.tidytasks.core.data.project
import app.tidytasks.core.data.task
import app.tidytasks.core.model.Density
import app.tidytasks.core.model.Lead
import app.tidytasks.core.model.Look
import app.tidytasks.core.model.Problem
import app.tidytasks.core.model.Reminder
import app.tidytasks.core.model.ReminderSettings
import app.tidytasks.core.model.Settings
import app.tidytasks.core.model.Sound
import app.tidytasks.core.model.Task
import app.tidytasks.core.model.TaskDraft
import app.tidytasks.core.model.TaskFields
import app.tidytasks.core.model.ThemeChoice
import app.tidytasks.core.rules.Group
import java.time.LocalTime
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlin.test.assertTrue

class DefaultTaskStoreTest : StoreTest() {
    private fun line(id: String, title: String, selected: Boolean = true, error: String? = null) =
        BulkLine(id, 1, TaskFields(title), error, null, null, selected)

    private fun List<Task>.ids() = map { it.id }

    @Test
    fun `starting shows what is stored`() = storeTest { app ->
        val settings = Settings(Density.COMPACT, ThemeChoice.DARK)
        app.repository.saveSettings(settings)
        app.open(listOf(task("a", due = TODAY), task("b"), task("c", projectId = "p")), listOf(project("p", "Home")))

        assertEquals(AppState.Loading, app.states.first())
        assertEquals(listOf("a"), app.ready.groups[Group.TODAY].ids())
        assertEquals("Home", app.ready.projects.getValue("p").name)
        assertEquals(settings, app.ready.settings)
        assertNull(app.store.notices.value)
    }

    @Test
    fun `adding stores the cleaned task, shows it and can be undone`() = storeTest { app ->
        app.open()
        assertEquals(SaveResult.Saved, app.store.add("a", TaskDraft(TaskFields("  Buy   milk ", dueDate = TODAY))))
        assertEquals("Buy milk", app.ready.groups[Group.TODAY].single().title)
        assertEquals("Added to Today", app.notice.text)
        app.assertInStep()

        app.undo()
        assertTrue(app.task("a").isDeleted)
        assertEquals("Deleted “Buy milk”", app.notice.text)
        assertNull(app.notice.undo)
        app.assertInStep()
    }

    @Test
    fun `a task that is not for today is not said to be`() = storeTest { app ->
        app.open()
        app.store.add("a", TaskDraft(TaskFields("Later", dueDate = TODAY.plusDays(1))))
        assertEquals("Added", app.notice.text)
        app.store.add("b", TaskDraft(TaskFields("Already missed", dueDate = TODAY, dueTime = LocalTime.of(9, 0))))
        assertEquals("Added", app.notice.text)
    }

    @Test
    fun `adding can make a project, or use the one with that name`() = storeTest { app ->
        app.open()
        app.store.add("a", TaskDraft(TaskFields("One"), newProjectName = " Home "))
        app.store.add("b", TaskDraft(TaskFields("Two"), newProjectName = "HOME"))

        assertEquals(listOf("Home"), app.ready.projects.values.map { it.name })
        assertEquals(app.task("a").projectId, app.task("b").projectId)
        app.assertInStep()
    }

    @Test
    fun `a form that is not valid is not saved and says why`() = storeTest { app ->
        app.open()
        val noTitle = assertNotSaved(Problem.Kind.INVALID, app.store.add("a", TaskDraft(TaskFields(" "))))
        assertEquals("Give the task a title.", noTitle.message)
        assertNotSaved(Problem.Kind.INVALID, app.store.add("a", TaskDraft(TaskFields("A"), newProjectName = " ")))
        assertNotSaved(Problem.Kind.INVALID, app.store.addProject(" "))

        assertNull(app.store.notices.value)
        assertTrue(app.ready.tasks.isEmpty() && app.ready.projects.isEmpty())
    }

    @Test
    fun `editing saves, and an edit from an old copy does not`() = storeTest { app ->
        app.open(listOf(task("a", "Old")))
        val original = app.task("a")
        assertEquals(SaveResult.Saved, app.store.edit(original, TaskDraft(TaskFields("New"), newProjectName = "Home")))
        assertEquals("New", app.task("a").title)
        assertEquals("Changes saved", app.notice.text)
        assertNull(app.notice.undo)

        assertNotSaved(Problem.Kind.CONFLICT, app.store.edit(original, TaskDraft(TaskFields("From an old copy"))))
        assertEquals("New", app.task("a").title)
        app.assertInStep()
    }

    @Test
    fun `saving an edit that changes nothing says nothing`() = storeTest { app ->
        app.open(listOf(task("a", "Same")))
        assertEquals(SaveResult.Saved, app.store.edit(app.task("a"), TaskDraft(TaskFields(" Same "))))
        assertNull(app.store.notices.value)
        assertEquals(1, app.task("a").revision)
    }

    @Test
    fun `completing and its undo`() = storeTest { app ->
        app.open(listOf(task("a", "Buy milk", due = TODAY)))
        app.store.complete("a")
        app.settle()
        assertEquals(listOf("a"), app.ready.groups.completed.ids())
        assertEquals("Completed “Buy milk”", app.notice.text)

        app.undo()
        assertEquals(listOf("a"), app.ready.groups[Group.TODAY].ids())
        assertEquals("Reopened “Buy milk”", app.notice.text)
        assertNull(app.notice.undo)
        app.assertInStep()
    }

    @Test
    fun `reopening and its undo`() = storeTest { app ->
        app.open(listOf(task("a").copy(completedAt = NOON)))
        app.store.reopen("a")
        app.settle()
        assertTrue(app.task("a").isActive)
        app.undo()
        assertTrue(app.task("a").isCompleted)
        app.assertInStep()
    }

    @Test
    fun `deleting and its undo`() = storeTest { app ->
        app.open(listOf(task("a", "Buy milk"), task("b")))
        app.store.delete("a")
        app.settle()
        assertEquals(listOf("a"), app.ready.deleted.ids())
        assertEquals("Deleted “Buy milk”", app.notice.text)

        app.undo()
        assertTrue(app.task("a").isActive && app.ready.deleted.isEmpty())
        assertEquals("Restored “Buy milk”", app.notice.text)
        app.assertInStep()
    }

    @Test
    fun `restoring and its undo`() = storeTest { app ->
        app.open(listOf(task("a").copy(deletedAt = NOON), task("b").copy(deletedAt = NOON.plusSeconds(1))))
        assertEquals(listOf("b", "a"), app.ready.deleted.ids())
        app.store.restore("a")
        app.settle()
        assertTrue(app.task("a").isActive)
        app.undo()
        assertEquals(setOf("a", "b"), app.ready.deleted.ids().toSet())
        app.assertInStep()
    }

    @Test
    fun `adding many keeps their order, skips what was not selected and can be undone`() = storeTest { app ->
        app.open()
        val lines = listOf(
            line("z", "First"), line("y", "Second"), line("x", "Skipped", selected = false),
            line("w", "Too long", error = "Too long"), line("a", "Third"),
        )
        assertEquals(SaveResult.Saved, app.store.addAll(lines, newProjectName = "Shopping"))
        assertEquals(listOf("First", "Second", "Third"), app.ready.groups[Group.NO_DATE].map { it.title })
        assertEquals("Added 3 tasks", app.notice.text)
        assertEquals(1, app.ready.projects.size)
        app.assertInStep()

        app.undo()
        assertEquals("Deleted 3 tasks", app.notice.text)
        assertEquals(3, app.ready.deleted.size)
        app.assertInStep()
        assertNotSaved(Problem.Kind.INVALID, app.store.addAll(lines.map { it.copy(selected = false) }))
    }

    @Test
    fun `erasing removes deleted tasks and says how many`() = storeTest { app ->
        app.open(listOf(task("a").copy(deletedAt = NOON), task("b")))
        assertEquals(SaveResult.Saved, app.store.eraseDeleted())
        assertEquals(setOf("b"), app.ready.tasks.keys)
        assertEquals("Permanently deleted 1 task", app.notice.text)
        assertNull(app.notice.undo)
        app.store.dismissNotice(app.notice.id)

        assertEquals(SaveResult.Saved, app.store.eraseDeleted())
        assertNull(app.store.notices.value)
        app.assertInStep()
    }

    @Test
    fun `projects can be added, renamed and deleted without losing tasks`() = storeTest { app ->
        app.open()
        app.store.addProject("Home")
        val home = app.ready.projects.keys.single()
        app.store.add("a", TaskDraft(TaskFields("Sweep", projectId = home)))
        assertNotSaved(Problem.Kind.INVALID, app.store.addProject("home"))
        app.store.addProject("Work")
        assertNotSaved(Problem.Kind.INVALID, app.store.renameProject(home, "work"))
        assertEquals(SaveResult.Saved, app.store.renameProject(home, "House"))
        app.assertInStep()

        assertEquals(SaveResult.Saved, app.store.deleteProject(home))
        assertEquals("Deleted project “House”", app.notice.text)
        assertNull(app.task("a").projectId)
        app.assertInStep()
    }

    @Test
    fun `the last of several quick settings changes wins`() = storeTest { app ->
        app.open()
        app.store.setDensity(Density.COMPACT)
        app.store.setTheme(ThemeChoice.DARK)
        app.store.setDensity(Density.COMFORTABLE)
        app.store.setTheme(ThemeChoice.LIGHT)
        app.settle()
        assertEquals(Settings(Density.COMFORTABLE, ThemeChoice.LIGHT), app.ready.settings)
        app.assertInStep()
    }

    @Test
    fun `every setting is still there the next time the app opens`() = storeTest { app ->
        app.open()
        val mine = ReminderSettings(
            on = false, sound = Sound.None, ringtone = Sound.Chosen("content://sounds/7", "Morning, bells"), vibrate = false,
            forNewTasks = Reminder(Lead.HOUR, rings = true), againAfterMinutes = 30,
        )
        app.store.setLook(Look.GLASS)
        app.store.setReminders { mine }
        app.settle()
        assertEquals(Settings(look = Look.GLASS, reminders = mine), app.repository.load().settings)

        app.store.setReminders { it.copy(forNewTasks = null) }
        app.settle()
        assertNull(app.repository.load().settings.reminders.forNewTasks)
        app.assertInStep()
    }

    @Test
    fun `a reminder is kept with its time and goes when the time does`() = storeTest { app ->
        app.open()
        val timed = TaskFields("Call", dueDate = app.ready.now.date, dueTime = LocalTime.of(15, 0), reminder = Reminder(Lead.TEN_MINUTES, rings = true))
        assertEquals(SaveResult.Saved, app.store.add("a", TaskDraft(timed)))
        assertEquals(timed, app.task("a").fields)
        assertEquals(SaveResult.Saved, app.store.edit(app.task("a"), TaskDraft(timed.copy(dueTime = null))))
        assertNull(app.task("a").reminder)
        app.assertInStep()
    }

    @Test
    fun `a draft is kept until the task is added`() = storeTest { app ->
        app.open()
        assertNull(app.store.loadDraft())
        app.store.saveDraft(TaskDraft(TaskFields("B")))
        app.store.saveDraft(TaskDraft(TaskFields("Bu")))
        assertEquals(TaskDraft(TaskFields("Bu")), app.store.loadDraft())
        app.settle()
        assertEquals(TaskDraft(TaskFields("Bu")), app.repository.loadDraft())

        app.store.add("a", TaskDraft(TaskFields("Buy")))
        app.settle()
        assertNull(app.store.loadDraft())
        assertNull(app.repository.loadDraft())
    }

    @Test
    fun `dismissing an old notice leaves the new one`() = storeTest { app ->
        app.open(listOf(task("a"), task("b")))
        app.store.complete("a")
        app.settle()
        val old = app.notice
        app.store.complete("b")
        app.settle()

        app.store.dismissNotice(old.id)
        assertEquals("Completed “Task b”", app.notice.text)
        app.store.dismissNotice(app.notice.id)
        assertNull(app.store.notices.value)
    }

    @Test
    fun `long titles are shortened at a whole character`() {
        val family = "👩‍👩‍👧‍👦"
        assertEquals("a".repeat(40), shortened("a".repeat(40)))
        assertEquals("a".repeat(39) + "…", shortened("a".repeat(41)))
        assertEquals(family.repeat(40), shortened(family.repeat(40)))
        assertEquals(family.repeat(39) + "…", shortened(family.repeat(41)))
        assertEquals("a".repeat(38) + "…", shortened("a".repeat(38) + " " + "b".repeat(20)))
        assertEquals("", shortened(""))
    }

    @Test
    fun `starting again when open changes nothing`() = storeTest { app ->
        app.open(listOf(task("a")))
        val before = app.ready
        app.store.start()
        app.settle()
        assertSame(before, app.ready)
    }
}
