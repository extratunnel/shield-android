// SPDX-License-Identifier: AGPL-3.0-only
// SPDX-FileCopyrightText: 2026 ExtraTunnel (Someet Shende, Shivansh Dwivedi)
package ai.extratunnel.phone.sms

/** The fields of an MMS M-Notification.ind that a messages app needs to store it and fetch it later. */
data class MmsNotification(
    val transactionId: String?,
    val from: String?,
    val contentLocation: String?,
    val size: Long?,
    val expirySeconds: Long?,
    val expiryAbsolute: Boolean,
    val messageType: Int?,
)

/**
 * A small reader for the WSP-encoded MMS headers (OMA-MMS-ENC) in a WAP push. Every header is a field byte
 * (high bit set) and a value whose first byte says its shape: 0-30 = that many bytes follow, 31 = a uintvar
 * length follows, 32-127 = a null-terminated string, 128-255 = a one-byte short integer. That is enough to read
 * the fields we need and skip the rest safely. Pure, so it is unit-tested.
 */
object WapPdu {
    private const val MESSAGE_TYPE = 0x8C
    private const val TRANSACTION_ID = 0x98
    private const val FROM = 0x89
    private const val CONTENT_LOCATION = 0x83
    private const val MESSAGE_SIZE = 0x8E
    private const val EXPIRY = 0x88

    fun parseNotification(pdu: ByteArray): MmsNotification? {
        var i = 0
        var type: Int? = null; var tid: String? = null; var from: String? = null; var loc: String? = null
        var size: Long? = null; var exp: Long? = null; var expAbs = false
        fun u8(at: Int) = pdu[at].toInt() and 0xFF
        fun text(at: Int): Pair<String, Int> {
            var j = at
            if (u8(j) == 0x7F) j++ // quote
            val start = j
            while (j < pdu.size && pdu[j].toInt() != 0) j++
            return String(pdu, start, j - start, Charsets.UTF_8) to (j + 1)
        }
        fun uintvar(at: Int): Pair<Long, Int> {
            var v = 0L; var j = at
            while (j < pdu.size) { val b = u8(j); v = (v shl 7) or (b and 0x7F).toLong(); j++; if (b and 0x80 == 0) break }
            return v to j
        }
        /** Where the value at [at] ends. */
        fun skip(at: Int): Int {
            val b = u8(at)
            return when {
                b <= 30 -> at + 1 + b
                b == 31 -> uintvar(at + 1).let { (len, j) -> j + len.toInt() }
                b < 128 -> text(at).second
                else -> at + 1
            }
        }
        fun longInt(at: Int): Long { val n = u8(at); var v = 0L; for (k in 1..n) v = (v shl 8) or u8(at + k).toLong(); return v }
        return runCatching {
            while (i < pdu.size) {
                val field = u8(i)
                if (field and 0x80 == 0) { i = text(i).second; i = skip(i); continue } // an application header: name then value
                val v = i + 1
                if (v >= pdu.size) break
                when (field) {
                    MESSAGE_TYPE -> type = u8(v)
                    TRANSACTION_ID -> tid = text(v).first
                    CONTENT_LOCATION -> loc = text(v).first
                    MESSAGE_SIZE -> size = if (u8(v) <= 30) longInt(v) else (u8(v) and 0x7F).toLong()
                    FROM -> {
                        // Value-length, then 0x80 address-present + encoded string, or 0x81 insert-address.
                        val (len, start) = if (u8(v) == 31) uintvar(v + 1).let { it.first.toInt() to it.second } else u8(v) to v + 1
                        if (len > 0 && u8(start) == 0x80) {
                            var s = start + 1
                            // An encoded string may carry its own value-length and charset first.
                            if (u8(s) <= 31) { s = if (u8(s) == 31) uintvar(s + 1).second else s + 1; if (u8(s) >= 0x80) s++ }
                            from = text(s).first.substringBefore("/TYPE=")
                        }
                    }
                    EXPIRY -> {
                        val start = if (u8(v) == 31) uintvar(v + 1).second else v + 1
                        expAbs = u8(start) == 0x80
                        exp = longInt(start + 1)
                    }
                }
                i = skip(v)
            }
            MmsNotification(tid, from, loc, size, exp, expAbs, type)
        }.getOrNull()?.takeIf { it.contentLocation != null || it.transactionId != null }
    }

    /** A WAP push carries the MMS headers after its own: find where M-Message-Type starts. */
    fun mmsHeaders(push: ByteArray): ByteArray {
        val at = (0 until push.size - 1).firstOrNull { (push[it].toInt() and 0xFF) == MESSAGE_TYPE && (push[it + 1].toInt() and 0xFF) in 0x80..0x9F }
        return if (at == null || at == 0) push else push.copyOfRange(at, push.size)
    }
}
