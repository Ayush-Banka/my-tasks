package gallery

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.toAwtImage
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.SkikoComposeUiTest
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasScrollToKeyAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.runSkikoComposeUiTest
import androidx.compose.ui.test.swipeUp
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.platform.Font
import androidx.compose.ui.unit.Density
import app.tidytasks.core.model.Look
import app.tidytasks.core.model.Reminder
import app.tidytasks.core.model.Settings
import app.tidytasks.core.rules.groupTasks
import app.tidytasks.core.store.Notice
import app.tidytasks.core.store.Undo
import app.tidytasks.ui.AppRoot
import app.tidytasks.ui.LocalPhone
import app.tidytasks.ui.Navigator
import app.tidytasks.ui.Screen
import app.tidytasks.ui.ringing.Ringing
import app.tidytasks.ui.ringing.RingingRoot
import app.tidytasks.ui.theme.LocalLetters
import daily.BritishEnglish
import daily.FakeStore
import daily.HOME
import daily.TODAY
import daily.WEEK
import daily.WORK
import java.awt.image.BufferedImage
import java.io.File
import java.time.LocalDateTime
import javax.imageio.ImageIO
import org.junit.Rule
import org.junit.Test

/** The app's own lettering, from the same files the phone uses. */
val LETTERS = FontFamily(
    listOf("regular" to FontWeight.Normal, "medium" to FontWeight.Medium, "semibold" to FontWeight.SemiBold).map { (name, weight) ->
        Font(File("../app/src/main/res/font/overused_grotesk_$name.ttf"), weight)
    },
)

/** Draws every page in each style, side by side, to build/screenshots/gallery. These are pictures to look at, not checks. */
@OptIn(ExperimentalTestApi::class)
class GalleryTest {
    @get:Rule val locale = BritishEnglish()

    private class Shot(val name: String, val steps: SkikoComposeUiTest.(Navigator, FakeStore) -> Unit)

    private val week = WEEK.map { if (it.id == "t1") it.copy(fields = it.fields.copy(reminder = Reminder(rings = true))) else it }

    private fun draw(shot: Shot, dark: Boolean, look: Look, width: Int, height: Int, text: Float): BufferedImage {
        lateinit var image: BufferedImage
        runSkikoComposeUiTest(Size(width * 2f, height * 2f), Density(2f, text)) {
            val store = FakeStore(week, listOf(HOME, WORK), settings = Settings(look = look))
            val nav = Navigator()
            val app: @Composable () -> Unit = {
                CompositionLocalProvider(LocalLetters provides LETTERS, LocalPhone provides PretendPhone()) { AppRoot(store, dark, nav) }
            }
            setContent(app)
            waitForIdle()
            shot.steps(this, nav, store)
            waitForIdle()
            image = captureToImage().toAwtImage()
        }
        return image
    }

    private fun sheet(name: String, shots: List<Shot>, width: Int = 390, height: Int = 844, text: Float = 1f, looks: List<Pair<Boolean, Look>> = STYLES) {
        val gap = 24
        for ((dark, look) in looks) {
            val all = BufferedImage((width + gap) * shots.size - gap, height, BufferedImage.TYPE_INT_RGB)
            val pen = all.createGraphics()
            pen.setRenderingHint(java.awt.RenderingHints.KEY_INTERPOLATION, java.awt.RenderingHints.VALUE_INTERPOLATION_BICUBIC)
            shots.forEachIndexed { i, shot -> pen.drawImage(draw(shot, dark, look, width, height, text), i * (width + gap), 0, width, height, null) }
            val file = File(System.getProperty("screenshots"), "gallery/$name-${look.name.lowercase()}-${if (dark) "dark" else "light"}.png")
            file.parentFile.mkdirs()
            ImageIO.write(all, "png", file)
        }
    }

    private fun SkikoComposeUiTest.tap(text: String) = touch(hasText(text))
    private fun SkikoComposeUiTest.press(name: String) = touch(hasContentDescription(name, substring = true))
    private fun SkikoComposeUiTest.touch(what: SemanticsMatcher) {
        waitForIdle()
        if (onAllNodes(what).fetchSemanticsNodes().isEmpty()) onNode(hasScrollToKeyAction()).performScrollToNode(what)
        val found = onAllNodes(what).onFirst()
        try { found.performScrollTo() } catch (_: AssertionError) { }
        found.performClick()
        waitForIdle()
    }

    private fun SkikoComposeUiTest.down() { waitForIdle(); onAllNodes(hasScrollAction()).onFirst().performTouchInput { swipeUp() } }
    private fun on(name: String, screen: Screen, steps: SkikoComposeUiTest.(Navigator, FakeStore) -> Unit = { _, _ -> }) = Shot(name) { nav, store ->
        if (screen in listOf(Screen.Today, Screen.Overview, Screen.Projects)) nav.showMain(screen) else nav.open(screen)
        waitForIdle()
        steps(nav, store)
    }

