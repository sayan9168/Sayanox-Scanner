package com.sayanox.scanner.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.sayanox.scanner.data.HistoryStore
import com.sayanox.scanner.data.ScanSettings
import com.sayanox.scanner.domain.LanDiscovery
import com.sayanox.scanner.domain.PortProfile
import com.sayanox.scanner.domain.PortScanner
import com.sayanox.scanner.domain.ScanHistoryEntry
import com.sayanox.scanner.domain.ScanSession
import com.sayanox.scanner.domain.ScanUpdate
import com.sayanox.scanner.util.NetworkUtils
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class LanDiscoveryState(
    val isRunning: Boolean = false,
    val checked: Int = 0,
    val alive: Int = 0,
    val hosts: List<String> = emptyList(),
    val error: String? = null
)

class ScannerViewModel(application: Application) : AndroidViewModel(application) {

    private val historyStore = HistoryStore(application)

    private val _session = MutableStateFlow(ScanSession())
    val session: StateFlow<ScanSession> = _session.asStateFlow()

    private val _settings = MutableStateFlow(ScanSettings())
    val settings: StateFlow<ScanSettings> = _settings.asStateFlow()

    private val _history = MutableStateFlow<List<ScanHistoryEntry>>(emptyList())
    val history: StateFlow<List<ScanHistoryEntry>> = _history.asStateFlow()

    private val _lan = MutableStateFlow(LanDiscoveryState())
    val lan: StateFlow<LanDiscoveryState> = _lan.asStateFlow()

    private val _localIp = MutableStateFlow<String?>(null)
    val localIp: StateFlow<String?> = _localIp.asStateFlow()

    private var scanJob: Job? = null
    private var lanJob: Job? = null
    private var customPortRange: Pair<Int, Int>? = null

    init {
        viewModelScope.launch {
            historyStore.settings.collect { _settings.value = it }
        }
        viewModelScope.launch {
            historyStore.history.collect { _history.value = it }
        }
        viewModelScope.launch(Dispatchers.IO) {
            val ip = NetworkUtils.localIpv4()
            _localIp.value = ip
        }
    }

    // ---- Target & profile ----

    fun updateTarget(target: String) {
        _session.update { it.copy(target = target.trim()) }
    }

    fun selectProfile(profile: PortProfile) {
        if (_session.value.isRunning) return
        _session.update { it.copy(profile = profile) }
    }

    fun setCustomPorts(from: Int, to: Int) {
        if (from < 1 || to > 65535 || from > to) return
        _session.update { it.copy(profile = PortProfile.CUSTOM) }
        customPortRange = from to to
    }

    // ---- DNS resolver ----

    fun resolveTarget() {
        val target = _session.value.target
        if (target.isBlank()) return
        _session.update { it.copy(isResolving = true, errorMessage = null) }
        viewModelScope.launch(Dispatchers.IO) {
            val result = NetworkUtils.resolveWithLatency(target)
            _session.update {
                it.copy(
                    isResolving = false,
                    resolvedIp = result?.first,
                    resolvedDnsMs = result?.second,
                    errorMessage = if (result == null) "Cannot resolve host" else null
                )
            }
        }
    }

    // ---- Settings ----

    fun updateTimeout(ms: Int) {
        val v = ms.coerceIn(100, 5_000)
        _settings.update { it.copy(timeoutMs = v) }
        viewModelScope.launch { historyStore.saveSettings(_settings.value) }
    }

    fun updateConcurrency(value: Int) {
        val v = value.coerceIn(4, 256)
        _settings.update { it.copy(maxConcurrent = v) }
        viewModelScope.launch { historyStore.saveSettings(_settings.value) }
    }

    // ---- Scanning ----

    fun startScan() {
        val current = _session.value
        if (current.isRunning || current.target.isBlank()) return

        val ports = when (current.profile) {
            PortProfile.CUSTOM -> {
                val range = customPortRange ?: (1 to 1024)
                (range.first..range.second).toList()
            }
            else -> current.profile.ports
        }

        if (ports.isEmpty()) {
            _session.update { it.copy(errorMessage = "No ports selected") }
            return
        }

        val cfg = _settings.value
        val scanner = PortScanner(
            timeoutMs = cfg.timeoutMs,
            maxConcurrent = cfg.maxConcurrent,
            grabBanners = true
        )

        scanJob?.cancel()
        _session.update {
            ScanSession(
                target = current.target,
                profile = current.profile,
                isRunning = true,
                totalPorts = ports.size,
                startTimeMs = System.currentTimeMillis(),
                resolvedIp = current.resolvedIp,
                resolvedDnsMs = current.resolvedDnsMs
            )
        }

        scanJob = viewModelScope.launch {
            scanner.scan(current.target, ports).collect { update ->
                when (update) {
                    is ScanUpdate.Started -> {
                        _session.update {
                            it.copy(totalPorts = update.totalPorts, isRunning = true)
                        }
                    }
                    is ScanUpdate.Progress -> {
                        _session.update {
                            it.copy(
                                scannedPorts = update.scanned,
                                openPorts = update.openPorts,
                                closedPortsCount = update.closedCount,
                                portsPerSecond = update.rate,
                                elapsedMs = update.elapsedMs
                            )
                        }
                    }
                    is ScanUpdate.Completed -> {
                        _session.update {
                            it.copy(
                                isRunning = false,
                                isCompleted = true,
                                openPorts = update.openPorts,
                                closedPortsCount = update.closedCount,
                                scannedPorts = it.totalPorts,
                                portsPerSecond = update.rate,
                                elapsedMs = update.elapsedMs
                            )
                        }
                        saveToHistory(update.openPorts.map { p -> p.port }, update.elapsedMs)
                    }
                    is ScanUpdate.Error -> {
                        _session.update {
                            it.copy(isRunning = false, errorMessage = update.message)
                        }
                    }
                }
            }
        }
    }

