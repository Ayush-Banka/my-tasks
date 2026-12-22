package secondary

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.LocalSaveableStateRegistry
import androidx.compose.runtime.saveable.SaveableStateRegistry
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.DesktopComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.SemanticsNodeInteractionsProvider
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.isSelectable
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.Density
import app.tidytasks.ui.AppRoot
import app.tidytasks.ui.LocalBackHandler
import app.tidytasks.ui.Navigator
import app.tidytasks.ui.Screen
import org.junit.rules.ExternalResource
import java.io.Serializable
import java.util.Locale

/** Dates and times on screen follow the phone's language, so tests choose one. */
class BritishEnglish : ExternalResource() {
    private val before = Locale.getDefault()
    override fun before() = Locale.setDefault(Locale.UK)
    override fun after() = Locale.setDefault(before)
}

/** The phone's back button: the last enabled handler on screen gets it, as on Android. */
class BackButton {
    private val handlers = mutableListOf<() -> (() -> Unit)?>()

    fun press() {
        handlers.asReversed().firstNotNullOf { it() }()
    }

    @Composable
    fun Handler(enabled: Boolean, onBack: () -> Unit) {
        val latest = rememberUpdatedState(if (enabled) onBack else null)
        DisposableEffect(Unit) {
            val handler = { latest.value }
            handlers += handler
            onDispose { handlers -= handler }
        }
    }
}

/** One screen of the real app, opened from Today, with a back button. */
class OpenApp(val store: FakeStore, screen: Screen) {
    val nav = Navigator(listOf(Screen.Today, screen))
    val back = BackButton()

    @Composable
    fun Content(dark: Boolean = false) {
        CompositionLocalProvider(LocalBackHandler provides { enabled, onBack -> back.Handler(enabled, onBack) }) {
            AppRoot(store, systemDark = dark, nav = nav)
        }
    }
}

/**
 * Keeps the state of [content] the way Android does when the phone is turned: saved, thrown away, and built again from
 * what was saved. Compose's own tester for this only works on Android.
 */
@OptIn(ExperimentalTestApi::class)
class TurningPhone(private val test: DesktopComposeUiTest) {
    private var registry by mutableStateOf<SaveableStateRegistry?>(newRegistry(null))

    fun setContent(content: @Composable () -> Unit) = test.setContent {
        registry?.let { CompositionLocalProvider(LocalSaveableStateRegistry provides it, content) }
    }

    fun turn() {
        test.waitForIdle()
        val saved = test.runOnUiThread { registry!!.performSave().also { registry = null } }
        test.waitForIdle()
        registry = newRegistry(saved)
        test.waitForIdle()
    }

    /** Refuses what Android could not store. */
    private fun newRegistry(saved: Map<String, List<Any?>>?) =
        SaveableStateRegistry(saved) { value -> (if (value is MutableState<*>) value.value else value).let { it == null || it is Serializable } }
}

/** Runs [test] on a screen of exactly this size in dp, drawn at two pixels per dp. */
@OptIn(ExperimentalTestApi::class)
fun onPhone(width: Int, height: Int, fontScale: Float = 1f, test: suspend DesktopComposeUiTest.() -> Unit) {
    DesktopComposeUiTest(width * 2, height * 2, density = Density(2f, fontScale), useStandardTestDispatcherForComposition = true)
        .runTest { (this as DesktopComposeUiTest).test() }
}

fun SemanticsNodeInteractionsProvider.text(text: String): SemanticsNodeInteraction = onNode(hasText(text))
fun SemanticsNodeInteractionsProvider.icon(name: String): SemanticsNodeInteraction = onNode(hasContentDescription(name))
fun SemanticsNodeInteractionsProvider.button(text: String): SemanticsNodeInteraction = onNode(hasText(text) and hasClickAction())
fun SemanticsNodeInteractionsProvider.dialogButton(text: String): SemanticsNodeInteraction =
    onNode(hasText(text) and hasClickAction() and hasAnyAncestor(isDialog()))
fun SemanticsNodeInteractionsProvider.field(label: String): SemanticsNodeInteraction = onNode(hasText(label) and hasSetTextAction())

/** One option of a group, as opposed to the same words elsewhere on the screen. */
fun SemanticsNodeInteractionsProvider.choice(text: String): SemanticsNodeInteraction = onNode(hasText(text) and isSelectable())

fun keepOnlyButton() = hasText("Keep only this one") and hasClickAction()

/** Opens what can be done with the project whose page is open. */
fun SemanticsNodeInteractionsProvider.changeProject(how: String) {
    icon("Change project").performClick()
    button(how).performClick()
}

/** Brings a button into view if it scrolls with the content. Pinned buttons are always in view. */
fun SemanticsNodeInteraction.reveal(): SemanticsNodeInteraction = try {
    performScrollTo()
} catch (_: AssertionError) {
    this
}
