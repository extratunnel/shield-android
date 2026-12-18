// SPDX-License-Identifier: AGPL-3.0-only
// SPDX-FileCopyrightText: 2026 ExtraTunnel (Someet Shende, Shivansh Dwivedi)
package ai.extratunnel.phone.core

import org.json.JSONArray
import org.json.JSONObject

/** The answers of the phone routes (app/PHONES.md, "Phone routes" and "The status"). Missing fields get safe defaults. */

data class Counts(val requests: Long = 0, val kept: Long = 0, val blocked: Long = 0, val passed: Long = 0)

data class GatewayInfo(
    val name: String = "",
    val kind: String = "computer",
    val stance: String = "",
    val stanceName: String = "",
    val sandbox: Boolean = false,
)

data class CertificateInfo(val sha256: String = "", val seenTrusted: Boolean = false)

data class Event(val n: Long, val ts: Long, val app: String, val host: String, val verdict: String, val kept: Long)

data class Skipped(val host: String, val why: String)

data class Status(
    val connected: Boolean = false,
    val since: Long = 0,
    val now: Long = 0,
    val state: String = "off",
    val headline: String = "",
    val sub: String = "",
    val gateway: GatewayInfo = GatewayInfo(),
    val certificate: CertificateInfo = CertificateInfo(),
    val session: Counts = Counts(),
    val today: Counts = Counts(),
    val events: List<Event> = emptyList(),
    val last: Long = 0,
    val skipped: List<Skipped> = emptyList(),
) {
    companion object {
        fun parse(text: String): Status = from(JSONObject(text))

        fun from(o: JSONObject): Status {
            val events = ArrayList<Event>()
            o.optJSONArray("events")?.forEachObject { e ->
                events += Event(
                    n = e.optLong("n"), ts = e.optLong("ts"), app = e.str("app", ""),
                    host = e.str("host", ""), verdict = e.str("verdict", ""), kept = e.optLong("kept"),
                )
            }
            val skipped = ArrayList<Skipped>()
            o.optJSONArray("skipped")?.forEachObject { s -> skipped += Skipped(s.str("host", ""), s.str("why", "")) }
            val connected = o.optBoolean("connected", false)
            return Status(
                connected = connected,
                since = o.optLong("since"),
                now = o.optLong("now"),
                state = o.str("state", if (connected) "on" else "off").ifEmpty { "off" },
                headline = o.str("headline", ""),
                sub = o.str("sub", ""),
                gateway = gatewayFrom(o.optJSONObject("gateway")),
                certificate = o.optJSONObject("certificate")?.let {
                    CertificateInfo(Fingerprint.normalise(it.str("sha256", "")), it.optBoolean("seen_trusted", false))
                } ?: CertificateInfo(),
                session = countsFrom(o.optJSONObject("session")),
                today = countsFrom(o.optJSONObject("today")),
                events = events.sortedBy { it.n },
                last = o.optLong("last", events.maxOfOrNull { it.n } ?: 0),
                skipped = skipped,
            )
        }

        fun gatewayFrom(g: JSONObject?): GatewayInfo = if (g == null) GatewayInfo() else GatewayInfo(
            name = g.str("name", ""), kind = g.str("kind", "computer"), stance = g.str("stance", ""),
            stanceName = g.str("stance_name", ""), sandbox = g.optBoolean("sandbox", false),
        )

        fun countsFrom(c: JSONObject?): Counts = if (c == null) Counts() else
            Counts(c.optLong("requests"), c.optLong("kept"), c.optLong("blocked"), c.optLong("passed"))
    }

    /** Newest requests across polls: the old list plus the new events, by number, at most [max], newest last. */
    fun mergeEvents(previous: List<Event>, max: Int = 20): List<Event> {
        val byN = LinkedHashMap<Long, Event>()
        for (e in previous) byN[e.n] = e
        for (e in events) byN[e.n] = e
        return byN.values.sortedBy { it.n }.takeLast(max)
    }
}

/** What `POST /phone/v1/pair` answers. */
data class PairResult(
    val deviceId: String,
    val token: String,
    val gateway: GatewayInfo,
    val caPem: String,
    val caSha256: String,
    val caName: String,
    val pacUrl: String,
    val proxyHost: String,
    val proxyPort: Int,
) {
    companion object {
        fun parse(text: String): PairResult {
            val o = JSONObject(text)
            val ca = o.optJSONObject("ca") ?: JSONObject()
            val proxy = o.optJSONObject("proxy") ?: JSONObject()
            return PairResult(
                deviceId = o.str("device_id", ""),
                token = o.getString("token"),
                gateway = Status.gatewayFrom(o.optJSONObject("gateway")),
                caPem = ca.str("pem", ""),
                caSha256 = Fingerprint.normalise(ca.str("sha256", "")),
                caName = ca.str("name", "ExtraTunnel"),
                pacUrl = o.str("pac_url", ""),
                proxyHost = proxy.str("host", ""),
                proxyPort = proxy.optInt("port", 0),
            )
        }
    }
}

/** `{"error": "<plain sentence>", "code": "<word>"}`. */
data class ApiErrorBody(val error: String, val code: String) {
    companion object {
        fun parse(text: String?): ApiErrorBody? = try {
            val o = JSONObject(text ?: "")
            ApiErrorBody(o.str("error", ""), o.str("code", ""))
        } catch (e: Exception) { null }
    }
}

/** optString, except that a JSON null is "missing" (org.json would turn it into the text "null"). */
internal fun JSONObject.str(key: String, default: String = ""): String =
    if (!has(key) || isNull(key)) default else optString(key, default)

private inline fun JSONArray.forEachObject(block: (JSONObject) -> Unit) {
    for (i in 0 until length()) optJSONObject(i)?.let(block)
}
