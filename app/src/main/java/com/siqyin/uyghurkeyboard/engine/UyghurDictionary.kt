package com.siqyin.uyghurkeyboard.engine

import android.content.Context
import java.io.BufferedReader

/**
 * Uyghur word dictionary: bundled frequency list + learned user words.
 * One UEY word list is shared by both the traditional and the Latin keyboard;
 * Latin input is converted to UEY before lookup.
 *
 * Fuzzy vowel matching lets a Latin typist who types the plain vowels e / o / u
 * still find words written with the rounded front vowels ë / ö / ü (ە/ې, و/ۆ, ۇ/ۈ):
 * both sides are folded to a base-vowel form so a prefix like "konul" can surface
 * "كۆڭۈل"-style spellings while exact matches still rank first.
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
            // A missing asset simply means no suggestions.
        }
    }

    private fun loadUser() {
        for ((key, value) in prefs.all) {
            if (key is String && value is Int) userWords[key] = value
        }
    }

    /**
     * Fold the front rounded vowels onto their plain counterparts so e↔ë, o↔ö, u↔ü
     * compare equal. The hamza carrier ئ and the first letter are never altered, so
     * [normalize] preserves the initial letter and the initial-bucket index stays valid.
     */
    private fun normalize(s: String): String {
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

    fun candidates(prefix: String, fuzzy: Boolean = false, limit: Int = 6): List<String> {
        if (prefix.isEmpty()) return emptyList()
        val bucket = byInitial[prefix[0]] ?: emptyList()
        val nk = if (fuzzy) normalize(prefix) else null
        val scored = HashMap<String, Int>(64)
        for (word in bucket) {
            if (word == prefix) continue
            val score = if (word.startsWith(prefix)) {
                val user = userWords[word] ?: 0
                val freq = words[word] ?: 1
                user * 50 + freq - word.length
            } else if (nk != null && normalize(word).startsWith(nk)) {
                val user = userWords[word] ?: 0
                val freq = words[word] ?: 1
                user * 40 + freq - word.length - 60
            } else {
                continue
            }
            scored[word] = score
        }
        for ((word, count) in userWords) {
            if (word != prefix && word.startsWith(prefix) && !scored.containsKey(word)) {
                scored[word] = count * 100
            }
        }
        return scored.entries.sortedByDescending { it.value }.map { it.key }.take(limit)
    }

    /** Edit-distance correction, only used when no prefix candidates exist. */
    fun corrections(word: String, limit: Int = 3): List<String> {
        if (word.length < 3) return emptyList()
        val maxDistance = if (word.length >= 6) 2 else 1
        val scored = ArrayList<Pair<String, Int>>()
        for ((candidate, freq) in words) {
            if (kotlin.math.abs(candidate.length - word.length) > maxDistance) continue
            if (candidate[0] != word[0]) continue
            val distance = editDistance(word, candidate, maxDistance)
            if (distance in 1..maxDistance) {
                scored.add(candidate to (freq - distance * 20))
            }
            if (scored.size > 400) break
        }
        return scored.sortedByDescending { it.second }.map { it.first }.take(limit)
    }

    /** Optimal-string-alignment distance with adjacent transposition (Damerau, unit costs). */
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

    /** Most frequent words, used as the pool for next-word prediction. */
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
}