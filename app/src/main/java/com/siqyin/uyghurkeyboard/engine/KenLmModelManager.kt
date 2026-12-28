package com.siqyin.uyghurkeyboard.engine

import android.content.Context
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.os.StatFs
import android.os.SystemClock
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import java.util.concurrent.CopyOnWriteArraySet
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Application-scoped manager for the optional KenLM language model (`char_trie_q8.bin`).
 *
 * Features:
 *  - Auto-detects models already installed by pre-2.2.0 versions or bundled inside assets.
 *  - Multi-source download (`hf-mirror.com` -> `huggingface.co`) with manual redirect handling
 *    for HTTP 301/302/303/307/308.
 *  - HTTP Range resumable downloads into `.part`, disk-space pre-check, SHA-256 verification,
 *    atomic install, and instant hot-load with zero IME restart.
 *  - Offline local `.bin` import via Android SAF and hot-unload deletion.
 */
object KenLmModelManager {

    enum class ErrorReason { NO_SPACE, NETWORK, VERIFY_FAILED, INVALID_FILE }

    sealed class State {
        data class NotInstalled(val resumableBytes: Long = 0L) : State()
        data class Installed(val sizeBytes: Long, val loaded: Boolean) : State()
        data class Downloading(
            val downloadedBytes: Long,
            val totalBytes: Long,
            val speedBytesPerSec: Long,
            val sourceName: String,
        ) : State()
        object Verifying : State()
        object Importing : State()
        data class Error(
            val reason: ErrorReason,
            val detail: String = "",
            val resumableBytes: Long = 0L,
        ) : State()
    }

    private data class Source(val name: String, val url: String)

    private val SOURCES = listOf(
        Source(
            name = "HF Mirror",
            url = "https://hf-mirror.com/Rekipjan/Uyghur-Char-KenLM-Input-Method/resolve/main/char_trie_q8.bin",
        ),
        Source(
            name = "HuggingFace",
            url = "https://huggingface.co/Rekipjan/Uyghur-Char-KenLM-Input-Method/resolve/main/char_trie_q8.bin",
        ),
    )

    private const val CONNECT_TIMEOUT_MS = 20_000
    private const val READ_TIMEOUT_MS = 30_000
    private const val MAX_REDIRECTS = 10
    private const val FREE_SPACE_HEADROOM_BYTES = 64L * 1024L * 1024L
    private const val PROGRESS_EMIT_INTERVAL_MS = 150L
    private const val USER_AGENT = "AnarKeyboard/2.2.0"

    private val executor = Executors.newSingleThreadExecutor()
    private val mainHandler = Handler(Looper.getMainLooper())
    private val listeners = CopyOnWriteArraySet<(State) -> Unit>()
    private val busy = AtomicBoolean(false)
    private val cancelRequested = AtomicBoolean(false)

    @Volatile
    private var currentState: State = State.NotInstalled()

    fun addListener(listener: (State) -> Unit) {
        listeners.add(listener)
        val snap = currentState
        mainHandler.post { listener(snap) }
    }

    fun removeListener(listener: (State) -> Unit) {
        listeners.remove(listener)
    }

    private fun emit(state: State) {
        currentState = state
        mainHandler.post {
            for (l in listeners) {
                l(state)
            }
        }
    }

    fun refreshState(context: Context) {
        if (busy.get()) return
        val appCtx = context.applicationContext
        if (KenLmScorer.isModelInstalled(appCtx)) {
            val size = KenLmScorer.installedModelSizeBytes(appCtx)
                .let { if (it > 0L) it else KenLmScorer.EXPECTED_MODEL_SIZE }
            val loaded = KenLmScorer.isReady()
            emit(State.Installed(sizeBytes = size, loaded = loaded))
            if (!loaded) {
                KenLmScorer.reloadIfAvailable(appCtx) { ok ->
                    if (ok && !busy.get()) {
                        val updatedSize = KenLmScorer.installedModelSizeBytes(appCtx)
                            .let { if (it > 0L) it else size }
                        emit(State.Installed(sizeBytes = updatedSize, loaded = true))
                    }
                }
            }
        } else {
            val part = KenLmScorer.partFile(appCtx)
            val resumable = if (part.exists()) part.length().coerceAtLeast(0L) else 0L
            emit(State.NotInstalled(resumableBytes = resumable))
        }
    }

