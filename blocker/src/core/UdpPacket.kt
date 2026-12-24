package app.adblocker.core

/** One IPv4 UDP packet read from the VPN interface. */
class UdpPacket(
    val source: ByteArray,
    val destination: ByteArray,
    val sourcePort: Int,
    val destinationPort: Int,
    val payload: ByteArray,
) {
    /** Wraps [data] in a packet going back to whoever sent this one. */
    fun reply(data: ByteArray): ByteArray {
        val total = IP_HEADER + UDP_HEADER + data.size
        val p = ByteArray(total)
        p[0] = 0x45
        put16(p, 2, total)
        put16(p, 6, 0x4000) // don't fragment
        p[8] = 64
        p[9] = UDP
        destination.copyInto(p, 12)
        source.copyInto(p, 16)
        put16(p, 10, checksum(p, IP_HEADER))
        put16(p, 20, destinationPort)
        put16(p, 22, sourcePort)
        put16(p, 24, UDP_HEADER + data.size)
        // The UDP checksum stays 0, which IPv4 defines as "not used".
        data.copyInto(p, IP_HEADER + UDP_HEADER)
        return p
    }

    companion object {
        private const val IP_HEADER = 20
        private const val UDP_HEADER = 8
        private const val UDP: Byte = 17
        const val MAX_PAYLOAD_OVERHEAD = IP_HEADER + UDP_HEADER

        fun parse(b: ByteArray, length: Int): UdpPacket? {
            if (length < IP_HEADER || (b[0].toInt() and 0xf0) != 0x40) return null
            val ip = (b[0].toInt() and 0x0f) * 4
            if (ip < IP_HEADER || length < ip + UDP_HEADER || b[9] != UDP) return null
            if (get16(b, 6) and 0x3fff != 0) return null // a fragment
            val udpLength = get16(b, ip + 4)
            if (udpLength < UDP_HEADER || ip + udpLength > length) return null
            return UdpPacket(
                b.copyOfRange(12, 16), b.copyOfRange(16, 20),
                get16(b, ip), get16(b, ip + 2),
                b.copyOfRange(ip + UDP_HEADER, ip + udpLength),
            )
        }

        fun checksum(b: ByteArray, length: Int): Int {
            var sum = 0
            for (i in 0 until length step 2) sum += get16(b, i)
            while (sum > 0xffff) sum = (sum and 0xffff) + (sum ushr 16)
            return sum.inv() and 0xffff
        }

        private fun get16(b: ByteArray, i: Int) =
            ((b[i].toInt() and 0xff) shl 8) or (b[i + 1].toInt() and 0xff)

        private fun put16(b: ByteArray, i: Int, v: Int) {
            b[i] = (v ushr 8).toByte()
            b[i + 1] = v.toByte()
        }
    }
}
