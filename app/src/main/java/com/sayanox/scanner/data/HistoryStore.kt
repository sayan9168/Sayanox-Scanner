package com.sayanox.scanner.data

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.sayanox.scanner.domain.ScanHistoryEntry
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import org.json.JSONArray
import org.json.JSONObject

private val Context.scannerDataStore by preferencesDataStore(name = "scanner_prefs")

/**
 * Persistent storage for scan history + tunable scan settings,
 * backed by Jetpack DataStore (Preferences).
 */
class HistoryStore(private val context: Context) {

    private object Keys {
        val HISTORY = stringPreferencesKey("scan_history_json")
        val TIMEOUT_MS = intPreferencesKey("timeout_ms")
        val MAX_CONCURRENT = intPreferencesKey("max_concurrent")
    }

    val history: Flow<List<ScanHistoryEntry>> = context.scannerDataStore.data.map { prefs ->
        prefs[Keys.HISTORY]?.let(::parseHistory) ?: emptyList()
    }

    val settings: Flow<ScanSettings> = context.scannerDataStore.data.map { prefs ->
        ScanSettings(
            timeoutMs = prefs[Keys.TIMEOUT_MS] ?: DEFAULT_TIMEOUT_MS,
            maxConcurrent = prefs[Keys.MAX_CONCURRENT] ?: DEFAULT_MAX_CONCURRENT
        )
    }

    suspend fun currentSettings(): ScanSettings = settings.first()

    suspend fun saveSettings(settings: ScanSettings) {
        context.scannerDataStore.edit { prefs ->
            prefs[Keys.TIMEOUT_MS] = settings.timeoutMs.coerceIn(100, 5_000)
            prefs[Keys.MAX_CONCURRENT] = settings.maxConcurrent.coerceIn(4, 256)
        }
    }

    /** Appends a new entry, keeping only the most recent [MAX_ENTRIES]. */
    suspend fun addEntry(entry: ScanHistoryEntry) {
        context.scannerDataStore.edit { prefs ->
            val current = prefs[Keys.HISTORY]?.let(::parseHistory) ?: emptyList()
            val updated = (listOf(entry) + current).take(MAX_ENTRIES)
            prefs[Keys.HISTORY] = serializeHistory(updated)
        }
    }

    suspend fun clearHistory() {
        context.scannerDataStore.edit { it.remove(Keys.HISTORY) }
    }

    private fun serializeHistory(entries: List<ScanHistoryEntry>): String {
        val arr = JSONArray()
        entries.forEach { e ->
            arr.put(JSONObject().apply {
                put("ts", e.timestampMs)
                put("target", e.target)
                put("profile", e.profileName)
                put("total", e.totalPorts)
                put("elapsed", e.elapsedMs)
                put("open", JSONArray(e.openPorts))
            })
        }
        return arr.toString()
    }

    private fun parseHistory(json: String): List<ScanHistoryEntry> = try {
        val arr = JSONArray(json)
        (0 until arr.length()).mapNotNull { i ->
            val o = arr.optJSONObject(i) ?: return@mapNotNull null
            val openArr = o.optJSONArray("open")
            val open = if (openArr != null) {
                (0 until openArr.length()).mapNotNull { j -> openArr.optInt(j, -1).takeIf { p -> p in 1..65535 } }
            } else emptyList()
            ScanHistoryEntry(
                timestampMs = o.optLong("ts", 0L),
                target = o.optString("target", ""),
                profileName = o.optString("profile", "Common"),
                totalPorts = o.optInt("total", 0),
                elapsedMs = o.optLong("elapsed", 0L),
                openPorts = open
            )
        }
    } catch (_: Exception) {
        emptyList()
    }

    companion object {
        const val DEFAULT_TIMEOUT_MS = 700
        const val DEFAULT_MAX_CONCURRENT = 48
        const val MAX_ENTRIES = 20
    }
}

data class ScanSettings(
    val timeoutMs: Int = HistoryStore.DEFAULT_TIMEOUT_MS,
    val maxConcurrent: Int = HistoryStore.DEFAULT_MAX_CONCURRENT
)
