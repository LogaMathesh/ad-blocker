package app.adblocker.core

/** The single question carried by a DNS query. [end] is the offset just past it. */
class DnsQuestion(val name: String, val type: Int, val end: Int)

/** Just enough of the DNS wire format to read a question and refuse it. */
object Dns {
    const val SERVFAIL = 2
    const val NXDOMAIN = 3
    private const val HEADER = 12

    /** Returns null for anything that is not a plain one-question query. */
    fun parseQuery(b: ByteArray): DnsQuestion? =
        if (b.size > HEADER && b[2].toInt() and 0x80 == 0) question(b) else null

    private fun question(b: ByteArray): DnsQuestion? {
        if (b.size <= HEADER || u16(b, 4) != 1) return null
        val name = StringBuilder()
        var i = HEADER
        while (true) {
            if (i >= b.size) return null
            val len = b[i].toInt() and 0xff
            i++
            if (len == 0) break
            if (len > 63 || i + len > b.size) return null
            if (name.isNotEmpty()) name.append('.')
            for (j in i until i + len) name.append((b[j].toInt() and 0xff).toChar().lowercaseChar())
            i += len
        }
        if (i + 4 > b.size) return null
        return DnsQuestion(name.toString(), u16(b, i), i + 4)
    }

    /** An answer with no records, carrying [rcode]. */
    fun emptyReply(query: ByteArray, q: DnsQuestion, rcode: Int): ByteArray {
        val r = query.copyOf(q.end)
        r[2] = ((query[2].toInt() and 0x79) or 0x80).toByte() // response; keep opcode and RD
        r[3] = (0x80 or rcode).toByte()                       // recursion available + rcode
        for (i in 6 until HEADER) r[i] = 0                    // no answer/authority/additional
        return r
    }

    /** True when [response] has the same id and question as [query], so stray packets are ignored. */
    fun matches(query: ByteArray, q: DnsQuestion, response: ByteArray): Boolean {
        if (response.size < HEADER || response[2].toInt() and 0x80 == 0) return false
        if (query[0] != response[0] || query[1] != response[1]) return false
        val rq = question(response) ?: return false
        return rq.name == q.name && rq.type == q.type
    }

    fun isTruncated(response: ByteArray) = response[2].toInt() and 0x02 != 0

    private fun u16(b: ByteArray, i: Int) =
        ((b[i].toInt() and 0xff) shl 8) or (b[i + 1].toInt() and 0xff)
}
