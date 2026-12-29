package com.musicbox.app.data

import java.text.Normalizer

/** What a song is searched by, the title first. */
fun songIndex(tracks: List<MusicTrack>) =
    SearchIndex(tracks) { listOf(it.title, it.artist, it.album, it.year?.toString().orEmpty()) }

/**
 * Searches [items] by the text of their fields, of which the first one is the title. Case, accents, symbols and the
 * order of the words do not matter, and each word may be in a different field. The texts are read once, at the first search.
 */
class SearchIndex<T>(private val items: List<T>, private val fields: (T) -> List<String>) {
    private class Field(val text: String) {
        val words = if (text.isEmpty()) emptyList() else text.split(' ')

        /** From each word to the end, without spaces: "ac dc" is also "acdc". */
        val joined = words.indices.map { words.drop(it).joinToString("") }

        /** Each word, alone and with the next one. */
        val similar = words + words.zipWithNext { first, second -> first + second }
    }

    private class Entry<T>(val item: T, val fields: List<Field>)

    private val entries by lazy { items.map { item -> Entry(item, fields(item).map { Field(normalize(it)) }) } }

    /**
     * The best matches first, or everything when nothing is asked.
     *
     * @param tolerant when nothing has all the words, accepts misspelled ones, and one missing if there are several.
     */
    fun find(query: String, tolerant: Boolean = true): List<T> {
        if (query.isBlank()) return items
        val wanted = normalize(query)
        // Names made of symbols, like "!!!".
        if (wanted.isEmpty()) return items.filter { item -> fields(item).any { query.trim() in it } }
        val all = wanted.split(' ')
        val words = all.filterNot { it in FEATURING }.ifEmpty { all }
        val exact = entries.filter { entry -> words.all { contains(entry, it) } }
        if (exact.isNotEmpty() || !tolerant) return exact.sortedBy { rank(it, wanted, words) }.map { it.item }
        return findSimilar(wanted, words)
    }

    private fun findSimilar(wanted: String, words: List<String>): List<T> {
        class Similar(val entry: Entry<T>, val missing: Int, val typos: Int)

        val allowedMissing = if (words.size >= WORDS_TO_MISS_ONE) 1 else 0
        val found = entries.mapNotNull { entry ->
            val typos = words.map { typos(entry, it) }
            val missing = typos.count { it == null }
            if (missing > allowedMissing) null else Similar(entry, missing, typos.sumOf { it ?: 0 })
        }
        val fewest = found.minOfOrNull { it.missing } ?: return emptyList()
        return found.filter { it.missing == fewest }
            .sortedWith(compareBy({ it.typos }, { rank(it.entry, wanted, words) }))
            .map { it.entry.item }
    }

    private fun contains(entry: Entry<T>, word: String) = entry.fields.any { field ->
        word in field.text || word.length >= MIN_JOINED && field.joined.any { it.startsWith(word) }
    }

    /** How many letters of [word] are wrong; null if it is not there. */
    private fun typos(entry: Entry<T>, word: String): Int? {
        if (contains(entry, word)) return 0
        val allowed = when {
            word.any(Char::isDigit) || word.length < 4 -> return null
            word.length < 8 -> 1
            else -> 2
        }
        return entry.fields.flatMap { it.similar }.minOfOrNull { prefixDistance(word, it) }?.takeIf { it <= allowed }
    }

    private fun rank(entry: Entry<T>, wanted: String, words: List<String>): Int {
        val title = entry.fields.first().text
        return when {
            title == wanted -> 0
            title.startsWith(wanted) -> 1
            " $wanted" in title -> 2
            entry.fields.any { it.text == wanted } -> 3
            words.all { it in title } -> 4
            entry.fields.any { wanted in it.text } -> 5
            else -> 6
        }
    }

    companion object {
        private const val MIN_JOINED = 3
        private const val WORDS_TO_MISS_ONE = 3
        private val FEATURING = setOf("feat", "ft", "featuring")

        /** Lower case words of letters and digits, without accents, separated by one space. */
        fun normalize(text: String): String {
            val plain = Normalizer.normalize(text.lowercase(), Normalizer.Form.NFD)
            return buildString(plain.length) {
                plain.forEachIndexed { index, char ->
                    val afterLetter = plain.getOrNull(index - 1)?.isLetter() == true
                    val beforeLetter = plain.getOrNull(index + 1)?.isLetter() == true
                    when {
                        Character.getType(char) == Character.NON_SPACING_MARK.toInt() -> Unit
                        char == 'ø' -> append('o')
                        char == 'ł' -> append('l')
                        char == 'đ' -> append('d')
                        char == 'æ' -> append("ae")
                        char == 'œ' -> append("oe")
                        char == 'ß' -> append("ss")
                        char.isLetterOrDigit() || char.isSurrogate() -> append(char)
                        // "Don't" is also written "dont".
                        char in "'’´`" && afterLetter && beforeLetter -> Unit
                        // "A$AP", "Ke$ha", "P!nk".
                        char == '$' && (afterLetter || beforeLetter) -> append('s')
                        char == '!' && afterLetter && beforeLetter -> append('i')
                        isNotEmpty() && last() != ' ' -> append(' ')
                    }
                }
            }.trim()
        }

        /**
         * Letters to add, remove, change or swap with the next one to turn [word] into [text] or into its start, as
         * the word may not be fully typed.
         */
        internal fun prefixDistance(word: String, text: String): Int {
            var beforePrevious = IntArray(0)
            var previous = IntArray(text.length + 1) { it }
            word.forEachIndexed { index, char ->
                val current = IntArray(text.length + 1)
                current[0] = index + 1
                for (column in 1..text.length) {
                    val changed = previous[column - 1] + if (char == text[column - 1]) 0 else 1
                    current[column] = minOf(changed, previous[column] + 1, current[column - 1] + 1)
                    if (index > 0 && column > 1 && char == text[column - 2] && word[index - 1] == text[column - 1]) {
                        current[column] = minOf(current[column], beforePrevious[column - 2] + 1)
                    }
                }
                beforePrevious = previous
                previous = current
            }
            return previous.min()
        }
    }
}
