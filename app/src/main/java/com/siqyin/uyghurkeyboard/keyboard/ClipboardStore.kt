package com.siqyin.uyghurkeyboard.keyboard

import android.content.Context
import android.util.Base64
import org.json.JSONArray
import org.json.JSONObject

data class ClipboardEntry(
    val text: String,
    val pinned: Boolean = false,
    val timestamp: Long = System.currentTimeMillis(),
)

/**
 * Persistent clipboard history store with pinned items, ordering, and safe encoding.
 */
class ClipboardStore(context: Context) {

    private val prefs = context.applicationContext.getSharedPreferences("clipboard_v2", Context.MODE_PRIVATE)
    private val legacyPrefs = context.applicationContext.getSharedPreferences("clip", Context.MODE_PRIVATE)
    private val entries = ArrayList<ClipboardEntry>()

    init {
        load()
    }

    fun list(): List<ClipboardEntry> = entries.toList()

    fun add(text: String) {
        if (text.isBlank()) return
        val existingIdx = entries.indexOfFirst { it.text == text }
        val wasPinned = if (existingIdx >= 0) entries[existingIdx].pinned else false
        if (existingIdx >= 0) entries.removeAt(existingIdx)
        entries.add(0, ClipboardEntry(text = text, pinned = wasPinned, timestamp = System.currentTimeMillis()))
        trimAndSort()
        save()
    }

    fun togglePin(entry: ClipboardEntry) {
        val idx = entries.indexOfFirst { it.text == entry.text }
        if (idx < 0) return
        val current = entries[idx]
        entries[idx] = current.copy(pinned = !current.pinned)
        trimAndSort()
        save()
    }

    fun remove(entry: ClipboardEntry) {
        entries.removeAll { it.text == entry.text }
        save()
    }

    fun clearUnpinned() {
        entries.removeAll { !it.pinned }
        save()
    }

    private fun trimAndSort() {
        entries.sortWith(compareByDescending<ClipboardEntry> { it.pinned }.thenByDescending { it.timestamp })
        while (entries.size > MAX_ENTRIES) {
            val idxToRemove = entries.indexOfLast { !it.pinned }
            if (idxToRemove >= 0) entries.removeAt(idxToRemove) else break
        }
    }

    private fun load() {
        entries.clear()
        val rawJson = prefs.getString("items", null)
        if (rawJson != null) {
            try {
                val arr = JSONArray(rawJson)
                for (i in 0 until arr.length()) {
                    val obj = arr.getJSONObject(i)
                    val b64 = obj.optString("b64", "")
                    val text = if (b64.isNotEmpty()) {
                        String(Base64.decode(b64, Base64.NO_WRAP), Charsets.UTF_8)
                    } else {
                        obj.optString("t", "")
                    }
                    if (text.isNotBlank()) {
                        entries.add(
                            ClipboardEntry(
                                text = text,
                                pinned = obj.optBoolean("p", false),
                                timestamp = obj.optLong("ts", 0L),
                            ),
                        )
                    }
                }
            } catch (_: Exception) {
                entries.clear()
            }
        } else {
            val legacy = legacyPrefs.getString("history", "") ?: ""
            if (legacy.isNotEmpty()) {
                legacy.split("\u0001").filter { it.isNotBlank() }.forEachIndexed { idx, part ->
                    entries.add(ClipboardEntry(text = part, pinned = false, timestamp = System.currentTimeMillis() - idx))
                }
                if (entries.isNotEmpty()) save()
            }
        }
        trimAndSort()
    }

    private fun save() {
        val arr = JSONArray()
        for (e in entries) {
            val obj = JSONObject()
            obj.put("b64", Base64.encodeToString(e.text.toByteArray(Charsets.UTF_8), Base64.NO_WRAP))
            obj.put("p", e.pinned)
            obj.put("ts", e.timestamp)
            arr.put(obj)
        }
        prefs.edit().putString("items", arr.toString()).apply()
    }

    companion object {
        private const val MAX_ENTRIES = 32
    }
}
