package com.lucien.keyboard

import java.io.Reader
import java.util.Locale
import java.util.TreeMap
import java.util.PriorityQueue
import kotlin.math.ln

/**
 * Offline dictionary-backed 26-key Pinyin. Dictionary: Android Pinyin IME /
 * Rime pinyin-simp (Apache-2.0, attribution and license in assets).
 * Exact matches always outrank prefix completion. A complete single syllable
 * shows its actual characters first, in dictionary frequency order.
 */
object PinyinEngine {
    private data class Entry(val text: String, val weight: Int) {
        val single = text.length == 1 ||
            (text.length == 2 && Character.isSurrogatePair(text[0], text[1]))
    }
    private data class Path(val text: String, val score: Double)

    private data class Lexicon(
        val exact: TreeMap<String, List<Entry>>,
        val shortcuts: Map<String, List<Entry>>
    )
    @Volatile private var lexicon = Lexicon(TreeMap(), emptyMap())
    @Volatile var isReady: Boolean = false
        private set

    private fun normalize(raw: String): String = raw.lowercase(Locale.ROOT)
        .replace("u:", "v")
        .replace('ü', 'v')
        .filter { it in 'a'..'z' }

    private val exactOrder = compareByDescending<Entry> { it.single }
        .thenByDescending { it.weight }.thenBy { it.text }

    @Synchronized
    fun load(reader: Reader): Int {
        if (isReady) {
            reader.close()
            return lexicon.exact.values.sumOf { it.size }
        }
        val groups = HashMap<String, MutableMap<String, Entry>>()
        val shortcuts = HashMap<String, MutableList<Entry>>()
        val syllableSeparator = Regex("\\s+")
        reader.buffered().useLines { lines ->
            lines.forEach { line ->
                val cols = line.split('\t', limit = 3)
                if (cols.size != 3) return@forEach
                val word = cols[0].trim()
                val syllables = cols[1].trim().split(syllableSeparator).map(::normalize).filter { it.isNotEmpty() }
                val key = syllables.joinToString("")
                val weight = cols[2].trim().toIntOrNull() ?: return@forEach
                if (word.isEmpty() || key.isEmpty()) return@forEach
                val entry = Entry(word, weight.coerceAtLeast(0))
                val group = groups.getOrPut(key) { HashMap() }
                val previous = group[word]
                if (previous == null || entry.weight > previous.weight) group[word] = entry
                // A pronunciation can be entered in full or by the initial of each
                // syllable, including conventional zh/ch/sh two-letter initials.
                // Build mixed spellings too (ni m, n men, xi h n, etc.).
                if (syllables.size <= 4) {
                    var variants = setOf("")
                    for (syllable in syllables) {
                        val forms = mutableSetOf(syllable, syllable.take(1))
                        if (syllable.startsWith("zh") || syllable.startsWith("ch") || syllable.startsWith("sh")) {
                            forms.add(syllable.take(2))
                        }
                        variants = variants.flatMap { prefix -> forms.map { prefix + it } }.toSet()
                    }
                    for (variant in variants) if (variant != key) {
                        shortcuts.getOrPut(variant) { ArrayList() }.add(entry)
                    }
                }
            }
        }
        require(groups.isNotEmpty()) { "Pinyin dictionary is empty" }
        val built = TreeMap<String, List<Entry>>()
        groups.forEach { (key, group) -> built[key] = group.values.sortedWith(exactOrder) }
        val shortIndex = HashMap<String, List<Entry>>(shortcuts.size)
        for ((key, entries) in shortcuts) {
            shortIndex[key] = entries.sortedWith(exactOrder).distinctBy { it.text }.take(256)
        }
        lexicon = Lexicon(built, shortIndex)
        isReady = true
        return built.values.sumOf { it.size }
    }

