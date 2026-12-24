package com.musicbox.app

import android.content.Context
import com.musicbox.app.data.LocalAudioImporter
import com.musicbox.app.data.MusicBoxDatabase
import com.musicbox.app.data.MusicLibraryRepository
import com.musicbox.app.download.DirectAudioDownloader
import com.musicbox.app.download.DownloadManager
import com.musicbox.app.download.DownloadService
import com.musicbox.app.download.DownloadSettings
import com.musicbox.app.download.NetworkMonitor
import com.musicbox.app.download.TrackDownloader
import com.musicbox.app.download.YouTubePlaylistSynchronizer
import com.musicbox.app.player.LocalAudioPlayer
import com.musicbox.app.youtube.YouTubeAudioResolver
import com.musicbox.app.youtube.YouTubePlaylistService
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import java.io.File

/** Process-wide dependencies, created on first use. */
class AppContainer(private val context: Context) {
    private val musicDirectory by lazy { File(context.filesDir, "music") }

    val repository by lazy { MusicLibraryRepository(MusicBoxDatabase.create(context).musicBoxDao()) }
    val player by lazy { LocalAudioPlayer(context, repository) }
    val importer by lazy { LocalAudioImporter(context.contentResolver, musicDirectory) }
    val downloadSettings by lazy { DownloadSettings(context) }
    val downloads by lazy {
        val trackDownloader = TrackDownloader(YouTubeAudioResolver(context), DirectAudioDownloader(), musicDirectory) {
            downloadSettings.format.value
        }
        DownloadManager(
            YouTubePlaylistSynchronizer(YouTubePlaylistService(), trackDownloader, repository, NetworkMonitor(context)),
            trackDownloader,
            repository,
            CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate),
            onStarted = { DownloadService.start(context) },
        )
    }
}