    fun startDownload(context: Context) {
        if (!busy.compareAndSet(false, true)) return
        cancelRequested.set(false)
        val appCtx = context.applicationContext

        executor.execute {
            try {
                if (KenLmScorer.isModelInstalled(appCtx)) {
                    val loaded = KenLmScorer.loadBlocking(appCtx)
                    val size = KenLmScorer.installedModelSizeBytes(appCtx)
                        .let { if (it > 0L) it else KenLmScorer.EXPECTED_MODEL_SIZE }
                    emit(State.Installed(sizeBytes = size, loaded = loaded))
                    return@execute
                }

                val dir = KenLmScorer.modelDir(appCtx)
                if (!dir.exists()) dir.mkdirs()
                val part = KenLmScorer.partFile(appCtx)
                val dst = KenLmScorer.modelFile(appCtx)

                if (part.exists() && part.length() > KenLmScorer.EXPECTED_MODEL_SIZE) {
                    runCatching { part.delete() }
                }

                val existingBytes = if (part.exists()) part.length() else 0L
                val remaining = (KenLmScorer.EXPECTED_MODEL_SIZE - existingBytes).coerceAtLeast(0L)
                val available = runCatching { StatFs(appCtx.filesDir.absolutePath).availableBytes }
                    .getOrDefault(Long.MAX_VALUE)
                if (available < remaining + FREE_SPACE_HEADROOM_BYTES) {
                    emit(
                        State.Error(
                            reason = ErrorReason.NO_SPACE,
                            resumableBytes = existingBytes,
                        ),
                    )
                    return@execute
                }

                if (existingBytes != KenLmScorer.EXPECTED_MODEL_SIZE) {
                    val downloaded = downloadFromSources(part)
                    if (cancelRequested.get()) {
                        val resumable = if (part.exists()) part.length() else 0L
                        emit(State.NotInstalled(resumableBytes = resumable))
                        return@execute
                    }
                    if (!downloaded) {
                        val resumable = if (part.exists()) part.length() else 0L
                        emit(
                            State.Error(
                                reason = ErrorReason.NETWORK,
                                resumableBytes = resumable,
                            ),
                        )
                        return@execute
                    }
                }

                emit(State.Verifying)
                val sha = computeSha256(part)
                if (!sha.equals(KenLmScorer.EXPECTED_MODEL_SHA256, ignoreCase = true)) {
                    runCatching { part.delete() }
                    emit(State.Error(reason = ErrorReason.VERIFY_FAILED, resumableBytes = 0L))
                    return@execute
                }

                KenLmScorer.release()
                if (dst.exists()) runCatching { dst.delete() }
                if (!part.renameTo(dst)) {
                    part.copyTo(dst, overwrite = true)
                    part.delete()
                }
                val loaded = KenLmScorer.loadBlocking(appCtx)
                emit(State.Installed(sizeBytes = dst.length(), loaded = loaded))
            } catch (t: Throwable) {
                val part = KenLmScorer.partFile(appCtx)
                val resumable = if (part.exists()) part.length() else 0L
                emit(
                    State.Error(
                        reason = ErrorReason.NETWORK,
                        detail = t.message.orEmpty(),
                        resumableBytes = resumable,
                    ),
                )
            } finally {
                busy.set(false)
            }
        }
    }

    fun cancelDownload() {
        cancelRequested.set(true)
    }

    fun importLocalModel(context: Context, uri: Uri) {
        if (!busy.compareAndSet(false, true)) return
        cancelRequested.set(false)
        val appCtx = context.applicationContext
        emit(State.Importing)

        executor.execute {
            try {
                val dir = KenLmScorer.modelDir(appCtx)
                if (!dir.exists()) dir.mkdirs()
                val part = KenLmScorer.partFile(appCtx)
                val dst = KenLmScorer.modelFile(appCtx)

                val input = appCtx.contentResolver.openInputStream(uri)
                    ?: throw IllegalStateException("Unable to open selected file")
                input.use { src ->
                    FileOutputStream(part, false).use { out ->
                        src.copyTo(out, 64 * 1024)
                    }
                }

                if (!part.exists() || part.length() < KenLmScorer.MIN_VALID_MODEL_SIZE) {
                    runCatching { part.delete() }
                    emit(State.Error(reason = ErrorReason.INVALID_FILE, resumableBytes = 0L))
                    return@execute
                }

                KenLmScorer.release()
                if (dst.exists()) runCatching { dst.delete() }
                if (!part.renameTo(dst)) {
                    part.copyTo(dst, overwrite = true)
                    part.delete()
                }
                val loaded = KenLmScorer.loadBlocking(appCtx)
                if (!loaded) {
                    runCatching { dst.delete() }
                    emit(State.Error(reason = ErrorReason.INVALID_FILE, resumableBytes = 0L))
                    return@execute
                }
                emit(State.Installed(sizeBytes = dst.length(), loaded = true))
            } catch (t: Throwable) {
                runCatching { KenLmScorer.partFile(appCtx).delete() }
                emit(
                    State.Error(
                        reason = ErrorReason.INVALID_FILE,
                        detail = t.message.orEmpty(),
                        resumableBytes = 0L,
                    ),
                )
            } finally {
                busy.set(false)
            }
        }
    }

    fun deleteModel(context: Context) {
        cancelRequested.set(true)
        val appCtx = context.applicationContext
        executor.execute {
            KenLmScorer.unloadAndDelete(appCtx)
            emit(State.NotInstalled(resumableBytes = 0L))
        }
    }

