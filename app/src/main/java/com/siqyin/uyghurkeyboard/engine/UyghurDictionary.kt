package com.siqyin.uyghurkeyboard.engine

import android.content.Context
import java.io.BufferedReader
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors

/**
 * Uyghur word & phrase dictionary:
 *  - Bundled 231k+ UEY frequency dictionary (`assets/dict/ug.txt`, merging
 *    Uyghur-Corpus + Anar Dictionary single words, tokens, lemmas, and variants).
 *  - Bundled 77k bigram/trigram continuation rules (`assets/dict/ug_phrases.txt`)
 *    extracted from Anar Dictionary's 340k+ multi-word phrases, idioms, and examples.
 *  - 2-character prefix & normalized prefix indexes pre-sorted by frequency descending
 *    for sub-millisecond candidate lookup on the main thread.
 *  - Learned personal words persisted in SharedPreferences.
 *
 * Loads asynchronously on a background thread with an atomic immutable snapshot swap
 * so the keyboard opens instantaneously with zero main-thread jank.
 */
class UyghurDictionary(context: Context) {

    private class BucketQuery(
        val list: List<String>,
        val target: String,
        val nkTarget: String?,
        val noMH: String?,
        val nkNoMH: String?,
        val cap: Int,
    )

    private class Snapshot(
        val words: HashMap<String, Int>,
        val byInitial: HashMap<Char, List<String>>,
        val byPrefix2: HashMap<String, List<String>>,
        val byNormPrefix2: HashMap<String, List<String>>,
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
        byPrefix2 = HashMap(),
        byNormPrefix2 = HashMap(),
        frequent = emptyList(),
        bigrams = HashMap(),
        trigrams = HashMap(),
    )

    private val userWords = ConcurrentHashMap<String, Int>()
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
        val loadedByPrefix2 = HashMap<String, MutableList<String>>(4096)
        val loadedByNormPrefix2 = HashMap<String, MutableList<String>>(4096)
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
                        if (loadedWords.containsKey(word)) {
                            if (freq > (loadedWords[word] ?: 0)) loadedWords[word] = freq
                            continue
                        }
                        loadedWords[word] = freq
                        loadedByInitial.getOrPut(word[0]) { ArrayList() }.add(word)
                        if (word.length >= 2) {
                            loadedByPrefix2.getOrPut(word.substring(0, 2)) { ArrayList() }.add(word)
                            val norm = normalizeVowels(stripMedialHamza(word))
                            if (norm.length >= 2) {
                                loadedByNormPrefix2.getOrPut(norm.substring(0, 2)) { ArrayList() }.add(word)
                            }
                        }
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

        val freqComparator = Comparator<String> { a, b ->
            (loadedWords[b] ?: 1).compareTo(loadedWords[a] ?: 1)
        }
        val top = loadedWords.entries.sortedByDescending { it.value }.take(8000).map { it.key }
        val immutableByInitial = HashMap<Char, List<String>>(loadedByInitial.size)
        for ((k, v) in loadedByInitial) {
            v.sortWith(freqComparator)
            immutableByInitial[k] = v
        }
        val immutableByPrefix2 = HashMap<String, List<String>>(loadedByPrefix2.size)
        for ((k, v) in loadedByPrefix2) {
            v.sortWith(freqComparator)
            immutableByPrefix2[k] = v
        }
        val immutableByNormPrefix2 = HashMap<String, List<String>>(loadedByNormPrefix2.size)
        for ((k, v) in loadedByNormPrefix2) {
            v.sortWith(freqComparator)
            immutableByNormPrefix2[k] = v
        }

