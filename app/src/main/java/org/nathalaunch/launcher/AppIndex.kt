package org.nathalaunch.launcher

import java.text.Collator
import java.text.Normalizer
import java.util.Locale

/** Stable keys include the launcher component, not just its package or translated title. */
data class Label(val id: String, val text: String, val original: String = text, val pkg: String = "") {
    val normalized = normalize(text)
    val words = normalized.split(Regex("[^\\p{L}\\p{N}]+")).filter(String::isNotEmpty)
    val initials = words.joinToString("") { it.take(1) }
    val originalKey = normalize(original)
}

private val combining = Regex("\\p{M}+")
fun normalize(value: String): String = Normalizer.normalize(value, Normalizer.Form.NFKD)
    .replace(combining, "").lowercase(Locale.ROOT)
    .replace("ß", "ss").replace("ø", "o").replace("æ", "ae").trim()

fun Label.searchRank(query: String): Int {
    if (query.isBlank()) return 0
    return when {
        normalized == query -> 0
        normalized.startsWith(query) -> 1
        words.any { it.startsWith(query) } || initials.startsWith(query) -> 2
        normalized.contains(query) -> 3
        originalKey.contains(query) -> 4
        pkg.contains(query, ignoreCase = true) -> 5
        query.length >= 3 && query.fold(0) { start, c ->
            if (start < 0) -1 else normalized.indexOf(c, start).let { if (it < 0) -1 else it + 1 }
        } >= 0 -> 6
        else -> Int.MAX_VALUE
    }
}

class Alphabet(val locale: Locale, private val transliterate: (String) -> String = { it }) {
    private val extras = when (locale.language) {
        "sv", "fi" -> "ÅÄÖ"
        "da", "nb", "no", "nn" -> "ÆØÅ"
        "es", "fil" -> "Ñ"
        else -> ""
    }
    private val collator = Collator.getInstance(locale).apply { strength = Collator.PRIMARY }

    fun letter(text: String): String {
        val first = text.trim().take(1).uppercase(locale)
        if (first.isEmpty() || !first[0].isLetter()) return "#"
        if (first[0] in extras) return first
        val simple = normalize(first).uppercase(Locale.ROOT).take(1)
        if (simple.firstOrNull() in 'A'..'Z') return simple
        val latin = normalize(transliterate(text)).uppercase(Locale.ROOT).take(1)
        return latin.takeIf { it.isNotEmpty() && it[0].isLetter() } ?: "#"
    }

    fun groups(
        labels: List<Label>,
        frequency: Map<String, Frequency>,
        byUse: Boolean,
        now: Long = System.currentTimeMillis(),
    ): Map<String, List<Label>> {
        val order = compareByDescending<Label> { if (byUse) frequency[it.id]?.score(now) ?: 0.0 else 0.0 }
            .thenComparator { a, b -> collator.compare(a.text, b.text) }.thenBy { it.id }
        return labels.groupBy { letter(it.text) }.entries
            .sortedWith(compareBy<Map.Entry<String, List<Label>>> { it.key == "#" }
                .thenComparator { a, b -> collator.compare(a.key, b.key) })
            .associate { it.key to it.value.sortedWith(order) }
    }
}

fun suggestedIds(
    setup: Setup, visible: Set<String>, usage: Map<String, Frequency>,
    connected: Boolean, now: Long = System.currentTimeMillis(),
): List<String> {
    val candidates = visible - setup.hidden - setup.favorites - setup.folders
    val audio = if (connected) setup.headphones.intersect(candidates) else emptySet()
    val suggested = if (setup.behavior.suggested) {
        usage.filterKeys { it in candidates && it !in audio && it !in setup.noSuggest }
            .filterValues { it.count >= 2 }.entries.sortedByDescending { it.value.score(now) }
            .take(3).map { it.key }
    } else emptyList()
    return audio.toList() + suggested
}
