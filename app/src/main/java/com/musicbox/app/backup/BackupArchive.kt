package com.musicbox.app.backup

import java.io.ByteArrayOutputStream
import java.io.File
import java.io.InputStream
import java.io.OutputStream
import java.util.zip.Deflater
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream
import kotlinx.serialization.SerializationException

/** The backup file: a ZIP with the library in JSON, first, and then the covers and the audio that go with it. */
internal object BackupArchive {
    enum class Kind(val folder: String) { COVER("covers"), AUDIO("audio"), PLAYLIST_COVER("playlists") }

    private const val LIBRARY = "backup.json"
    private const val MAX_LIBRARY_BYTES = 64 * 1024 * 1024

    /** Of a file that goes with the library. Nothing else is taken out, so a name cannot lead out of its folder. */
    private val fileName = Regex("(covers|audio|playlists)/([A-Za-z0-9_-]+)(?:\\.([A-Za-z0-9]{1,8}))?")

    /**
     * @param covers and [audio], by the ID of their song.
     * @param playlistCovers by [BackupPlaylist.cover].
     */
    fun write(
        output: OutputStream,
        backup: LibraryBackup,
        covers: Map<String, File>,
        audio: Map<String, File>,
        playlistCovers: Map<String, File> = emptyMap(),
    ) {
        ZipOutputStream(output.buffered()).use { zip ->
            zip.putNextEntry(ZipEntry(LIBRARY))
            zip.write(backup.encode().toByteArray())
            zip.closeEntry()
            // Images and audio are already compressed.
            zip.setLevel(Deflater.NO_COMPRESSION)
            fun add(kind: Kind, id: String, extension: String, file: File) {
                zip.putNextEntry(ZipEntry("${kind.folder}/$id$extension"))
                file.inputStream().use { it.copyTo(zip) }
                zip.closeEntry()
            }
            covers.forEach { (id, file) -> add(Kind.COVER, id, "", file) }
            playlistCovers.forEach { (name, file) -> add(Kind.PLAYLIST_COVER, name, "", file) }
            audio.forEach { (id, file) -> add(Kind.AUDIO, id, file.extension.let { if (it.isEmpty()) "" else ".$it" }, file) }
        }
    }

    /** Null if it is not a backup, or it is from a newer version of the app. */
    fun read(input: InputStream): LibraryBackup? {
        val zip = ZipInputStream(input.buffered())
        // Any file can be picked: only the first entry is looked at.
        if (zip.nextEntry?.name != LIBRARY) return null
        val content = ByteArrayOutputStream()
        val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
        while (true) {
            val count = zip.read(buffer)
            if (count < 0) break
            content.write(buffer, 0, count)
            if (content.size() > MAX_LIBRARY_BYTES) return null
        }
        return try {
            LibraryBackup.decode(content.toString("UTF-8")).takeIf { it.version <= LibraryBackup.VERSION }
        } catch (_: SerializationException) {
            null
        }
    }

    /** Gives [take] each file that goes with the library, to read it before the next one. */
    fun readFiles(input: InputStream, take: (kind: Kind, id: String, extension: String, content: InputStream) -> Unit) {
        val zip = ZipInputStream(input.buffered())
        while (true) {
            val entry = zip.nextEntry ?: return
            val (folder, id, extension) = fileName.matchEntire(entry.name)?.destructured ?: continue
            take(Kind.entries.first { it.folder == folder }, id, extension, zip)
        }
    }
}
