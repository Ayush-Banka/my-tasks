package app.tidytasks.updates

import android.content.Context
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.os.storage.StorageManager
import app.tidytasks.core.updates.Release
import app.tidytasks.core.updates.UpdateException
import app.tidytasks.core.updates.UpdateProblem
import app.tidytasks.core.updates.UpdateSource
import app.tidytasks.core.updates.parseRelease
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.SocketTimeoutException
import java.net.URL
import java.net.UnknownHostException
import java.security.MessageDigest
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext

/** Where the newest version of this app is put. GitHub sends each of its files on to the place where it is stored. */
private const val NEWEST = "https://github.com/Ayush-Banka/my-tasks/releases/latest/download/"
private const val DESCRIPTION = "my-tasks.properties"
private const val LONGEST_DESCRIPTION = 16 * 1024

/** Room that must be left over: Android copies the file once more when it installs it. */
private const val SPARE_BYTES = 40L * 1024 * 1024

/** The file that was fetched, until Android has taken it over. It is in the cache, so the phone can clear it away. */
fun updateFolder(context: Context) = File(context.cacheDir, "updates")

/**
 * The only place in the app that uses the internet. It asks for two files and sends nothing but the request itself: no name,
 * no phone model, nothing about tasks.
 */
class Download(private val context: Context) : UpdateSource {
    private val storage = context.getSystemService(StorageManager::class.java)

    override suspend fun newest(): Release? = withContext(Dispatchers.IO) {
        fetch(DESCRIPTION) { input ->
            val text = input.readNBytesUpTo(LONGEST_DESCRIPTION).decodeToString()
            parseRelease(text) ?: throw UpdateException(UpdateProblem.SERVER)
        }
    }

    override suspend fun download(release: Release, onProgress: (Long) -> Unit) = withContext(Dispatchers.IO) {
        val file = File(updateFolder(context), release.file)
        // Android may have closed the app while the person was in the phone's settings.
        if (file.length() == release.size && sum(file) == release.sha256 && isOurs(file, release)) return@withContext
        updateFolder(context).deleteRecursively()
        if (!updateFolder(context).mkdirs() || !hasRoom(release)) throw UpdateException(UpdateProblem.NO_SPACE)
        val part = File(updateFolder(context), "unfinished.apk")
        try {
            fetch(release.file) { input -> save(input, part, release, onProgress) } ?: throw UpdateException(UpdateProblem.SERVER)
            if (sum(part) != release.sha256 || !isOurs(part, release)) throw UpdateException(UpdateProblem.NOT_GENUINE)
            if (!part.renameTo(file)) throw UpdateException(UpdateProblem.NO_SPACE)
        } finally {
            part.delete()
        }
    }

    /** Counts what Android can clear away by itself, such as the caches of other apps. */
    private fun hasRoom(release: Release): Boolean = try {
        storage.getAllocatableBytes(storage.getUuidForPath(context.cacheDir)) >= release.size + SPARE_BYTES
    } catch (_: IOException) {
        false
    }

    private suspend fun save(input: InputStream, to: File, release: Release, onProgress: (Long) -> Unit) {
        val buffer = ByteArray(64 * 1024)
        var done = 0L
        val output = try {
            FileOutputStream(to).also { storage.allocateBytes(it.fd, release.size) }
        } catch (_: IOException) {
            throw UpdateException(UpdateProblem.NO_SPACE)
        }
        output.use {
            while (true) {
                currentCoroutineContext().ensureActive()
                val read = input.read(buffer)
                if (read < 0) return
                done += read
                if (done > release.size) throw UpdateException(UpdateProblem.NOT_GENUINE)
                try { output.write(buffer, 0, read) } catch (_: IOException) { throw UpdateException(UpdateProblem.NO_SPACE) }
                onProgress(done)
            }
        }
    }

    /** Null when there is no such file. */
    private suspend fun <T> fetch(name: String, read: suspend (InputStream) -> T): T? {
        val connection = try { URL(NEWEST + name).openConnection() as HttpURLConnection } catch (_: IOException) { throw UpdateException(UpdateProblem.SERVER) }
        try {
            connection.connectTimeout = TIMEOUT_MILLIS
            connection.readTimeout = TIMEOUT_MILLIS
            connection.useCaches = false
            // Android would otherwise name the model of the phone here.
            connection.setRequestProperty("User-Agent", "app")
            val answer = connection.responseCode
            if (answer == HttpURLConnection.HTTP_NOT_FOUND) return null
            if (answer != HttpURLConnection.HTTP_OK || connection.url.protocol != "https") throw UpdateException(UpdateProblem.SERVER)
            return connection.inputStream.use { read(it) }
        } catch (_: UnknownHostException) {
            throw UpdateException(UpdateProblem.OFFLINE)
        } catch (_: SocketTimeoutException) {
            throw UpdateException(UpdateProblem.SERVER)
        } catch (_: IOException) {
            throw UpdateException(UpdateProblem.OFFLINE)
        } finally {
            connection.disconnect()
        }
    }

    private fun sum(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        file.inputStream().use { input ->
            val buffer = ByteArray(64 * 1024)
            while (true) {
                val read = input.read(buffer)
                if (read < 0) break
                digest.update(buffer, 0, read)
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }

    /** The same app, newer than this one, and signed with the same key. Android checks the key again when it installs. */
    private fun isOurs(file: File, release: Release): Boolean {
        val packages = context.packageManager
        val own = packages.getPackageInfo(context.packageName, PackageManager.GET_SIGNING_CERTIFICATES)
        val new = packages.getPackageArchiveInfo(file.path, PackageManager.GET_SIGNING_CERTIFICATES or READ_SIGNATURES) ?: return false
        return new.packageName == own.packageName && new.longVersionCode == release.code && new.longVersionCode > own.longVersionCode &&
            signers(new).isNotEmpty() && signers(new) == signers(own)
    }

    private fun signers(info: PackageInfo): Set<String> = info.signingInfo?.apkContentsSigners.orEmpty().map { it.toCharsString() }.toSet()

    private companion object {
        const val TIMEOUT_MILLIS = 20_000

        /** Android 10 reads the certificates of a file only when it is asked in this older way as well. */
        const val READ_SIGNATURES = 0x40
    }
}

private fun InputStream.readNBytesUpTo(most: Int): ByteArray {
    val buffer = ByteArray(most)
    var filled = 0
    while (filled < most) {
        val read = read(buffer, filled, most - filled)
        if (read < 0) break
        filled += read
    }
    return buffer.copyOf(filled)
}
