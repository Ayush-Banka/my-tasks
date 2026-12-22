package app.tidytasks.core.updates

import java.time.Clock
import java.time.Duration
import java.time.Instant
import java.time.ZoneId
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher

class UpdatesTest {
    private val newer = Release(4, "1.1.1", 1_000, "0".repeat(64))
    private var now = Instant.parse("2026-03-10T12:00:00Z")

    private val clock = object : Clock() {
        override fun instant() = now
        override fun getZone() = error("not used")
        override fun withZone(zone: ZoneId) = this
    }

    private class Source(var newest: Release?) : UpdateSource {
        var problem: UpdateProblem? = null
        var checks = 0
        var downloads = 0
        var hold: CompletableDeferred<Unit>? = null

        override suspend fun newest(): Release? {
            checks++
            problem?.let { throw UpdateException(it) }
            return newest
        }

        override suspend fun download(release: Release, onProgress: (Long) -> Unit) {
            downloads++
            onProgress(400)
            hold?.await()
            problem?.let { throw UpdateException(it) }
        }
    }

    private class Installer(var allowed: Boolean = true) : UpdateInstaller {
        val installed = mutableListOf<Release>()
        var asked = 0
        var onInstall: () -> Unit = {}
        override fun mayInstall() = allowed
        override fun openPermission() { asked++ }
        override suspend fun install(release: Release) { installed += release; onInstall() }
    }

    private class Memory : UpdateMemory {
        override var checkedAt: Instant? = null
        override var laterCode = 0L
        override var laterAt: Instant? = null
    }

    private val source = Source(newer)
    private val installer = Installer()
    private val memory = Memory()

    @OptIn(ExperimentalCoroutinesApi::class)
    private fun app(current: Long = 3) = Updates(current, source, installer, memory, clock, TestScope(UnconfinedTestDispatcher()))

    private val updates = app()

    @Test
    fun `a newer version is offered but not downloaded until it is asked for`() {
        updates.checkQuietly()
        assertEquals(UpdateState.Available(newer), updates.state.value)
        assertTrue(updates.banner.value)
        assertEquals(0, source.downloads)

        updates.update()
        assertEquals(1, source.downloads)
        assertEquals(listOf(newer), installer.installed)
        assertEquals(UpdateState.Installing(newer), updates.state.value)
    }

    @Test
    fun `the same or an older version, and no version at all, are not offered`() {
        for (other in listOf(newer.copy(code = 3), newer.copy(code = 2), null)) {
            source.newest = other
            updates.check()
            assertEquals(UpdateState.None(checked = true), updates.state.value, "$other")
            assertFalse(updates.banner.value)
        }
        updates.update()
        assertEquals(0, source.downloads)
    }

    @Test
    fun `it looks again after an hour, also after the clock was set back`() {
        source.newest = newer.copy(code = 3)
        updates.checkQuietly()
        now += Duration.ofMinutes(59)
        app().checkQuietly()
        assertEquals(1, source.checks)
        now += Duration.ofMinutes(1)
        app().checkQuietly()
        assertEquals(2, source.checks)
        now -= Duration.ofDays(300)
        app().checkQuietly()
        assertEquals(3, source.checks)
    }

    @Test
    fun `a quiet check that fails says nothing and is tried again next time`() {
        source.problem = UpdateProblem.OFFLINE
        updates.checkQuietly()
        assertEquals(UpdateState.None(), updates.state.value)
        updates.checkQuietly()
        assertEquals(2, source.checks)
    }

    @Test
    fun `a check that was asked for says what went wrong`() {
        source.problem = UpdateProblem.OFFLINE
        updates.check()
        assertEquals(UpdateState.Failed(UpdateProblem.OFFLINE, null), updates.state.value)
    }

    @Test
    fun `later puts the banner away for a day, and a still newer version brings it back at once`() {
        updates.checkQuietly()
        updates.later()
        assertFalse(updates.banner.value)
        assertEquals(UpdateState.Available(newer), updates.state.value, "Settings still offers it")

        memory.checkedAt = null
        now += Duration.ofHours(23)
        val soon = app().also { it.checkQuietly() }
        assertFalse(soon.banner.value)

        memory.checkedAt = null
        source.newest = newer.copy(code = 5, name = "1.1.2")
        assertTrue(app().also { it.checkQuietly() }.banner.value)

        source.newest = newer
        memory.checkedAt = null
        now += Duration.ofHours(1)
        assertTrue(app().also { it.checkQuietly() }.banner.value)
    }

    @Test
    fun `without permission it waits, and goes on when the person comes back`() {
        installer.allowed = false
        updates.check()
        updates.update()
        assertEquals(UpdateState.NeedsPermission(newer), updates.state.value)
        updates.openPermission()
        assertEquals(1, installer.asked)

        now += Duration.ofDays(2)
        updates.checkQuietly()
        updates.resume()
        assertEquals(UpdateState.NeedsPermission(newer), updates.state.value, "still not allowed")

        installer.allowed = true
        updates.resume()
        assertEquals(listOf(newer), installer.installed)
        assertEquals(1, source.downloads, "it is not downloaded a second time")
        updates.resume()
        assertEquals(1, installer.installed.size)
    }

    @Test
    fun `progress is shown and a download can be stopped`() {
        source.hold = CompletableDeferred()
        updates.check()
        updates.update()
        assertEquals(UpdateState.Downloading(newer, 400), updates.state.value)
        updates.update()
        updates.check()
        assertEquals(1, source.downloads, "one at a time")
        updates.cancel()
        assertEquals(UpdateState.Available(newer), updates.state.value)
        assertTrue(installer.installed.isEmpty())
    }

    @Test
    fun `a download that fails can be tried again and nothing is installed`() {
        updates.check()
        for (problem in listOf(UpdateProblem.OFFLINE, UpdateProblem.NO_SPACE, UpdateProblem.NOT_GENUINE)) {
            source.problem = problem
            updates.update()
            assertEquals(UpdateState.Failed(problem, newer), updates.state.value)
        }
        assertTrue(installer.installed.isEmpty())
        source.problem = null
        updates.update()
        assertEquals(1, installer.installed.size)
    }

    @Test
    fun `saying no to Android's question is shown, even when the answer comes at once`() {
        installer.onInstall = { updates.installFailed() }
        updates.check()
        updates.update()
        assertEquals(UpdateState.Failed(UpdateProblem.NOT_INSTALLED, newer), updates.state.value)
    }

    @Test
    fun `an offer comes back when the app is started again, until it is put away`() {
        updates.checkQuietly()
        assertTrue(updates.banner.value)
        val restarted = app().also { it.checkQuietly() }
        assertTrue(restarted.banner.value, "the same day")
        restarted.later()
        assertFalse(app().also { it.checkQuietly() }.banner.value)
    }
}
