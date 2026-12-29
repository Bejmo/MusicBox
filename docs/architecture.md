# Architecture

A single-module native Android app. State flows down to the UI; events go back through callbacks.

```mermaid
graph TD
    UI[ui: Compose screens] --> VM[MusicBoxViewModel]
    UI --> Player[player: LocalAudioPlayer]
    VM --> Repo[data: MusicLibraryRepository]
    VM --> DM[download: DownloadManager]
    VM --> Player
    VM --> Lyrics[lyrics: LyricsService]
    DM --> Lyrics
    Lyrics --> Repo
    DM --> Sync[YouTubePlaylistSynchronizer]
    DM --> TD[TrackDownloader]
    Sync --> TD
    Sync --> YT[youtube]
    TD --> YT
    Sync --> Repo
    Player --> Repo
    Repo --> DB[(Room)]
    Service[MusicPlaybackService] --> Player
```

## Dependencies

`MusicBoxApplication` owns one `AppContainer`, which lazily creates the repository, player, importer and download manager. `MainActivity` and `MusicPlaybackService` read from it, so both share the same player.

## UI state

`MusicBoxViewModel` exposes the library, playlists, favorites and navigation as one `MusicBoxUiState`, and the player and download states as their own flows. It survives configuration changes, so rotating the screen keeps the current screen and running downloads. At most one dialog is open, described by `AppDialog`.

The app opens on the home screen (`ui/home`): shortcuts to favorites and the first playlists, and the songs listened to and added lately. `PlayHistory` records a song in `track_plays` once it has sounded for ten seconds in a row. The bottom bar leads to the home screen, the search of the whole library (`ui/search`), the library and the downloads; the settings open from the corner of each of them. The library has tabs for songs, playlists, artists and albums; playlists, favorites, artists and albums open on top of it, and `NavigationState.origins` remembers where each one was opened from, so Back, the back button and a swipe from the left edge return there. During the swipe `ScreenSlide` draws both screens; it follows the back gesture of the system and `edgeSwipeBack`, which sends the same events. `NavigationState.leftInLibrary` remembers what was open in the library when another button of the bottom bar is pressed, and the library button returns to it; pressed again, it goes to the tabs. Artists, albums and years (opened from the year in the full player) are not stored: `TrackCollections` groups the songs by name, and playback started from one keeps that name as its source.

The search screen looks in the library and, unless only the library is chosen, on YouTube Music. `SearchIndex` is the search of every list of the app and of the car: all the words, in any order and field, and only when nothing has them, misspelled ones. `YouTubeSearch` asks the private API of its website, without a key, for one kind of result at a time (`YouTubeKind`: songs, videos, albums or playlists), and `YouTubeSearcher` waits for a pause in the typing before each request. Results are matched by ID with the library and with `DownloadQueue`, which tells if they are saved or how their download goes.

A result can be played without saving it. It becomes a `MusicTrack` without file (`isStreamed`), which is never stored in the database: `StreamedTracks`, in the repository, keeps it with its list and its lyrics while the app runs, so nothing of it is restored after a restart. Whatever needs the song in the library, like adding it to a playlist, downloads it first, and the player then takes the saved copy. `StreamDataSource` gives ExoPlayer its audio from `AudioStreams`, which downloads the whole song with a `TrackDownloader` of its own to `cacheDir/streams` and lets the player read the file as it grows. The cache keeps the last 300 MB played. Downloading a song that is there copies it, without asking YouTube for anything if it was played since the app started. A song that YouTube does not offer is skipped; any other failure stops playback, because the next song would fail too.

The artists of a song are stored as one text, separated by commas. YouTube only gives the channel, so `YouTubeArtists` reads them all from YouTube Music when a song is downloaded or its metadata is refreshed; the channel is used when that fails. `ArtistNames` splits it at commas, semicolons and "feat.", so the song is listed under each of them; "&" and "x" are left alone because they are also part of group names.

## Imported playlists

"Importar desde un archivo", in the dialog of "Nueva playlist", makes a local playlist from an M3U, M3U8 or XSPF file of another player. Only the names are taken from it (`PlaylistFile`), never the audio. `LibraryMatcher` finds each song in the library with the rules of `LyricsMatcher`; when in doubt it finds nothing, because the user sees a missing song but not a wrong one. "Exportar a un archivo", in the menu of a playlist, writes an M3U8 with the names of its songs, the missing ones included, and made-up paths.

