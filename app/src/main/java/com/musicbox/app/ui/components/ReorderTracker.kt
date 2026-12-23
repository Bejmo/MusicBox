package com.musicbox.app.ui.components

/** Turns a vertical drag into whole list positions. */
internal class ReorderTracker {
    private var index = 0
    private var distance = 0f

    fun start(startIndex: Int) {
        index = startIndex
        distance = 0f
    }

    /** Returns how many positions the item moved with this drag event; negative is up. */
    fun drag(deltaY: Float, stepPx: Float, lastIndex: Int): Int {
        distance += deltaY
        var steps = 0
        while (distance >= stepPx && index < lastIndex) {
            index++
            distance -= stepPx
            steps++
        }
        while (distance <= -stepPx && index > 0) {
            index--
            distance += stepPx
            steps--
        }
        return steps
    }
}