    private fun downloadFromSources(part: File): Boolean {
        for (source in SOURCES) {
            if (cancelRequested.get()) return false
            val ok = tryDownloadSingleSource(source, part)
            if (ok) return true
            if (cancelRequested.get()) return false
        }
        return false
    }

    private fun tryDownloadSingleSource(source: Source, part: File): Boolean {
        var rangeStart = if (part.exists()) part.length() else 0L
        var conn: HttpURLConnection? = null
        try {
            conn = openWithRedirects(source.url, rangeStart)
            val code = conn.responseCode
            val append: Boolean
            val totalBytes: Long
            when {
                code == HttpURLConnection.HTTP_PARTIAL && rangeStart > 0L -> {
                    append = true
                    val contentLen = parseContentLength(conn)
                    totalBytes = if (contentLen > 0L) rangeStart + contentLen else KenLmScorer.EXPECTED_MODEL_SIZE
                }
                code == HttpURLConnection.HTTP_OK -> {
                    append = false
                    rangeStart = 0L
                    val contentLen = parseContentLength(conn)
                    totalBytes = if (contentLen > 0L) contentLen else KenLmScorer.EXPECTED_MODEL_SIZE
                }
                code == 416 && part.exists() && part.length() == KenLmScorer.EXPECTED_MODEL_SIZE -> {
                    return true
                }
                else -> return false
            }

            var downloaded = rangeStart
            val buf = ByteArray(64 * 1024)
            var lastEmitAt = 0L
            var speedWindowStart = SystemClock.elapsedRealtime()
            var speedWindowBytes = 0L
            var currentSpeed = 0L

            emit(State.Downloading(downloaded, totalBytes, 0L, source.name))

            conn.inputStream.use { input ->
                FileOutputStream(part, append).use { out ->
                    while (!cancelRequested.get()) {
                        val n = input.read(buf)
                        if (n < 0) break
                        out.write(buf, 0, n)
                        downloaded += n
                        speedWindowBytes += n

                        val now = SystemClock.elapsedRealtime()
                        val elapsedWindow = now - speedWindowStart
                        if (elapsedWindow >= 600L) {
                            val instant = (speedWindowBytes * 1000L) / elapsedWindow
                            currentSpeed = if (currentSpeed == 0L) instant else (currentSpeed * 6 + instant * 4) / 10
                            speedWindowStart = now
                            speedWindowBytes = 0L
                        }
                        if (now - lastEmitAt >= PROGRESS_EMIT_INTERVAL_MS) {
                            lastEmitAt = now
                            emit(State.Downloading(downloaded, totalBytes, currentSpeed, source.name))
                        }
                    }
                    out.flush()
                }
            }

            if (cancelRequested.get()) return false
            return downloaded >= KenLmScorer.EXPECTED_MODEL_SIZE ||
                (totalBytes > 0L && downloaded >= totalBytes)
        } catch (_: Throwable) {
            return false
        } finally {
            conn?.disconnect()
        }
    }

    private fun parseContentLength(conn: HttpURLConnection): Long =
        runCatching { conn.getHeaderField("Content-Length")?.trim()?.toLong() ?: -1L }.getOrDefault(-1L)

    private fun openWithRedirects(initialUrl: String, rangeStart: Long): HttpURLConnection {
        var currentUrl = initialUrl
        repeat(MAX_REDIRECTS) {
            val conn = (URL(currentUrl).openConnection() as HttpURLConnection).apply {
                instanceFollowRedirects = false
                connectTimeout = CONNECT_TIMEOUT_MS
                readTimeout = READ_TIMEOUT_MS
                setRequestProperty("User-Agent", USER_AGENT)
                setRequestProperty("Accept-Encoding", "identity")
                if (rangeStart > 0L) {
                    setRequestProperty("Range", "bytes=$rangeStart-")
                }
            }
            val code = conn.responseCode
            if (code == 301 || code == 302 || code == 303 || code == 307 || code == 308) {
                val loc = conn.getHeaderField("Location")
                conn.disconnect()
                if (loc.isNullOrBlank()) {
                    throw IllegalStateException("Redirect missing Location header ($code)")
                }
                currentUrl = URL(URL(currentUrl), loc).toString()
            } else {
                return conn
            }
        }
        throw IllegalStateException("Too many redirects while downloading KenLM model")
    }

    private fun computeSha256(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        val buf = ByteArray(64 * 1024)
        file.inputStream().use { input ->
            while (true) {
                val n = input.read(buf)
                if (n < 0) break
                digest.update(buf, 0, n)
            }
        }
        val bytes = digest.digest()
        val sb = StringBuilder(bytes.size * 2)
        for (b in bytes) {
            val v = b.toInt() and 0xFF
            sb.append(HEX_CHARS[v ushr 4])
            sb.append(HEX_CHARS[v and 0x0F])
        }
        return sb.toString()
    }

    private val HEX_CHARS = "0123456789abcdef".toCharArray()
}