    fun suggest(input: String, limit: Int = 6): List<String> {
        val key = normalize(input)
        if (key.isEmpty() || limit <= 0) return emptyList()
        val snapshot = lexicon
        if (snapshot.exact.isEmpty()) return emptyList()

        val exact = snapshot.exact[key].orEmpty()
        val shorthand = snapshot.shortcuts[key].orEmpty()
        // n, m and ng are real interjections, but when entering a single
        // initial the common characters for all matching syllables come first.
        val initialOnly = (key.length == 1 && key[0] !in "aeiou") || key in setOf("zh", "ch", "sh")
        if (initialOnly) {
            val direct = (exact + shorthand).sortedWith(exactOrder).distinctBy { it.text }
            if (direct.isNotEmpty()) return direct.take(limit).map { it.text }
        }
        // A complete Pinyin reading such as ni/da/min/lv keeps its exact
        // characters ahead of every shortened phrase that happens to match.
        if (exact.any { it.single }) return exact.take(limit).map { it.text }

        val direct = (exact + shorthand).distinctBy { it.text }.map { it.text }
        if (direct.size >= minOf(limit, 36)) return direct.take(limit)
        val full = if (key.length >= 2) compose(key, snapshot, false) else emptyList()
        val combined = if (full.isNotEmpty()) full else if (key.length >= 2) compose(key, snapshot, true) else emptyList()
        val results = (direct + combined).distinct()
        if (results.size >= limit) return results.take(limit)
        // A partial last syllable can still be completed by the full-Pinyin
        // prefix matcher, even when no shortened dictionary form is present.
        val partial = prefixMatches(key, snapshot.exact, minOf(160, limit))
        return (results + partial).distinct().take(limit)
    }

    private fun prefixMatches(
        key: String, snapshot: TreeMap<String, List<Entry>>, limit: Int
    ): List<String> {
        // Only retain the best small prefix list, rather than sorting every
        // possible completion whenever the user types an initial.
        val order = compareByDescending<Entry> { key.length <= 2 && it.single }
            .thenByDescending { it.weight }.thenBy { it.text }
        val queue = PriorityQueue<Entry>(limit.coerceAtLeast(1), order.reversed())
        val seen = HashMap<String, Entry>()
        for ((code, entries) in snapshot.tailMap(key, true)) {
            if (!code.startsWith(key)) break
            for (entry in entries) {
                val old = seen[entry.text]
                if (old == null || order.compare(entry, old) < 0) seen[entry.text] = entry
            }
        }
        for (entry in seen.values) {
            if (queue.size < limit) queue.add(entry)
            else if (order.compare(entry, queue.peek()) < 0) {
                queue.poll()
                queue.add(entry)
            }
        }
        return queue.toList().sortedWith(order).map { it.text }
    }

    private fun compose(key: String, snapshot: Lexicon, allowShortcuts: Boolean): List<String> {
        if (key.length > 40) return emptyList()
        val beam = Array(key.length + 1) { mutableListOf<Path>() }
        beam[0].add(Path("", 0.0))
        for (start in 0 until key.length) {
            if (beam[start].isEmpty()) continue
            val prefixes = beam[start].sortedByDescending { it.score }.distinctBy { it.text }.take(12)
            for (end in start + 1..minOf(key.length, start + 18)) {
                val part = key.substring(start, end)
                val matches = (snapshot.exact[part].orEmpty().take(8) +
                    if (allowShortcuts) snapshot.shortcuts[part].orEmpty().take(8) else emptyList())
                    .distinctBy { it.text }.sortedWith(compareByDescending<Entry> { it.weight }).take(8)
                if (matches.isEmpty()) continue
                for (prefix in prefixes) for (entry in matches) {
                    // Relative frequency plus a per-chunk cost avoids preferring
                    // a long chain of unrelated high-frequency single characters.
                    val score = prefix.score + ln(entry.weight.toDouble() + 1.0) - 13.8
                    beam[end].add(Path(prefix.text + entry.text, score))
                }
                if (beam[end].size > 120) {
                    val best = beam[end].sortedByDescending { it.score }.distinctBy { it.text }.take(24)
                    beam[end].clear()
                    beam[end].addAll(best)
                }
            }
        }
        return beam[key.length].sortedByDescending { it.score }.distinctBy { it.text }
            .take(24).map { it.text }
    }
}