Songs that are not found are stored in `missing_tracks`, which shares the numbering of `playlist_tracks`, so both are moved, removed and restored together as `PlaylistEntry`. `TrackList` shows them in their place, or at the end when the list is sorted or searched; playback, Android Auto and the song counts do not see them. Tapping one opens `MissingTrackSheet`, which looks in the library and on YouTube. The chosen song is noted in `chosenId`, and takes the place whenever it joins the playlist (`addTracksToPlaylist`): at once if it is in the library, or when its download ends. If the download is cancelled or fails, the place stays missing.

## Playback

`LocalAudioPlayer` drives ExoPlayer, through `PlayerDecks`, and publishes `PlaybackState`. The playback position is a separate flow (`position`, every 250 ms) that only the seek bar and the mini player progress line collect, so the rest of the UI does not recompose while a song plays. Metadata edits are copied into the state from `repository.tracks`. The rules it applies are separate and mostly pure:

- `PlaybackQueue`: the thread and the pending queue (below), and how a saved session is read back.
- `ShuffleCycle`: the shuffled order of the source, with no repeats until every track was played.
- `UpcomingTracks`: what follows the pending queue, for the queue panel.
- `NextStep`: what happens when the current track ends or the next button is pressed.
- `SourceOrder`: next and previous without shuffle.
- `AudioFocusController`, `PlaybackSessionStore`, `PlaybackServiceConnection`: Android integration.

### Gapless playback

ExoPlayer holds at most two items: the current track and the one `NextStep` says follows it, so there is no silence between songs. The second item is decided again, without touching the current one, when the thread, the queue, shuffle, repeat or the sleep timer change, and when tracks or playlist contents change in the database. Nothing is preloaded past a sleep timer stop or the end of the source; the player then ends and `LocalAudioPlayer` handles it. Repeat-one preloads the same track.

When ExoPlayer moves to the second item, `onMediaItemTransition` applies the step to the state (thread, queue, shuffle cycle, persistence, notification cover) and preloads the following one. The shuffled order comes from a seed kept by `ShuffleCycle`, so the preload, the next button, the cover preload and the queue panel agree. The seed is saved in the preferences (`shuffle_seed`), and changes with each cycle, with another list and when shuffle is turned on again.

The media session does not give controllers the timeline or the commands that change the items, so the preloaded item is not visible to them. `SessionPlayer` wraps ExoPlayer for the session: previous and next, from the notification, a headset or the steering wheel, always run the app's own rules.

### Transitions

One ExoPlayer cannot play two songs at once, so `PlayerDecks` has two that take turns. `LocalAudioPlayer.player` is the one with the current song, and the only one it listens to. With a transition chosen in the settings (`TransitionSettings`), the preloaded song is also loaded in the other deck ten seconds before the songs overlap. When it is time the decks swap: the state moves on to the next song at once, as in a gapless change, and the old deck fades out. `SessionPlayer` follows the swap with `setPlayer`. If the other deck is not ready, or there is no transition for that pair, the gapless preload plays as usual.

`SongTransition` has the rules: how long the overlap is (at most a third of either song), which songs have none (those of the same album in a row without shuffle, and a repeated one) and the volume curves. The mix also needs `AudioEdgesReader`, which decodes the first and last 20 seconds of both songs to find where the silence ends and starts, and `BassCutProcessor`, a filter in each deck that hands the bass over halfway. Songs without a file keep their silences. The next and previous buttons do not wait: the current song fades out in 0.4 seconds while the other one loads.

### Queue

The queue follows AIMP. `PlaybackState.thread` holds the tracks actually played (at most 200) with a cursor on the current one, and `queue` holds the pending ones.

- Next takes the first pending track, even after going back: the rest of the thread is skipped. Without pending tracks it moves forward through the thread, then continues the source (library, favorites or playlist) of `sourceAnchor`: the last track played from its own list. Queued songs do not move it, whatever list they were added from.
- Previous always goes back one song. At the start of the thread it prepends the previous track of the source; with shuffle on it restarts the song.
- A song picked from a list, or a pending one, goes to the end of the thread. The other pending ones stay.
- The panel of the player lists the pending tracks and, under them, the ones that follow (`UpcomingTracks`), which can only be tapped to jump to them. With shuffle, those are the rest of the cycle. The queue screen only lists the pending tracks. What was already played is not shown.
- "Play next", "add to queue", reordering and "clear" only touch the pending tracks.

