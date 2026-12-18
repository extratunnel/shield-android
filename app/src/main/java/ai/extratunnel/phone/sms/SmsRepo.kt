// SPDX-License-Identifier: AGPL-3.0-only
// SPDX-FileCopyrightText: 2026 ExtraTunnel (Someet Shende, Shivansh Dwivedi)
package ai.extratunnel.phone.sms

import ai.extratunnel.phone.defaults.Contacts
import ai.extratunnel.phone.guard.Phones
import ai.extratunnel.phone.scam.Blocklist
import ai.extratunnel.phone.shield.Shield
import android.Manifest
import android.content.ContentValues
import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Telephony
import java.util.concurrent.ConcurrentHashMap

data class SmsThread(
    val threadId: Long,
    val address: String,
    val name: String?,
    val snippet: String,
    val date: Long,
    val unread: Int,
    val verdict: SmsVerdict?,
) {
    val title: String get() = name ?: address
    val blocked: Boolean get() = verdict?.folder == SmsFolder.BLOCKED
    val flagged: Boolean get() = (verdict?.score ?: 0) >= 30
}

data class SmsMessage(
    val id: Long,
    val threadId: Long,
    val address: String,
    val body: String,
    val date: Long,
    val incoming: Boolean,
    val type: Int,
    val status: Int,
    val read: Boolean,
    val mms: Boolean = false,
    val images: List<Uri> = emptyList(),
    val pendingMms: Boolean = false,
)

/**
 * The Telephony provider, which the default messages app owns: read threads and messages, write what arrives
 * and what is sent, mark read. Plus what ExtraTunnel remembers about each text (its verdict at arrival), the
 * senders you trusted, and the ones you blocked (shared with the call shield's block list).
 */
object SmsRepo {
    private val verdicts = ConcurrentHashMap<Long, SmsVerdict>()

    fun canRead(c: Context) = c.checkSelfPermission(Manifest.permission.READ_SMS) == PackageManager.PERMISSION_GRANTED

    private fun flags(c: Context) = c.getSharedPreferences("sms_flags", Context.MODE_PRIVATE)

    fun trusted(c: Context): Set<String> = flags(c).getStringSet("trusted", emptySet())!!.toSet()

    fun setTrusted(c: Context, address: String, on: Boolean) {
        val k = key(c, address)
        val s = trusted(c).let { if (on) it + k else it - k }
        flags(c).edit().putStringSet("trusted", s).apply()
        verdicts.clear()
    }

    fun isBlockedSender(c: Context, address: String): Boolean = key(c, address) in Shield.prefs.blockedNumbers

    fun blockSender(c: Context, address: String) {
        Shield.prefs.blockedNumbers = Shield.prefs.blockedNumbers + key(c, address)
        verdicts.clear()
    }

    /** Numbers as E.164 so "+91 98…" and "098…" match; sender IDs stay as they are. */
    fun key(c: Context, address: String): String =
        if (address.count { it.isDigit() } >= 6 && address.none { it.isLetter() }) Phones.e164(c, address) ?: address else address.trim()

    /** Stores the verdict given when a text arrived (it knew whether the link was new to this phone). */
    fun remember(c: Context, id: Long, v: SmsVerdict) {
        if (v.score < 30) return
        flags(c).edit().putString("m:$id", "${v.score}\t${v.category ?: ""}\t${v.reasons.joinToString("\u001f")}").apply()
    }

    fun verdict(c: Context, id: Long, address: String, body: String): SmsVerdict = verdicts.getOrPut(id) {
        val v = SmsClassifier.classify(
            body, address, Contacts.name(c, address) != null,
            blocked = { h -> Blocklist.matchIn(h, PAGE_LISTS)?.let(Blocklist::label) },
            trustedSender = key(c, address) in trusted(c), blockedSender = isBlockedSender(c, address),
        )
        val stored = flags(c).getString("m:$id", null)?.split('\t')
        if (stored != null && stored.size == 3 && (stored[0].toIntOrNull() ?: 0) > v.score && key(c, address) !in trusted(c)) {
            v.copy(score = stored[0].toInt(), reasons = (stored[2].split('\u001f') + v.reasons).filter { it.isNotBlank() }.distinct(), category = stored[1].ifBlank { v.category })
        } else v
    }

    fun forget() = verdicts.clear()

    // ---- reading ---------------------------------------------------------------------------------------------

