package com.example.data.local

import com.example.teach.normalizeArabicForMatch

/**
 * Slice 4: explicit memory commands, parsed deterministically before the
 * planner so «تذكّر أن…» actually reaches rememberFact (previously no
 * caller), «انسَ…» forgets, and recall questions are answered from stored
 * facts. Also relevance scoring so planner context is the facts related to
 * the command, not merely the first twelve stored.
 */
sealed interface MemoryIntent {
    data class Remember(val fact: String) : MemoryIntent
    data class Forget(val query: String) : MemoryIntent
    data class Recall(val query: String) : MemoryIntent
}

object MemoryIntents {
    private val rememberPrefixes = listOf(
        "تذكر ان", "تذكر أنّ", "تذكّر أن", "احفظ ان", "احفظ أن", "سجل ان", "دوّن أن", "دون ان"
    )
    private val forgetPrefixes = listOf(
        "انس ان", "انسَ أن", "انسى ان", "احذف من ذاكرتك", "امسح من ذاكرتك", "انس"
    )
    private val recallPrefixes = listOf(
        "ماذا تتذكر عن", "شو بتتذكر عن", "ماذا تعرف عني", "شو بتعرف عني", "ماذا في ذاكرتك"
    )

    fun parse(command: String): MemoryIntent? {
        val trimmed = command.trim().trimEnd('.', '؟', '!', '。')
        val normalized = normalizeArabicForMatch(trimmed)
        for (p in rememberPrefixes) {
            val np = normalizeArabicForMatch(p)
            if (normalized.startsWith(np)) {
                // Fact text from the original after the prefix word count.
                val words = trimmed.split(Regex("\\s+"))
                val fact = words.drop(np.split(" ").size).joinToString(" ").trim()
                if (fact.isNotBlank()) return MemoryIntent.Remember(fact)
            }
        }
        for (p in forgetPrefixes) {
            val np = normalizeArabicForMatch(p)
            if (normalized == np || normalized.startsWith("$np ")) {
                val words = trimmed.split(Regex("\\s+"))
                val query = words.drop(np.split(" ").size).joinToString(" ").trim()
                if (query.isNotBlank()) return MemoryIntent.Forget(query)
            }
        }
        for (p in recallPrefixes) {
            val np = normalizeArabicForMatch(p)
            if (normalized.startsWith(np)) {
                val words = trimmed.split(Regex("\\s+"))
                val query = words.drop(np.split(" ").size).joinToString(" ").trim()
                return MemoryIntent.Recall(query)
            }
        }
        return null
    }

    private val stopWords = setOf(
        "في", "من", "الى", "إلى", "على", "ان", "أن", "ما", "ماذا", "هو", "هي",
        "لي", "لك", "عندي", "افتح", "شغل", "اعمل", "سوي", "بدي", "اريد"
    )

    fun tokens(text: String): Set<String> =
        normalizeArabicForMatch(text)
            .split(Regex("[^\\p{L}\\p{N}]+"))
            .filter { it.length >= 3 && it !in stopWords }
            .toSet()

    /** Overlap score between a query and a stored fact (0 = unrelated). */
    fun relevance(query: String, fact: String): Int {
        val q = tokens(query)
        if (q.isEmpty()) return 0
        val f = tokens(fact)
        return q.count { qt -> f.any { it == qt || it.startsWith(qt) || qt.startsWith(it) } }
    }

    /** Facts ranked by relevance to [query], then recency; capped by chars. */
    fun relevantFacts(
        query: String,
        facts: List<UserMemoryEntity>,
        maxChars: Int
    ): List<UserMemoryEntity> {
        val ranked = facts.sortedWith(
            compareByDescending<UserMemoryEntity> { relevance(query, it.fact) }
                .thenByDescending { it.confidence }
                .thenByDescending { it.id }
        )
        val out = mutableListOf<UserMemoryEntity>()
        var used = 0
        for (fact in ranked) {
            if (out.size >= 12) break
            val len = fact.fact.length + 3
            if (used + len > maxChars && out.isNotEmpty()) break
            out += fact
            used += len
        }
        return out
    }
}
