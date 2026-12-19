package com.lucien.keyboard

import android.content.Context

/**
 * Offline-only English predictor. Learned word counts stay in this app's private preferences.
 * No network permission or remote language service is used.
 */
object LocalPredictor {
    private const val PREFS = "lucien_local_dictionary"
    private const val KEY = "word_counts"

    private val seedWords = listOf(
        "teaching", "teacher", "team", "teach", "technology", "thank", "thanks",
        "the", "there", "their", "they", "this", "that", "think", "through",
        "apple", "application", "app", "about", "amazing", "always", "around",
        "because", "beautiful", "business", "class", "classroom", "communication",
        "could", "course", "day", "different", "english", "experience", " france",
        "french", "friend", "good", "great", "have", "hello", "help", "important",
        "learn", "learning", "lesson", "like", "love", "make", "maybe", "money",
        "need", "people", "please", "probably", "really", "student", "students",
        "study", "thank", "today", "tomorrow", "very", "want", "work", "would"
    ).map { it.trim() }.filter { it.isNotEmpty() }.distinct()

    private fun readCounts(context: Context): MutableMap<String, Int> {
        val raw = context.getSharedPreferences(PREFS, 0).getString(KEY, "").orEmpty()
        val result = mutableMapOf<String, Int>()
        raw.split("|").forEach { entry ->
            val parts = entry.split(":", limit = 2)
            if (parts.size == 2) {
                val word = parts[0]
                val count = parts[1].toIntOrNull() ?: 0
                if (word.matches(Regex("[a-z]{2,}")) && count > 0) result[word] = count
            }
        }
        return result
    }

    fun learn(context: Context, word: String) {
        val normalized = word.lowercase().filter { it in 'a'..'z' }
        if (normalized.length !in 2..32) return
        val counts = readCounts(context)
        counts[normalized] = (counts[normalized] ?: 0) + 1
        val serialized = counts.entries
            .sortedByDescending { it.value }
            .take(1200)
            .joinToString("|") { "${it.key}:${it.value}" }
        context.getSharedPreferences(PREFS, 0).edit().putString(KEY, serialized).apply()
    }

    fun suggest(context: Context, prefix: String, limit: Int): List<String> {
        if (!Prefs.predictionsEnabled(context)) return emptyList()
        val p = prefix.lowercase().filter { it in 'a'..'z' }
        if (p.length < 2) return emptyList()
        val counts = readCounts(context)
        return (seedWords + counts.keys).distinct()
            .filter { it.startsWith(p) && it != p }
            .sortedWith(compareByDescending<String> { counts[it] ?: 0 }.thenBy { it.length })
            .take(limit)
            .map { it.replaceFirstChar { ch -> ch.uppercase() } }
    }

    fun topWords(context: Context, limit: Int): List<String> {
        if (!Prefs.predictionsEnabled(context)) return emptyList()
        return readCounts(context).entries.sortedByDescending { it.value }
            .take(limit).map { it.key.replaceFirstChar { ch -> ch.uppercase() } }
    }
}
