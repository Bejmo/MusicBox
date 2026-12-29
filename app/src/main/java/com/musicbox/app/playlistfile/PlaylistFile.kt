package com.musicbox.app.playlistfile

import com.musicbox.app.data.MusicTrack
import com.musicbox.app.data.PlaylistGap
import org.w3c.dom.Element
import org.w3c.dom.Node
import org.xml.sax.InputSource
import java.io.StringReader
import java.net.URLDecoder
import java.nio.ByteBuffer
import java.nio.charset.CharacterCodingException
import java.nio.charset.Charset
import javax.xml.parsers.DocumentBuilderFactory

/** A song as a playlist file names it. [artist] is empty and [durationMs] 0 when the file does not tell. */
data class ListedSong(val title: String, val artist: String, val durationMs: Long)

/** The content of a playlist file. Reads the M3U, M3U8 and XSPF of other players, like AIMP, and writes M3U8. */
data class PlaylistFile(val name: String, val songs: List<ListedSong>) {
    /** Only names the songs: the paths are made up, for the players that need one. */
    fun toM3u8(): String = buildString {
        appendLine("#EXTM3U")
        appendLine("#PLAYLIST:${name.onOneLine()}")
        songs.forEach { song ->
            val label = listOf(song.artist, song.title).map { it.onOneLine() }.filter { it.isNotEmpty() }.joinToString(" - ")
            appendLine("#EXTINF:${if (song.durationMs > 0) song.durationMs / 1_000 else -1},$label")
            // A line that starts with "#" would not be a song.
            appendLine(label.replace(PATH_SEPARATOR, "_").trimStart('#', ' ').ifEmpty { "audio" } + ".m4a")
        }
    }

    private fun String.onOneLine() = replace(LINE_BREAKS, " ").trim()

    companion object {
        private val LINE_BREAKS = Regex("""[\r\n]+""")
        private val PATH_SEPARATOR = Regex("""[/\\]""")
        private const val UTF8_BOM = "\uFEFF"
        private val M3U_EXTENSIONS = setOf("m3u", "m3u8")
        private val TRACK_NUMBER = Regex("""^\d{1,3}(?:\s*[.)]\s*|\s+-\s+)(?=\D)""")

        /** A playlist of the library, with the songs it lacks in their place. */
        fun of(name: String, tracks: List<MusicTrack>, gaps: List<PlaylistGap>): PlaylistFile {
            val missing = gaps.groupBy({ it.songsBefore }, { ListedSong(it.track.title, it.track.artist, it.track.durationMs) })
            val songs = tracks.flatMapIndexed { index, track ->
                missing[index].orEmpty() + ListedSong(track.title, track.artist, track.durationMs)
            }
            return PlaylistFile(name, songs + missing[tracks.size].orEmpty())
        }

        /** Null if it is not a playlist that can be read. */
        fun parse(content: ByteArray, fileName: String): PlaylistFile? {
            val text = decode(content).removePrefix(UTF8_BOM)
            val fallbackName = fileName.substringBeforeLast('.').trim().ifEmpty { "Playlist importada" }
            val start = text.trimStart()
            val file = when {
                start.startsWith("<") -> parseXspf(start)
                start.startsWith("#EXTM3U") || fileName.substringAfterLast('.').lowercase() in M3U_EXTENSIONS -> parseM3u(text)
                else -> null
            }
            return file?.takeIf { it.songs.isNotEmpty() }?.let { it.copy(name = it.name.ifBlank { fallbackName }) }
        }

        /** M3U files have no declared encoding: the old ones use that of Windows. */
        private fun decode(content: ByteArray): String {
            if (content.size >= 2) {
                val first = content[0].toInt() and 0xFF
                val second = content[1].toInt() and 0xFF
                if (first == 0xFF && second == 0xFE || first == 0xFE && second == 0xFF) return String(content, Charsets.UTF_16)
            }
            return try {
                Charsets.UTF_8.newDecoder().decode(ByteBuffer.wrap(content)).toString()
            } catch (_: CharacterCodingException) {
                String(content, Charset.forName("windows-1252"))
            }
        }

        private fun parseM3u(text: String): PlaylistFile {
            var name = ""
            var info: ListedSong? = null
            val songs = mutableListOf<ListedSong>()
            text.lineSequence().map { it.trim() }.filter { it.isNotEmpty() }.forEach { line ->
                when {
                    line.startsWith("#PLAYLIST:", ignoreCase = true) -> name = line.substringAfter(':').trim()
                    line.startsWith("#EXTINF:", ignoreCase = true) -> info = extInf(line.substringAfter(':'))
                    line.startsWith("#") -> Unit
                    else -> {
                        songs += info?.takeIf { it.title.isNotEmpty() } ?: fromPath(line).copy(durationMs = info?.durationMs ?: 0L)
                        info = null
                    }
                }
            }
            return PlaylistFile(name, songs)
        }

        /** "215,Artist - Title", sometimes with attributes after the seconds. */
        private fun extInf(value: String): ListedSong {
            val seconds = value.takeWhile { it.isDigit() || it == '-' || it == '.' }.toDoubleOrNull() ?: 0.0
            return named(value.substringAfter(',', ""), (seconds * 1_000).toLong().coerceAtLeast(0L))
        }

        private fun parseXspf(text: String): PlaylistFile? {
            val root = runCatching {
                val builder = DocumentBuilderFactory.newInstance().newDocumentBuilder()
                // Nothing outside the file is read.
                builder.setEntityResolver { _, _ -> InputSource(StringReader("")) }
                builder.parse(InputSource(StringReader(text))).documentElement
            }.getOrNull()?.takeIf { it.nodeName == "playlist" } ?: return null
            val songs = root.child("trackList")?.children("track").orEmpty().mapNotNull { track ->
                val durationMs = track.text("duration").toLongOrNull()?.coerceAtLeast(0L) ?: 0L
                val title = track.text("title")
                val artist = track.text("creator")
                when {
                    title.isNotEmpty() && artist.isNotEmpty() -> ListedSong(title, artist, durationMs)
                    title.isNotEmpty() -> named(title, durationMs)
                    else -> track.text("location").takeIf { it.isNotEmpty() }?.let { fromPath(it).copy(durationMs = durationMs) }
                }
            }
            return PlaylistFile(root.text("title"), songs)
        }

        private fun Element.children(name: String): List<Element> =
            (0 until childNodes.length).map(childNodes::item).filter { it.nodeType == Node.ELEMENT_NODE && it.nodeName == name }.map { it as Element }

        private fun Element.child(name: String): Element? = children(name).firstOrNull()

        private fun Element.text(name: String): String = child(name)?.textContent?.trim().orEmpty()

        /** The name of the file is all that is known of the song. */
        private fun fromPath(path: String): ListedSong {
            val decoded = if (!path.contains("://")) path else try {
                // Only forms write the spaces as "+".
                URLDecoder.decode(path.replace("+", "%2B"), "UTF-8")
            } catch (_: IllegalArgumentException) {
                path
            }
            val file = decoded.substringAfterLast('/').substringAfterLast('\\')
            val name = file.substringBeforeLast('.').ifBlank { file }
            return named(name.replace(TRACK_NUMBER, ""), 0L)
        }

        private fun named(text: String, durationMs: Long): ListedSong {
            val parts = text.split(" - ", limit = 2).map { it.trim() }
            return if (parts.size == 2 && parts.all { it.isNotEmpty() }) {
                ListedSong(title = parts[1], artist = parts[0], durationMs = durationMs)
            } else {
                ListedSong(text.trim(), "", durationMs)
            }
        }
    }
}
