package gallery

import app.tidytasks.core.model.Sound
import app.tidytasks.core.updates.Updates
import app.tidytasks.ui.Allowed
import app.tidytasks.ui.Phone
import app.tidytasks.ui.PhoneSetting
import kotlinx.coroutines.flow.MutableStateFlow

/** Takes notes of what the pages ask the phone for. */
class PretendPhone(allowed: Allowed = Allowed(), override val updates: Updates? = null) : Phone {
    override val version = "1.1.0"
    override val allowed = MutableStateFlow(allowed)
    override val playing = MutableStateFlow<Sound?>(null)
    val asked = mutableListOf<String>()

    override fun askToNotify() { asked += "notify" }
    override fun open(setting: PhoneSetting) { asked += setting.name }
    override fun open(address: String) { asked += address }
    override suspend fun sounds(ringtones: Boolean) = SOUNDS
    override fun play(sound: Sound, ringtone: Boolean) { playing.value = sound }
    override fun stopPlaying() { playing.value = null }
    override fun tryReminder(rings: Boolean) { asked += if (rings) "ring" else "remind" }

    companion object {
        val SOUNDS = listOf("Morning", "Chime", "Bell", "Marimba", "Soft piano").map { Sound.Chosen("content://sound/$it", it) }
    }
}
