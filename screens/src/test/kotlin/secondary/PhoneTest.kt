package secondary

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.DesktopComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import app.tidytasks.core.updates.Release
import app.tidytasks.core.updates.UpdateException
import app.tidytasks.core.updates.UpdateInstaller
import app.tidytasks.core.updates.UpdateMemory
import app.tidytasks.core.updates.UpdateProblem
import app.tidytasks.core.updates.UpdateSource
import app.tidytasks.core.updates.Updates
import app.tidytasks.ui.Allowed
import app.tidytasks.ui.LocalPhone
import app.tidytasks.ui.Screen
import gallery.PretendPhone
import java.time.Clock
import java.time.Instant
import kotlin.test.assertEquals
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import org.junit.Rule
import org.junit.Test

/** What the pages ask of the phone: updates, notifications and links. */
@OptIn(ExperimentalTestApi::class)
class PhoneTest {
    @get:Rule val locale = BritishEnglish()

    private class Source : UpdateSource {
        var newest: Release? = Release(4, "1.1.1", 8_000_000, "0".repeat(64))
        var problem: UpdateProblem? = null
        override suspend fun newest() = newest
        override suspend fun download(release: Release, onProgress: (Long) -> Unit) { problem?.let { throw UpdateException(it) } }
    }

    private class Installer : UpdateInstaller {
        var allowed = false
        var asked = 0
        var installed = 0
        override fun mayInstall() = allowed
        override fun openPermission() { asked++ }
        override suspend fun install(release: Release) { installed++ }
    }

    private class Memory : UpdateMemory {
        override var checkedAt: Instant? = null
        override var laterCode = 0L
        override var laterAt: Instant? = null
    }

    private val source = Source()
    private val installer = Installer()
    private val updates = Updates(3, source, installer, Memory(), Clock.systemUTC(), CoroutineScope(Dispatchers.Unconfined))

    private fun DesktopComposeUiTest.open(phone: PretendPhone, screen: Screen): OpenApp {
        val app = OpenApp(FakeStore(listOf(MILK), listOf(HOME)), screen)
        setContent { CompositionLocalProvider(LocalPhone provides phone) { app.Content() } }
        waitForIdle()
        return app
    }

    private fun DesktopComposeUiTest.reach(text: String) {
        if (onAllNodes(hasText(text)).fetchSemanticsNodes().isEmpty()) onAllNodes(hasScrollToNodeAction()).onFirst().performScrollToNode(hasText(text))
        button(text).reveal().performClick()
        waitForIdle()
    }

    @Test
    fun `the banner leads from the offer to Android's question`() = onPhone(320, 568) {
        open(PretendPhone(updates = updates), Screen.Overview)
        onNodeWithText("Update").assertDoesNotExist()
        updates.checkQuietly()
        waitForIdle()
        text("Version 1.1.1 is ready").assertIsDisplayed()

        source.problem = UpdateProblem.OFFLINE
        reach("Update")
        text(UpdateProblem.OFFLINE.message).assertIsDisplayed()

        source.problem = null
        reach("Try again")
        reach("Turn on")
        assertEquals(1, installer.asked)
        installer.allowed = true
        updates.resume()
        waitForIdle()
        text("Almost done").assertIsDisplayed()
        assertEquals(1, installer.installed)
    }

    @Test
    fun `the banner is there on every main page, also before there is any task`() = onPhone(390, 844) {
        val app = OpenApp(FakeStore(), Screen.Today)
        setContent { CompositionLocalProvider(LocalPhone provides PretendPhone(updates = updates)) { app.Content() } }
        updates.checkQuietly()
        for (page in listOf(Screen.Today, Screen.Overview, Screen.Projects)) {
            app.nav.showMain(page)
            waitForIdle()
            text("Version 1.1.1 is ready").assertIsDisplayed()
        }
    }

    @Test
    fun `Later puts the banner away, and Settings still offers the update`() = onPhone(390, 844) {
        val app = open(PretendPhone(updates = updates), Screen.Overview)
        updates.checkQuietly()
        waitForIdle()
        reach("Later")
        onNodeWithText("Version 1.1.1 is ready").assertDoesNotExist()
        app.nav.open(Screen.Settings)
        waitForIdle()
        reach("Check for updates")
        text("Version 1.1.1 is ready").reveal().assertIsDisplayed()
        source.newest = null
        reach("Check for updates")
        text("You have the newest version").assertIsDisplayed()
    }

    @Test
    fun `the line about who made it opens the page of the person who made it`() = onPhone(390, 844) {
        val phone = PretendPhone(updates = updates)
        open(phone, Screen.Settings)
        reach("Made by Ayush Banka")
        assertEquals(listOf("https://www.linkedin.com/in/ayush-banka/"), phone.asked)
    }

    @Test
    fun `Notifications says what the phone is holding back and helps to change it`() = onPhone(390, 844) {
        val phone = PretendPhone(Allowed(notifications = false, fullScreen = false, onTime = false))
        open(phone, Screen.Notifications)
        reach("Allow notifications")
        phone.allowed.value = Allowed(notifications = true, fullScreen = false, onTime = false)
        waitForIdle()
        reach("Allow exact alarms")
        phone.allowed.value = Allowed(notifications = true, fullScreen = false, onTime = true)
        waitForIdle()
        reach("Allow full screen")
        reach("Reminder")
        reach("Alarm")
        assertEquals(listOf("NOTIFICATIONS", "ON_TIME", "FULL_SCREEN", "remind", "ring"), phone.asked)
    }
}
