package com.siqyin.uyghurkeyboard.engine

import android.content.Context
import java.io.BufferedReader

/**
 * Uyghur word dictionary: bundled frequency list + learned user words.
 * One UEY word list is shared by both the traditional and the Latin keyboard;
 * Latin input is converted to UEY before lookup.
 *
 * Improvements in v2.0.0:
 *  - Exact prefix matches are surfaced first (with higher priority than longer extensions);
 *  - Typing UEY bare word-initial vowels (e.g. when Smart Hamza is off) seamlessly searches
 *    the 'ئ'-initial bucket;
 *  - Medial hamza tolerance allows words like سائەت / سەنئەت to be found even if medial ئ
 *    is omitted while exact hamza matches always rank higher.
 */
class UyghurDictionary(context: Context) {

    private val words = HashMap<String, Int>(150000)
    private val byInitial = HashMap<Char, MutableList<String>>()
    private val frequent = ArrayList<String>()
    private val userWords = HashMap<String, Int>()
    private val prefs = context.getSharedPreferences("user_dict", Context.MODE_PRIVATE)

    init {
        loadBundled(context)
        loadUser()
    }

    private fun loadBundled(context: Context) {
        try {
            context.assets.open("dict/ug.txt").use { input ->
                BufferedReader(input.bufferedReader()).useLines { lines ->
                    for (line in lines) {
                        val tab = line.indexOf('\t')
                        if (tab <= 0) continue
                        val word = line.substring(0, tab)
                        if (word.isEmpty()) continue
                        val freq = line.substring(tab + 1).toIntOrNull() ?: 1
                        words[word] = freq
                        byInitial.getOrPut(word[0]) { ArrayList() }.add(word)
                    }
                }
            }
            val top = words.entries.sortedByDescending { it.value }.take(8000)
            frequent.clear()
            for (e in top) frequent.add(e.key)
        } catch (_: Exception) {
            // Missing asset simply means no suggestions.
        }
    }

    private fun loadUser() {
        for ((key, value) in prefs.all) {
            if (key is String && value is Int) userWords[key] = value
        }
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

    fun candidates(prefix: String, fuzzy: Boolean = false, limit: Int = 16): List<String> {
        if (prefix.isEmpty()) return emptyList()
        val buckets = ArrayList<List<String>>(2)
        byInitial[prefix[0]]?.let { buckets.add(it) }

        val expandedPrefix = if (prefix[0] in UEY_VOWELS) "ئ$prefix" else null
        if (expandedPrefix != null) {
            byInitial['ئ']?.let { buckets.add(it) }
        }

        val nk = if (fuzzy) normalizeVowels(prefix) else null
        val noMedialHamzaPrefix = if (prefix.length >= 2) stripMedialHamza(prefix) else null
        val nkNoMedialHamza = if (fuzzy && noMedialHamzaPrefix != null) normalizeVowels(noMedialHamzaPrefix) else null
        val scored = HashMap<String, Int>(96)

        for (bucket in buckets) {
            val target = if (bucket === byInitial['ئ'] && expandedPrefix != null) expandedPrefix else prefix
            for (word in bucket) {
                val user = userWords[word] ?: 0
                val freq = words[word] ?: 1
                val score = when {
                    word == target -> 10_000 + user * 100 + freq
                    word.startsWith(target) -> user * 60 + freq - word.length
                    nk != null && normalizeVowels(word) == nk -> 6_000 + user * 80 + freq
                    nk != null && normalizeVowels(word).startsWith(nk) -> user * 45 + freq - word.length - 60
                    noMedialHamzaPrefix != null && stripMedialHamza(word).startsWith(noMedialHamzaPrefix) ->
                        user * 35 + freq - word.length - 220
                    nkNoMedialHamza != null && normalizeVowels(stripMedialHamza(word)).startsWith(nkNoMedialHamza) ->
                        user * 30 + freq - word.length - 320
                    else -> continue
                }
                val prev = scored[word]
                if (prev == null || score > prev) scored[word] = score
            }
        }

        for ((word, count) in userWords) {
            if (word.startsWith(prefix) && !scored.containsKey(word)) {
                scored[word] = (if (word == prefix) 10_000 else 0) + count * 120
            }
        }

        return scored.entries.sortedByDescending { it.value }.map { it.key }.take(limit)
    }

    /** Edit-distance correction, only used when no prefix candidates exist. */
    fun corrections(word: String, limit: Int = 4): List<String> {
        if (word.length < 3) return emptyList()
        val maxDistance = if (word.length >= 6) 2 else 1
        val scored = ArrayList<Pair<String, Int>>()
        val bucket = byInitial[word[0]] ?: return emptyList()
        for (candidate in bucket) {
            val freq = words[candidate] ?: 1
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

    fun topWords(limit: Int): List<String> = frequent.take(limit)

    fun learn(word: String) {
        if (word.length < 2) return
        val next = (userWords[word] ?: 0) + 1
        userWords[word] = next
        prefs.edit().putInt(word, next).apply()
    }

    fun clearUser() {
        userWords.clear()
        prefs.edit().clear().apply()
    }

    companion object {
        private val UEY_VOWELS = setOf('ا', 'ە', 'ى', 'و', 'ۇ', 'ۆ', 'ۈ', 'ې')
    }
}
