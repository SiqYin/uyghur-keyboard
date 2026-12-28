package com.siqyin.uyghurkeyboard.engine

import android.content.Context
import java.io.File
import java.util.LinkedHashMap
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicBoolean

/**
 * JNI bridge to the optional KenLM language model
 * (Rekipjan/Uyghur-Char-KenLM-Input-Method, MIT).
 *
 * Starting with v2.2.0, `char_trie_q8.bin` (~220.3 MiB / 231 MB) is no longer bundled inside
 * the default APK. Users can download or locally import it from Settings, and users upgrading
 * from pre-2.2.0 versions automatically keep and reuse their existing copy in `filesDir/kenlm/`
 * (or any bundled asset if present).
 */
object KenLmScorer {

    const val MODEL_FILENAME = "char_trie_q8.bin"
    const val MODEL_PART_FILENAME = "char_trie_q8.bin.part"
    const val EXPECTED_MODEL_SIZE = 231_012_850L
    const val EXPECTED_MODEL_SHA256 = "5e41e17febee1c90ccb3b548f1bdf02b6b4247edd7e99e4d290ef3e8c7a0593e"
    const val MIN_VALID_MODEL_SIZE = 1_000_000L

    private const val MAX_SCORE_CACHE = 4096
    private const val MAX_PREDICT_CACHE = 64

    @Volatile
    private var ready = false
    private val loading = AtomicBoolean(false)
    private val nativeLibLoaded = AtomicBoolean(false)

    private val scoreCache = ConcurrentHashMap<String, Float>()
    private val predictCache = object : LinkedHashMap<String, List<String>>(MAX_PREDICT_CACHE, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, List<String>>?): Boolean =
            size > MAX_PREDICT_CACHE
    }

    private external fun nativeInit(path: String): Boolean
    private external fun nativeScore(word: String): Float
    private external fun nativePredict(context: String, candidates: String): FloatArray
    private external fun nativeRelease()

    fun modelDir(context: Context): File = File(context.applicationContext.filesDir, "kenlm")

    fun modelFile(context: Context): File = File(modelDir(context), MODEL_FILENAME)

    fun partFile(context: Context): File = File(modelDir(context), MODEL_PART_FILENAME)

    fun hasBundledAsset(context: Context): Boolean = runCatching {
        context.applicationContext.assets.open("model/$MODEL_FILENAME").use { true }
    }.getOrDefault(false)

    /** Returns true when a valid model file exists in internal storage or inside APK assets. */
    fun isModelInstalled(context: Context): Boolean {
        val f = modelFile(context)
        if (f.exists() && f.length() >= MIN_VALID_MODEL_SIZE) return true
        return hasBundledAsset(context)
    }

    fun installedModelSizeBytes(context: Context): Long {
        val f = modelFile(context)
        return if (f.exists() && f.length() >= MIN_VALID_MODEL_SIZE) f.length() else 0L
    }

    private fun ensureNativeLibraryLoaded(): Boolean {
        if (nativeLibLoaded.get()) return true
        return try {
            System.loadLibrary("uykenlmjni")
            nativeLibLoaded.set(true)
            true
        } catch (_: Throwable) {
            nativeLibLoaded.set(false)
            false
        }
    }

    private fun extractBundledIfPresent(appContext: Context, dst: File): Boolean {
        if (dst.exists() && dst.length() >= MIN_VALID_MODEL_SIZE) return true
        return try {
            val dir = dst.parentFile ?: modelDir(appContext)
            if (!dir.exists()) dir.mkdirs()
            val tmp = File(dir, "$MODEL_FILENAME.asset_tmp")
            appContext.assets.open("model/$MODEL_FILENAME").use { input ->
                tmp.outputStream().use { out -> input.copyTo(out, 1 shl 20) }
            }
            if (dst.exists()) dst.delete()
            if (!tmp.renameTo(dst)) {
                tmp.copyTo(dst, overwrite = true)
                tmp.delete()
            }
            dst.exists() && dst.length() >= MIN_VALID_MODEL_SIZE
        } catch (_: Throwable) {
            false
        }
    }

    fun loadAsync(context: Context, onComplete: ((Boolean) -> Unit)? = null) {
        if (ready) {
            onComplete?.invoke(true)
            return
        }
        if (!loading.compareAndSet(false, true)) return
        val appContext = context.applicationContext
        Thread {
            var loaded = false
            try {
                loaded = loadInternal(appContext)
            } finally {
                loading.set(false)
                onComplete?.invoke(loaded)
            }
        }.apply { isDaemon = true }.start()
    }

    fun reloadIfAvailable(context: Context, onComplete: ((Boolean) -> Unit)? = null) {
        loadAsync(context, onComplete)
    }

    fun loadBlocking(context: Context): Boolean {
        if (ready) return true
        val appContext = context.applicationContext
        if (!loading.compareAndSet(false, true)) {
            return ready
        }
        return try {
            loadInternal(appContext)
        } finally {
            loading.set(false)
        }
    }

    private fun loadInternal(appContext: Context): Boolean {
        if (ready) return true
        val dst = modelFile(appContext)
        if (!dst.exists() || dst.length() < MIN_VALID_MODEL_SIZE) {
            if (!extractBundledIfPresent(appContext, dst)) {
                ready = false
                return false
            }
        }
        if (!ensureNativeLibraryLoaded()) {
            ready = false
            return false
        }
        return try {
            ready = nativeInit(dst.absolutePath)
            ready
        } catch (_: Throwable) {
            ready = false
            false
        }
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

    fun release() {
        ready = false
        if (nativeLibLoaded.get()) {
            try {
                nativeRelease()
            } catch (_: Throwable) {
                // ignore
            }
        }
        scoreCache.clear()
        synchronized(predictCache) { predictCache.clear() }
    }

    fun unloadAndDelete(context: Context): Boolean {
        release()
        val dst = modelFile(context)
        val part = partFile(context)
        if (part.exists()) runCatching { part.delete() }
        if (dst.exists()) runCatching { dst.delete() }
        return !dst.exists()
    }
}