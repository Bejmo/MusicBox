package com.musicbox.app.car.screens

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Rect
import android.text.TextPaint
import android.text.TextUtils
import com.musicbox.app.AppContainer
import com.musicbox.app.artwork.ArtworkLoader
import com.musicbox.app.car.CarVerse
import com.musicbox.app.car.CarVerses
import com.musicbox.app.data.MusicTrack
import com.musicbox.app.lyrics.LyricsContent
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream

/** What the car player shows in lyrics mode. [card] is the cover with the title and the artist under it, as PNG. */
internal class CarLyrics(val trackId: String, val verse: CarVerse, val card: ByteArray)

/** Follows the song, or is null while the mode is off or the song has no lyrics with times. */
@OptIn(ExperimentalCoroutinesApi::class)
internal fun carLyrics(context: Context, container: AppContainer): Flow<CarLyrics?> = combine(
    container.lyricsSettings.carLyricsVisible,
    container.player.state.map { it.track }.distinctUntilChanged(),
) { visible, track -> track.takeIf { visible } }
    .distinctUntilChanged()
    .flatMapLatest { track ->
        if (track == null) return@flatMapLatest flowOf(null)
        flow {
            val card = songCard(track, ArtworkLoader.load(context, track, COVER_DP))
            emitAll(verses(container, track.id).map { verse -> verse?.let { CarLyrics(track.id, it, card) } })
        }
    }

@OptIn(ExperimentalCoroutinesApi::class)
private fun verses(container: AppContainer, trackId: String): Flow<CarVerse?> =
    container.lyrics.observe(trackId).distinctUntilChanged().flatMapLatest { state ->
        val synced = state.content as? LyricsContent.Synced ?: return@flatMapLatest flowOf(null)
        val verses = CarVerses(synced.lines)
        container.player.position.map { verses.at(it + state.offsetMs) }
    }.distinctUntilChanged()

/** The car player has no room for the title next to the lyrics, so it goes in the image. */
private suspend fun songCard(track: MusicTrack, cover: Bitmap?): ByteArray = withContext(Dispatchers.Default) {
    val card = Bitmap.createBitmap(CARD_PX, CARD_PX, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(card)
    val left = (CARD_PX - COVER_PX) / 2
    cover?.let { canvas.drawBitmap(it, null, Rect(left, 0, left + COVER_PX, COVER_PX), Paint(Paint.FILTER_BITMAP_FLAG)) }
    val paint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { textAlign = Paint.Align.CENTER }
    fun line(text: String, baseline: Float) {
        val fitting = TextUtils.ellipsize(text, paint, CARD_PX.toFloat(), TextUtils.TruncateAt.END)
        canvas.drawText(fitting.toString(), CARD_PX / 2f, baseline, paint)
    }
    paint.color = Color.WHITE
    paint.textSize = 62f
    line(track.title, 512f)
    paint.color = Color.LTGRAY
    paint.textSize = 48f
    line(track.artist, 578f)
    ByteArrayOutputStream().use { stream ->
        card.compress(Bitmap.CompressFormat.PNG, 100, stream)
        stream.toByteArray()
    }
}

private const val COVER_DP = 192
private const val CARD_PX = 600
private const val COVER_PX = 440
