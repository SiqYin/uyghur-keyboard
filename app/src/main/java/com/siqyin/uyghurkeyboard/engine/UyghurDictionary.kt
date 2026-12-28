package com.siqyin.uyghurkeyboard.engine

import android.content.Context
import java.io.BufferedReader
import java.util.concurrent.Executors

/**
 * Uyghur word & phrase dictionary:
 *  - Bundled 231k+ UEY frequency dictionary (`assets/dict/ug.txt`, merging
 *    Uyghur-Corpus + Anar Dictionary single words, tokens, lemmas, and variants).
 *  - Bundled 77k bigram/trigram continuation rules (`assets/dict/ug_phrases.txt`)
 *    extracted from Anar Dictionary's 340k+ multi-word phrases, idioms, and examples.
 *  - Learned personal words persisted in SharedPreferences.
 *
 * Loads asynchronously on a background thread with an atomic immutable snapshot swap
 * so the keyboard opens instantaneously with zero main-thread jank.
 */
class UyghurDictionary(context: Context) {

    private class Snapshot(
        val words: HashMap<String, Int>,
        val byInitial: HashMap<Char, List<String>>,
        val frequent: List<String>,
        val bigrams: HashMap<String, List<String>>,
        val trigrams: HashMap<String, List<String>>,
    ) {
        val wordCount: Int get() = words.size
        val phraseRuleCount: Int get() = bigrams.size + trigrams.size
    }

    @Volatile
    private var snapshot: Snapshot = Snapshot(
        words = HashMap(),
        byInitial = HashMap(),
        frequent = emptyList(),
        bigrams = HashMap(),
        trigrams = HashMap(),
    )

    private val userWords = HashMap<String, Int>()
    private val prefs = context.getSharedPreferences("user_dict", Context.MODE_PRIVATE)
    private val loader = Executors.newSingleThreadExecutor()

    init {
        loadUser()
        val appContext = context.applicationContext
        loader.execute { loadBundled(appContext) }
    }

    fun bundledWordCount(): Int = snapshot.wordCount

    fun phraseRuleCount(): Int = snapshot.phraseRuleCount

    private fun loadBundled(context: Context) {
        val loadedWords = HashMap<String, Int>(250_000)
        val loadedByInitial = HashMap<Char, MutableList<String>>(64)
        val loadedBigrams = HashMap<String, List<String>>(44_000)
        val loadedTrigrams = HashMap<String, List<String>>(36_000)

        try {
            context.assets.open("dict/ug.txt").use { input ->
                BufferedReader(input.bufferedReader()).useLines { lines ->
                    for (line in lines) {
                        val tab = line.indexOf('\t')
                        if (tab <= 0) continue
                        val word = line.substring(0, tab)
                        if (word.isEmpty()) continue
                        val freq = line.substring(tab + 1).toIntOrNull() ?: 1
                        loadedWords[word] = freq
                        loadedByInitial.getOrPut(word[0]) { ArrayList() }.add(word)
                    }
                }
            }
        } catch (_: Exception) {
            // Missing word asset simply leaves base dictionary empty.
        }

        try {
            context.assets.open("dict/ug_phrases.txt").use { input ->
                BufferedReader(input.bufferedReader()).useLines { lines ->
                    for (line in lines) {
                        if (line.length < 4 || line[1] != '\t') continue
                        val secondTab = line.indexOf('\t', 2)
                        if (secondTab <= 2) continue
                        val kind = line[0]
                        val key = line.substring(2, secondTab)
                        val values = line.substring(secondTab + 1).split(',').filter { it.isNotEmpty() }
                        if (values.isEmpty()) continue
                        when (kind) {
                            'B' -> loadedBigrams[key] = values
                            'T' -> loadedTrigrams[key] = values
                        }
                    }
                }
            }
        } catch (_: Exception) {
            // Missing phrase asset gracefully falls back to KenLM / unigram ranking.
        }

        val top = loadedWords.entries.sortedByDescending { it.value }.take(8000).map { it.key }
        val immutableByInitial = HashMap<Char, List<String>>(loadedByInitial.size)
        for ((k, v) in loadedByInitial) {
            immutableByInitial[k] = v
        }

        snapshot = Snapshot(
            words = loadedWords,
            byInitial = immutableByInitial,
            frequent = top,
            bigrams = loadedBigrams,
            trigrams = loadedTrigrams,
        )
    }

