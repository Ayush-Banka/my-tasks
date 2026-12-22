package app.tidytasks.core.reminders

import app.tidytasks.core.model.Lead
import app.tidytasks.core.model.Reminder
import app.tidytasks.core.model.ReminderSettings
import app.tidytasks.core.model.Task
import app.tidytasks.core.model.TaskFields
import java.time.Clock
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class RemindersTest {
    private val zone = ZoneId.of("UTC")
    private var now = at("10:00")
    private var tasks = emptyMap<String, Task>()
    private var settings = ReminderSettings()

    private val clock = object : Clock() {
        override fun instant() = now
        override fun getZone() = error("The zone is asked for separately")
        override fun withZone(zone: ZoneId) = this
    }

    private inner class FakePhone : ReminderPhone {
        override val showing = mutableMapOf<String, Instant?>()
        val shown = mutableListOf<Pair<String, Manner>>()
        var wake: Instant? = null
        var wakeRings = false

        override fun show(task: Task, manner: Manner) {
            shown += task.id to manner
            showing[task.id] = if (manner == Manner.RING) now else null
        }
        override fun hide(taskId: String) { showing -= taskId }
        override fun wakeAt(at: Instant?, rings: Boolean) { wake = at; wakeRings = rings }
    }

    private class FakeMemory : ReminderMemory {
        override var remindedUntil: Instant? = null
        override var again = emptyMap<String, Instant>()
    }

    private val phone = FakePhone()
    private val memory = FakeMemory()
    private val reminders = Reminders(phone, memory, clock) { zone }

    private fun at(time: String, day: String = "2026-03-10"): Instant = Instant.parse("${day}T$time:00Z")

    private fun task(id: String, time: String, reminder: Reminder? = Reminder(), set: Instant = at("08:00")) =
        Task(id, TaskFields("Task $id", dueDate = LocalDate.of(2026, 3, 10), dueTime = LocalTime.parse(time), reminder = reminder), set, updatedAt = set)

    private fun have(vararg list: Task) { tasks = list.associateBy { it.id } }
    private fun sync() = reminders.sync(tasks, settings)
    private fun syncAt(time: String) { now = at(time); sync() }

    @Test
    fun `a reminder comes once, at its time`() {
        have(task("a", "11:00"))
        sync()
        assertEquals(emptyList(), phone.shown)
        assertEquals(at("11:00"), phone.wake)

        syncAt("11:00")
        sync()
        assertEquals(listOf("a" to Manner.NOTIFY), phone.shown)
        assertNull(phone.wake)
    }

    @Test
    fun `it comes as long before as was asked`() {
        have(
            task("ten", "15:00", Reminder(Lead.TEN_MINUTES)), task("hour", "15:00", Reminder(Lead.HOUR)),
            task("time", "15:00"), task("never", "15:00", reminder = null),
        )
        sync()
        assertEquals(at("14:00"), phone.wake)
        syncAt("14:00")
        assertEquals(at("14:50"), phone.wake)
        syncAt("14:50")
        syncAt("15:00")
        assertEquals(listOf("hour", "ten", "time"), phone.shown.map { it.first })
    }

    @Test
    fun `one that would already be over when it is set comes at the time itself`() {
        assertEquals(at("15:00"), remindAt(task("a", "15:00", Reminder(Lead.HOUR), set = at("14:20")), zone))
        assertEquals(at("15:00"), remindAt(task("a", "15:00", Reminder(Lead.DAY), set = at("08:00")), zone))
        assertEquals(at("14:00"), remindAt(task("a", "15:00", Reminder(Lead.HOUR), set = at("13:59")), zone))
    }

    @Test
    fun `a day before is the same time yesterday, also when the clocks change`() {
        val london = ZoneId.of("Europe/London")
        val date = LocalDate.of(2026, 3, 29)
        assertEquals(at("09:00", "2026-03-28"), remindAt(date, LocalTime.of(9, 0), Lead.DAY, at("08:00"), london))
        assertEquals(at("08:00", "2026-03-29"), remindAt(date, LocalTime.of(9, 0), Lead.AT_TIME, at("08:00"), london))
    }

    @Test
    fun `a task added after its time says nothing`() {
        have(task("a", "09:00", set = at("09:30")))
        sync()
        syncAt("10:30")
        assertEquals(emptyList(), phone.shown)
        assertNull(phone.wake)
    }

    @Test
    fun `the first time the app runs, what is already over is left alone`() {
        have(task("a", "09:00"))
        sync()
        assertEquals(emptyList(), phone.shown)
    }

    @Test
    fun `reminders missed while the phone was off come when it is on again, but not old ones and not ringing`() {
        have(task("ring", "11:00", Reminder(rings = true)), task("a", "12:00"))
        sync()
        syncAt("13:00")
        assertEquals(setOf("ring" to Manner.NOTIFY, "a" to Manner.NOTIFY), phone.shown.toSet())

        have(task("b", "14:00"))
        sync()
        now = at("15:00", "2026-03-11")
        sync()
        assertEquals(2, phone.shown.size)
    }

    @Test
    fun `ringing goes quiet after a while and the reminder stays`() {
        have(task("a", "11:00", Reminder(rings = true)))
        sync()
        syncAt("11:00")
        assertEquals(listOf("a" to Manner.RING), phone.shown)
        assertEquals(at("11:00") + Reminders.RING_FOR, phone.wake)

        syncAt("11:02")
        assertEquals(1, phone.shown.size)
        assertEquals(at("11:05"), phone.wake)

        syncAt("11:05")
        assertEquals("a" to Manner.QUIETLY, phone.shown.last())
        assertEquals(setOf("a"), phone.showing.keys)
        assertNull(phone.wake)
    }

    @Test
    fun `doing, deleting or moving a task takes its reminder away`() {
        val waiting = listOf("done", "deleted", "moved").map { task(it, "11:00") }
        have(*waiting.toTypedArray())
        sync()
        syncAt("11:00")
        assertEquals(3, phone.showing.size)

        have(waiting[0].copy(completedAt = now), waiting[1].copy(deletedAt = now), task("moved", "12:00", set = at("11:00")))
        syncAt("11:01")
        assertEquals(emptySet(), phone.showing.keys)
        assertEquals(at("12:00"), phone.wake)
    }

    @Test
    fun `asking again hides it now and brings it back the same way later`() {
        have(task("a", "11:00", Reminder(rings = true)))
        sync()
        syncAt("11:00")
        now = at("11:01")
        reminders.again("a", tasks, settings)
        assertEquals(emptySet(), phone.showing.keys)
        assertEquals(at("11:11"), phone.wake)

        syncAt("11:05")
        assertEquals(1, phone.shown.size)
        syncAt("11:11")
        assertEquals(listOf("a" to Manner.RING, "a" to Manner.RING), phone.shown)
        assertEquals(emptyMap(), memory.again)
    }

    @Test
    fun `a task done while it waits to come back does not come back`() {
        have(task("a", "11:00"))
        sync()
        syncAt("11:00")
        reminders.again("a", tasks, settings)
        have(task("a", "11:00").copy(completedAt = now))
        syncAt("11:10")
        assertEquals(1, phone.shown.size)
        assertEquals(emptyMap(), memory.again)
    }

    @Test
    fun `switched off, nothing shows, and switching on again does not bring back what was missed`() {
        have(task("a", "11:00"), task("b", "12:00"), task("c", "13:00"))
        sync()
        syncAt("11:00")
        settings = ReminderSettings(on = false)
        sync()
        assertEquals(emptySet(), phone.showing.keys)
        assertNull(phone.wake)

        syncAt("12:00")
        settings = ReminderSettings()
        syncAt("12:30")
        assertEquals(1, phone.shown.size)
        assertEquals(at("13:00"), phone.wake)
    }

    @Test
    fun `stopping hides one reminder for good`() {
        have(task("a", "11:00", Reminder(rings = true)), task("b", "11:00"))
        sync()
        syncAt("11:00")
        reminders.stop("a")
        syncAt("11:05")
        assertEquals(setOf("b"), phone.showing.keys)
        assertEquals(2, phone.shown.size)
    }

    @Test
    fun `turning the clock back neither repeats a reminder at once nor loses the next`() {
        have(task("a", "11:00"), task("b", "12:00"))
        sync()
        syncAt("11:30")
        phone.hide("a")
        syncAt("10:45")
        assertEquals(1, phone.shown.size)
        assertEquals(at("11:00"), phone.wake)
    }

    @Test
    fun `a reminder rings for the same length of time however often it is looked at`() {
        have(task("a", "11:00", Reminder(rings = true)))
        sync()
        for (second in 0..299 step 20) { now = at("11:00") + Duration.ofSeconds(second.toLong()); sync() }
        assertEquals(listOf("a" to Manner.RING), phone.shown)
    }

    @Test
    fun `the phone is told when the next thing rings, so that it treats it as an alarm`() {
        have(task("a", "12:00"), task("b", "13:00", Reminder(rings = true)))
        sync()
        assertEquals(at("12:00") to false, phone.wake to phone.wakeRings)
        syncAt("12:00")
        assertEquals(at("13:00") to true, phone.wake to phone.wakeRings)
        syncAt("13:00")
        assertEquals(at("13:00") + Reminders.RING_FOR to false, phone.wake to phone.wakeRings, "going quiet is no alarm")
        reminders.again("b", tasks, settings)
        assertEquals(at("13:10") to true, phone.wake to phone.wakeRings)
    }
}
