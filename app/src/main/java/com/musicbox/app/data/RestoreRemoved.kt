package com.musicbox.app.data

/**
 * Puts the [removed] items of [before] back into [current], each after the closest item that preceded
 * it and is still there. Items added to [current] meanwhile are kept.
 */
internal fun <T, K> restoreRemoved(current: List<T>, before: List<T>, removed: Set<K>, key: (T) -> K): List<T> {
    val result = current.toMutableList()
    val present = current.mapTo(HashSet(), key)
    val preceding = HashSet<K>()
    before.forEach { item ->
        val itemKey = key(item)
        if (itemKey in removed && present.add(itemKey)) {
            result.add(result.indexOfLast { key(it) in preceding } + 1, item)
        }
        preceding.add(itemKey)
    }
    return result
}
