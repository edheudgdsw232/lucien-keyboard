package com.lucien.keyboard

import android.content.Context

/**
 * Offline, on-device word completion. Learned word frequencies never leave this device.
 */
object LocalPredictor {
    private const val PREFS = "lucien_local_dictionary"
    private const val KEY = "word_counts"

    private val dictionaries = mapOf(
        "en" to listOf(
            "teaching","teacher","teach","team","technology","thanks","thank","the","there","their","they","this","that","think","through",
            "apple","application","app","about","amazing","always","around","because","beautiful","business","class","classroom",
            "communication","course","day","different","english","experience","france","french","friend","good","great","have",
            "hello","help","important","learn","learning","lesson","like","love","make","maybe","money","need","people","please",
            "probably","really","student","students","study","today","tomorrow","very","want","work","would","conversation",
            "pronunciation","vocabulary","grammar","practice","schedule","university","Toulouse","AmazingTalker"
        ),
        "fr" to listOf(
            "bonjour","bonsoir","salut","merci","beaucoup","comment","pourquoi","parce","parceque","français","française",
            "france","francais","apprendre","apprentissage","étudiant","étudiante","étudier","enseignement","enseignant",
            "professeur","cours","classe","travail","travailler","université","Toulouse","conversation","prononciation",
            "vocabulaire","grammaire","pratique","aujourd'hui","demain","maintenant","toujours","avec","mais","aussi",
            "je","j'aime","vous","nous","bonjour","besoin","merci"
        )
    )

    private fun readCounts(context: Context, language: String): MutableMap<String, Int> {
        val raw = context.getSharedPreferences(PREFS, 0).getString("$KEY:$language", "").orEmpty()
        val result = mutableMapOf<String, Int>()
        raw.split("|").forEach { entry ->
            val parts = entry.split(":", limit = 2)
            if (parts.size == 2) {
                val word = parts[0]
                val count = parts[1].toIntOrNull() ?: 0
                if (word.length in 2..40 && count > 0) result[word] = count
            }
        }
        return result
    }

    fun learn(context: Context, word: String, language: String = Prefs.language(context)) {
        val normalized = word.trim().lowercase()
        if (normalized.length !in 2..40 || normalized.any { it.isWhitespace() || it.isDigit() }) return
        val counts = readCounts(context, language)
        counts[normalized] = (counts[normalized] ?: 0) + 1
        val serialized = counts.entries.sortedByDescending { it.value }.take(1500)
            .joinToString("|") { "${it.key}:${it.value}" }
        context.getSharedPreferences(PREFS, 0).edit().putString("$KEY:$language", serialized).apply()
    }

    fun suggest(context: Context, prefix: String, limit: Int, language: String = Prefs.language(context)): List<String> {
        if (!Prefs.predictionsEnabled(context) || prefix.length < 1) return emptyList()
        val counts = readCounts(context, language)
        val seeded = dictionaries[language].orEmpty()
        return (seeded + counts.keys).distinct()
            .filter { it.startsWith(prefix, ignoreCase = true) && !it.equals(prefix, true) }
            .sortedWith(compareByDescending<String> { counts[it] ?: 0 }.thenBy { it.length })
            .take(limit)
    }

    fun topWords(context: Context, limit: Int, language: String = Prefs.language(context)): List<String> {
        if (!Prefs.predictionsEnabled(context)) return emptyList()
        return readCounts(context, language).entries.sortedByDescending { it.value }.take(limit).map { it.key }
    }
}
