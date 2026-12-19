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

    @Volatile private var index = TreeMap<String, List<Entry>>()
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
            return index.values.sumOf { it.size }
        }
        val groups = HashMap<String, MutableMap<String, Entry>>()
        reader.buffered().useLines { lines ->
            lines.forEach { line ->
                val cols = line.split('\t', limit = 3)
                if (cols.size != 3) return@forEach
                val word = cols[0].trim()
                val key = normalize(cols[1])
                val weight = cols[2].trim().toIntOrNull() ?: return@forEach
                if (word.isEmpty() || key.isEmpty()) return@forEach
                val entry = Entry(word, weight.coerceAtLeast(0))
                val group = groups.getOrPut(key) { HashMap() }
                val previous = group[word]
                if (previous == null || entry.weight > previous.weight) group[word] = entry
            }
        }
        require(groups.isNotEmpty()) { "Pinyin dictionary is empty" }
        val built = TreeMap<String, List<Entry>>()
        groups.forEach { (key, group) -> built[key] = group.values.sortedWith(exactOrder) }
        index = built
        isReady = true
        return built.values.sumOf { it.size }
    }

    fun suggest(input: String, limit: Int = 6): List<String> {
        val key = normalize(input)
        if (key.isEmpty() || limit <= 0) return emptyList()
        val snapshot = index
        if (snapshot.isEmpty()) return emptyList()

        // In particular ni, min, da, nv and lv never get drowned out by
        // unrelated words whose pronunciations merely start with those letters.
        snapshot[key]?.let { exact -> return exact.take(limit).map { it.text } }

        // For an unlisted continuous phrase, try real complete syllable/word
        // combinations before offering longer prefix completions.
        val combined = if (key.length >= 4) compose(key, snapshot) else emptyList()
        if (combined.size >= limit) return combined.take(limit)
        val partial = prefixMatches(key, snapshot, minOf(160, limit))
        return (combined + partial).distinct().take(limit)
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

    private fun compose(key: String, snapshot: TreeMap<String, List<Entry>>): List<String> {
        if (key.length > 40) return emptyList()
        val beam = Array(key.length + 1) { mutableListOf<Path>() }
        beam[0].add(Path("", 0.0))
        for (start in 0 until key.length) {
            if (beam[start].isEmpty()) continue
            val prefixes = beam[start].sortedByDescending { it.score }.distinctBy { it.text }.take(12)
            for (end in start + 1..minOf(key.length, start + 18)) {
                val matches = snapshot[key.substring(start, end)] ?: continue
                for (prefix in prefixes) for (entry in matches.take(4)) {
                    val score = prefix.score + ln(entry.weight.toDouble() + 1.0) - 9.0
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