    fun threads(c: Context): List<SmsThread> {
        if (!canRead(c)) return emptyList()
        data class Acc(val id: Long, val address: String, val body: String, val date: Long, var unread: Int, val incoming: Boolean, var lastIncoming: Pair<Long, String>?)
        val map = LinkedHashMap<Long, Acc>()
        runCatching {
            c.contentResolver.query(
                Telephony.Sms.CONTENT_URI,
                arrayOf(Telephony.Sms._ID, Telephony.Sms.THREAD_ID, Telephony.Sms.ADDRESS, Telephony.Sms.BODY, Telephony.Sms.DATE, Telephony.Sms.TYPE, Telephony.Sms.READ),
                null, null, Telephony.Sms.DATE + " DESC LIMIT 4000",
            )?.use { cur ->
                while (cur.moveToNext()) {
                    val tid = cur.getLong(1)
                    val incoming = cur.getInt(5) == Telephony.Sms.MESSAGE_TYPE_INBOX
                    val a = map.getOrPut(tid) { Acc(cur.getLong(0), cur.getString(2) ?: "", cur.getString(3) ?: "", cur.getLong(4), 0, incoming, null) }
                    if (incoming && cur.getInt(6) == 0) a.unread++
                    if (incoming && a.lastIncoming == null) a.lastIncoming = cur.getLong(0) to (cur.getString(3) ?: "")
                }
            }
        }
        val out = map.map { (tid, a) ->
            val v = a.lastIncoming?.let { (id, body) -> verdict(c, id, a.address, body) }
            SmsThread(tid, a.address, Contacts.name(c, a.address), a.body, a.date, a.unread, v)
        }.toMutableList()
        // Picture messages: threads that have only MMS, and newer MMS snippets.
        runCatching {
            c.contentResolver.query(Telephony.Mms.CONTENT_URI, arrayOf(Telephony.Mms._ID, Telephony.Mms.THREAD_ID, Telephony.Mms.DATE, Telephony.Mms.READ, Telephony.Mms.MESSAGE_BOX),
                null, null, Telephony.Mms.DATE + " DESC LIMIT 300")?.use { cur ->
                val seen = HashSet<Long>()
                while (cur.moveToNext()) {
                    val tid = cur.getLong(1)
                    if (!seen.add(tid)) continue
                    val date = cur.getLong(2) * 1000
                    val i = out.indexOfFirst { it.threadId == tid }
                    if (i >= 0) { if (date > out[i].date) out[i] = out[i].copy(snippet = "Picture message", date = date) }
                    else {
                        val addr = mmsAddress(c, cur.getLong(0)) ?: continue
                        out += SmsThread(tid, addr, Contacts.name(c, addr), "Picture message", date, if (cur.getInt(3) == 0) 1 else 0, null)
                    }
                }
            }
        }
        return out.sortedByDescending { it.date }
    }

    fun messages(c: Context, threadId: Long): List<SmsMessage> {
        if (!canRead(c)) return emptyList()
        val out = ArrayList<SmsMessage>()
        runCatching {
            c.contentResolver.query(
                Telephony.Sms.CONTENT_URI,
                arrayOf(Telephony.Sms._ID, Telephony.Sms.ADDRESS, Telephony.Sms.BODY, Telephony.Sms.DATE, Telephony.Sms.TYPE, Telephony.Sms.STATUS, Telephony.Sms.READ),
                Telephony.Sms.THREAD_ID + "=?", arrayOf(threadId.toString()), Telephony.Sms.DATE + " ASC",
            )?.use { cur ->
                while (cur.moveToNext()) {
                    val type = cur.getInt(4)
                    out += SmsMessage(cur.getLong(0), threadId, cur.getString(1) ?: "", cur.getString(2) ?: "", cur.getLong(3),
                        type == Telephony.Sms.MESSAGE_TYPE_INBOX, type, cur.getInt(5), cur.getInt(6) != 0)
                }
            }
        }
        runCatching {
            c.contentResolver.query(Telephony.Mms.CONTENT_URI, arrayOf(Telephony.Mms._ID, Telephony.Mms.DATE, Telephony.Mms.MESSAGE_BOX, Telephony.Mms.READ, Telephony.Mms.MESSAGE_TYPE),
                Telephony.Mms.THREAD_ID + "=?", arrayOf(threadId.toString()), null)?.use { cur ->
                while (cur.moveToNext()) {
                    val id = cur.getLong(0)
                    val pending = cur.getInt(4) == 130 // m-notification-ind: not downloaded yet
                    val (text, images) = if (pending) "" to emptyList() else mmsParts(c, id)
                    val box = cur.getInt(2)
                    out += SmsMessage(id, threadId, mmsAddress(c, id) ?: "", text, cur.getLong(1) * 1000, box == Telephony.Mms.MESSAGE_BOX_INBOX,
                        0, 0, cur.getInt(3) != 0, mms = true, images = images, pendingMms = pending)
                }
            }
        }
        return out.sortedBy { it.date }
    }

