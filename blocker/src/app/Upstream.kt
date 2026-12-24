package app.adblocker

import android.util.Log
import app.adblocker.core.Dns
import app.adblocker.core.DnsQuestion
import java.io.DataInputStream
import java.io.IOException
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.Socket
import java.net.SocketTimeoutException

/** Forwards allowed lookups to the DNS servers of the network the phone is really using. */
class Upstream(
    private val protectUdp: (DatagramSocket) -> Boolean,
    private val protectTcp: (Socket) -> Boolean,
) {
    @Volatile var servers: List<InetAddress> = emptyList()
    @Volatile private var lastGood: InetAddress? = null

    fun resolve(query: ByteArray, q: DnsQuestion): ByteArray? = try {
        udp(query, q)?.let { (server, answer) ->
            if (Dns.isTruncated(answer)) tcp(server, query, q) ?: answer else answer
        }
    } catch (e: IOException) {
        Log.d(TAG, "lookup failed: $e")
        null
    }

    /**
     * Asks the server that answered last, then the others at short intervals until one replies.
     * Networks do list dead servers, and waiting each one out makes apps give up first.
     */
    private fun udp(query: ByteArray, q: DnsQuestion): Pair<InetAddress, ByteArray>? =
        DatagramSocket().use { s ->
            protectUdp(s)
            val order = servers.sortedByDescending { it == lastGood }.take(3)
            val buffer = ByteArray(MAX_ANSWER)
            val start = System.nanoTime()
            var asked = 0
            while (true) {
                val elapsed = ((System.nanoTime() - start) / 1_000_000L).toInt()
                if (elapsed >= TIMEOUT_MS) {
                    Log.d(TAG, "no answer from $order")
                    return null
                }
                if (asked < order.size && elapsed >= asked * STAGGER_MS) {
                    val server = order[asked++]
                    try {
                        s.send(DatagramPacket(query, query.size, server, 53))
                    } catch (e: IOException) {
                        Log.d(TAG, "cannot reach DNS server $server: $e")
                    }
                    continue
                }
                s.soTimeout = (if (asked < order.size) asked * STAGGER_MS else TIMEOUT_MS) - elapsed
                val p = DatagramPacket(buffer, buffer.size)
                try {
                    s.receive(p)
                } catch (_: SocketTimeoutException) {
                    continue
                }
                val answer = buffer.copyOf(p.length)
                if (p.port == 53 && p.address in order && Dns.matches(query, q, answer)) {
                    lastGood = p.address
                    return p.address to answer
                }
            }
            @Suppress("UNREACHABLE_CODE") null
        }

    private fun tcp(server: InetAddress, query: ByteArray, q: DnsQuestion): ByteArray? = try {
        Socket().use { s ->
            s.bind(null) // creates the descriptor so it can be protected before connecting
            protectTcp(s)
            s.connect(InetSocketAddress(server, 53), TIMEOUT_MS)
            s.soTimeout = TIMEOUT_MS
            s.getOutputStream().write(byteArrayOf((query.size ushr 8).toByte(), query.size.toByte()) + query)
            val input = DataInputStream(s.getInputStream())
            val answer = ByteArray(input.readUnsignedShort()).also(input::readFully)
            answer.takeIf { it.size <= MAX_ANSWER && Dns.matches(query, q, it) }
        }
    } catch (_: IOException) {
        null
    }

    companion object {
        private const val TAG = "AdBlocker"
        private const val TIMEOUT_MS = 4500 // just under the 5 s Android itself waits
        private const val STAGGER_MS = 300
        const val MAX_ANSWER = 8192
    }
}
