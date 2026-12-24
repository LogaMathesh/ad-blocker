import app.adblocker.core.*

var failures = 0
fun check(name: String, ok: Boolean) { println((if (ok) "pass  " else "FAIL  ") + name); if (!ok) failures++ }

fun query(name: String, type: Int = 1): ByteArray {
    val out = java.io.ByteArrayOutputStream()
    out.write(byteArrayOf(0x12, 0x34, 1, 0, 0, 1, 0, 0, 0, 0, 0, 0))
    name.split('.').forEach { out.write(it.length); out.write(it.toByteArray()) }
    out.write(byteArrayOf(0, 0, type.toByte(), 0, 1))
    return out.toByteArray()
}

fun main(args: Array<String>) {
    val q = query("Ads.Example.COM", 28)
    val p = Dns.parseQuery(q)!!
    check("reads name in lower case", p.name == "ads.example.com")
    check("reads type", p.type == 28)
    check("rejects empty packet", Dns.parseQuery(ByteArray(0)) == null)
    check("survives every truncation", (0 until q.size).all { Dns.parseQuery(q.copyOf(it)) == null })
    check("rejects compression pointer in question", Dns.parseQuery(q.clone().also { it[12] = 0xc0.toByte() }) == null)
    val r = Dns.emptyReply(q, p, Dns.NXDOMAIN)
    check("refusal is NXDOMAIN and a response", r[3].toInt() and 15 == 3 && r[2].toInt() and 0x80 != 0)
    check("refusal matches its query", Dns.matches(q, p, r))
    check("a response is not a query", Dns.parseQuery(r) == null)
    check("wrong id is ignored", !Dns.matches(q, p, r.clone().also { it[0] = 9 }))
    val other = query("other.com"); val op = Dns.parseQuery(other)!!
    check("wrong question is ignored", !Dns.matches(q, p, Dns.emptyReply(other, op, 0)))
    check("extra records are dropped from refusal", run {
        val e = q.clone().also { it[11] = 1 } + ByteArray(11)
        Dns.emptyReply(e, Dns.parseQuery(e)!!, 3).let { it.size == q.size && it[11].toInt() == 0 }
    })

    val a = byteArrayOf(10, 0, 0, 1); val b = byteArrayOf(10, 0, 0, 2)
    val wire = UdpPacket(b, a, 53, 40000, ByteArray(0)).reply(q) // from a:40000 to b:53
    val u = UdpPacket.parse(wire, wire.size)!!
    check("packet round trip", u.source.contentEquals(a) && u.destination.contentEquals(b) && u.sourcePort == 40000 && u.destinationPort == 53 && u.payload.contentEquals(q))
    check("IP checksum verifies", UdpPacket.checksum(wire, 20) == 0)
    check("short packets rejected", (0 until wire.size).all { UdpPacket.parse(wire, it) == null })
    check("TCP rejected", UdpPacket.parse(wire.clone().also { it[9] = 6 }, wire.size) == null)

    val f = DomainFilter(DomainFilter.parse(sequenceOf("# note", "", "ads.com  # x", "0.0.0.0 hosts-style.net", "127.0.0.1 localhost")))
    check("list parsed", f.size == 2)
    check("blocks domain and subdomain", f.isBlocked("ads.com") && f.isBlocked("a.b.ads.com") && f.isBlocked("hosts-style.net"))
    check("does not block lookalike", !f.isBlocked("badads.com") && !f.isBlocked("ads.com.example.org"))
    f.userAllowed = setOf("ok.ads.com"); f.userBlocked = setOf("news.com", "bad.ok.ads.com")
    check("user allow beats list", !f.isBlocked("ok.ads.com") && f.isBlocked("ads.com"))
    check("user block works", f.isBlocked("cdn.news.com"))
    check("most specific user choice wins", f.isBlocked("bad.ok.ads.com"))

    f.blocklist = setOf("new.org")
    check("replacing the list takes effect", f.isBlocked("x.new.org") && !f.isBlocked("ads.com"))
    check("user choices survive a new list", f.isBlocked("cdn.news.com") && !f.isBlocked("ok.ads.com"))

    val real = DomainFilter(DomainFilter.parse(java.io.File(args[0]).readLines().asSequence()))
    check("Google ad hosts blocked", listOf("googleads.g.doubleclick.net", "pagead2.googlesyndication.com", "securepubads.g.doubleclick.net").all(real::isBlocked))
    check("everyday hosts allowed", listOf("www.google.com", "www.facebook.com", "inshorts.com", "fonts.gstatic.com", "play.googleapis.com", "unity3d.com").none(real::isBlocked))
    println("blocklist entries: ${real.size}; failures: $failures")
    if (failures > 0) kotlin.system.exitProcess(1)
}
