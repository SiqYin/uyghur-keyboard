package com.siqyin.uyghurkeyboard.update

import android.content.Context
import com.siqyin.uyghurkeyboard.settings.SettingsStore
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

/**
 * Checks GitHub Releases for a newer version of Anar Keyboard.
 *
 * - [SettingsStore.updateDismissedFor]: version dismissed via "Not Now"; suppresses both
 *   in-app dialog and system notifications until a higher version is published.
 * - [SettingsStore.updateNotifiedFor]: version for which a system notification was already shown.
 */
object UpdateChecker {

    private const val OWNER = "SiqYin"
    private const val REPO = "uyghur-keyboard"

    private const val RELEASES_PREFIX = "https://github.com/$OWNER/$REPO/releases/"

    private const val LATEST_RELEASE_API =
        "https://api.github.com/repos/$OWNER/$REPO/releases/latest"

    const val RELEASES_PAGE = "https://github.com/$OWNER/$REPO/releases/latest"

    data class Result(val latestVersion: String, val pageUrl: String)

    sealed class CheckOutcome {
        data class UpdateAvailable(val result: Result) : CheckOutcome()
        data class UpToDate(val currentVersion: String) : CheckOutcome()
        object Failed : CheckOutcome()
    }

    /**
     * Fetches the latest published release silently (no dismissed/notified filtering).
     * Returns [Result] iff a strictly newer version is available; otherwise returns null.
     */
    fun fetchLatestAvailable(context: Context): Result? {
        val current = currentVersionName(context)
        if (current.isEmpty()) return null
        val fetched = runCatching { fetchLatestRelease(current) }.getOrNull() ?: return null
        if (!isNewer(fetched.latestVersion, current)) return null
        return fetched
    }

    /**
     * Performs a check for the manual "Check for Updates Now" action and reports status.
     */
    fun checkNow(context: Context): CheckOutcome {
        val current = currentVersionName(context)
        if (current.isEmpty()) return CheckOutcome.Failed
        val fetched = runCatching { fetchLatestRelease(current) }.getOrNull()
            ?: return CheckOutcome.Failed
        return if (isNewer(fetched.latestVersion, current)) {
            CheckOutcome.UpdateAvailable(fetched)
        } else {
            CheckOutcome.UpToDate(current)
        }
    }

    fun shouldShowDialog(store: SettingsStore, version: String): Boolean =
        store.updateDismissedFor != version

    fun shouldNotify(store: SettingsStore, version: String): Boolean =
        store.updateNotifiedFor != version && store.updateDismissedFor != version

    fun markNotified(store: SettingsStore, version: String) {
        store.updateNotifiedFor = version
    }

    fun markDismissed(store: SettingsStore, version: String) {
        store.updateDismissedFor = version
        store.updateNotifiedFor = version
    }

    private fun currentVersionName(context: Context): String = runCatching {
        context.packageManager
            .getPackageInfo(context.packageName, 0)
            .versionName
            .orEmpty()
            .trim()
    }.getOrElse { "" }

    private fun fetchLatestRelease(currentVersion: String): Result? {
        fetchFromApi(currentVersion)?.let { return it }
        return fetchFromRedirect(currentVersion)
    }

    private fun fetchFromApi(currentVersion: String): Result? {
        val conn = (URL(LATEST_RELEASE_API).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = 5000
            readTimeout = 5000
            setRequestProperty("Accept", "application/vnd.github+json")
            setRequestProperty("User-Agent", "AnarKeyboard/$currentVersion")
        }
        try {
            if (conn.responseCode != HttpURLConnection.HTTP_OK) return null
            val body = conn.inputStream.bufferedReader().use { it.readText() }
            val obj = JSONObject(body)
            val rawTag = obj.optString("tag_name", "").trim()
            val version = rawTag.removePrefix("v").removePrefix("V").trim()
            if (version.isEmpty()) return null
            val htmlUrl = obj.optString("html_url", "").trim()
            val pageUrl = if (htmlUrl.startsWith(RELEASES_PREFIX)) {
                htmlUrl
            } else {
                "${RELEASES_PREFIX}tag/$rawTag"
            }
            return Result(version, pageUrl)
        } finally {
            conn.disconnect()
        }
    }

    private fun fetchFromRedirect(currentVersion: String): Result? {
        val conn = (URL(RELEASES_PAGE).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            instanceFollowRedirects = false
            connectTimeout = 5000
            readTimeout = 5000
            setRequestProperty("User-Agent", "AnarKeyboard/$currentVersion")
        }
        try {
            val code = conn.responseCode
            if (code !in 300..399) return null
            val location = conn.getHeaderField("Location").orEmpty().trim()
            val tagMarker = "/releases/tag/"
            val idx = location.indexOf(tagMarker)
            if (idx < 0) return null
            val rawTag = location.substring(idx + tagMarker.length)
                .substringBefore('?')
                .substringBefore('#')
                .trim()
            val version = rawTag.removePrefix("v").removePrefix("V").trim()
            if (version.isEmpty()) return null
            val pageUrl = if (location.startsWith(RELEASES_PREFIX)) {
                location
            } else {
                "${RELEASES_PREFIX}tag/$rawTag"
            }
            return Result(version, pageUrl)
        } finally {
            conn.disconnect()
        }
    }

    /**
     * Semantic numeric version comparison: returns true if [a] is strictly newer than [b].
     */
    internal fun isNewer(a: String, b: String): Boolean {
        val pa = numericSegments(a)
        val pb = numericSegments(b)
        val n = maxOf(pa.size, pb.size)
        for (i in 0 until n) {
            val na = pa.getOrNull(i) ?: 0
            val nb = pb.getOrNull(i) ?: 0
            if (na != nb) return na > nb
        }
        return false
    }

    private fun numericSegments(v: String): List<Int> {
        val core = v.trim().removePrefix("v").removePrefix("V")
            .substringBefore('-').substringBefore('+')
        return core.split('.').mapNotNull { it.trim().toIntOrNull() }
    }
}