Both are saved in `playback_queue`: thread rows have `isCompleted` set and `manualQueueCursor` is the position of the current row. `sourceAnchor` is in the `auto*` columns of `playback_session`. Thread rows do not keep a track alive: one dropped from its last playlist is deleted and leaves the thread. If it is the current track or a pending one, `OrphanTracks` remembers it and it is deleted once the player lets it go.

## Player UI

`ui/player` holds two sheets, both a `SheetState` that follows the finger and settles with a spring: `PlayerSheetState` (mini player to full player) and `QueueSheetState` (the queue panel inside the full player, which leaves a compact header on top when open). Its tab shows the song that comes next. The queue has no button in the bottom bar unless there are queued songs and nothing loaded in the player to open it from. `NavigationState.playerQueueVisible` says whether the queue should be open. The panel is closed by its tab, by Back, or by dragging down, also from the list once it is at its top.

`SwipeableTrack` skips tracks on horizontal swipes and slides on every track change, except in the mini player, where only a swipe slides. The full player background comes from the dominant color of the cover (`artwork/DominantColor.kt`), darkened so that text keeps its contrast and cached in memory.

When the song changes, `TrackList` scrolls smoothly to its row and centers it (without animation when the change happened while the list was closed), unless it was picked from that list or the list is in selection or reorder mode.

## Android Auto

MusicBox has two interfaces in the car, both playing through `LocalAudioPlayer`.

`car/screens` has the one that Android Auto shows when it supports Car App API 8: screens made with the templates of the Car App Library, which is the only way to have a button on each song to add it to the queue, or to remove it in the queue tab. `CarList` turns the entries of `CarCatalog` into rows and follows their changes, and `CarPage` splits the lists that go over the row limit of the car. Every list has a floating button to the player while there is a song, and the library, the favorites and each playlist can be searched on their own. Google has media apps with templates in beta: on the Play Store they can only be in the internal and closed testing tracks.

Both players have a button for the lyrics mode, a saved preference (`LyricsSettings`). Android Auto draws them from a media session and leaves no room for lyrics, so `CarPlayer` puts them in the metadata: the current verse as the title, the next one as the subtitle, and the cover with the title and artist drawn under it as the artwork. Each interface has its own media session (`CarMediaSession`), so none of this reaches the phone notification. `CarVerses` cuts the verses that do not fit. In the screens the mode only works while the player is in view; in the plain interface, for as long as the car is connected to it. Songs without timed lyrics keep the normal player.

`CarBrowserService` is the plain interface, and the one seen in a real car with the APK from GitHub. The likely reason is that the "Unknown sources" setting of Android Auto does not cover apps built with the Car App Library, though the simulator shows them. Android Auto draws what it lets it browse and search. `CarCatalog` has the library, the favorites, the playlists and the queue. `CarNode` turns each row into a media ID that keeps the list it came from, so playback goes on through that list.

The two services are apart because a Media3 library service silently cuts each list at 256 KB, about 450 songs. `CarBrowserService` extends `MediaBrowserServiceCompat`, which leaves the sending to Android, in pieces and without that limit.

`CarSessionCallback` answers the session. A song picked in the car is started by `LocalAudioPlayer`; `onSetMediaItems` then fails on purpose so that Media3 leaves the ExoPlayer items alone. `PlayRequests` does the same for voice searches, which also reach `MainActivity` from the phone's assistant. When the library has nothing for a search, it asks YouTube Music for songs, which are played like those of the search tab; misspelled words are only accepted in the library when YouTube gives nothing.

In the plain interface the queue has "Añadir canciones", which opens the same lists wrapped in `CarNode.Adding`: there, picking a song adds it to the queue instead of playing it. Its rows cannot have buttons: Android Auto 18.2 does not announce support for custom browse actions in its root hints.

The shuffle, favorite and repeat buttons are only set while `CarConnection` reports a car, since the phone notification shares the session. Without a car, its only extra button is the cross, which stops the player and hides the notification until something plays again. Covers go through `CarArtworkProvider`, exported and read-only, because Android Auto only loads `content://` images.

To try it, use Google's Desktop Head Unit with a phone, and turn on "Unknown sources" in the developer settings of Android Auto: it hides apps that were not installed from the Play Store.

## Home screen widget

`PlaybackWidgetUpdater` follows `LocalAudioPlayer.state` and `WidgetSettings` and redraws every placed widget while the process lives; the last drawing stays on screen after that. `playbackWidgetViews` builds the `RemoteViews`, also for the preview in `WidgetSettingsActivity`, so both always match.

