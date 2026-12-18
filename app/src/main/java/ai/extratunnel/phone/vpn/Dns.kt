// SPDX-License-Identifier: AGPL-3.0-only
// SPDX-FileCopyrightText: 2026 ExtraTunnel (Someet Shende, Shivansh Dwivedi)
package ai.extratunnel.phone.vpn

/** A DNS query that arrived on the tunnel, with the addresses needed to answer it. */
data class DnsPacket(
    val v6: Boolean,
    val src: ByteArray,
    val dst: ByteArray,
    val srcPort: Int,
    val dstPort: Int,
    val dns: ByteArray,
    val name: String,
    val qtype: Int,
)

/**
 * The few bytes of IPv4, IPv6, UDP and DNS the DNS shield needs: read a query out of a tunnel packet, and wrap an
 * answer (forwarded, or a refusal made here) back into a packet for the tunnel. Pure Kotlin, unit-tested.
 */
object Dns {
    const val NXDOMAIN = 3

    fun parse(pkt: ByteArray, len: Int): DnsPacket? {
        if (len < 20) return null
        val version = (pkt[0].toInt() shr 4) and 0xF
        val udpOff: Int
        val v6: Boolean
        val src: ByteArray
        val dst: ByteArray
        if (version == 4) {
            val ihl = (pkt[0].toInt() and 0xF) * 4
            if (pkt[9].toInt() != 17 || len < ihl + 8) return null
            val frag = ((pkt[6].toInt() and 0x1F) shl 8) or (pkt[7].toInt() and 0xFF)
            if (frag != 0 || (pkt[6].toInt() and 0x20) != 0) return null
            src = pkt.copyOfRange(12, 16); dst = pkt.copyOfRange(16, 20); udpOff = ihl; v6 = false
        } else if (version == 6) {
            if (len < 48 || pkt[6].toInt() != 17) return null
            src = pkt.copyOfRange(8, 24); dst = pkt.copyOfRange(24, 40); udpOff = 40; v6 = true
        } else return null
        val sport = u16(pkt, udpOff)
        val dport = u16(pkt, udpOff + 2)
        val ulen = u16(pkt, udpOff + 4)
        if (dport != 53 || ulen < 8 + 12) return null
        val end = minOf(len, udpOff + ulen)
        val dns = pkt.copyOfRange(udpOff + 8, end)
        val q = question(dns) ?: return null
        return DnsPacket(v6, src, dst, sport, dport, dns, q.first, q.second)
    }

    /** The first question's name and type, or null if it isn't a plain query. */
    fun question(dns: ByteArray): Pair<String, Int>? {
        if (dns.size < 12) return null
        if ((dns[2].toInt() and 0x80) != 0) return null // a response, not a query
        if (u16(dns, 4) < 1) return null
        val (name, next) = readName(dns, 12) ?: return null
        if (next + 4 > dns.size) return null
        return name to u16(dns, next)
    }

    /** Reads a (possibly compressed) name. Returns the name and the offset just after it in the original place. */
    fun readName(b: ByteArray, start: Int): Pair<String, Int>? {
        val sb = StringBuilder()
        var i = start
        var end = -1
        var hops = 0
        while (true) {
            if (i >= b.size) return null
            val l = b[i].toInt() and 0xFF
            when {
                l == 0 -> { if (end < 0) end = i + 1; break }
                l and 0xC0 == 0xC0 -> {
                    if (i + 1 >= b.size || ++hops > 16) return null
                    if (end < 0) end = i + 2
                    i = ((l and 0x3F) shl 8) or (b[i + 1].toInt() and 0xFF)
                }
                else -> {
                    if (i + 1 + l > b.size) return null
                    if (sb.isNotEmpty()) sb.append('.')
                    for (k in 1..l) sb.append((b[i + k].toInt() and 0xFF).toChar())
                    i += l + 1
                }
            }
        }
        return sb.toString().lowercase() to end
    }

    /** A refusal for [query]: the same id and question, NXDOMAIN, no answers. */
    fun refuse(query: ByteArray, rcode: Int = NXDOMAIN): ByteArray {
        val (_, next) = readName(query, 12) ?: return query
        val qEnd = minOf(query.size, next + 4)
        val out = query.copyOfRange(0, qEnd)
        out[2] = (0x80 or (query[2].toInt() and 0x79)).toByte() // QR=1, keep opcode and RD, AA=0, TC=0
        out[3] = (0x80 or (rcode and 0xF)).toByte() // RA=1
        out[4] = 0; out[5] = 1 // QDCOUNT=1
        for (k in 6..11) out[k] = 0
        return out
    }

