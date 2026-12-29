package com.s1companion.app

import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.NetworkInterface
import java.net.Socket

/** Looks for the scooter's screen on the current Wi-Fi hotspot and checks
 *  whether its diagnostics port answers. This only detects the device;
 *  it does not yet read any data from it. */
object Scooter {

    const val DIAGNOSTICS_PORT = 50005

    data class Found(val address: String, val reachable: Boolean)

    /** Finds this phone's own IPv4 address on its active Wi-Fi/hotspot
     *  interface, e.g. "192.168.43.1". Returns null if none is found. */
    fun ownAddress(): String? {
        val interfaces = NetworkInterface.getNetworkInterfaces() ?: return null
        for (iface in interfaces) {
            if (!iface.isUp || iface.isLoopback) continue
            for (address in iface.interfaceAddresses) {
                val ip = address.address
                val text = ip.hostAddress ?: continue
                if (!text.contains(":") && !ip.isLoopbackAddress &&
                    (text.startsWith("192.168.") || text.startsWith("10.") ||
                     text.startsWith("172."))
                ) {
                    return text
                }
            }
        }
        return null
    }

    /** Tests every address 1-254 on the given /24 network (e.g. base
     *  "192.168.43") for an open diagnostics port, a few at a time.
     *  Call this off the main thread. Reports progress via onEach. */
    fun scanSubnet(base: String, onEach: (Int, Int) -> Unit): List<Found> {
        val found = mutableListOf<Found>()
        val threads = mutableListOf<Thread>()
        val lock = Any()
        var done = 0

        for (last in 1..254) {
            val address = "$base.$last"
            val thread = Thread {
                val result = check(address)
                synchronized(lock) {
                    if (result.reachable) found.add(result)
                    done++
                    onEach(done, 254)
                }
            }
            threads.add(thread)
        }

        // Run in small batches so we don't open 254 sockets at once.
        for (group in threads.chunked(24)) {
            group.forEach { it.start() }
            group.forEach { it.join() }
        }
        return found
    }

    /** Tests one address directly. */
    fun check(host: String): Found {
        return try {
            val address = InetAddress.getByName(host)
            val reachable = try {
                Socket().use {
                    it.connect(InetSocketAddress(address, DIAGNOSTICS_PORT), 300)
                    true
                }
            } catch (e: Exception) {
                false
            }
            Found(host, reachable)
        } catch (e: Exception) {
            Found(host, false)
        }
    }
}