    private fun mmsParts(c: Context, id: Long): Pair<String, List<Uri>> {
        val texts = mutableListOf<String>()
        val images = mutableListOf<Uri>()
        runCatching {
            c.contentResolver.query(Uri.parse("content://mms/part"), arrayOf("_id", "ct", "text"), "mid=?", arrayOf(id.toString()), null)?.use { cur ->
                while (cur.moveToNext()) {
                    val ct = cur.getString(1) ?: continue
                    when {
                        ct.startsWith("image/") -> images += Uri.parse("content://mms/part/" + cur.getLong(0))
                        ct == "text/plain" -> cur.getString(2)?.let { texts += it }
                    }
                }
            }
        }
        return texts.joinToString("\n") to images
    }

    private fun mmsAddress(c: Context, id: Long): String? = runCatching {
        c.contentResolver.query(Uri.parse("content://mms/$id/addr"), arrayOf("address", "type"), null, null, null)?.use { cur ->
            var any: String? = null
            while (cur.moveToNext()) {
                val a = cur.getString(0) ?: continue
                if (a == "insert-address-token") continue
                if (cur.getInt(1) == 137) return@use a // from
                if (any == null) any = a
            }
            any
        }
    }.getOrNull()

    fun threadFor(c: Context, address: String): Long = runCatching { Telephony.Threads.getOrCreateThreadId(c, address) }.getOrDefault(-1L)

    fun addressOf(c: Context, threadId: Long): String? = runCatching {
        c.contentResolver.query(Telephony.Sms.CONTENT_URI, arrayOf(Telephony.Sms.ADDRESS), Telephony.Sms.THREAD_ID + "=?", arrayOf(threadId.toString()), Telephony.Sms.DATE + " DESC LIMIT 1")?.use {
            if (it.moveToFirst()) it.getString(0) else null
        }
    }.getOrNull()

    // ---- writing ---------------------------------------------------------------------------------------------

    fun insertIncoming(c: Context, address: String, body: String, sent: Long, subId: Int): Uri? = runCatching {
        c.contentResolver.insert(Telephony.Sms.Inbox.CONTENT_URI, ContentValues().apply {
            put(Telephony.Sms.ADDRESS, address)
            put(Telephony.Sms.BODY, body)
            put(Telephony.Sms.DATE, System.currentTimeMillis())
            put(Telephony.Sms.DATE_SENT, sent)
            put(Telephony.Sms.READ, 0)
            put(Telephony.Sms.SEEN, 0)
            put(Telephony.Sms.TYPE, Telephony.Sms.MESSAGE_TYPE_INBOX)
            if (subId >= 0) put(Telephony.Sms.SUBSCRIPTION_ID, subId)
        })
    }.getOrNull()

    fun insertOutgoing(c: Context, address: String, body: String): Uri? = runCatching {
        c.contentResolver.insert(Telephony.Sms.Outbox.CONTENT_URI, ContentValues().apply {
            put(Telephony.Sms.ADDRESS, address)
            put(Telephony.Sms.BODY, body)
            put(Telephony.Sms.DATE, System.currentTimeMillis())
            put(Telephony.Sms.READ, 1)
            put(Telephony.Sms.SEEN, 1)
            put(Telephony.Sms.TYPE, Telephony.Sms.MESSAGE_TYPE_OUTBOX)
            put(Telephony.Sms.STATUS, Telephony.Sms.STATUS_PENDING)
        })
    }.getOrNull()

    fun setType(c: Context, uri: Uri, type: Int) {
        runCatching { c.contentResolver.update(uri, ContentValues().apply { put(Telephony.Sms.TYPE, type) }, null, null) }
    }

    fun setStatus(c: Context, uri: Uri, status: Int) {
        runCatching { c.contentResolver.update(uri, ContentValues().apply { put(Telephony.Sms.STATUS, status) }, null, null) }
    }

    fun markRead(c: Context, threadId: Long) {
        val v = ContentValues().apply { put(Telephony.Sms.READ, 1); put(Telephony.Sms.SEEN, 1) }
        runCatching { c.contentResolver.update(Telephony.Sms.CONTENT_URI, v, Telephony.Sms.THREAD_ID + "=? AND " + Telephony.Sms.READ + "=0", arrayOf(threadId.toString())) }
        runCatching { c.contentResolver.update(Telephony.Mms.CONTENT_URI, ContentValues().apply { put(Telephony.Mms.READ, 1); put(Telephony.Mms.SEEN, 1) }, Telephony.Mms.THREAD_ID + "=? AND " + Telephony.Mms.READ + "=0", arrayOf(threadId.toString())) }
    }

    fun deleteThread(c: Context, threadId: Long) {
        runCatching { c.contentResolver.delete(Uri.withAppendedPath(Telephony.Threads.CONTENT_URI, threadId.toString()), null, null) }
    }

    val PAGE_LISTS = setOf(Blocklist.PHISHING, Blocklist.INTEL, Blocklist.TEST)
}
