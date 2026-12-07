package com.sayanox.scanner.util

import java.net.Inet4Address
import java.net.InetAddress
import java.net.NetworkInterface
import java.util.regex.Pattern

object NetworkUtils {

    private val IPV4_PATTERN = Pattern.compile(
        "^((25[0-5]|2[0-4][0-9]|[01]?[0-9][0-9]?)\\.){3}(25[0-5]|2[0-4][0-9]|[01]?[0-9][0-9]?)$"
    )

    fun isValidIPv4(ip: String): Boolean = IPV4_PATTERN.matcher(ip).matches()

    fun isValidHostnameOrIp(input: String): Boolean {
        if (input.isBlank()) return false
        if (isValidIPv4(input)) return true
        // Basic hostname check
        return input.matches(Regex("^[a-zA-Z0-9]([a-zA-Z0-9\\-]{0,61}[a-zA-Z0-9])?(\\.[a-zA-Z0-9]([a-zA-Z0-9\\-]{0,61}[a-zA-Z0-9])?)*$"))
    }

    /**
     * Best-effort resolve. Returns original string on failure.
     */
    fun resolveHost(host: String): String {
        return try {
            InetAddress.getByName(host).hostAddress ?: host
        } catch (_: Exception) {
            host
        }
    }

    /** Resolves with DNS timing. Returns null on failure. */
    fun resolveWithLatency(host: String): Pair<String, Long>? = try {
        val start = System.nanoTime()
        val addr = InetAddress.getByName(host)
        val dnsMs = (System.nanoTime() - start) / 1_000_000
        (addr.hostAddress ?: host) to dnsMs
    } catch (_: Exception) {
        null
    }

    /** First non-loopback IPv4 of this device, or null. */
    fun localIpv4(): String? = try {
        NetworkInterface.getNetworkInterfaces()?.toList()
            ?.filter { it.isUp && !it.isLoopback }
            ?.flatMap { it.inetAddresses.toList() }
            ?.filterIsInstance<Inet4Address>()
            ?.firstOrNull { !it.isLoopbackAddress && !it.isLinkLocalAddress }
            ?.hostAddress
    } catch (_: Exception) {
        null
    }

    /** Guess gateway by assuming .1 on the device's /24 subnet. Best-effort only. */
    fun guessGateway(): String? {
        val ip = localIpv4() ?: return null
        val parts = ip.split(".")
        if (parts.size != 4) return null
        return "${parts[0]}.${parts[1]}.${parts[2]}.1"
    }

    /** /24 CIDR for the local IPv4, e.g. "192.168.1.0/24". */
    fun localSubnetCidr(): String? {
        val ip = localIpv4() ?: return null
        val parts = ip.split(".")
        if (parts.size != 4) return null
        return "${parts[0]}.${parts[1]}.${parts[2]}.0/24"
    }
}
