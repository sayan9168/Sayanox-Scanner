package com.sayanox.scanner.domain

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * One saved entry of a finished (or stopped) scan — powers the History feature.
 */
data class ScanHistoryEntry(
    val timestampMs: Long,
    val target: String,
    val profileName: String,
    val totalPorts: Int,
    val elapsedMs: Long,
    val openPorts: List<Int>
) {
    val openCount: Int get() = openPorts.size

    fun formattedTime(): String =
        SimpleDateFormat("dd MMM yyyy, HH:mm", Locale.getDefault()).format(Date(timestampMs))

    fun openPortsPreview(max: Int = 8): String {
        if (openPorts.isEmpty()) return "none"
        val shown = openPorts.take(max).joinToString(", ")
        return if (openPorts.size > max) "$shown +${openPorts.size - max}" else shown
    }

    fun buildReport(): String = buildString {
        appendLine("SAYANOX // SCAN REPORT")
        appendLine("======================")
        appendLine("Target   : $target")
        appendLine("Profile  : $profileName")
        appendLine("Scanned  : $totalPorts ports")
        appendLine("Elapsed  : ${elapsedMs} ms")
        appendLine("Open     : $openCount")
        appendLine("Time     : ${formattedTime()}")
        if (openPorts.isNotEmpty()) {
            appendLine()
            appendLine("Open ports:")
            openPorts.forEach { appendLine("  $it/tcp") }
        }
    }
}
