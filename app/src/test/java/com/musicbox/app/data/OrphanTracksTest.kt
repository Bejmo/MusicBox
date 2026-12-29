package com.musicbox.app.data

import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test
import java.lang.reflect.Proxy

class OrphanTracksTest {
    /** Only what deleting a playlist needs; anything else fails. */
    private class FakeDao(unused: MusicBoxDao) : MusicBoxDao by unused {
        val library = mutableMapOf<String, MusicTrack>()
        val links = mutableMapOf<String, List<String>>()
        val favorites = mutableSetOf<String>()
        val inPlayer = mutableSetOf<String>()

        override suspend fun getTrack(trackId: String) = library[trackId]
        override suspend fun saveTrack(track: MusicTrack) { library[track.id] = track }
        override suspend fun deleteTrack(trackId: String) { library.remove(trackId) }
        override suspend fun getPlaylist(playlistId: String): MusicPlaylist? = null
        override suspend fun deletePlaylistAndGetTrackIds(playlistId: String) = links.remove(playlistId).orEmpty()
        override suspend fun setFavorite(trackId: String, isFavorite: Boolean) {
            if (isFavorite) favorites += trackId else favorites -= trackId
        }
        override suspend fun isTrackKept(trackId: String) = trackId in favorites || links.values.any { trackId in it }
        override suspend fun isTrackInPlayer(trackId: String) = trackId in inPlayer
    }

    private var stored = emptySet<String>()
    private val dao = FakeDao(
        Proxy.newProxyInstance(javaClass.classLoader, arrayOf(MusicBoxDao::class.java)) { _, method, _ ->
            if (method.name.startsWith("observe")) emptyFlow<Nothing>() else error("Unexpected ${method.name}")
        } as MusicBoxDao,
    ).apply {
        listOf("a", "b", "c").forEach { library[it] = track(it) }
        links["list"] = listOf("a", "b", "c")
    }

    private fun track(id: String) = MusicTrack(id, id, "", "", 0L, "missing/$id", null, addedAt = 0L)

    /** Reads what was stored, as after a restart. */
    private fun repository() = MusicLibraryRepository(dao, OrphanTracks(stored) { stored = it })

    @Test
    fun `the playing song is deleted when the player lets it go`() = runBlocking {
        dao.inPlayer += "b"
        repository().deletePlaylistAndPruneOrphans("list")
        assertEquals(setOf("b"), dao.library.keys)

        repository().pruneReleasedTracks(inPlayer = setOf("b"))
        assertEquals(setOf("b"), dao.library.keys)

        dao.inPlayer.clear()
        repository().pruneReleasedTracks(inPlayer = emptySet())
        assertEquals(emptySet<String>(), dao.library.keys)
        assertEquals(emptySet<String>(), stored)
    }

    @Test
    fun `a song in another playlist is not deleted later`() = runBlocking {
        dao.inPlayer += "b"
        dao.links["other"] = listOf("b")
        repository().deletePlaylistAndPruneOrphans("list")
        dao.inPlayer.clear()
        repository().pruneReleasedTracks(inPlayer = emptySet())

        assertEquals(setOf("b"), dao.library.keys)
    }

    @Test
    fun `a song made favorite meanwhile stays`() = runBlocking {
        dao.inPlayer += "b"
        val repository = repository()
        repository.deletePlaylistAndPruneOrphans("list")
        repository.setFavorite("b", true)
        repository.setFavorite("b", false)
        dao.inPlayer.clear()
        repository.pruneReleasedTracks(inPlayer = emptySet())

        assertEquals(setOf("b"), dao.library.keys)
    }

    @Test
    fun `songs that never were in the deleted playlist are left alone`() = runBlocking {
        dao.library["single"] = track("single")
        repository().deletePlaylistAndPruneOrphans("list")
        repository().pruneReleasedTracks(inPlayer = emptySet())

        assertEquals(setOf("single"), dao.library.keys)
    }
}