    fun stopScan() {
        scanJob?.cancel()
        val s = _session.value
        val elapsed = System.currentTimeMillis() - s.startTimeMs
        _session.update {
            it.copy(isRunning = false, isCompleted = true, elapsedMs = elapsed)
        }
        if (s.scannedPorts > 0) {
            saveToHistory(s.openPorts.map { p -> p.port }, elapsed)
        }
    }

    private fun saveToHistory(openPortList: List<Int>, elapsed: Long) {
        val s = _session.value
        viewModelScope.launch {
            historyStore.addEntry(
                ScanHistoryEntry(
                    timestampMs = System.currentTimeMillis(),
                    target = s.target,
                    profileName = s.profile.displayName,
                    totalPorts = s.totalPorts,
                    elapsedMs = elapsed,
                    openPorts = openPortList
                )
            )
        }
    }

    fun applyHistoryEntry(entry: ScanHistoryEntry) {
        if (_session.value.isRunning) return
        val profile = PortProfile.entries.find { it.displayName.equals(entry.profileName, true) }
            ?: PortProfile.entries.find { it.name.equals(entry.profileName, true) }
        _session.update {
            it.copy(
                target = entry.target,
                profile = profile ?: it.profile,
                errorMessage = null
            )
        }
    }

    fun clearHistory() {
        viewModelScope.launch { historyStore.clearHistory() }
    }

    // ---- Report export ----

    fun buildReport(): String {
        val s = _session.value
        if (s.openPorts.isEmpty() && !s.isCompleted) return ""
        return buildString {
            appendLine("SAYANOX // SCAN REPORT")
            appendLine("======================")
            appendLine("Target   : ${s.target}")
            s.resolvedIp?.let { appendLine("Resolved : $it") }
            appendLine("Profile  : ${s.profile.displayName}")
            appendLine("Timeout  : ${_settings.value.timeoutMs} ms")
            appendLine("Threads  : ${_settings.value.maxConcurrent}")
            appendLine("Scanned  : ${s.scannedPorts}/${s.totalPorts} ports")
            appendLine("Elapsed  : ${s.elapsedMs} ms")
            appendLine("Open     : ${s.openCount}  Closed: ${s.closedPortsCount}")
            appendLine("Time     : ${java.text.SimpleDateFormat("dd MMM yyyy, HH:mm", java.util.Locale.getDefault()).format(java.util.Date())}")
            appendLine()
            if (s.openPorts.isEmpty()) {
                appendLine("No open ports found.")
            } else {
                appendLine("Open ports:")
                s.openPorts.forEach { p ->
                    val banner = p.banner?.let { "  | $it" } ?: ""
                    appendLine("  ${p.port}/tcp  ${p.serviceHint}  ${p.latencyMs}ms$banner")
                }
            }
        }
    }

    // ---- LAN discovery ----

    fun startLanDiscovery() {
        if (_lan.value.isRunning) return
        _lan.value = LanDiscoveryState(isRunning = true)
        lanJob = viewModelScope.launch {
            try {
                val ip = _localIp.value ?: withContext(Dispatchers.IO) {
                    NetworkUtils.localIpv4().also { _localIp.value = it }
                }
                if (ip == null) {
                    _lan.value = LanDiscoveryState(error = "No local IP found")
                    return@launch
                }
                val hosts = LanDiscovery.discoverLocalLan(ip) { checked, alive ->
                    _lan.update { it.copy(checked = checked, alive = alive) }
                }
                _lan.value = LanDiscoveryState(checked = 253, alive = hosts.size, hosts = hosts)
            } catch (e: Exception) {
                _lan.value = LanDiscoveryState(error = e.message ?: "Discovery failed")
            }
        }
    }

    fun stopLanDiscovery() {
        lanJob?.cancel()
        _lan.value = LanDiscoveryState()
    }

    fun resetLan() {
        lanJob?.cancel()
        _lan.value = LanDiscoveryState()
    }

    // ---- Reset ----

    fun reset() {
        scanJob?.cancel()
        _session.value = ScanSession(target = _session.value.target)
    }
}
