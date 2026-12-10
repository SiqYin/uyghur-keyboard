package com.siqyin.uyghurkeyboard.engine

import android.content.Context
import java.io.BufferedReader

/**
 * Uyghur word dictionary: bundled frequency list + learned user words.
 * One UEY word list is shared by both the traditional and the Latin keyboard;
 * Latin input is converted to UEY before lookup.
 */
class UyghurDictionary(context: Context) {

    private val words = HashMap<String, Int>(70000)
    private val byInitial = HashMap<Char, MutableList<String>>()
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
                        val freq = line.substring(tab + 1).toIntOrNull() ?: 1
                        words[word] = freq
                        byInitial.getOrPut(word[0]) { ArrayList() }.add(word)
                    }
                }
            }
        } catch (_: Exception) {
            // A missing asset simply means no suggestions.
        }
    }

    private fun loadUser() {
        for ((key, value) in prefs.all) {
            if (key is String && value is Int) userWords[key] = value
        }
    }

    fun candidates(prefix: String, limit: Int = 6): List<String> {
        if (prefix.isEmpty()) return emptyList()
        val result = ArrayList<Pair<String, Int>>(64)
        val bucket = byInitial[prefix[0]] ?: emptyList<String>()
        for (word in bucket) {
            if (!word.startsWith(prefix)) continue
            if (word == prefix) continue
            val user = userWords[word] ?: 0
            val freq = words[word] ?: 1
            result.add(word to (user * 50 + freq - word.length))
        }
        for ((word, count) in userWords) {
            if (word.startsWith(prefix) && word != prefix) {
                result.add(word to count * 100)
            }
        }
        return result.sortedByDescending { it.second }.map { it.first }.distinct().take(limit)
    }

    /** Edit-distance correction, only when no exact prefix candidates exist. */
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
        }
        return scored.sortedByDescending { it.second }.map { it.first }.take(limit)
    }

    private fun editDistance(a: String, b: String, limit: Int): Int {
        if (a == b) return 0
        val previous = IntArray(b.length + 1) { it }
        val current = IntArray(b.length + 1)
        for (i in 1..a.length) {
            current[0] = i
            var rowMin = current[0]
            for (j in 1..b.length) {
                val cost = if (a[i - 1] == b[j - 1]) 0 else 1
                current[j] = minOf(previous[j] + 1, current[j - 1] + 1, previous[j - 1] + cost)
                if (current[j] < rowMin) rowMin = current[j]
            }
            if (rowMin > limit) return limit + 1
            System.arraycopy(current, 0, previous, 0, current.size)
        }
        return previous[b.length]
    }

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