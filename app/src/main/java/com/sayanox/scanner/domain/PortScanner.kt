package com.sayanox.scanner.domain

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import java.net.InetSocketAddress
import java.net.Socket
import java.net.SocketTimeoutException
import java.util.concurrent.atomic.AtomicInteger
import kotlin.system.measureTimeMillis

/**
 * High-performance, unprivileged TCP connect port scanner.
 *
 * Uses pure Java sockets — no root required.
 * Concurrent scanning with configurable parallelism, timeout
 * and optional service banner grabbing on open ports.
 */
class PortScanner(
    private val timeoutMs: Int = 800,
    private val maxConcurrent: Int = 64,
    private val grabBanners: Boolean = true
) {

    /**
     * Scans the given ports against [host] and emits progressive updates.
     */
    fun scan(
        host: String,
        ports: List<Int>
    ): Flow<ScanUpdate> = channelFlow {
        if (ports.isEmpty()) {
            send(ScanUpdate.Error("No ports to scan"))
            return@channelFlow
        }

        val total = ports.size
        val scanned = AtomicInteger(0)
        val closedCount = AtomicInteger(0)
        val openResults = mutableListOf<PortResult>()
        val startTime = System.currentTimeMillis()

        send(ScanUpdate.Started(total))

        val semaphore = Semaphore(maxConcurrent)

        coroutineScope {
            val jobs = ports.map { port ->
                async(Dispatchers.IO) {
                    if (!isActive) return@async null

                    semaphore.withPermit {
                        val result = probePort(host, port)
                        val scannedNow = scanned.incrementAndGet()
                        if (result.isOpen) {
                            synchronized(openResults) {
                                openResults.add(result)
                            }
                        } else {
                            closedCount.incrementAndGet()
                        }

                        val elapsed = System.currentTimeMillis() - startTime
                        val rate = if (elapsed > 0) scannedNow * 1000f / elapsed else 0f
                        val snapshot = synchronized(openResults) {
                            openResults.sortedBy { it.port }.toList()
                        }

                        send(
                            ScanUpdate.Progress(
                                scanned = scannedNow,
                                total = total,
                                openPorts = snapshot,
                                closedCount = closedCount.get(),
                                rate = rate,
                                elapsedMs = elapsed
                            )
                        )
                        result
                    }
                }
            }
            jobs.awaitAll()
        }

        val elapsed = System.currentTimeMillis() - startTime
        val finalOpen = synchronized(openResults) { openResults.sortedBy { it.port }.toList() }
        send(
            ScanUpdate.Completed(
                openPorts = finalOpen,
                closedCount = closedCount.get(),
                elapsedMs = elapsed,
                rate = if (elapsed > 0) total * 1000f / elapsed else 0f
            )
        )
    }

    private suspend fun probePort(host: String, port: Int): PortResult = withContext(Dispatchers.IO) {
        var latency = -1L
        var banner: String? = null
        val isOpen = try {
            Socket().use { socket ->
                latency = measureTimeMillis {
                    socket.connect(InetSocketAddress(host, port), timeoutMs)
                }
                if (grabBanners) {
                    banner = grabBanner(host, port, socket)
                }
            }
            true
        } catch (_: SocketTimeoutException) {
            false
        } catch (_: Exception) {
            false
        }
        PortResult(
            port = port,
            isOpen = isOpen,
            latencyMs = if (isOpen) latency else -1,
            banner = if (isOpen) banner else null
        )
    }

    /**
     * Best-effort service banner grab from an already-connected socket.
     * HTTP-like ports get a lightweight HEAD probe; chatter protocols are read directly.
     */
    private fun grabBanner(host: String, port: Int, socket: Socket): String? {
        val sendsProbe = port in HTTP_PORTS || port == REDIS_PORT
        val shouldRead = sendsProbe || port in SPEAK_FIRST_PORTS
        if (!shouldRead) return null

        return try {
            socket.soTimeout = BANNER_TIMEOUT_MS
            val out = socket.getOutputStream()
            when {
                port in HTTP_PORTS -> {
                    out.write(
                        "HEAD / HTTP/1.0\r\nHost: $host\r\nConnection: close\r\n\r\n"
                            .toByteArray(Charsets.US_ASCII)
                    )
                    out.flush()
                }
                port == REDIS_PORT -> {
                    out.write("PING\r\n".toByteArray(Charsets.US_ASCII))
                    out.flush()
                }
            }
            val input = socket.getInputStream()
            val buf = ByteArray(256)
            val n = input.read(buf)
            if (n > 0) sanitizeBanner(String(buf, 0, n, Charsets.US_ASCII)) else null
        } catch (_: Exception) {
            null
        }
    }

    private fun sanitizeBanner(raw: String): String? {
        val printable = buildString(raw.length) {
            for (c in raw) {
                if (c.code in 32..126) append(c) else append(' ')
            }
        }
        val cleaned = printable
            .replace(Regex("\\s+"), " ")
            .trim()
        return if (cleaned.length >= 4) cleaned.take(80) else null
    }

    private companion object {
        const val BANNER_TIMEOUT_MS = 400
        const val REDIS_PORT = 6379

        /** Ports that speak HTTP — we send a tiny HEAD request first. */
        val HTTP_PORTS = setOf(
            80, 81, 591, 3000, 5000, 8000, 8008, 8080, 8081, 8088, 8888, 9000, 9090, 9200
        )

        /** Ports where the server sends a banner immediately after connect. */
        val SPEAK_FIRST_PORTS = setOf(21, 22, 23, 25, 110, 143, 3306, 5900)
    }
}

sealed class ScanUpdate {
    data class Started(val totalPorts: Int) : ScanUpdate()
    data class Progress(
        val scanned: Int,
        val total: Int,
        val openPorts: List<PortResult>,
        val closedCount: Int,
        val rate: Float,
        val elapsedMs: Long
    ) : ScanUpdate()
    data class Completed(
        val openPorts: List<PortResult>,
        val closedCount: Int,
        val elapsedMs: Long,
        val rate: Float
    ) : ScanUpdate()
    data class Error(val message: String) : ScanUpdate()
}