        snapshot = Snapshot(
            words = loadedWords,
            byInitial = immutableByInitial,
            byPrefix2 = immutableByPrefix2,
            byNormPrefix2 = immutableByNormPrefix2,
            frequent = top,
            bigrams = loadedBigrams,
            trigrams = loadedTrigrams,
        )
    }

    private fun loadUser() {
        for ((key, value) in prefs.all) {
            if (key is String && value is Int) userWords[key] = value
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

        val expandedPrefix = if (prefix[0] in UEY_VOWELS) "ئ$prefix" else null
        val nk = if (fuzzy) normalizeVowels(prefix) else null
        val nkExpanded = if (fuzzy && expandedPrefix != null) normalizeVowels(expandedPrefix) else null
        val noMedialHamzaPrefix = if (prefix.length >= 2) stripMedialHamza(prefix) else null
        val noMedialHamzaExpanded = if (expandedPrefix != null && expandedPrefix.length >= 2) stripMedialHamza(expandedPrefix) else null
        val nkNoMedialHamza = if (fuzzy && noMedialHamzaPrefix != null) normalizeVowels(noMedialHamzaPrefix) else null
        val nkNoMedialHamzaExpanded = if (fuzzy && noMedialHamzaExpanded != null) normalizeVowels(noMedialHamzaExpanded) else null
        val scored = HashMap<String, Int>(96)

        fun evalAndRecord(
            word: String,
            target: String,
            nkTarget: String?,
            noMH: String?,
            nkNoMH: String?,
        ): Boolean {
            val user = userWords[word] ?: 0
            val freq = snap.words[word] ?: 1
            val ctxBonus = if (contextBoost.isNotEmpty() && word in contextBoost) CONTEXT_BONUS else 0
            val direct: Boolean
            val score = when {
                word == target -> {
                    direct = true
                    10_000 + ctxBonus + user * 100 + freq
                }
                word.startsWith(target) -> {
                    direct = true
                    ctxBonus + user * 60 + freq - word.length
                }
                nkTarget != null && normalizeVowels(word) == nkTarget -> {
                    direct = false
                    6_000 + ctxBonus + user * 80 + freq
                }
                nkTarget != null && normalizeVowels(word).startsWith(nkTarget) -> {
                    direct = false
                    ctxBonus + user * 45 + freq - word.length - 60
                }
                noMH != null && stripMedialHamza(word).startsWith(noMH) -> {
                    direct = false
                    ctxBonus + user * 35 + freq - word.length - 220
                }
                nkNoMH != null && normalizeVowels(stripMedialHamza(word)).startsWith(nkNoMH) -> {
                    direct = false
                    ctxBonus + user * 30 + freq - word.length - 320
                }
                else -> return false
            }
            val prev = scored[word]
            if (prev == null || score > prev) scored[word] = score
            return direct
        }

        // 1. Direct O(1) exact checks so exact words are never missed regardless of bucket cap.
        if (snap.words.containsKey(prefix)) {
            evalAndRecord(prefix, prefix, nk, noMedialHamzaPrefix, nkNoMedialHamza)
        }
        if (expandedPrefix != null && snap.words.containsKey(expandedPrefix)) {
            evalAndRecord(expandedPrefix, expandedPrefix, nkExpanded, noMedialHamzaExpanded, nkNoMedialHamzaExpanded)
        }

        // 2. Direct O(|contextBoost|) check so phrase-boosted words always rank properly.
        if (contextBoost.isNotEmpty()) {
            for (word in contextBoost) {
                if (expandedPrefix != null && word.startsWith('ئ')) {
                    evalAndRecord(word, expandedPrefix, nkExpanded, noMedialHamzaExpanded, nkNoMedialHamzaExpanded)
                } else {
                    evalAndRecord(word, prefix, nk, noMedialHamzaPrefix, nkNoMedialHamza)
                }
            }
        }

        // 3. Bucket lookup: 1-char uses top frequency entries in byInitial; 2+ char uses byPrefix2 / byNormPrefix2.
        val queries = ArrayList<BucketQuery>(4)
        fun addQuery(list: List<String>?, isExpanded: Boolean, cap: Int) {
            if (list == null || list.isEmpty()) return
            if (queries.any { it.list === list }) return
            if (isExpanded && expandedPrefix != null) {
                queries.add(BucketQuery(list, expandedPrefix, nkExpanded, noMedialHamzaExpanded, nkNoMedialHamzaExpanded, cap))
            } else {
                queries.add(BucketQuery(list, prefix, nk, noMedialHamzaPrefix, nkNoMedialHamza, cap))
            }
        }

        if (prefix.length == 1) {
            addQuery(snap.byInitial[prefix[0]], isExpanded = false, cap = MAX_SCAN_SINGLE)
            if (expandedPrefix != null) {
                addQuery(snap.byInitial['ئ'], isExpanded = true, cap = MAX_SCAN_SINGLE)
            }
        } else if (!fuzzy) {
            addQuery(snap.byPrefix2[prefix.substring(0, 2)], isExpanded = false, cap = MAX_SCAN_PREFIX2)
            if (expandedPrefix != null) {
                addQuery(snap.byPrefix2[expandedPrefix.substring(0, 2)], isExpanded = true, cap = MAX_SCAN_PREFIX2)
            }
            if (prefix[1] in UEY_VOWELS && prefix[0] != 'ئ') {
                addQuery(snap.byPrefix2["${prefix[0]}ئ"], isExpanded = false, cap = MAX_SCAN_PREFIX2)
            }
            if (noMedialHamzaPrefix != null && noMedialHamzaPrefix.length >= 2) {
                val mh2 = noMedialHamzaPrefix.substring(0, 2)
                if (mh2 != prefix.substring(0, 2)) {
                    addQuery(snap.byPrefix2[mh2], isExpanded = false, cap = MAX_SCAN_PREFIX2)
                }
            }
        } else {
            val normP2 = normalizeVowels(stripMedialHamza(prefix)).take(2)
            if (normP2.length == 2) {
                addQuery(snap.byNormPrefix2[normP2], isExpanded = false, cap = MAX_SCAN_PREFIX2)
            }
            if (expandedPrefix != null) {
                val expNorm2 = normalizeVowels(stripMedialHamza(expandedPrefix)).take(2)
                if (expNorm2.length == 2) {
                    addQuery(snap.byNormPrefix2[expNorm2], isExpanded = true, cap = MAX_SCAN_PREFIX2)
                }
            }
        }

        for (q in queries) {
            var directMatches = 0
            val max = minOf(q.list.size, q.cap)
            for (i in 0 until max) {
                val word = q.list[i]
                if (evalAndRecord(word, q.target, q.nkTarget, q.noMH, q.nkNoMH)) {
                    directMatches++
                    if (directMatches >= EARLY_STOP_DIRECT) break
                }
            }
        }

        // 4. Scan personal learned words directly (zero HashMap copy).
        for ((word, count) in userWords) {
            if ((word.startsWith(prefix) || (expandedPrefix != null && word.startsWith(expandedPrefix))) &&
                !scored.containsKey(word)
            ) {
                val ctxBonus = if (contextBoost.isNotEmpty() && word in contextBoost) CONTEXT_BONUS else 0
                val exact = word == prefix || word == expandedPrefix
                scored[word] = (if (exact) 10_000 else 0) + ctxBonus + count * 120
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
        var inspected = 0
        for (candidate in bucket) {
            inspected++
            if (inspected > MAX_SCAN_CORRECTIONS) break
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

    /** Bundled + learned frequency for exact [word] (0 if unknown). Safe from any thread. */
    fun wordFrequency(word: String): Int {
        if (word.isEmpty()) return 0
        return (snapshot.words[word] ?: 0) + (userWords[word] ?: 0)
    }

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
        userWords.clear()
        prefs.edit().clear().apply()
    }

    companion object {
        private const val CONTEXT_BONUS = 1500
        private const val MAX_SCAN_SINGLE = 600
        private const val MAX_SCAN_PREFIX2 = 1500
        private const val MAX_SCAN_CORRECTIONS = 2500
        private const val EARLY_STOP_DIRECT = 64
        private val UEY_VOWELS = setOf('ا', 'ە', 'ى', 'و', 'ۇ', 'ۆ', 'ۈ', 'ې')
    }
}