    /** Wraps [dnsReply] in IP+UDP addressed back to the asker of [q]. */
    fun wrap(q: DnsPacket, dnsReply: ByteArray): ByteArray {
        val udpLen = 8 + dnsReply.size
        return if (!q.v6) {
            val total = 20 + udpLen
            val p = ByteArray(total)
            p[0] = 0x45; p[1] = 0
            put16(p, 2, total); put16(p, 4, 0); p[6] = 0x40; p[7] = 0 // don't fragment
            p[8] = 64; p[9] = 17
            System.arraycopy(q.dst, 0, p, 12, 4); System.arraycopy(q.src, 0, p, 16, 4)
            put16(p, 10, checksum(p, 0, 20, 0))
            put16(p, 20, q.dstPort); put16(p, 22, q.srcPort); put16(p, 24, udpLen); put16(p, 26, 0) // UDP checksum optional on IPv4
            System.arraycopy(dnsReply, 0, p, 28, dnsReply.size)
            p
        } else {
            val total = 40 + udpLen
            val p = ByteArray(total)
            p[0] = 0x60
            put16(p, 4, udpLen); p[6] = 17; p[7] = 64
            System.arraycopy(q.dst, 0, p, 8, 16); System.arraycopy(q.src, 0, p, 24, 16)
            put16(p, 40, q.dstPort); put16(p, 42, q.srcPort); put16(p, 44, udpLen); put16(p, 46, 0)
            System.arraycopy(dnsReply, 0, p, 48, dnsReply.size)
            // IPv6 requires the UDP checksum, over a pseudo-header.
            var sum = 0L
            for (k in 8 until 40 step 2) sum += u16(p, k)
            sum += udpLen.toLong() + 17
            var c = checksum(p, 40, udpLen, sum)
            if (c == 0) c = 0xFFFF
            put16(p, 46, c)
            p
        }
    }

    fun checksum(b: ByteArray, off: Int, len: Int, initial: Long): Int {
        var sum = initial
        var i = off
        while (i + 1 < off + len) { sum += u16(b, i); i += 2 }
        if (i < off + len) sum += (b[i].toInt() and 0xFF) shl 8
        while (sum shr 16 != 0L) sum = (sum and 0xFFFF) + (sum shr 16)
        return (sum.inv() and 0xFFFF).toInt()
    }

    fun u16(b: ByteArray, i: Int) = ((b[i].toInt() and 0xFF) shl 8) or (b[i + 1].toInt() and 0xFF)
    private fun put16(b: ByteArray, i: Int, v: Int) { b[i] = (v shr 8).toByte(); b[i + 1] = v.toByte() }

    /** A query for [name] (used by the mDNS sweep and the tests). */
    fun query(id: Int, name: String, qtype: Int, unicastResponse: Boolean = false): ByteArray {
        val out = java.io.ByteArrayOutputStream()
        out.write(byteArrayOf((id shr 8).toByte(), id.toByte(), 0x01, 0x00, 0, 1, 0, 0, 0, 0, 0, 0))
        for (label in name.trimEnd('.').split('.')) { out.write(label.length); out.write(label.toByteArray()) }
        out.write(0)
        out.write(byteArrayOf((qtype shr 8).toByte(), qtype.toByte(), (if (unicastResponse) 0x80 else 0).toByte(), 1))
        return out.toByteArray()
    }

    /** The PTR targets in a response's answers (mDNS service discovery). */
    fun ptrAnswers(b: ByteArray): List<String> {
        if (b.size < 12) return emptyList()
        val qd = u16(b, 4); val an = u16(b, 6) + u16(b, 8) + u16(b, 10)
        var i = 12
        repeat(qd) { i = (readName(b, i) ?: return emptyList()).second + 4 }
        val out = mutableListOf<String>()
        repeat(an) {
            val (_, next) = readName(b, i) ?: return out
            if (next + 10 > b.size) return out
            val type = u16(b, next); val rdlen = u16(b, next + 8)
            val rd = next + 10
            if (type == 12) readName(b, rd)?.let { out += it.first }
            i = rd + rdlen
        }
        return out
    }
}
