# AGENTS.md

MusicBox is a native Android music player (Kotlin, Jetpack Compose, Media3, Room) that imports local audio and downloads songs and playlists from YouTube. There is no backend and no web app: everything lives in the single Gradle module `:app`.

Read `docs/architecture.md` for how the pieces interact.

## Commands

Run from the repository root (`./gradlew` on Linux/macOS, `.\gradlew.bat` on Windows). JDK 21 and the Android SDK are required.

| Task | Command |
| --- | --- |
| Compile | `.\gradlew.bat compileDebugKotlin` |
| Unit tests | `.\gradlew.bat testDebugUnitTest` |
| Debug APK: MusicBox Dev, installs next to MusicBox | `.\gradlew.bat assembleDebug` |
| Release APK, the one to install (signed with the debug key) | `.\gradlew.bat assembleRelease` |
| Lint | `.\gradlew.bat lintDebug` |

## Package map (`app/src/main/java/com/musicbox/app`)

| Path | Contents |
| --- | --- |
| `MainActivity`, `MusicBoxApplication`, `AppContainer` | Entry points and manual dependency wiring (no DI framework) |
| `data/` | Room entities (one per file), DAO, migrations, repository, local audio import |
| `artwork/` | Cover loading, caching, cropping and notification artwork |
| `youtube/` | Link parsing, audio and playlist resolution; `attestation/` (PoToken), `sabr/` (streaming protocol) |
| `spotify/` | Spotify playlists and albums: links, reading their public page, choosing the same song on YouTube |
| `download/` | Download queue, retry, playlist synchronization |
| `lyrics/` | Lyrics search (YouTube Music, LRCLIB), LRC parsing, matching of YouTube titles |
| `player/` | Playback engine, queue and shuffle rules, media service, session persistence |
| `car/` | Android Auto: browsable catalog, search, buttons and covers for the media session |
| `playlistfile/` | Playlists of other players: M3U8 and XSPF parsing, M3U8 writing, matching with the library |
| `backup/` | Backup file: what it has, reading and writing it, restoring |
| `share/` | The panel that opens when a link is shared from YouTube to MusicBox |
| `widget/` | Home screen widget: provider, drawing, settings screen |
| `update/` | Finds, downloads and installs the versions published on GitHub |
| `ui/` | `MusicBoxApp` (layout), `MusicBoxViewModel`, one folder per feature |

## To change X, go to Y

