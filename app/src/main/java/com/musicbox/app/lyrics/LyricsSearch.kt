package com.musicbox.app.lyrics

import java.text.Normalizer

/** Places of this text where [query] appears, ignoring case and accents. */
fun String.findLyrics(query: String): List<IntRange> {
    val wanted = foldForSearch(query.trim())
    if (wanted.isEmpty()) return emptyList()
    val text = foldForSearch(this)
    return generateSequence(text.indexOf(wanted)) { text.indexOf(wanted, it + wanted.length) }
        .takeWhile { it >= 0 }
        .map { it until it + wanted.length }
        .toList()
}

/** Folds each character into exactly one, so that the positions are valid in the original text. */
private fun foldForSearch(text: String): String = buildString(text.length) {
    text.forEach { char ->
        val base = if (char.code < 128) char else Normalizer.normalize(char.toString(), Normalizer.Form.NFD).first()
        append(if (base == '’') '\'' else base.lowercaseChar())
    }
}
