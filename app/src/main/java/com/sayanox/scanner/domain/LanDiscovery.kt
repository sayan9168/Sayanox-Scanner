package com.sayanox.scanner.domain

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import java.net.InetSocketAddress
import java.net.Socket
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicInteger

/**
 * Discovers live hosts on the local /24 subnet without root:
 * a fast TCP "ping" probing a handful of common ports per host.
 */
object LanDiscovery {

    /** Ports used to decide a host is "alive". */
    private val ALIVE_PROBES = listOf(80, 443, 22, 445, 3389)

    private const val PER_HOST_TIMEOUT_MS = 400
    private const val MAX_CONCURRENT_HOSTS = 64

    /**
     * Scans the local /24 (derived from [localIpv4]) and returns
     * sorted IPs that answered at least one probe.
     */
    suspend fun discoverLocalLan(
        localIpv4: String?,
        onProgress: (checked: Int, alive: Int) -> Unit = { _, _ -> }
    ): List<String> {
        val base = localIpv4 ?: return emptyList()
        val parts = base.split(".")
        if (parts.size != 4) return emptyList()

        val prefix = "${parts[0]}.${parts[1]}.${parts[2]}."
        val targets = (1..254).map { prefix + it }.filter { it != base }

        return probeHosts(targets, onProgress)
    }

    /** Probes an explicit list of IPs concurrently. */
    suspend fun probeHosts(
        targets: List<String>,
        onProgress: (checked: Int, alive: Int) -> Unit = { _, _ -> }
    ): List<String> {
        val alive = ConcurrentHashMap.newKeySet<String>()
        val checked = AtomicInteger(0)

        coroutineScope {
            val sem = Semaphore(MAX_CONCURRENT_HOSTS)
            val jobs = targets.map { ip ->
                async(Dispatchers.IO) {
                    withPermit(sem) {
                        if (isAlive(ip)) alive.add(ip)
                        val c = checked.incrementAndGet()
                        onProgress(c, alive.size)
                    }
                }
            }
            jobs.awaitAll()
        }

        return alive.sortedWith(ipSorter)
    }

    private suspend fun isAlive(ip: String): Boolean {
        for (port in ALIVE_PROBES) {
            try {
                Socket().use { s ->
                    s.connect(InetSocketAddress(ip, port), PER_HOST_TIMEOUT_MS)
                    return true
                }
            } catch (_: Exception) {
                // try next probe port
            }
        }
        return false
    }

    /** Natural IP ordering: 192.168.1.10 < 192.168.1.100. */
    private val ipSorter = compareBy<String> { ip ->
        val octets = ip.split(".").mapNotNull { it.toIntOrNull() }
        if (octets.size == 4) (octets[0] shl 24) or (octets[1] shl 16) or (octets[2] shl 8) or octets[3]
        else Int.MAX_VALUE
    }
}
