package app.tidytasks

import android.Manifest
import android.app.AlarmManager
import android.app.NotificationManager
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.media.Ringtone
import android.media.RingtoneManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.edit
import androidx.core.net.toUri
import app.tidytasks.core.model.Sound
import app.tidytasks.core.updates.Updates
import app.tidytasks.reminders.Notifications
import app.tidytasks.reminders.phoneDefault
import app.tidytasks.ui.Allowed
import app.tidytasks.ui.Phone
import app.tidytasks.ui.PhoneSetting
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** What the pages need from Android. It belongs to the app rather than to a page, so turning the phone changes nothing. */
class AndroidPhone(private val context: Context, private val scope: CoroutineScope, private val notifications: Notifications, override val updates: Updates) : Phone {
    override val version: String = context.packageManager.getPackageInfo(context.packageName, 0).versionName.orEmpty()

    private val saved = context.getSharedPreferences("phone", Context.MODE_PRIVATE)
    private val _allowed = MutableStateFlow(whatIsAllowed())
    override val allowed: StateFlow<Allowed> get() = _allowed

    /** The page that is open, which is the only one that can show Android's question. */
    var activity: MainActivity? = null

    /** The person may have changed any of these in the phone's own settings, so look again whenever the app comes to the front. */
    fun lookAgain() { _allowed.value = whatIsAllowed() }

    private fun whatIsAllowed() = Allowed(
        notifications = context.getSystemService(NotificationManager::class.java).areNotificationsEnabled(),
        fullScreen = Build.VERSION.SDK_INT < 34 || context.getSystemService(NotificationManager::class.java).canUseFullScreenIntent(),
        onTime = Build.VERSION.SDK_INT < 31 || context.getSystemService(AlarmManager::class.java).canScheduleExactAlarms(),
    )

    /** Android stops showing its question after it was turned down twice. */
    private fun mayAsk(): Boolean {
        val page = activity ?: return false
        return Build.VERSION.SDK_INT >= 33 && !allowed.value.notifications &&
            (!saved.getBoolean(ASKED, false) || page.shouldShowRequestPermissionRationale(Manifest.permission.POST_NOTIFICATIONS))
    }

    override fun askToNotify() {
        if (Build.VERSION.SDK_INT < 33 || !mayAsk()) return
        saved.edit { putBoolean(ASKED, true) }
        activity?.askToNotify?.launch(Manifest.permission.POST_NOTIFICATIONS)
    }

    override fun open(setting: PhoneSetting) {
        val own = Uri.fromParts("package", context.packageName, null)
        when {
            setting == PhoneSetting.NOTIFICATIONS && mayAsk() -> askToNotify()
            setting == PhoneSetting.FULL_SCREEN && Build.VERSION.SDK_INT >= 34 -> show(Intent(Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT, own))
            setting == PhoneSetting.ON_TIME && Build.VERSION.SDK_INT >= 31 -> show(Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, own))
            else -> show(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName))
        }
    }

    override fun open(address: String) = show(Intent(Intent.ACTION_VIEW, address.toUri()))

    /** A few phones leave out one of these pages. Then there is nothing to open, and nothing should break. */
    fun show(intent: Intent) {
        try {
            context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        } catch (_: ActivityNotFoundException) {
            return
        }
    }

    override suspend fun sounds(ringtones: Boolean): List<Sound.Chosen> = withContext(Dispatchers.IO) {
        val kinds = if (ringtones) listOf(RingtoneManager.TYPE_ALARM, RingtoneManager.TYPE_RINGTONE) else listOf(RingtoneManager.TYPE_NOTIFICATION)
        kinds.flatMap(::soundsOf).distinctBy { it.address }
    }

    private fun soundsOf(kind: Int): List<Sound.Chosen> {
        val manager = RingtoneManager(context).apply { setType(kind) }
        return manager.cursor.use { list ->
            buildList {
                while (list.moveToNext()) {
                    val name = list.getString(RingtoneManager.TITLE_COLUMN_INDEX) ?: continue
                    add(Sound.Chosen(manager.getRingtoneUri(list.position).toString(), name))
                }
            }
        }
    }

    private val _playing = MutableStateFlow<Sound?>(null)
    override val playing: StateFlow<Sound?> get() = _playing
    private var player: Ringtone? = null
    private var watch: Job? = null

    override fun play(sound: Sound, ringtone: Boolean) {
        stopPlaying()
        val address = when (sound) {
            Sound.None -> return
            Sound.PhoneDefault -> phoneDefault(context, ringtone)
            is Sound.Chosen -> sound.address.toUri()
        }
        val made = RingtoneManager.getRingtone(context, address) ?: return
        // At the volume it will really have.
        val usage = if (ringtone) AudioAttributes.USAGE_ALARM else AudioAttributes.USAGE_NOTIFICATION
        made.audioAttributes = AudioAttributes.Builder().setUsage(usage).setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build()
        made.play()
        player = made
        _playing.value = sound
        watch = scope.launch {
            do delay(LOOK_AGAIN_MILLIS) while (made.isPlaying)
            stopPlaying()
        }
    }

    override fun stopPlaying() {
        watch?.cancel()
        player?.stop()
        player = null
        _playing.value = null
    }

    /** Without permission nothing would appear, which looks like a reminder that does not work. */
    override fun tryReminder(rings: Boolean) = if (allowed.value.notifications) notifications.tryOut(rings) else open(PhoneSetting.NOTIFICATIONS)

    private companion object {
        const val ASKED = "asked to notify"
        const val LOOK_AGAIN_MILLIS = 300L
    }
}
