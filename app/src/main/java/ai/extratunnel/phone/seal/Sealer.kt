// SPDX-License-Identifier: AGPL-3.0-only
// SPDX-FileCopyrightText: 2026 ExtraTunnel (Someet Shende, Shivansh Dwivedi)
package ai.extratunnel.phone.seal

import org.json.JSONArray
import org.json.JSONObject

/**
 * The stand-ins and what they stand for. The same detail always gets the same stand-in (the text is compared
 * exactly, as on the desktop: "Rajesh" and "RAJESH" are two), so an answer that mentions ⟦NAME_1⟧ twice is restored
 * to the same person both times, today or next week. Pure: [SealStore] keeps it encrypted on the phone.
 */
class SealVault {
    data class Entry(val handle: String, val type: String, val text: String, val firstSeen: Long)

    private val byKey = LinkedHashMap<String, Entry>()
    private val byHandle = HashMap<String, Entry>()
    private val counters = HashMap<String, Int>()

    val size: Int get() = byHandle.size

    private fun key(type: String, text: String) = type + "\u0000" + text

    /** The handle for (type, text), made on first sight. The flag says whether it is new. */
    fun handleFor(type: SealType, text: String, now: Long = System.currentTimeMillis()): Pair<String, Boolean> {
        byKey[key(type.tag, text)]?.let { return it.handle to false }
        val n = (counters[type.tag] ?: 0) + 1
        counters[type.tag] = n
        val e = Entry("${type.tag}_$n", type.tag, text, now)
        byKey[key(type.tag, text)] = e
        byHandle[e.handle] = e
        return e.handle to true
    }

    fun lookup(handle: String): String? = byHandle[handle]?.text

    fun entries(): List<Entry> = byHandle.values.sortedBy { it.firstSeen }

    fun clear() { byKey.clear(); byHandle.clear(); counters.clear() }

    /** Forgets the oldest stand-ins past [max]; their numbers are not reused. */
    fun trim(max: Int) {
        if (byHandle.size <= max) return
        entries().take(byHandle.size - max).forEach { e -> byHandle.remove(e.handle); byKey.remove(key(e.type, e.text)) }
    }

    fun toJson(): String = JSONObject()
        .put("v", 1)
        .put("counters", JSONObject().apply { counters.forEach { (k, v) -> put(k, v) } })
        .put("entries", JSONArray().apply { entries().forEach { e -> put(JSONObject().put("h", e.handle).put("t", e.type).put("x", e.text).put("s", e.firstSeen)) } })
        .toString()

    companion object {
        fun fromJson(s: String?): SealVault {
            val v = SealVault()
            if (s.isNullOrBlank()) return v
            val o = JSONObject(s)
            o.optJSONObject("counters")?.let { c -> c.keys().forEach { k -> v.counters[k] = c.getInt(k) } }
            val a = o.optJSONArray("entries") ?: JSONArray()
            for (i in 0 until a.length()) {
                val e = a.getJSONObject(i)
                val en = Entry(e.getString("h"), e.getString("t"), e.getString("x"), e.optLong("s"))
                v.byHandle[en.handle] = en
                v.byKey[v.key(en.type, en.text)] = en
                val num = en.handle.substringAfterLast('_').toIntOrNull() ?: 0
                if (num > (v.counters[en.type] ?: 0)) v.counters[en.type] = num
            }
            return v
        }
    }
}

/** One detail that was sealed: where it was in the original, the stand-in, and where the stand-in is in the output. */
data class Sealed(val finding: Finding, val original: String, val handle: String, val outStart: Int, val outEnd: Int)

data class SealResult(val input: String, val text: String, val items: List<Sealed>) {
    val count: Int get() = items.size
    /** "2 emails, 1 card number" style counts by plain label, most first. */
    fun summary(): List<Pair<String, Int>> = items.groupingBy { it.finding.label() }.eachCount().entries.sortedByDescending { it.value }.map { it.key to it.value }
}

data class RestoreResult(val text: String, val restored: Int, val unknown: List<String>)

object Sealer {
    const val OPEN = "⟦"
    const val CLOSE = "⟧"
    private val tags = SealType.entries.joinToString("|") { it.tag }
    /** ⟦NAME_1⟧, plus the forms models sometimes write back: [NAME_1], ⟦ NAME_1 ⟧, and the bare NAME_1. */
    private val handleRx = Regex("""⟦\s*((?:$tags)_\d+)\s*⟧|\[\[?\s*((?:$tags)_\d+)\s*]]?|(?<![A-Za-z0-9_])((?:$tags)_\d+)(?![A-Za-z0-9_])""")

    fun handleText(h: String) = OPEN + h + CLOSE

    fun seal(text: String, vault: SealVault, findings: List<Finding> = Detect.scan(text)): SealResult {
        val out = StringBuilder(text.length + findings.size * 8)
        val items = ArrayList<Sealed>(findings.size)
        var i = 0
        for (f in findings) {
            if (f.start < i) continue
            out.append(text, i, f.start)
            val original = text.substring(f.start, f.end)
            val h = vault.handleFor(f.type, original).first
            val start = out.length
            out.append(handleText(h))
            items += Sealed(f, original, h, start, out.length)
            i = f.end
        }
        out.append(text, i, text.length)
        return SealResult(text, out.toString(), items)
    }

    /** Puts the real details back into an answer. Stand-ins this phone never made are left as they are. */
    fun restore(text: String, vault: SealVault): RestoreResult {
        var n = 0
        val unknown = LinkedHashSet<String>()
        val out = handleRx.replace(text) { m ->
            val h = m.groups[1]?.value ?: m.groups[2]?.value ?: m.groups[3]!!.value
            val real = vault.lookup(h)
            if (real == null) { if (m.groups[3] == null) unknown += h; m.value } else { n++; real }
        }
        return RestoreResult(out, n, unknown.toList())
    }

    /** True when the text holds at least one stand-in, so "Restore" makes sense. */
    fun hasHandles(text: String): Boolean = handleRx.containsMatchIn(text)
}
