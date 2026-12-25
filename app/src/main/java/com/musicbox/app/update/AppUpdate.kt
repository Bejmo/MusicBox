package com.musicbox.app.update

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/** A published version, as the release workflow describes it in version.json. */
@Serializable
data class AppUpdate(
    val versionCode: Int,
    val versionName: String,
    val apkUrl: String,
    val sha256: String,
) {
    fun isNewerThan(installedVersionCode: Int): Boolean = versionCode > installedVersionCode

    companion object {
        private val json = Json { ignoreUnknownKeys = true }

        fun parse(text: String): AppUpdate = json.decodeFromString<AppUpdate>(text).also {
            require(it.apkUrl.startsWith("https://")) { "The APK must come over HTTPS" }
        }
    }
}

/** What the settings screen shows about updates. */
sealed interface UpdateState {
    data object Idle : UpdateState
    data object Checking : UpdateState
    data object UpToDate : UpdateState
    data class Available(val update: AppUpdate) : UpdateState

    /** [progress] goes from 0 to 1, or is null when the size is not known. */
    data class Downloading(val update: AppUpdate, val progress: Float?) : UpdateState
    data class Ready(val update: AppUpdate) : UpdateState
    data class Failed(val message: String) : UpdateState
}