    private fun loadUser() {
        synchronized(userWords) {
            for ((key, value) in prefs.all) {
                if (key is String && value is Int) userWords[key] = value
            }
        }
    }

    /**
     * Returns context-aware next-word predictions from Anar Dictionary's
     * trigram (idioms/sentences) and bigram (collocations) continuation tables.
     */
    fun phrasePredictions(contextWords: List<String>, limit: Int = 8): List<String> {
        if (contextWords.isEmpty()) return emptyList()
        val snap = snapshot
        val out = LinkedHashSet<String>(limit)

        if (contextWords.size >= 2) {
            val triKey = "${contextWords[contextWords.lastIndex - 1]} ${contextWords.last()}"
            snap.trigrams[triKey]?.forEach { w ->
                out.add(w)
                if (out.size >= limit) return out.toList()
            }
        }

        val biKey = contextWords.last()
        snap.bigrams[biKey]?.forEach { w ->
            out.add(w)
            if (out.size >= limit) return out.toList()
        }

        return out.toList()
    }

    /** High-priority continuation set used to boost matching prefix candidates while typing. */
    fun contextBoostSet(contextWords: List<String>): Set<String> {
        if (contextWords.isEmpty()) return emptySet()
        return phrasePredictions(contextWords, limit = 12).toHashSet()
    }

    private fun normalizeVowels(s: String): String {
        if (s.indexOfFirst { it == 'ۆ' || it == 'ۈ' || it == 'ې' } < 0) return s
        val sb = StringBuilder(s.length)
        for (ch in s) {
            sb.append(
                when (ch) {
                    'ۆ' -> 'و'
                    'ۈ' -> 'ۇ'
                    'ې' -> 'ە'
                    else -> ch
                },
            )
        }
        return sb.toString()
    }

    /** Strip medial hamza (preserving index 0) for hamza-tolerant prefix matching. */
    private fun stripMedialHamza(s: String): String {
        if (s.length <= 1 || s.indexOf('ئ', 1) < 0) return s
        val sb = StringBuilder(s.length)
        sb.append(s[0])
        for (i in 1 until s.length) {
            val ch = s[i]
            if (ch != 'ئ') sb.append(ch)
        }
        return sb.toString()
    }

