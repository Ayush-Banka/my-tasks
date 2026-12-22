package app.tidytasks.updates

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.IntentCompat
import androidx.core.content.edit
import app.tidytasks.TidyTasksApp
import app.tidytasks.core.updates.Release
import app.tidytasks.core.updates.UpdateException
import app.tidytasks.core.updates.UpdateInstaller
import app.tidytasks.core.updates.UpdateMemory
import app.tidytasks.core.updates.UpdateProblem
import java.io.File
import java.io.IOException
import java.time.Instant
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Hands the file to Android's own installer, which asks the person before it replaces the app. */
class Installer(private val context: Context, private val show: (Intent) -> Unit) : UpdateInstaller {
    override fun mayInstall(): Boolean = context.packageManager.canRequestPackageInstalls()

    override fun openPermission() = show(Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.fromParts("package", context.packageName, null)))

    override suspend fun install(release: Release) = withContext(Dispatchers.IO) {
        val file = File(updateFolder(context), release.file)
        val installer = context.packageManager.packageInstaller
        // Whatever an earlier try left behind only takes up room.
        installer.mySessions.forEach { installer.abandonSession(it.sessionId) }
        try {
            val wanted = PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL)
            wanted.setAppPackageName(context.packageName)
            wanted.setSize(file.length())
            installer.openSession(installer.createSession(wanted)).use { session ->
                session.openWrite("app", 0, file.length()).use { output ->
                    file.inputStream().use { it.copyTo(output) }
                    session.fsync(output)
                }
                // Android fills in its answer, so this one intent has to be changeable. It names its receiver, which only Android can reach.
                val changeable = if (Build.VERSION.SDK_INT >= 31) PendingIntent.FLAG_MUTABLE else 0
                val answer = PendingIntent.getBroadcast(context, 0, Intent(context, InstallReceiver::class.java), changeable or PendingIntent.FLAG_UPDATE_CURRENT)
                session.commit(answer.intentSender)
            }
        } catch (_: IOException) {
            throw UpdateException(UpdateProblem.NO_SPACE)
        }
    }
}

/** Hears from Android how the installation goes. When it works, the app has been replaced by then and this is not called. */
class InstallReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val app = context.applicationContext as TidyTasksApp
        when (intent.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE)) {
            PackageInstaller.STATUS_PENDING_USER_ACTION ->
                IntentCompat.getParcelableExtra(intent, Intent.EXTRA_INTENT, Intent::class.java)?.let(app.phone::show)
            PackageInstaller.STATUS_SUCCESS -> Unit
            PackageInstaller.STATUS_FAILURE_STORAGE -> app.updates.installFailed(UpdateProblem.NO_SPACE)
            else -> app.updates.installFailed()
        }
    }
}

/** When it last looked and what was put off. */
class SavedUpdateMemory(context: Context) : UpdateMemory {
    private val saved = context.getSharedPreferences("updates", Context.MODE_PRIVATE)

    override var checkedAt: Instant? by Moment("checked")
    override var laterAt: Instant? by Moment("later at")
    override var laterCode: Long
        get() = saved.getLong("later", 0)
        set(value) = saved.edit { putLong("later", value) }

    private inner class Moment(private val name: String) {
        operator fun getValue(owner: Any?, property: Any?): Instant? = saved.getLong(name, 0).takeIf { it > 0 }?.let(Instant::ofEpochMilli)
        operator fun setValue(owner: Any?, property: Any?, value: Instant?) = saved.edit { putLong(name, value?.toEpochMilli() ?: 0) }
    }
}
