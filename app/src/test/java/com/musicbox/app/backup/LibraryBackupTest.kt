package com.musicbox.app.backup

import com.musicbox.app.data.LibraryContent
import com.musicbox.app.data.MissingTrack
import com.musicbox.app.data.MusicPlaylist
import com.musicbox.app.data.PlaylistTrack
import com.musicbox.app.data.SongMatch
import com.musicbox.app.data.TrackPlay
import com.musicbox.app.track
import com.musicbox.app.youtube.YouTubeIds
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class LibraryBackupTest {
    @get:Rule val folder = TemporaryFolder()

    private val video = "abcdefghijk"
    private val content = LibraryContent(
        tracks = listOf(
            track(video, title = "Editado", artist = "A", album = "B", year = 1999, durationMs = 5, addedAt = 7)
                .copy(isFavorite = true, artworkUri = YouTubeIds.thumbnailUrl(video)),
            track("imported-1", title = "Mía", artist = "Yo", durationMs = 9, addedAt = 8).copy(mimeType = "audio/mpeg"),
        ),
        playlists = listOf(
            MusicPlaylist("youtube:PL1", "De YouTube", 3, 0, "PL1", "https://youtube.com/playlist?list=PL1", 4),
            MusicPlaylist("local:1", "Local", 5, 1),
        ),
        entries = listOf(
            PlaylistTrack("youtube:PL1", video, 0),
            PlaylistTrack("local:1", "imported-1", 0),
            MissingTrack("missing:1", "local:1", "Falta", "C", 6, 1, chosenId = "zzzzzzzzzzz", sourceId = "spotify:track:1"),
            PlaylistTrack("local:1", video, 2),
        ),
        lyricsOffsets = mapOf(video to -300L),
        plays = listOf(TrackPlay(video, 11)),
        matches = listOf(SongMatch("spotify:track:2", video)),
    )
    private val settings = BackupSettings("ALBUMS", 200, true, false, BackupWidget(-1, 2, 3, true, false), "SAVER", "MIX", 8)

    private fun backup(covers: Set<String> = emptySet()) = LibraryBackup.of(content, covers, settings, createdAt = 1)

    private fun LibraryBackup.restored(audio: Map<String, StoredAudio>, covers: Map<String, String> = emptyMap()) =
        toContent(audio::get, covers::get, playlistCoverOf = { "file:///new/$it" }, pendingPath = { "/pending/$it" })

    private val onDevice = mapOf(video to StoredAudio("/music/$video", "audio/mp4"), "imported-1" to StoredAudio("/music/imported-1", "audio/mpeg"))

    @Test
    fun `everything comes back when the songs are still on the device`() {
        val restored = LibraryBackup.decode(backup().encode()).restored(onDevice)
        // Missing songs get a new ID.
        fun LibraryContent.sameIds() = copy(entries = entries.map { if (it is MissingTrack) it.copy(id = "missing") else it })
        assertEquals(content.sameIds(), restored.sameIds())
        assertEquals(settings, LibraryBackup.decode(backup().encode()).settings)
    }

    @Test
    fun `without audio a YouTube song waits for its download and an imported one is missing`() {
        val restored = backup().restored(emptyMap())
        assertEquals(listOf(video), restored.tracks.map { it.id })
        assertEquals("/pending/$video", restored.tracks.single().filePath)
        assertEquals("Editado", restored.tracks.single().title)
        val local = restored.entries.filter { it.playlistId == "local:1" }
        assertEquals(listOf(0, 1, 2), local.map { it.position })
        assertEquals(listOf("Mía", "Falta"), local.filterIsInstance<MissingTrack>().map { it.title })
        assertEquals(video, (local.last() as PlaylistTrack).trackId)
    }

    @Test
    fun `only the covers that are not the thumbnail are kept`() {
        val custom = content.copy(tracks = content.tracks.map { it.copy(artworkUri = "file:///covers/${it.id}") })
        val saved = LibraryBackup.of(custom, setOf(video, "imported-1"), settings, 1)
        assertEquals(listOf(null, null), saved.tracks.map { it.cover })
        assertEquals("file:///new", saved.restored(onDevice, mapOf(video to "file:///new")).tracks.first().artworkUri)
        assertEquals(YouTubeIds.thumbnailUrl(video), saved.restored(onDevice).tracks.first().artworkUri)
    }

    @Test
    fun `the covers chosen for the playlists come back`() {
        val saved = LibraryBackup.of(content, emptySet(), settings, 1, playlistCovers = mapOf("local:1" to "playlist-a"))
        val restored = LibraryBackup.decode(saved.encode()).restored(onDevice)
        assertEquals(listOf(null, "file:///new/playlist-a"), restored.playlists.map { it.artworkUri })
        val file = folder.newFile("playlist").apply { writeText("cover") }
        val bytes = ByteArrayOutputStream().also { BackupArchive.write(it, saved, emptyMap(), emptyMap(), mapOf("playlist-a" to file)) }.toByteArray()
        val files = mutableListOf<String>()
        BackupArchive.readFiles(ByteArrayInputStream(bytes)) { kind, id, _, input -> files += "$kind $id ${input.readBytes().decodeToString()}" }
        assertEquals(listOf("PLAYLIST_COVER playlist-a cover"), files)
    }

    @Test
    fun `listening to a song is not a change, and editing it is`() {
        fun of(content: LibraryContent, createdAt: Long) = LibraryBackup.of(content, emptySet(), settings, createdAt).fingerprint(emptyList())
        assertEquals(of(content, 1), of(content.copy(plays = emptyList()), 2))
        assertNotEquals(of(content, 1), of(content.copy(tracks = content.tracks.map { it.copy(title = "Otro") }), 1))
        assertNotEquals(backup().fingerprint(emptyList()), backup().fingerprint(listOf("cover")))
    }

    @Test
    fun `the archive returns the library and its files`() {
        val cover = folder.newFile("cover").apply { writeText("cover") }
        val audio = File(folder.root, "song.mp3").apply { writeText("audio") }
        val bytes = ByteArrayOutputStream().also { BackupArchive.write(it, backup(), mapOf(video to cover), mapOf("imported-1" to audio)) }.toByteArray()
        assertEquals(backup(), BackupArchive.read(ByteArrayInputStream(bytes)))
        val files = mutableListOf<List<String>>()
        BackupArchive.readFiles(ByteArrayInputStream(bytes)) { kind, id, extension, input ->
            files += listOf(kind.name, id, extension, input.readBytes().decodeToString())
        }
        assertEquals(listOf(listOf("COVER", video, "", "cover"), listOf("AUDIO", "imported-1", "mp3", "audio")), files)
    }

    @Test
    fun `other files are not backups`() {
        fun zip(vararg entries: Pair<String, String>) = ByteArrayOutputStream().also { output ->
            ZipOutputStream(output).use { zip -> entries.forEach { (name, text) -> zip.putNextEntry(ZipEntry(name)); zip.write(text.toByteArray()) } }
        }.toByteArray()
        assertNull(BackupArchive.read(ByteArrayInputStream("not a zip".toByteArray())))
        assertNull(BackupArchive.read(ByteArrayInputStream(zip("other.txt" to "x"))))
        assertNull(BackupArchive.read(ByteArrayInputStream(zip("backup.json" to "{nope"))))
        assertNull(BackupArchive.read(ByteArrayInputStream(zip("backup.json" to backup().copy(version = LibraryBackup.VERSION + 1).encode()))))
        BackupArchive.readFiles(ByteArrayInputStream(zip("covers/../../evil" to "x", "audio/a/b.mp3" to "x"))) { _, _, _, _ -> error("taken") }
    }
}
