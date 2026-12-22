package app.tidytasks.core.store

import app.tidytasks.core.data.TODAY
import app.tidytasks.core.data.task
import app.tidytasks.core.model.TaskDraft
import app.tidytasks.core.model.TaskFields
import app.tidytasks.core.rules.Group
import java.time.Duration
import java.time.Instant
import java.time.LocalTime
import java.time.ZoneId
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotSame
import kotlin.test.assertSame
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent

@OptIn(ExperimentalCoroutinesApi::class)
class StoreTimeTest : StoreTest() {
    private fun TestScope.pass(time: Duration) {
        advanceTimeBy(time.toMillis())
        runCurrent()
    }

    private fun AppState.Ready.groupOf(id: String): Group =
        groups.active.entries.single { (_, tasks) -> tasks.any { it.id == id } }.key

    @Test
    fun `at midnight today's tasks become overdue and tomorrow's become today's`() =
        storeTest(startsAt = Instant.parse("2026-03-10T23:58:30Z")) { app ->
            app.open(listOf(task("today", due = TODAY), task("tomorrow", due = TODAY.plusDays(1))))

            pass(Duration.ofMillis(89_999))
            assertEquals(Group.TODAY, app.ready.groupOf("today"))
            assertEquals(Group.UPCOMING, app.ready.groupOf("tomorrow"))

            pass(Duration.ofMillis(1))
            assertEquals(Group.OVERDUE, app.ready.groupOf("today"))
            assertEquals(Group.TODAY, app.ready.groupOf("tomorrow"))
            assertEquals(TODAY.plusDays(1), app.ready.now.date)
            app.assertInStep()
        }

    @Test
    fun `days keep turning while the app stays open`() = storeTest { app ->
        app.open(listOf(task("a", due = TODAY.plusDays(2))))
        pass(Duration.ofHours(36))
        assertEquals(Group.TODAY, app.ready.groupOf("a"))
        pass(Duration.ofHours(24))
        assertEquals(Group.OVERDUE, app.ready.groupOf("a"))
    }

    @Test
    fun `a timed task becomes overdue just after its minute, not at it`() = storeTest { app ->
        app.open(listOf(task("a", due = TODAY, time = LocalTime.of(12, 5))))
        pass(Duration.ofMinutes(5))
        assertEquals(Group.TODAY, app.ready.groupOf("a"))
        pass(Duration.ofMillis(1))
        assertEquals(Group.OVERDUE, app.ready.groupOf("a"))
    }

    @Test
    fun `a deadline added later is noticed on time`() = storeTest { app ->
        app.open()
        pass(Duration.ofMillis(59_500))
        app.store.add("a", TaskDraft(TaskFields("Soon", dueDate = TODAY, dueTime = LocalTime.of(12, 1))))
        assertEquals(Group.TODAY, app.ready.groupOf("a"))
        pass(Duration.ofMillis(501))
        assertEquals(Group.OVERDUE, app.ready.groupOf("a"))
    }

    @Test
    fun `nothing is grouped again while nothing can have changed`() = storeTest { app ->
        app.open(listOf(task("a", due = TODAY)))
        val before = app.ready
        pass(Duration.ofHours(3))
        app.store.refreshNow()
        app.settle()
        assertSame(before, app.ready)
    }

    @Test
    fun `a new timezone is noticed when the app comes back`() = storeTest { app ->
        app.open(listOf(task("a", due = TODAY.plusDays(1)), task("b", due = TODAY, time = LocalTime.of(18, 0))))
        assertEquals(Group.UPCOMING, app.ready.groupOf("a"))
        assertEquals(Group.TODAY, app.ready.groupOf("b"))

        app.zone = ZoneId.of("Pacific/Kiritimati")
        app.store.refreshNow()
        app.settle()

        assertEquals(app.zone, app.ready.now.zone)
        assertEquals(Group.TODAY, app.ready.groupOf("a"))
        assertEquals(Group.OVERDUE, app.ready.groupOf("b"))
        assertEquals(TODAY.plusDays(1), app.task("a").dueDate, "A due date never moves with the timezone")
    }

    @Test
    fun `a clock moved by hand, in either direction, is noticed within a minute`() = storeTest { app ->
        app.open(listOf(task("a", due = TODAY)))

        app.clockMoved = Duration.ofDays(1)
        pass(Duration.ofMinutes(1))
        assertEquals(Group.OVERDUE, app.ready.groupOf("a"))

        app.clockMoved = Duration.ofDays(-1)
        pass(Duration.ofMinutes(1))
        assertEquals(Group.UPCOMING, app.ready.groupOf("a"))
    }

    @Test
    fun `every change is grouped for the time it happens`() = storeTest { app ->
        app.open(listOf(task("a")))
        val before = app.ready.now
        pass(Duration.ofSeconds(30))
        app.store.complete("a")
        app.settle()
        assertNotSame(before, app.ready.now)
        assertEquals(app.clock.instant(), app.ready.now.instant)
        assertEquals(app.clock.instant(), app.task("a").completedAt)
    }
}
