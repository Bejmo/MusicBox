package com.musicbox.app

import android.content.Context
import com.musicbox.app.artwork.ArtworkPrefetcher
import com.musicbox.app.artwork.PlaylistCovers
import com.musicbox.app.backup.AutomaticBackups
import com.musicbox.app.backup.BackupManager
import com.musicbox.app.car.CarCatalog
import com.musicbox.app.car.PlayRequests
import com.musicbox.app.car.screens.CarPlayer
import com.musicbox.app.data.LocalAudioImporter
import com.musicbox.app.data.MusicBoxDatabase
import com.musicbox.app.data.MusicLibraryRepository
import com.musicbox.app.data.OrphanTracks
import com.musicbox.app.download.AudioStreams
import com.musicbox.app.download.DirectAudioDownloader
import com.musicbox.app.download.DownloadManager
import com.musicbox.app.download.DownloadSettings
import com.musicbox.app.download.DownloadQueueStore
import com.musicbox.app.download.DownloadService
import com.musicbox.app.download.LibraryMetadataRefresher
import com.musicbox.app.download.NetworkMonitor
import com.musicbox.app.download.SpotifySongFinder
import com.musicbox.app.download.TrackDownloader
import com.musicbox.app.download.YouTubePlaylistSynchronizer
import com.musicbox.app.lyrics.FoundLyrics
import com.musicbox.app.lyrics.LrcLibClient
import com.musicbox.app.lyrics.LyricsFinder
import com.musicbox.app.lyrics.LyricsMatcher
import com.musicbox.app.lyrics.LyricsService
import com.musicbox.app.lyrics.LyricsSettings
import com.musicbox.app.lyrics.YouTubeMusicLyrics
import com.musicbox.app.player.LocalAudioPlayer
import com.musicbox.app.player.PlayHistory
import com.musicbox.app.player.TransitionSettings
import com.musicbox.app.playlistfile.PlaylistFiles
import com.musicbox.app.spotify.SpotifyPlaylistReader
import com.musicbox.app.ui.library.LibrarySettings
import com.musicbox.app.update.UpdateManager
import com.musicbox.app.youtube.YouTubeArtists
import com.musicbox.app.youtube.YouTubeAudioResolver
import com.musicbox.app.youtube.YouTubeIds
import com.musicbox.app.youtube.YouTubePlaylistService
import com.musicbox.app.youtube.YouTubeSearch
import com.musicbox.app.widget.PlaybackWidgetUpdater
import com.musicbox.app.widget.WidgetSettings
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import java.io.File

/** Process-wide dependencies, created on first use. */
class AppContainer(private val context: Context) {
    private val musicDirectory by lazy { File(context.filesDir, "music") }
    private val coversDirectory by lazy { File(context.filesDir, "artwork") }

    val repository by lazy { MusicLibraryRepository(MusicBoxDatabase.create(context).musicBoxDao(), OrphanTracks.stored(context)) }
    private val network by lazy { NetworkMonitor(context) }
    private val artworkPrefetcher by lazy {
        ArtworkPrefetcher(context, repository.tracks, network, CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate))
            .also { it.start() }
    }
    val lyrics by lazy {
        val youTubeMusic = YouTubeMusicLyrics()
        val lrcLib = LrcLibClient()
        val finder = LyricsFinder(
            youTubeMusic = { track -> track.id.takeIf(YouTubeIds::isVideoId)?.let { youTubeMusic.find(it) }?.let(::FoundLyrics) },
            lrcLib = { track -> lrcLib.find(LyricsMatcher.queries(track))?.let { FoundLyrics(it.synced) } },
        )
        LyricsService(repository, finder, network, lyricsSettings.offsetMs, CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate))
    }
    val lyricsSettings by lazy { LyricsSettings(context) }
    val player by lazy {
        LocalAudioPlayer(context, repository, streams, transitionSettings).also {
            lyrics.follow(it.state)
            widget.follow(it)
            PlayHistory(repository, CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)).follow(it.state)
        }
    }
    val transitionSettings by lazy { TransitionSettings(context) }
    internal val playRequests by lazy { PlayRequests(player, repository, YouTubeSearch(), audioResolver::prepare) }
    internal val carCatalog by lazy {
        CarCatalog(
            playlists = { repository.playlists.first() },
            playback = {
                player.awaitRestored()
                player.state.value
            },
            sourceTracks = repository::sourceTracks,
        )
    }
    /** One for the whole process: it listens to the player for as long as that lives. */
    internal val carPlayer by lazy { CarPlayer(player) }
    /** The same for the player that Android Auto draws, which can be connected at the same time. */
    internal val carBrowserPlayer by lazy { CarPlayer(player) }
    val widgetSettings by lazy { WidgetSettings(context) }
    val widget by lazy {
        PlaybackWidgetUpdater(context, widgetSettings, CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate))
    }
    val importer by lazy { LocalAudioImporter(context.contentResolver, musicDirectory) }
    internal val playlistCovers by lazy { PlaylistCovers(context.contentResolver, coversDirectory) }
    val playlistFiles by lazy { PlaylistFiles(context.contentResolver) }
    val librarySettings by lazy { LibrarySettings(context) }
    /** One for downloads and playback: they share the attestation, which takes a while to get. */
    val audioResolver by lazy { YouTubeAudioResolver(context) }
    private val artists by lazy { YouTubeArtists() }
    val playlistService by lazy { YouTubePlaylistService(artists) }

    val downloadSettings by lazy { DownloadSettings(context) }

    private val streamsDirectory by lazy { File(context.cacheDir, "streams") }
    private val streamDownloader by lazy { TrackDownloader(audioResolver, DirectAudioDownloader(), streamsDirectory) }
    private val streams by lazy {
        val downloader = streamDownloader
        AudioStreams(streamsDirectory, CoroutineScope(SupervisorJob() + Dispatchers.IO)) { videoId, report ->
            var partial: File? = null
            downloader.download(
                videoId,
                onResolved = { partial = downloader.partialFile(it) },
                onRetry = { report(null) },
                onProgress = { _, _, _ -> report(partial) },
            ).file
        }
    }
    val downloads by lazy {
        val trackDownloader = TrackDownloader(audioResolver, DirectAudioDownloader(), musicDirectory, played = streamDownloader) {
            downloadSettings.quality.value
        }
        DownloadManager(
            YouTubePlaylistSynchronizer(
                playlistService,
                trackDownloader,
                repository,
                network,
                lyrics,
                artists,
                SpotifyPlaylistReader(),
                SpotifySongFinder(YouTubeSearch(), repository, network),
            ),
            playlistService,
            artists,
            trackDownloader,
            repository,
            lyrics,
            network,
            DownloadQueueStore(context),
            CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate),
            onStarted = { DownloadService.start(context) },
        )
    }

    val metadataRefresher by lazy {
        LibraryMetadataRefresher(playlistService, repository, network, CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate))
    }

    val updates by lazy { UpdateManager(context, CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)) }

    val backups by lazy {
        BackupManager(context.contentResolver, repository, librarySettings, lyricsSettings, widgetSettings, downloadSettings, transitionSettings, musicDirectory, coversDirectory)
    }

    val automaticBackups by lazy { AutomaticBackups(context, backups, CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)) }

    /** Starts storing the missing covers. Calling it again does nothing. */
    fun prefetchArtwork() {
        artworkPrefetcher
    }
}