| Change | File |
| --- | --- |
| Colors, theme | `ui/theme/Theme.kt` |
| Add a screen | `ui/navigation/Destination.kt`, then `ui/ScreenContent.kt` |
| Add a dialog | `AppDialog` in `ui/MusicBoxViewModel.kt`, then `ui/AppDialogs.kt` |
| Song lists (search, sort, group, selection) | `ui/tracklist/` |
| Mini player, full player, sleep timer | `ui/player/` |
| Bottom bar, going back between screens | `ui/navigation/` (`NavigationState.kt` is pure) |
| How songs are found by text, in the app and in the car | `data/SearchIndex.kt` |
| Library tabs: playlists, artists, albums | `ui/library/`; what they contain, `data/TrackCollections.kt` and `data/PlaylistSummary.kt` |
| Home screen | `ui/home/HomeView.kt`; which songs count as listened to, `player/PlayHistory.kt` |
| How several artists of a song are told apart | `data/ArtistNames.kt` |
| Search tab | `ui/search/SearchView.kt`; what is read from YouTube, `youtube/YouTubeSearch.kt` |
| Playing from YouTube without saving | `download/AudioStreams.kt` (cache), read by `player/StreamDataSource.kt`; what is known of those songs, `data/StreamedTracks.kt` |
| Title, search and menu of a list | `ui/components/SearchTopBar.kt` |
| What changes with the phone on its side | whoever calls `isLowAndWide()` (`ui/components/WindowShape.kt`) |
| Header of a playlist, artist or album | `ui/tracklist/TrackListHeader.kt` |
| Cover chosen for a playlist | `ui/dialogs/PlaylistCoverDialog.kt`, with the maths in `artwork/SquareCrop.kt`; its file, `artwork/PlaylistCovers.kt` |
| Importing or exporting a playlist file | `playlistfile/PlaylistFile.kt` (formats), `playlistfile/LibraryMatcher.kt` (which song is which) |
| What a backup keeps | `backup/LibraryBackup.kt`; the file, `backup/BackupArchive.kt`; its settings, `ui/settings/BackupSection.kt` |
| Songs missing from an imported playlist | `data/MissingTrack.kt`, `ui/tracklist/MissingTrackRow.kt`; the panel that looks for them, `ui/search/MissingTrackSheet.kt` |
| Options of a song | `ui/tracklist/TrackMenuSheet.kt` |
| Sharing from YouTube | `share/` |
| Queue behaviour | `player/PlaybackQueue.kt` (pure), applied by `player/LocalAudioPlayer.kt` |
| Songs listed after the queue | `player/UpcomingTracks.kt`, shown by `ui/queue/QueueView.kt` |
| Shuffle | `player/ShuffleCycle.kt` |
| Transitions between songs | `player/SongTransition.kt` (pure: when and how they overlap), `player/PlayerDecks.kt` (the two players); their settings, `ui/settings/TransitionSection.kt` |
| What is restored after a restart | `player/PlaybackSessionStore.kt` |
| Database schema | entity in `data/`, `data/DatabaseMigrations.kt`, `version` in `data/MusicBoxDatabase.kt` |
| Lyrics screen and current verse | `ui/lyrics/` |
| Add a setting | `ui/settings/SettingsView.kt`, with the cards and panels of `ui/settings/SettingsCards.kt` |
| Tab the library opens with | `ui/library/LibrarySettings.kt`, `ui/settings/SettingsView.kt` |
| Default offset of the lyrics | `lyrics/LyricsSettings.kt`, `ui/settings/LyricsOffsetSection.kt` |
| Lyrics sources, their order and when stored lyrics are replaced | `lyrics/LyricsFinder.kt` |
| Which LRCLIB lyrics are accepted for a track | `lyrics/LyricsMatcher.kt` |
| Home screen widget | `res/layout/widget_playback.xml`, drawn by `widget/PlaybackWidgetViews.kt` |
| Widget colors and options | `widget/WidgetAppearance.kt`, `widget/WidgetSettingsScreen.kt` |
| Screens and song buttons in Android Auto | `car/screens/` |
| Lyrics in the Android Auto player | `car/screens/CarPlayer.kt`, cut by `car/CarVerses.kt`; button in `car/CarButtons.kt` (plain interface) and `car/screens/CarScreens.kt` |
| What Android Auto lists and its order | `car/CarCatalog.kt`; voice and search in `car/CarSearch.kt` and `car/PlayRequests.kt` |
| Download behaviour | `download/` |
| Download quality | `download/DownloadSettings.kt`; which stream it takes, `youtube/AudioFormat.kt` |
| Download queue: order, duplicates, cancel, retry | `download/DownloadQueue.kt` (pure), run by `download/DownloadManager.kt` |
| Downloads screen | `ui/downloads/` |
| Which song is the one of a Spotify playlist | `spotify/SpotifyMatcher.kt`, asked by `download/SpotifySongFinder.kt`; kept in `data/SongMatch.kt` |
| Updates | `update/UpdateManager.kt`, shown by `ui/settings/UpdateSection.kt` |
| What is new in each version | `CHANGELOG.md`, under `## NEXT VERSION` until it is published |
| Publishing a version | `docs/releasing.md`, `.github/workflows/release.yml` |

## Invariants

- Work in `dev`; `main` only gets what is ready to publish. Never set the version by hand: it comes from the tag.
- Keep the signing key: an APK signed with another one cannot update the installed app.
- Keep `applicationId`, `MainActivity` and `player.MusicPlaybackService` names.
- Never edit an existing migration. A schema change needs a new migration and a version bump.
- Persisted locations: database `musicbox.db`, preferences `musicbox_player`, audio in `filesDir/music`, custom covers in `filesDir/artwork`.
- Composables receive state and callbacks, never the repository.
- Put new logic that does not need Android in plain classes and test it in `app/src/test`.
- User-facing text is Spanish. Documentation is English, `CHANGELOG.md` included.
- A change that users notice adds a line to `CHANGELOG.md`.
- `youtube/attestation/` derives from Metrolist (GPL-3.0): keep the license notices.
