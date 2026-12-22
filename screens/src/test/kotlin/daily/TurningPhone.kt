package daily

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.LocalSaveableStateRegistry
import androidx.compose.runtime.saveable.SaveableStateRegistry
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import java.io.Serializable

/** Throws the screens away and builds them again from what they saved, as Android does when the phone turns. */
@OptIn(ExperimentalTestApi::class)
class TurningPhone(private val test: ComposeUiTest) {
    private var registry by mutableStateOf<SaveableStateRegistry?>(SaveableStateRegistry(null, ::fitsInABundle))

    fun setContent(content: @Composable () -> Unit) = test.setContent {
        registry?.let { CompositionLocalProvider(LocalSaveableStateRegistry provides it, content = content) }
    }

    fun turn() = turn { test.waitForIdle() }

    /** Turns the phone while something is still moving. Needs the clock to be stopped. */
    fun turnMidway() = turn { repeat(2) { test.mainClock.advanceTimeByFrame() } }

    private fun turn(settle: () -> Unit) {
        val saved = test.runOnUiThread { checkNotNull(registry).performSave().also { registry = null } }
        settle()
        test.runOnUiThread { registry = SaveableStateRegistry(saved, ::fitsInABundle) }
        settle()
    }

    /** Android refuses to save anything else, and would crash the app. */
    private fun fitsInABundle(value: Any): Boolean = when (value) {
        is MutableState<*> -> value.value?.let(::fitsInABundle) ?: true
        is Function<*> -> false
        is Collection<*> -> value is Serializable && value.all { it == null || fitsInABundle(it) }
        else -> value is Serializable
    }
}