The buttons are broadcasts to `PlaybackWidgetProvider`, which may start the process: it waits for the saved session (`awaitRestored`) before running the command. Colors and options (`WidgetAppearance`) are shared by all the widgets. The background is transparent unless a color is chosen or the colors follow the cover. Without a cover the logo silhouette is shown in the primary color.

## Lyrics

`LyricsService` finds the lyrics of the tracks that lack them and stores them in `track_lyrics`, so they work offline. It searches after each download, when a track without lyrics stays as the current one for two seconds (waiting for a connection if needed), after a manual edit, and for every track without lyrics on "Actualizar metadatos". Only lyrics with times are accepted. Opening the lyrics screen always searches again and replaces the stored ones if others are found, which also resets their offset. A search that finds nothing is stored too and not repeated on playback for a week; one that fails is not stored, and never makes a download fail.

`LyricsFinder` asks the sources in order. `YouTubeMusicLyrics` goes first, for tracks that come from YouTube: it reads the lyrics tab of the exact video through the private API of YouTube Music, without a key. Music videos often have their text without times there, which counts as not found. If it fails, LRCLIB is asked only when there are no stored lyrics with times.

`LrcLibClient` reads lrclib.net, which needs no key: the title, artist, album and duration are sent, one request at a time. `LyricsMatcher` cleans YouTube titles and rejects results of another artist, version (live, remix) or with more than 15 seconds of difference.

`LyricsState` is what the UI shows. The full player has the current verse above the seek bar (`CurrentVerse`, a saved preference) and `LyricsScreen` covers the whole app, drawn over everything else. Both derive the current line from `position`, so they only recompose when the line changes. The offset is added to the position. The one in the settings (`LyricsSettings`, 0 by default) applies to every track except those adjusted from their lyrics, which store their own. `LyricsScreen` can also search text in the lyrics (`findLyrics`, ignoring case and accents); it stops following the song meanwhile.

## Downloads

`DownloadManager` runs the queued requests one at a time (a video or a playlist each) and publishes `DownloadState`. The rules of the queue are in `DownloadQueue`, immutable and free of Android: the same playlist is never queued twice, a song in several playlists counts and downloads once, and a finished request leaves unless something failed. The user can pause the whole queue, or postpone one request, which is set aside while the others go on. Both last after a restart, until the user goes on with them. A song stopped halfway starts over. Waiting playlists are read ahead only to show what they contain, and read again when their turn comes. Refreshing a playlist from its screen goes through the same queue.

`DownloadQueueStore` keeps the queue in the preferences, without the pending songs. `MainActivity` resumes it whenever the app comes to the foreground, unless the user paused it. Deleting a playlist takes it out of the queue, which would otherwise create it again.

`TrackDownloader` resolves the video (`YouTubeAudioResolver`, which mints a PoToken in a hidden WebView), then `DirectAudioDownloader` fetches it, through SABR when the resolver returns a SABR stream and with a plain HTTP request otherwise. A rejected attestation is retried once with a fresh token.

Audio is saved as YouTube serves it, without transcoding: `<videoId>.m4a` (AAC) or, with the SAVER quality of `DownloadSettings`, `<videoId>.webm` (Opus of about 70 kbps), falling back to M4A when the video has no Opus. Downloading a saved song again keeps its format. `chooseAudio` in `AudioFormat.kt` picks the stream. Songs played without saving are always M4A.

Synchronizing a playlist mirrors YouTube without emptying the stored copy. `PlaylistDiff` compares the new listing with the one recorded in `playlist_tracks` (`listingTitle`, `listingArtist`, `listingDurationMs`), not with the editable track metadata, so manual edits are not changes. Metadata is read only for tracks whose listing changed; the first synchronization after the upgrade just records the reference. Removals, order and changed data are applied in one transaction (`applyPlaylistSync`), then new songs join as they download; a failed download does not stop the rest. "Actualizar metadatos" reads every track again, four at a time, replacing manual edits. In the library, `LibraryMetadataRefresher` does the same for every song from YouTube, outside the download queue and without looking for lyrics. `unlinkPlaylist` turns a synchronized playlist into a local one by clearing its source; it keeps its ID, so synchronizing the same YouTube playlist again makes another one with a new ID (`newSyncedPlaylistId`).

