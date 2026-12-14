package com.siqyin.uyghurkeyboard.engine

import android.content.Context
import java.io.File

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

    @Volatile
    private var ready = false
    private var attempted = false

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
    fun score(word: String): Float = if (ready) nativeScore(word) else -99.0f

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
    }
}