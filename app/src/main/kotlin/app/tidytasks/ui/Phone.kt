package app.tidytasks.ui

import androidx.compose.runtime.staticCompositionLocalOf
import app.tidytasks.core.model.Sound
import app.tidytasks.core.updates.Updates
import kotlinx.coroutines.ExperimentalForInheritanceCoroutinesApi
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.flow.FlowCollector
import kotlinx.coroutines.flow.StateFlow

/** What the phone lets the app do. Each of these can be taken back at any time in the phone's own settings. */
data class Allowed(val notifications: Boolean = true, val fullScreen: Boolean = true, val onTime: Boolean = true)

/** The pages of the phone's own settings that the app can point to. */
enum class PhoneSetting { NOTIFICATIONS, FULL_SCREEN, ON_TIME }

/** What only the phone itself can do for the pages. The app provides the real one, and screen tests one that only takes notes. */
interface Phone {
    /** This version of the app, such as "1.1.0". */
    val version: String
    val allowed: StateFlow<Allowed>
    val updates: Updates?

    /** Shows the phone's own question, unless the person has answered it for good. */
    fun askToNotify()
    fun open(setting: PhoneSetting)

    /** Opens a web page in the person's browser. */
    fun open(address: String)

    /** The sounds that are already on the phone: long ones for [ringtones], short ones otherwise. */
    suspend fun sounds(ringtones: Boolean): List<Sound.Chosen>
    fun play(sound: Sound, ringtone: Boolean)
    fun stopPlaying()

    /** What [play] is playing at the moment. */
    val playing: StateFlow<Sound?>

    /** Shows a reminder now, exactly as a real one would come. */
    fun tryReminder(rings: Boolean)
}

private object NoPhone : Phone {
    override val version = ""
    override val allowed = Always(Allowed())
    override val updates: Updates? = null
    override fun askToNotify() = Unit
    override fun open(setting: PhoneSetting) = Unit
    override fun open(address: String) = Unit
    override suspend fun sounds(ringtones: Boolean) = emptyList<Sound.Chosen>()
    override fun play(sound: Sound, ringtone: Boolean) = Unit
    override fun stopPlaying() = Unit
    override val playing = Always<Sound?>(null)
    override fun tryReminder(rings: Boolean) = Unit
}

/** A value that never changes, as a flow. */
@OptIn(ExperimentalForInheritanceCoroutinesApi::class)
private class Always<T>(override val value: T) : StateFlow<T> {
    override val replayCache = listOf(value)
    override suspend fun collect(collector: FlowCollector<T>): Nothing { collector.emit(value); awaitCancellation() }
}

val LocalPhone = staticCompositionLocalOf<Phone> { NoPhone }
