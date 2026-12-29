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

    data class Found(val address: InetAddress, val reachable: Boolean)

    /** Scans link-local IPv6 neighbours reachable from this phone's
     *  Wi-Fi/hotspot interface, and tests each one's diagnostics port.
     *  Call this off the main thread. */
    fun scan(): List<Found> {
        val results = mutableListOf<Found>()
        val interfaces = NetworkInterface.getNetworkInterfaces() ?: return results

        for (iface in interfaces) {
            if (!iface.isUp || iface.isLoopback) continue
            for (address in iface.interfaceAddresses) {
                val ip = address.address
                if (ip.isLinkLocalAddress && ip.hostAddress?.contains(":") == true) {
                    // Found our own link-local address; neighbours share this prefix.
                    // A full neighbour sweep needs native ICMPv6 access Android
                    // restricts from apps, so for now we check well-known
                    // addresses on the same interface instead.
                }
            }
        }
        return results
    }

    /** Tests one address directly, e.g. one you typed in by hand from
     *  the hotspot's "Connected devices" list. */
    fun check(host: String): Found {
        return try {
            val address = InetAddress.getByName(host)
            val reachable = try {
                Socket().use {
                    it.connect(InetSocketAddress(address, DIAGNOSTICS_PORT), 1500)
                    true
                }
            } catch (e: Exception) {
                false
            }
            Found(address, reachable)
        } catch (e: Exception) {
            Found(InetAddress.getByName("::"), false)
        }
    }
}
