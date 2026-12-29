package com.musicbox.app.playlistfile

import com.musicbox.app.data.MissingTrack
import com.musicbox.app.data.MusicTrack
import com.musicbox.app.data.PlaylistGap
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PlaylistFileTest {
    private fun parse(text: String, fileName: String = "Mi lista.m3u8") = PlaylistFile.parse(text.toByteArray(), fileName)

    @Test
    fun `reads the songs of an M3U8`() {
        val file = parse(
            "\uFEFF#EXTM3U\r\n#EXTINF:215,Rosalía - Malamente\r\nD:\\Música\\01.mp3\r\n\r\n#EXTGRP:Pop\r\n#EXTINF:-1 a=\"b\",Artist - Song - Remix\r\nx.mp3\r\n",
        )!!
        assertEquals("Mi lista", file.name)
        assertEquals(listOf(ListedSong("Malamente", "Rosalía", 215_000L), ListedSong("Song - Remix", "Artist", 0L)), file.songs)
    }

    @Test
    fun `takes the song from the file name when there is nothing else`() {
        val file = parse("#PLAYLIST:Coche\nC:\\Music\\01. Queen - Bohemian Rhapsody.mp3\n../a/99 Luftballons.flac\nfile:///sdcard/A%20B+C.mp3\n#EXTINF:60,\nMuse - Uprising.mp3")!!
        assertEquals("Coche", file.name)
        assertEquals(
            listOf(
                ListedSong("Bohemian Rhapsody", "Queen", 0L),
                ListedSong("99 Luftballons", "", 0L),
                ListedSong("A B+C", "", 0L),
                ListedSong("Uprising", "Muse", 60_000L),
            ),
            file.songs,
        )
    }

    @Test
    fun `reads old files without UTF-8 and files in UTF-16`() {
        val text = "#EXTM3U\n#EXTINF:1,Peña - Canción\na.mp3"
        val expected = listOf(ListedSong("Canción", "Peña", 1_000L))
        assertEquals(expected, PlaylistFile.parse(text.toByteArray(charset("windows-1252")), "a.m3u")!!.songs)
        assertEquals(expected, PlaylistFile.parse(text.toByteArray(Charsets.UTF_16), "a.m3u")!!.songs)
    }

    @Test
    fun `reads the songs of an XSPF`() {
        val file = parse(
            """<?xml version="1.0" encoding="UTF-8"?>
            <playlist version="1" xmlns="http://xspf.org/ns/0/"><title>Viaje</title><trackList>
            <track><location>a.mp3</location><title>Tom &amp; Jerry</title><creator>Duo</creator><duration>90500</duration></track>
            <track><location>file:///C:/M%C3%BAsica/Queen%20-%20Innuendo.mp3</location></track>
            <track></track>
            </trackList></playlist>""",
            "lista.xspf",
        )!!
        assertEquals("Viaje", file.name)
        assertEquals(listOf(ListedSong("Tom & Jerry", "Duo", 90_500L), ListedSong("Innuendo", "Queen", 0L)), file.songs)
    }

    @Test
    fun `writes an M3U8 that can be read again`() {
        val file = PlaylistFile("Viaje", listOf(ListedSong("Malamente", "Rosalía", 215_000L), ListedSong("#1 / Uno", "", 0L)))
        assertEquals(
            "#EXTM3U\n#PLAYLIST:Viaje\n#EXTINF:215,Rosalía - Malamente\nRosalía - Malamente.m4a\n#EXTINF:-1,#1 / Uno\n1 _ Uno.m4a\n",
            file.toM3u8(),
        )
        assertEquals(file, parse(file.toM3u8()))
    }

    @Test
    fun `exports the missing songs in their place`() {
        fun track(title: String) = MusicTrack(title, title, "A", "", 1_000L, "", null)
        fun gap(title: String, songsBefore: Int) = PlaylistGap(MissingTrack(title, "p", title, "A", 1_000L, 0), songsBefore)
        val file = PlaylistFile.of("Lista", listOf(track("2"), track("4")), listOf(gap("1", 0), gap("3", 1), gap("5", 2), gap("6", 2)))
        assertEquals(listOf("1", "2", "3", "4", "5", "6"), file.songs.map { it.title })
    }

    @Test
    fun `rejects what is not a playlist`() {
        assertNull(parse("hola", "notas.txt"))
        assertNull(parse("<html><body/></html>", "a.xspf"))
        assertNull(parse("<playlist", "a.xspf"))
        assertNull(parse("#EXTM3U\n"))
    }
}