    fun candidates(
        prefix: String,
        fuzzy: Boolean = false,
        limit: Int = 16,
        contextBoost: Set<String> = emptySet(),
    ): List<String> {
        if (prefix.isEmpty()) return emptyList()
        val snap = snapshot
        val userCopy = synchronized(userWords) { HashMap(userWords) }

        val buckets = ArrayList<List<String>>(2)
        snap.byInitial[prefix[0]]?.let { buckets.add(it) }

        val expandedPrefix = if (prefix[0] in UEY_VOWELS) "ئ$prefix" else null
        if (expandedPrefix != null) {
            snap.byInitial['ئ']?.let { buckets.add(it) }
        }

        val nk = if (fuzzy) normalizeVowels(prefix) else null
        val noMedialHamzaPrefix = if (prefix.length >= 2) stripMedialHamza(prefix) else null
        val nkNoMedialHamza = if (fuzzy && noMedialHamzaPrefix != null) normalizeVowels(noMedialHamzaPrefix) else null
        val scored = HashMap<String, Int>(96)

        for (bucket in buckets) {
            val target = if (bucket === snap.byInitial['ئ'] && expandedPrefix != null) expandedPrefix else prefix
            for (word in bucket) {
                val user = userCopy[word] ?: 0
                val freq = snap.words[word] ?: 1
                val ctxBonus = if (contextBoost.isNotEmpty() && word in contextBoost) CONTEXT_BONUS else 0
                val score = when {
                    word == target -> 10_000 + ctxBonus + user * 100 + freq
                    word.startsWith(target) -> ctxBonus + user * 60 + freq - word.length
                    nk != null && normalizeVowels(word) == nk -> 6_000 + ctxBonus + user * 80 + freq
                    nk != null && normalizeVowels(word).startsWith(nk) -> ctxBonus + user * 45 + freq - word.length - 60
                    noMedialHamzaPrefix != null && stripMedialHamza(word).startsWith(noMedialHamzaPrefix) ->
                        ctxBonus + user * 35 + freq - word.length - 220
                    nkNoMedialHamza != null && normalizeVowels(stripMedialHamza(word)).startsWith(nkNoMedialHamza) ->
                        ctxBonus + user * 30 + freq - word.length - 320
                    else -> continue
                }
                val prev = scored[word]
                if (prev == null || score > prev) scored[word] = score
            }
        }

        for ((word, count) in userCopy) {
            if (word.startsWith(prefix) && !scored.containsKey(word)) {
                val ctxBonus = if (contextBoost.isNotEmpty() && word in contextBoost) CONTEXT_BONUS else 0
                scored[word] = (if (word == prefix) 10_000 else 0) + ctxBonus + count * 120
            }
        }

        return scored.entries.sortedByDescending { it.value }.map { it.key }.take(limit)
    }

    /** Edit-distance correction, only used when no prefix candidates exist. */
    fun corrections(word: String, limit: Int = 4): List<String> {
        if (word.length < 3) return emptyList()
        val snap = snapshot
        val maxDistance = if (word.length >= 6) 2 else 1
        val scored = ArrayList<Pair<String, Int>>()
        val bucket = snap.byInitial[word[0]] ?: return emptyList()
        for (candidate in bucket) {
            val freq = snap.words[candidate] ?: 1
            if (kotlin.math.abs(candidate.length - word.length) > maxDistance) continue
            val distance = editDistance(word, candidate, maxDistance)
            if (distance in 1..maxDistance) {
                scored.add(candidate to (freq - distance * 20))
            }
            if (scored.size > 300) break
        }
        return scored.sortedByDescending { it.second }.map { it.first }.take(limit)
    }

    private fun editDistance(a: String, b: String, limit: Int): Int {
        if (a == b) return 0
        val width = b.length + 1
        var prev2 = IntArray(width)
        var prev = IntArray(width) { it }
        var cur = IntArray(width)
        for (i in 1..a.length) {
            cur[0] = i
            var rowMin = cur[0]
            for (j in 1..b.length) {
                val cost = if (a[i - 1] == b[j - 1]) 0 else 1
                var v = minOf(prev[j] + 1, cur[j - 1] + 1, prev[j - 1] + cost)
                if (i > 1 && j > 1 && a[i - 1] == b[j - 2] && a[i - 2] == b[j - 1]) {
                    v = minOf(v, prev2[j - 2] + 1)
                }
                cur[j] = v
                if (v < rowMin) rowMin = v
            }
            if (rowMin > limit) return limit + 1
            val tmp = prev2
            prev2 = prev
            prev = cur
            cur = tmp
        }
        return prev[b.length]
    }

    fun topWords(limit: Int): List<String> = snapshot.frequent.take(limit)

    fun learn(word: String) {
        if (word.length < 2) return
        val next = synchronized(userWords) {
            val v = (userWords[word] ?: 0) + 1
            userWords[word] = v
            v
        }
        prefs.edit().putInt(word, next).apply()
    }

    fun clearUser() {
        synchronized(userWords) {
            userWords.clear()
        }
        prefs.edit().clear().apply()
    }

    companion object {
        private const val CONTEXT_BONUS = 1500
        private val UEY_VOWELS = setOf('ا', 'ە', 'ى', 'و', 'ۇ', 'ۆ', 'ۈ', 'ې')
    }
}