    private val everyday = listOf(
        on("today", Screen.Today), on("overview", Screen.Overview) { _, _ -> tap("Upcoming") }, on("projects", Screen.Projects),
        on("one project", Screen.OneProject("home")),
        Shot("first") { _, store -> store.state.value = store.ready.copy(tasks = emptyMap(), groups = groupTasks(emptyList(), store.ready.now)) },
        on("undo", Screen.Today) { _, store -> store.notices.value = Notice(1, "Buy stamps is done", Undo.Restore(listOf("x"))) },
    )
    private val adding = listOf(
        on("new", Screen.Today) { nav, _ -> nav.newTask(TODAY) },
        on("time", Screen.Today) { nav, _ -> nav.newTask(TODAY); press("Time: ") },
        on("date", Screen.Today) { nav, _ -> nav.newTask(TODAY); tap("Pick a date") },
        on("edit", Screen.Today) { nav, _ -> nav.edit("t2") },
        on("remind", Screen.Today) { nav, _ -> nav.edit("t1"); press("Reminder: ") },
    )
    private val finding = listOf(
        on("filter", Screen.Overview) { _, _ -> press("Filter") },
        on("search", Screen.Search) { _, _ -> onNode(hasSetTextAction()).performTextInput("the") },
        on("project choice", Screen.Today) { nav, _ -> nav.newTask(TODAY); press("Project: ") },
        on("new project", Screen.Projects) { _, _ -> tap("New project") },
        on("delete project", Screen.OneProject("home")) { _, _ -> press("Change project"); tap("Delete project") },
    )
    private val rest = listOf(
        on("settings", Screen.Settings), on("settings end", Screen.Settings) { _, _ -> down() }, on("notifications", Screen.Notifications),
        on("sound", Screen.Notifications) { _, _ -> press("Alarm ringtone") }, on("paste", Screen.BulkPaste),
    )
    private val alike = listOf(
        on("duplicates", Screen.Duplicates), on("compare", Screen.Compare(listOf("u4", "n2"))), on("merge", Screen.Compare(listOf("u4", "n2"))) { _, _ -> tap("Merge") },
        on("already there", Screen.Today) { nav, _ ->
            nav.newTask(TODAY); waitForIdle(); onNode(hasSetTextAction()).performTextInput("Order groceries"); tap("Add task")
        },
        on("deleted", Screen.RecentlyDeleted) { _, store -> store.delete("t2"); store.delete("u1") },
    )

    @Test fun everyday() = sheet("1-everyday", everyday)
    @Test fun adding() = sheet("2-adding", adding)
    @Test fun finding() = sheet("3-finding", finding)
    @Test fun rest() = sheet("4-the-rest", rest)
    @Test fun alike() = sheet("5-alike", alike)
    /** The ringing page is a page of its own, outside the rest of the app. Its bell never stands still, so time is stopped. */
    @Test fun ringing() {
        for ((name, width, height, text) in listOf(Phone("ringing", 390, 844, 1f), Phone("ringing-small-large-text", 320, 568, 2f))) for ((dark, look) in STYLES) {
            runSkikoComposeUiTest(Size(width * 2f, height * 2f), Density(2f, text)) {
                mainClock.autoAdvance = false
                setContent {
                    CompositionLocalProvider(LocalLetters provides LETTERS) {
                        RingingRoot(Ringing("Call the dentist about Thursday", "Home"), LocalDateTime.of(2026, 3, 10, 11, 0), Settings(look = look), dark, {}, {}, {})
                    }
                }
                mainClock.advanceTimeBy(700)
                val file = File(System.getProperty("screenshots"), "gallery/$name-${look.name.lowercase()}-${if (dark) "dark" else "light"}.png")
                file.parentFile.mkdirs()
                ImageIO.write(captureToImage().toAwtImage(), "png", file)
            }
        }
    }

    private data class Phone(val name: String, val width: Int, val height: Int, val text: Float)

    @Test fun small() {
        sheet("6-small", everyday + adding, 320, 568, looks = STYLES.take(1))
        sheet("7-small-large-text", everyday + adding, 320, 568, text = 2f, looks = STYLES.take(1))
        sheet("8-small-large-text", finding + rest + alike, 320, 568, text = 2f, looks = STYLES.take(1))
    }

    private companion object {
        val STYLES = listOf(false to Look.GLASS, true to Look.GLASS, false to Look.NORMAL, true to Look.NORMAL)
    }
}
