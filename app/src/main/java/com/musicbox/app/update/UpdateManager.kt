package com.musicbox.app.update

import android.content.Context
import android.content.Intent
import android.util.Log
import androidx.core.content.FileProvider
import androidx.core.content.edit
import com.musicbox.app.BuildConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.IOException
import java.security.MessageDigest

/** Finds, downloads and hands to Android the versions published on GitHub. MusicBox Dev does not update itself. */
class UpdateManager(private val context: Context, private val scope: CoroutineScope) {
    private val client = OkHttpClient()
    private val preferences = context.getSharedPreferences("musicbox_player", Context.MODE_PRIVATE)
    private val apk = File(context.cacheDir, "updates/MusicBox.apk")
    private val mutableState = MutableStateFlow<UpdateState>(UpdateState.Idle)
    private val mutableNotice = MutableStateFlow<AppUpdate?>(null)
    val state = mutableState.asStateFlow()

    /** A version found without the user asking, to be announced once. */
    val notice = mutableNotice.asStateFlow()

    fun check() {
        if (isBusy()) return
        mutableState.value = UpdateState.Checking
        scope.launch {
            mutableState.value = try {
                val update = latest()
                if (update.isNewerThan(BuildConfig.VERSION_CODE)) UpdateState.Available(update) else UpdateState.UpToDate
            } catch (error: CancellationException) {
                throw error
            } catch (error: NoReleaseException) {
                UpdateState.Failed("Todavía no hay ninguna versión publicada")
            } catch (error: Exception) {
                UpdateState.Failed("No se pudo buscar actualizaciones. Comprueba la conexión")
            }
        }
    }

    /** At most once a day, and silent unless there is something new. */
    fun checkDaily() {
        val now = System.currentTimeMillis()
        val sinceLast = now - preferences.getLong(CHECKED_AT_KEY, 0L)
        if (BuildConfig.DEBUG || state.value != UpdateState.Idle || sinceLast in 0 until DAY_MS) return
        scope.launch {
            val update = try {
                latest()
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                return@launch
            }
            preferences.edit { putLong(CHECKED_AT_KEY, now) }
            if (update.isNewerThan(BuildConfig.VERSION_CODE) && state.value == UpdateState.Idle) {
                mutableState.value = UpdateState.Available(update)
                mutableNotice.value = update
            }
        }
    }

    fun consumeNotice() {
        mutableNotice.value = null
    }

    fun download() {
        val update = (state.value as? UpdateState.Available)?.update ?: return
        mutableState.value = UpdateState.Downloading(update, null)
        scope.launch {
            try {
                fetch(update)
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                Log.w(TAG, "Update not downloaded", error)
                mutableState.value = UpdateState.Failed("No se pudo descargar la actualización")
                return@launch
            }
            mutableState.value = UpdateState.Ready(update)
            install()
        }
    }

    /** Opens the Android installer, which asks for permission the first time. */
    fun install() {
        if (state.value !is UpdateState.Ready) return
        if (!apk.exists()) {
            // Android may clear the cache at any time.
            mutableState.value = UpdateState.Failed("La actualización ya no está descargada")
            return
        }
        val uri = FileProvider.getUriForFile(context, "${BuildConfig.APPLICATION_ID}.updates", apk)
        context.startActivity(
            Intent(Intent.ACTION_VIEW)
                .setDataAndType(uri, "application/vnd.android.package-archive")
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK),
        )
    }

    private fun isBusy() = state.value == UpdateState.Checking || state.value is UpdateState.Downloading

    private suspend fun latest(): AppUpdate = withContext(Dispatchers.IO) {
        client.newCall(Request.Builder().url(BuildConfig.UPDATE_URL).build()).execute().use { response ->
            if (response.code == 404) throw NoReleaseException()
            if (!response.isSuccessful) throw IOException("HTTP ${response.code}")
            AppUpdate.parse(response.body.string())
        }
    }

    private suspend fun fetch(update: AppUpdate) = withContext(Dispatchers.IO) {
        apk.parentFile?.mkdirs()
        val digest = MessageDigest.getInstance("SHA-256")
        client.newCall(Request.Builder().url(update.apkUrl).build()).execute().use { response ->
            if (!response.isSuccessful) throw IOException("HTTP ${response.code}")
            val size = response.body.contentLength()
            var done = 0L
            var shownPercent = -1L
            apk.outputStream().use { output ->
                val input = response.body.byteStream()
                val buffer = ByteArray(64 * 1024)
                while (true) {
                    val count = input.read(buffer)
                    if (count < 0) break
                    output.write(buffer, 0, count)
                    digest.update(buffer, 0, count)
                    done += count
                    val percent = if (size > 0) done * 100 / size else -1L
                    if (percent != shownPercent) {
                        shownPercent = percent
                        mutableState.value = UpdateState.Downloading(update, if (percent >= 0) percent / 100f else null)
                    }
                }
            }
        }
        val sha256 = digest.digest().joinToString("") { "%02x".format(it) }
        if (!sha256.equals(update.sha256, ignoreCase = true)) {
            apk.delete()
            throw IOException("The APK is not the published one")
        }
    }

    private class NoReleaseException : IOException()

    private companion object {
        const val TAG = "MusicBoxUpdate"
        const val CHECKED_AT_KEY = "update_checked_at"
        const val DAY_MS = 24 * 60 * 60 * 1_000L
    }
}
