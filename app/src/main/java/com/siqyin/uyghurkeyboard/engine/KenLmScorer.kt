package com.siqyin.uyghurkeyboard.engine

import android.content.Context
import java.io.File
import java.util.LinkedHashMap
import java.util.concurrent.ConcurrentHashMap

/**
 * JNI bridge to the bundled KenLM language model
 * (Rekipjan/Uyghur-Char-KenLM-Input-Method, MIT).
 *
 * The quantized trie model `char_trie_q8.bin` (~231 MB) is shipped under
 * `assets/model/char_trie_q8.bin` (stored uncompressed), copied once into
 * `filesDir/kenlm/` on first launch and memory-mapped by the native library.
 *
 * If the native library or the model asset is unavailable (e.g. a build without
 * the model), [isReady] stays false and callers fall back to frequency ranking.
 */
object KenLmScorer {

    private const val MAX_SCORE_CACHE = 4096
    private const val MAX_PREDICT_CACHE = 64

    @Volatile
    private var ready = false
    private var attempted = false

    private val scoreCache = ConcurrentHashMap<String, Float>()
    private val predictCache = object : LinkedHashMap<String, List<String>>(MAX_PREDICT_CACHE, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, List<String>>?): Boolean =
            size > MAX_PREDICT_CACHE
    }

    private external fun nativeInit(path: String): Boolean
    private external fun nativeScore(word: String): Float
    private external fun nativePredict(context: String, candidates: String): FloatArray
    private external fun nativeRelease()

    fun loadAsync(context: Context) {
        if (attempted) return
        attempted = true
        val appContext = context.applicationContext
        Thread {
            try {
                System.loadLibrary("uykenlmjni")
                val dir = File(appContext.filesDir, "kenlm")
                if (!dir.exists()) dir.mkdirs()
                val dst = File(dir, "char_trie_q8.bin")
                if (!dst.exists() || dst.length() < 1_000_000L) {
                    appContext.assets.open("model/char_trie_q8.bin").use { input ->
                        dst.outputStream().use { out -> input.copyTo(out, 1 shl 20) }
                    }
                }
                ready = nativeInit(dst.absolutePath)
            } catch (t: Throwable) {
                ready = false
            }
        }.apply { isDaemon = true }.start()
    }

    fun isReady(): Boolean = ready

    /** KenLM log10 probability of a (Uyghur Arabic script) word; higher is better. */
    fun score(word: String): Float {
        if (!ready) return -99.0f
        scoreCache[word]?.let { return it }
        val prob = try {
            nativeScore(word)
        } catch (_: Throwable) {
            return -99.0f
        }
        if (scoreCache.size < MAX_SCORE_CACHE) {
            scoreCache[word] = prob
        }
        return prob
    }

    /** Returns cached next-word predictions for [context] without touching JNI or mmap. */
    fun getCachedPrediction(context: List<String>): List<String>? {
        if (context.isEmpty()) return null
        val key = context.joinToString(" ")
        return synchronized(predictCache) { predictCache[key] }
    }

    /**
     * Score [candidates] for [context] with LRU caching so repeated contexts return in O(1).
     * Intended to be called on a background thread.
     */
    fun predictCached(
        context: List<String>,
        candidates: List<String>,
        topK: Int = 10,
    ): List<String> {
        if (!ready || context.isEmpty() || candidates.isEmpty() || topK <= 0) return emptyList()
        val ctx = context.joinToString(" ")
        synchronized(predictCache) {
            predictCache[ctx]?.let { return it }
        }
        val cands = candidates.joinToString("\n")
        val scores = try {
            nativePredict(ctx, cands)
        } catch (_: Throwable) {
            return emptyList()
        }
        if (scores.isEmpty()) return emptyList()
        val top = candidates.mapIndexed { i, c -> c to (scores.getOrElse(i) { -99.0f }) }
            .sortedByDescending { it.second }
            .take(topK)
            .map { it.first }
        synchronized(predictCache) {
            predictCache[ctx] = top
        }
        return top
    }

    /**
     * Score each candidate word given the preceding context words, returning them sorted
     * best-first. Used for next-word (continuation) prediction. Empty when the model is
     * not ready.
     */
    fun predict(context: List<String>, candidates: List<String>): List<Pair<String, Float>> {
        if (!ready || candidates.isEmpty()) return emptyList()
        val ctx = context.joinToString(" ")
        val cands = candidates.joinToString("\n")
        val scores = try {
            nativePredict(ctx, cands)
        } catch (_: Throwable) {
            return emptyList()
        }
        return candidates.mapIndexed { i, c -> c to (scores.getOrElse(i) { -99.0f }) }
            .sortedByDescending { it.second }
    }

    @Suppress("unused")
    fun release() {
        if (ready) {
            try {
                nativeRelease()
            } catch (_: Throwable) {
                // ignore
            }
        }
        ready = false
        scoreCache.clear()
        synchronized(predictCache) { predictCache.clear() }
    }
}