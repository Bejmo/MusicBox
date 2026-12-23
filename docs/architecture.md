# Architecture

A single-module native Android app. State flows down to the UI; events go back through callbacks.

```mermaid
graph TD
    UI[ui: Compose screens] --> VM[MusicBoxViewModel]
    UI --> Player[player: LocalAudioPlayer]
    VM --> Repo[data: MusicLibraryRepository]
    VM --> DM[download: DownloadManager]
    VM --> Player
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

## Playback

`LocalAudioPlayer` drives ExoPlayer and publishes `PlaybackState`. The rules it applies are separate and mostly pure:

- `PlaybackQueue`: manual queue insertion, removal, reordering and where playback continues.
- `ShuffleCycle`: no repeats until every track of the source was played.
- `SourceOrder`: next and previous without shuffle.
- `AudioFocusController`, `PlaybackSessionStore`, `PlaybackServiceConnection`: Android integration.

## Downloads

`DownloadManager` runs one request at a time (a video or a playlist) and publishes `DownloadState`. `TrackDownloader` resolves the video (`YouTubeAudioResolver`, which mints a PoToken in a hidden WebView), then `DirectAudioDownloader` fetches it, through SABR when the resolver returns a SABR stream and with a plain HTTP request otherwise. A rejected attestation is retried once with a fresh token.

Synchronizing a playlist mirrors YouTube without emptying the stored copy. `PlaylistDiff` compares the new listing with the one recorded in `playlist_tracks` (`listingTitle`, `listingArtist`, `listingDurationMs`), not with the editable track metadata, so manual edits are not changes. Metadata is read only for tracks whose listing changed; the first synchronization after the upgrade just records the reference. Removals, order and changed data are applied in one transaction (`applyPlaylistSync`), then new songs join as they download; a failed download does not stop the rest. "Actualizar metadatos" reads every track again, four at a time, replacing manual edits.

## Storage

Everything is private to the app: Room database `musicbox.db`, audio in `filesDir/music`, custom covers in `filesDir/artwork`, and player preferences in `musicbox_player`.
