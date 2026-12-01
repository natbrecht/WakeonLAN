package com.example.wakeonlan

import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress

/**
 * Wake-on-LAN magic packet sender.
 *
 * The magic packet is a UDP broadcast frame containing:
 *   - 6 bytes of 0xFF
 *   - 16 repetitions of the target MAC address (6 bytes each)
 *   = 102 bytes total
 */
object WakeOnLan {

    /**
     * Sends a Wake-on-LAN magic packet.
     *
     * @param macAddress  Target MAC in format "AA:BB:CC:DD:EE:FF" or "AA-BB-CC-DD-EE-FF"
     * @param broadcastIp Broadcast IP address (e.g. "192.168.1.255")
     * @param port        UDP port (default: 9)
     * @return true if the packet was sent successfully, false otherwise
     */
    fun send(macAddress: String, broadcastIp: String, port: Int = 9): Boolean {
        return try {
            val macBytes = parseMac(macAddress)
            val magicPacket = buildMagicPacket(macBytes)
            val address = InetAddress.getByName(broadcastIp)

            DatagramSocket().use { socket ->
                socket.broadcast = true
                val packet = DatagramPacket(magicPacket, magicPacket.size, address, port)
                socket.send(packet)
            }
            true
        } catch (e: Exception) {
            e.printStackTrace()
            false
        }
    }

    /**
     * Parses a MAC address string into a 6-byte array.
     */
    private fun parseMac(mac: String): ByteArray {
        val parts = mac.uppercase().split(":", "-")
        require(parts.size == 6) { "MAC address must have 6 octets" }
        return parts.map { it.toInt(16).toByte() }.toByteArray()
    }

    /**
     * Builds the 102-byte magic packet.
     */
    private fun buildMagicPacket(macBytes: ByteArray): ByteArray {
        val packet = ByteArray(102)

        // First 6 bytes: 0xFF
        for (i in 0..5) {
            packet[i] = 0xFF.toByte()
        }

        // Repeat MAC address 16 times
        for (i in 0..15) {
            System.arraycopy(macBytes, 0, packet, 6 + i * 6, 6)
        }

        return packet
    }

    /**
     * Validates a MAC address format.
     */
    fun isValidMac(mac: String): Boolean {
        val regex = Regex("^([0-9A-Fa-f]{2}[:-]){5}[0-9A-Fa-f]{2}$")
        return regex.matches(mac.trim())
    }

    /**
     * Validates an IP address format.
     */
    fun isValidIp(ip: String): Boolean {
        return try {
            val parts = ip.trim().split(".")
            parts.size == 4 && parts.all { it.toIntOrNull() in 0..255 }
        } catch (e: Exception) {
            false
        }
    }

    /**
     * Validates a port number.
     */
    fun isValidPort(port: String): Boolean {
        val p = port.trim().toIntOrNull() ?: return false
        return p in 1..65535
    }
}
