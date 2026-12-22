package secondary

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.performClick
import app.tidytasks.core.model.Settings
import app.tidytasks.ui.LocalBackHandler
import app.tidytasks.ui.ringing.Ringing
import app.tidytasks.ui.ringing.RingingRoot
import app.tidytasks.ui.ringing.reminderWords
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import kotlin.test.assertEquals
import org.junit.Rule
import org.junit.Test

@OptIn(ExperimentalTestApi::class)
class RingingTest {
    @get:Rule val locale = BritishEnglish()

    @Test
    fun `every answer is in reach on a small phone with very large text, and going back does not leave it ringing unseen`() = onPhone(320, 568, fontScale = 2f) {
        val answers = mutableListOf<String>()
        val back = BackButton()
        // The bell never stands still, so the clock is moved by hand.
        mainClock.autoAdvance = false
        setContent {
            CompositionLocalProvider(LocalBackHandler provides { enabled, onBack -> back.Handler(enabled, onBack) }) {
                RingingRoot(
                    Ringing("Call the dentist about the appointment on Thursday and ask whether the X-ray is ready", "Home"),
                    LocalDateTime.of(2026, 3, 10, 11, 0), Settings(), systemDark = false,
                    onDone = { answers += "done" }, onAgain = { answers += "again" }, onStop = { answers += "stop" },
                )
            }
        }
        mainClock.advanceTimeBy(500)
        text("11:00").assertIsDisplayed()
        onNode(hasText("Call the dentist", substring = true)).assertIsDisplayed()
        back.press()
        for (name in listOf("Mark as done", "In 10 minutes", "Stop")) {
            button(name).assertIsDisplayed().performClick()
            mainClock.advanceTimeBy(1_000)
        }
        assertEquals(listOf("done", "again", "stop"), answers)
    }

    @Test
    fun `a notification says how the time of the task and this moment relate`() {
        val day = LocalDate.of(2026, 3, 10)
        val eleven = LocalTime.of(11, 0)
        fun words(now: String) = reminderWords(day, eleven, LocalDateTime.parse(now))
        assertEquals("It's 11:00", words("2026-03-10T11:00:03"))
        assertEquals("Due at 11:00", words("2026-03-10T10:50:00"))
        assertEquals("Due tomorrow at 11:00", words("2026-03-09T11:00:00"))
        assertEquals("Was due at 11:00", words("2026-03-10T11:10:00"))
        assertEquals("Was due yesterday at 11:00", words("2026-03-11T08:00:00"))
    }
}