While a download runs, `DownloadService` (a `dataSync` foreground service with a wake lock) keeps the process and its network alive: without it Android cuts the network as soon as the screen turns off. It downloads nothing itself; it mirrors `DownloadState` in a notification with actions to pause and cancel and the approximate time left (`RemainingTimeEstimator`, the median pace of the latest tracks). Android 15 and later limit it to about six hours a day, after which the queue is paused until the app is opened again.

Spotify playlists and albums (`SpotifyList`) go through the same synchronizer; the songs of an album also take its name. `SpotifyPlaylistReader` reads the page that Spotify makes to embed a playlist in other websites, without signing in or using its API. That page is not a documented interface and shows 100 songs at most, so the total is read from the page of the playlist: while there are more, or the total is unknown, the stored songs that are not in the listing stay at the end instead of being removed. `SpotifySongFinder` looks for each song in the library and then on YouTube Music, and `SpotifyMatcher` accepts one only with the same title, artist, version and length. Google blocks a connection that searches too much, so the searches go one by one with a pause, only when the turn of the playlist comes, and stop at the first refusal (`SearchRefusedException`): the synchronization goes on with the songs already known, and the next one looks for the rest. The result is kept in `song_matches`, by Spotify URI, so each song is looked for once and what the user chooses lasts. Every song without audio is a `MissingTrack` with its `sourceId`, also while its download is pending; `applyPlaylistSync` puts the matched song in its place as soon as it is in the library.

Losing the connection pauses the queue at the current track (`NetworkMonitor`) instead of failing the rest. Failed tracks are not retried on their own: they stay in the Downloads screen, where "Reintentar fallidas" downloads them again. Videos YouTube does not offer (`VideoUnavailableException`) are shown apart and left out of that retry.

When YouTube takes the device for a bot (`BotCheckException`) it refuses every video, so the queue is paused at that song instead of failing the rest. A rejected attestation ("The page needs to be reloaded") is renewed and tried once more (`AttestationRetry`); if two songs in a row are still rejected, the queue is paused too. It goes on with "Continuar" or the next time the app is opened.

`share/ShareActivity` takes the links shared from YouTube and draws a panel over that app to choose where the song goes. Title and cover come from YouTube's oEmbed service (`YouTubeOEmbed`), which is quick but gives no duration. The chosen local playlist travels in the request (`DownloadRequest.targetPlaylistIds`, stored with the queue) and gets the song once it is saved.

## Storage

Everything is private to the app: Room database `musicbox.db` (lyrics included), audio in `filesDir/music`, custom covers of songs and playlists in `filesDir/artwork`, and player, download and widget preferences in `musicbox_player`.

Covers from the network are downloaded once to `cacheDir/artwork` (`ArtworkStore`), which Android may empty when space runs low. `ArtworkPrefetcher` stores those of the whole library one at a time while there is a connection. `ArtworkLoader` decodes them to the size they are shown at and keeps the result in memory, with a limit on simultaneous loads.

### Backups

`BackupManager` exports the library to a ZIP that the user places wherever they want: `backup.json` (`LibraryBackup`) and the files that go with it. It only has what cannot be read again from YouTube: playlists and their order, the data of the songs, favorites, lyrics offsets, custom covers, the matches of the Spotify songs, settings and, if asked for, the audio of the imported songs. The titles of every song are there because nothing records which ones were edited.

Restoring replaces the playlists and settings, and deletes no song or audio. A song from YouTube that is not on the device is stored with the path of a file that does not exist: `MusicTrack.playsFromYouTube` makes the player stream it meanwhile, and the `PENDING_SONGS` request of the download queue gets its audio without touching its data (`saveDownloaded` does the same if a playlist gets it first). An imported song without audio becomes a `MissingTrack` in its playlists.

`AutomaticBackups` saves one in a folder chosen by the user when `MainActivity` starts, if it is time (`BackupFrequency`) and the content changed since the last one (`LibraryBackup.fingerprint`). It remembers the files it made and deletes only those, down to the last five.

## Updates

`UpdateManager` reads `version.json` from the latest GitHub release, at most once a day when the app opens and whenever the user asks in the settings. If its `versionCode` is higher than the installed one, it downloads the APK to the cache, compares its SHA-256 and opens the Android installer, which always asks the user. Android closes the app to update it; the download queue goes on when it is opened again. MusicBox Dev does not look for updates. See [releasing.md](releasing.md) for how a version is published.
