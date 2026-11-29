package com.quickshare.tv

import android.content.Context
import androidx.core.content.edit
import com.quickshare.tv.protocol.TransferHistoryEntry
import com.quickshare.tv.protocol.TransferHistoryStatus
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject

/**
 * Persists a history of completed and failed Quick Share transfer attempts in SharedPreferences.
 */
object TransferHistoryStore {
    private const val PREFS_NAME = "quick_share_transfer_history"
    private const val KEY_ENTRIES = "history_entries_v1"
    private const val MAX_ENTRIES = 100

    private val lock = Any()

    @Volatile
    private var initialized = false

    private val _entries = MutableStateFlow<List<TransferHistoryEntry>>(emptyList())
    val entries: StateFlow<List<TransferHistoryEntry>> = _entries.asStateFlow()

    fun ensureInitialized(context: Context) {
        if (initialized) return
        synchronized(lock) {
            if (initialized) return
            val prefs = context.applicationContext.getSharedPreferences(
                PREFS_NAME,
                Context.MODE_PRIVATE
            )
            val raw = prefs.getString(KEY_ENTRIES, null)
            _entries.value = if (raw.isNullOrBlank()) emptyList() else parseEntries(raw)
            initialized = true
        }
    }

    fun addEntries(context: Context, newEntries: List<TransferHistoryEntry>) {
        if (newEntries.isEmpty()) return
        ensureInitialized(context)
        synchronized(lock) {
            val merged = (newEntries + _entries.value)
                .distinctBy { it.id }
                .take(MAX_ENTRIES)
            _entries.value = merged
            persist(context, merged)
        }
    }

    fun addEntry(context: Context, entry: TransferHistoryEntry) {
        addEntries(context, listOf(entry))
    }

    fun removeEntry(context: Context, entryId: String) {
        ensureInitialized(context)
        synchronized(lock) {
            val updated = _entries.value.filterNot { it.id == entryId }
            _entries.value = updated
            persist(context, updated)
        }
    }

    fun clearAll(context: Context) {
        ensureInitialized(context)
        synchronized(lock) {
            _entries.value = emptyList()
            persist(context, emptyList())
        }
    }

    private fun persist(context: Context, list: List<TransferHistoryEntry>) {
        val json = serializeEntries(list)
        context.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit(commit = true) {
                putString(KEY_ENTRIES, json)
            }
    }

    private fun serializeEntries(list: List<TransferHistoryEntry>): String {
        val arr = JSONArray()
        for (item in list) {
            val obj = JSONObject().apply {
                put("id", item.id)
                put("fileName", item.fileName)
                put("senderName", item.senderName)
                put("size", item.size)
                put("mimeType", item.mimeType)
                if (item.contentUri != null) {
                    put("contentUri", item.contentUri)
                }
                put("timestampMillis", item.timestampMillis)
                put("status", item.status.name)
                if (item.errorReason != null) {
                    put("errorReason", item.errorReason)
                }
            }
            arr.put(obj)
        }
        return arr.toString()
    }

    private fun parseEntries(raw: String): List<TransferHistoryEntry> {
        return runCatching {
            val arr = JSONArray(raw)
            buildList(arr.length()) {
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val statusName = obj.optString("status", TransferHistoryStatus.COMPLETED.name)
                    val status = runCatching { TransferHistoryStatus.valueOf(statusName) }
                        .getOrDefault(TransferHistoryStatus.COMPLETED)
                    val contentUri = obj.optString("contentUri", "").takeIf { it.isNotBlank() }
                    val errorReason = obj.optString("errorReason", "").takeIf { it.isNotBlank() }
                    add(
                        TransferHistoryEntry(
                            id = obj.optString("id").ifBlank { "entry_$i" },
                            fileName = obj.optString("fileName", "Unknown file"),
                            senderName = obj.optString("senderName", ""),
                            size = obj.optLong("size", 0L),
                            mimeType = obj.optString("mimeType", "application/octet-stream"),
                            contentUri = contentUri,
                            timestampMillis = obj.optLong("timestampMillis", 0L),
                            status = status,
                            errorReason = errorReason
                        )
                    )
                }
            }
        }.getOrDefault(emptyList())
    }
}
