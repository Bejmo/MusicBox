package com.musicbox.app.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.math.cos
import kotlin.math.sin

internal enum class MusicBoxIcon {
    Playlist, YouTubePlaylist, Heart, Star, Selection, Home, Library, Queue, Downloads,
    Add, Search, Sort, Group, Close, More, Menu, Timer, Refresh, Previous, Next, Play, Pause, Shuffle, Repeat,
    RepeatOne, SelectAll, Delete, MoveUp, MoveDown, DragHandle, Settings, Verse, Lyrics, Expand, Collapse,
    Back, Forward, Grid, PlayNext, Artist, Album, Edit,
}

@Composable
internal fun MusicBoxIcon(
    icon: MusicBoxIcon,
    modifier: Modifier = Modifier,
    tint: Color = Color.White,
    size: Dp = 24.dp,
    active: Boolean = false,
) {
    Canvas(modifier.size(size)) {
        scale(scaleX = this.size.width / 24f, scaleY = this.size.height / 24f, pivot = Offset.Zero) {
            val strokeWidth = 2f
            fun line(x1: Float, y1: Float, x2: Float, y2: Float, width: Float = strokeWidth) {
                drawLine(tint, Offset(x1, y1), Offset(x2, y2), width, cap = StrokeCap.Round)
            }
            fun path(points: List<Offset>, closeShape: Boolean = false, fill: Boolean = false) {
                val shape = Path().apply {
                    moveTo(points.first().x, points.first().y)
                    points.drop(1).forEach { lineTo(it.x, it.y) }
                    if (closeShape) close()
                }
                drawPath(shape, tint, style = if (fill) androidx.compose.ui.graphics.drawscope.Fill else Stroke(strokeWidth, join = StrokeJoin.Round, cap = StrokeCap.Round))
            }
            fun circle(x: Float, y: Float, radius: Float, fill: Boolean = false) {
                drawCircle(tint, radius, Offset(x, y), style = if (fill) androidx.compose.ui.graphics.drawscope.Fill else Stroke(strokeWidth))
            }
            fun arc(startAngle: Float, sweepAngle: Float) {
                drawArc(tint, startAngle, sweepAngle, useCenter = false, topLeft = Offset(3f, 3f), size = Size(18f, 18f), style = Stroke(strokeWidth, cap = StrokeCap.Round))
            }
            when (icon) {
                MusicBoxIcon.Playlist, MusicBoxIcon.YouTubePlaylist -> {
                    line(3f, 5f, 14f, 5f)
                    line(3f, 10f, 14f, 10f)
                    line(3f, 15f, 10f, 15f)
                    if (icon == MusicBoxIcon.YouTubePlaylist) {
                        path(listOf(Offset(15f, 14f), Offset(15f, 21f), Offset(21f, 17.5f)), closeShape = true, fill = true)
                    } else {
                        line(17f, 5f, 17f, 16f)
                        line(17f, 5f, 21f, 4f)
                        circle(15.5f, 17f, 1.5f, fill = true)
                    }
                }
                MusicBoxIcon.Heart -> {
                    val shape = Path().apply {
                        moveTo(12f, 20.5f)
                        cubicTo(5f, 15.5f, 2.5f, 12f, 2.5f, 8.5f)
                        cubicTo(2.5f, 5.5f, 4.7f, 3.5f, 7.3f, 3.5f)
                        cubicTo(9.2f, 3.5f, 11f, 4.6f, 12f, 6.4f)
                        cubicTo(13f, 4.6f, 14.8f, 3.5f, 16.7f, 3.5f)
                        cubicTo(19.3f, 3.5f, 21.5f, 5.5f, 21.5f, 8.5f)
                        cubicTo(21.5f, 12f, 19f, 15.5f, 12f, 20.5f)
                        close()
                    }
                    drawPath(shape, tint, style = if (active) androidx.compose.ui.graphics.drawscope.Fill else Stroke(strokeWidth, join = StrokeJoin.Round))
                }
                MusicBoxIcon.Star -> {
                    val points = listOf(Offset(12f, 2.5f), Offset(14.9f, 8.5f), Offset(21.5f, 9.4f), Offset(16.7f, 14.1f), Offset(17.8f, 21f), Offset(12f, 17.7f), Offset(6.2f, 21f), Offset(7.3f, 14.1f), Offset(2.5f, 9.4f), Offset(9.1f, 8.5f))
                    path(points, closeShape = true, fill = active)
                }
                MusicBoxIcon.Selection, MusicBoxIcon.SelectAll -> {
                    circle(12f, 12f, 9f)
                    if (active || icon == MusicBoxIcon.SelectAll) path(listOf(Offset(7.5f, 12.2f), Offset(10.5f, 15.2f), Offset(16.8f, 8.8f)))
                }
                MusicBoxIcon.Home -> {
                    path(listOf(Offset(3f, 11f), Offset(12f, 3.5f), Offset(21f, 11f)))
                    path(listOf(Offset(5.5f, 10f), Offset(5.5f, 20f), Offset(10f, 20f), Offset(10f, 14f), Offset(14f, 14f), Offset(14f, 20f), Offset(18.5f, 20f), Offset(18.5f, 10f)))
                }
                MusicBoxIcon.Library -> {
                    path(listOf(Offset(4f, 4f), Offset(17f, 4f), Offset(17f, 19f), Offset(4f, 19f)), closeShape = true)
                    path(listOf(Offset(7f, 7f), Offset(14f, 7f)))
                    path(listOf(Offset(7f, 10f), Offset(13f, 10f)))
                    path(listOf(Offset(7f, 13f), Offset(12f, 13f)))
                    path(listOf(Offset(17f, 8f), Offset(20f, 8f), Offset(20f, 21f), Offset(7f, 21f)))
                }
                MusicBoxIcon.Queue -> {
                    circle(4f, 6f, 1f, fill = true); line(8f, 6f, 21f, 6f)
                    circle(4f, 12f, 1f, fill = true); line(8f, 12f, 21f, 12f)
                    circle(4f, 18f, 1f, fill = true); line(8f, 18f, 21f, 18f)
                }
                MusicBoxIcon.Downloads -> {
                    path(listOf(Offset(12f, 3f), Offset(12f, 15f)))
                    path(listOf(Offset(7f, 10f), Offset(12f, 15f), Offset(17f, 10f)))
                    path(listOf(Offset(4f, 18f), Offset(4f, 21f), Offset(20f, 21f), Offset(20f, 18f)))
                }
                MusicBoxIcon.Add -> { line(12f, 4f, 12f, 20f); line(4f, 12f, 20f, 12f) }
                MusicBoxIcon.Search -> { circle(10.5f, 10.5f, 6.5f); line(15.5f, 15.5f, 21f, 21f) }
                MusicBoxIcon.Sort -> { line(4f, 6f, 16f, 6f); line(4f, 12f, 13f, 12f); line(4f, 18f, 10f, 18f); path(listOf(Offset(18f, 18f), Offset(18f, 8f), Offset(15f, 11f))); path(listOf(Offset(18f, 8f), Offset(21f, 11f))) }
                MusicBoxIcon.Group -> { line(4f, 5f, 20f, 5f); line(7f, 10f, 17f, 10f); line(10f, 15f, 14f, 15f); line(12f, 15f, 12f, 21f) }
                MusicBoxIcon.Close -> { line(6f, 6f, 18f, 18f); line(18f, 6f, 6f, 18f) }
                MusicBoxIcon.More -> { circle(5f, 12f, 1.4f, true); circle(12f, 12f, 1.4f, true); circle(19f, 12f, 1.4f, true) }
                MusicBoxIcon.Menu -> { line(4f, 6f, 20f, 6f); line(4f, 12f, 20f, 12f); line(4f, 18f, 20f, 18f) }
                MusicBoxIcon.Timer -> { circle(12f, 13f, 8f); line(12f, 13f, 12f, 8f); line(12f, 13f, 16f, 15f); line(9f, 2.5f, 15f, 2.5f); line(12f, 2.5f, 12f, 5f) }
                MusicBoxIcon.Refresh -> {
                    arc(180f, 137f); path(listOf(Offset(18.6f, 5.9f), Offset(21f, 8f)))
                    path(listOf(Offset(21f, 3f), Offset(21f, 8f), Offset(16f, 8f)))
                    arc(0f, 137f); path(listOf(Offset(5.4f, 18.1f), Offset(3f, 16f)))
                    path(listOf(Offset(3f, 21f), Offset(3f, 16f), Offset(8f, 16f)))
                }
                MusicBoxIcon.Previous -> { path(listOf(Offset(19f, 5f), Offset(9f, 12f), Offset(19f, 19f)), closeShape = true, fill = true); line(5f, 5f, 5f, 19f) }
                MusicBoxIcon.Next -> { path(listOf(Offset(5f, 5f), Offset(15f, 12f), Offset(5f, 19f)), closeShape = true, fill = true); line(19f, 5f, 19f, 19f) }
                MusicBoxIcon.Play -> path(listOf(Offset(8f, 4f), Offset(19f, 12f), Offset(8f, 20f)), closeShape = true, fill = true)
                MusicBoxIcon.Pause -> { line(9f, 5f, 9f, 19f, 3f); line(16f, 5f, 16f, 19f, 3f) }
                MusicBoxIcon.Shuffle -> { path(listOf(Offset(4f, 7f), Offset(7f, 7f), Offset(17f, 17f), Offset(20f, 17f))); path(listOf(Offset(16f, 14f), Offset(20f, 17f), Offset(16f, 20f))); path(listOf(Offset(4f, 17f), Offset(7f, 17f), Offset(17f, 7f), Offset(20f, 7f))); path(listOf(Offset(16f, 4f), Offset(20f, 7f), Offset(16f, 10f))) }
                MusicBoxIcon.Repeat, MusicBoxIcon.RepeatOne -> {
                    path(listOf(Offset(17f, 2.5f), Offset(21f, 6.5f), Offset(17f, 10.5f)))
                    path(listOf(Offset(21f, 6.5f), Offset(5f, 6.5f), Offset(3f, 8.5f), Offset(3f, 11f)))
                    path(listOf(Offset(7f, 21.5f), Offset(3f, 17.5f), Offset(7f, 13.5f)))
                    path(listOf(Offset(3f, 17.5f), Offset(19f, 17.5f), Offset(21f, 15.5f), Offset(21f, 13f)))
                    if (icon == MusicBoxIcon.RepeatOne) line(12f, 10f, 12f, 15f)
                }
                MusicBoxIcon.Delete -> { path(listOf(Offset(5f, 7f), Offset(19f, 7f))); path(listOf(Offset(8f, 7f), Offset(9f, 20f), Offset(15f, 20f), Offset(16f, 7f))); path(listOf(Offset(10f, 4f), Offset(14f, 4f))); line(10f, 10f, 10.5f, 17f); line(14f, 10f, 13.5f, 17f) }
                MusicBoxIcon.MoveUp -> { path(listOf(Offset(12f, 5f), Offset(7f, 10f))); path(listOf(Offset(12f, 5f), Offset(17f, 10f))); line(12f, 5f, 12f, 19f) }
                MusicBoxIcon.MoveDown -> { path(listOf(Offset(12f, 19f), Offset(7f, 14f))); path(listOf(Offset(12f, 19f), Offset(17f, 14f))); line(12f, 5f, 12f, 19f) }
                MusicBoxIcon.Expand -> path(listOf(Offset(6f, 9f), Offset(12f, 15f), Offset(18f, 9f)))
                MusicBoxIcon.Collapse -> path(listOf(Offset(6f, 15f), Offset(12f, 9f), Offset(18f, 15f)))
                MusicBoxIcon.Settings -> {
                    fun rim(degrees: Double, radius: Float): Offset {
                        val angle = Math.toRadians(degrees)
                        return Offset(12f + radius * cos(angle).toFloat(), 12f + radius * sin(angle).toFloat())
                    }
                    // Six teeth, the first one pointing up.
                    val teeth = (0 until 6).flatMap { tooth ->
                        val center = tooth * 60.0 - 90.0
                        listOf(rim(center - 21, 7f), rim(center - 13, 9.8f), rim(center + 13, 9.8f), rim(center + 21, 7f))
                    }
                    path(teeth, closeShape = true)
                    circle(12f, 12f, 2.8f)
                }
                MusicBoxIcon.Verse -> {
                    path(listOf(Offset(3f, 6f), Offset(21f, 6f), Offset(21f, 18f), Offset(3f, 18f)), closeShape = true)
                    line(7.5f, 12f, 16.5f, 12f)
                }
                MusicBoxIcon.Lyrics -> {
                    path(listOf(Offset(3f, 8f), Offset(3f, 3f), Offset(8f, 3f)))
                    path(listOf(Offset(16f, 3f), Offset(21f, 3f), Offset(21f, 8f)))
                    path(listOf(Offset(21f, 16f), Offset(21f, 21f), Offset(16f, 21f)))
                    path(listOf(Offset(8f, 21f), Offset(3f, 21f), Offset(3f, 16f)))
                    line(8f, 9f, 16f, 9f); line(8f, 12f, 14f, 12f); line(8f, 15f, 16f, 15f)
                }
                MusicBoxIcon.Back -> path(listOf(Offset(15f, 5f), Offset(8f, 12f), Offset(15f, 19f)))
                MusicBoxIcon.Forward -> path(listOf(Offset(9f, 5f), Offset(16f, 12f), Offset(9f, 19f)))
                MusicBoxIcon.Grid -> listOf(4f, 14f).forEach { x ->
                    listOf(4f, 14f).forEach { y -> path(listOf(Offset(x, y), Offset(x + 6f, y), Offset(x + 6f, y + 6f), Offset(x, y + 6f)), closeShape = true) }
                }
                MusicBoxIcon.PlayNext -> {
                    line(4f, 6f, 20f, 6f); line(4f, 12f, 12f, 12f); line(4f, 18f, 12f, 18f)
                    path(listOf(Offset(16f, 11f), Offset(16f, 20f), Offset(22f, 15.5f)), closeShape = true, fill = true)
                }
                MusicBoxIcon.Artist -> {
                    circle(12f, 8f, 4f)
                    val shoulders = Path().apply {
                        moveTo(4f, 21f)
                        cubicTo(4f, 16.5f, 8f, 15f, 12f, 15f)
                        cubicTo(16f, 15f, 20f, 16.5f, 20f, 21f)
                    }
                    drawPath(shoulders, tint, style = Stroke(strokeWidth, cap = StrokeCap.Round))
                }
                MusicBoxIcon.Album -> { circle(12f, 12f, 9f); circle(12f, 12f, 2.5f) }
                MusicBoxIcon.Edit -> {
                    path(listOf(Offset(4f, 20f), Offset(4f, 16f), Offset(16f, 4f), Offset(20f, 8f), Offset(8f, 20f)), closeShape = true)
                    line(13f, 7f, 17f, 11f)
                }
                MusicBoxIcon.DragHandle -> { listOf(7f, 12f, 17f).forEach { y -> circle(9f, y, 1.2f, true); circle(15f, y, 1.2f, true) } }
            }
        }
    }
}
