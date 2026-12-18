// SPDX-License-Identifier: AGPL-3.0-only
// SPDX-FileCopyrightText: 2026 ExtraTunnel (Someet Shende, Shivansh Dwivedi)
package ai.extratunnel.phone.cloud

import ai.extratunnel.phone.BuildConfig
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.security.MessageDigest
import java.util.zip.GZIPInputStream

class CloudError(val status: Int, val code: String, message: String) : Exception(message) {
    /** The route does not exist on this server yet, or the server says the feature is not switched on. */
    val notLive: Boolean get() = (status == 404 && code == "not_found") || code in setOf("sms_unavailable", "mail_not_configured", "intel_not_ready")
}

data class PhoneStart(val challengeId: String, val delivery: String, val devCode: String?)
data class PhoneVerify(val token: String, val needsProfile: Boolean)
data class Me(val name: String?, val email: String?, val emailVerified: Boolean, val phone: String?)
data class NumberIntel(val score: Int, val reports: Int, val label: String?)
/** The cloud feed, split: [domains] are phishing, malware and scam domains; [trackers] are the tracker entries. */
data class IntelList(val version: String?, val domains: List<String>, val trackers: List<String> = emptyList())
data class BreachResult(val available: Boolean, val reason: String?, val hits: List<BreachHit>)
data class Device(val id: String, val existing: Boolean)
data class BreachHit(val name: String, val date: String, val dataClasses: List<String>, val accounts: Long?)

/**
 * The ExtraTunnel Cloud client (cloud/AUTH.md): phone and email sign-in, the intel feeds and the breach check.
 * Plain HttpURLConnection and org.json, like the rest of the app. Every call is direct and short-timed.
 */
class CloudApi(private val base: String = BuildConfig.API_BASE, private val token: () -> String? = { null }) {
    var connectTimeoutMs = 6000
    var readTimeoutMs = 10000

    fun phoneStart(e164: String): PhoneStart {
        val j = post("/v1/auth/phone/start", JSONObject().put("phone", e164), auth = false)
        return PhoneStart(j.getString("challenge_id"), j.optString("delivery", "sms"), j.optString("dev_code").ifBlank { null })
    }

    fun phoneVerify(challengeId: String, code: String): PhoneVerify {
        val j = post("/v1/auth/phone/verify", JSONObject().put("challenge_id", challengeId).put("code", code), auth = false)
        return PhoneVerify(j.getString("token"), j.optBoolean("needs_profile", true))
    }

    /** Saves the name and email and sends the email code. Returns the dev code when the server gives one (test accounts). */
    fun profile(name: String, email: String): String? {
        val j = post("/v1/auth/profile", JSONObject().put("name", name).put("email", email))
        return j.optString("dev_code").ifBlank { null }
    }

    fun emailVerify(code: String): Boolean = post("/v1/auth/email/verify", JSONObject().put("code", code)).let {
        it.optBoolean("email_verified", it.optBoolean("verified", false))
    }

    fun emailResend() { post("/v1/auth/email/resend", JSONObject()) }

    fun logout() { post("/v1/auth/logout", JSONObject()) }

    /** Deletes the account and everything the server holds for it (Play's account-deletion rule). */
    fun deleteMe() { read(open("DELETE", "/v1/me", auth = true)) }

    /** Registers this phone (or finds it again by [installId]). Returns the device id. */
    fun registerDevice(model: String, os: String, appVersion: String, name: String, installId: String): Device {
        val j = post("/v1/devices", JSONObject().put("platform", "android").put("model", model).put("os", os)
            .put("app_version", appVersion).put("name", name).put("install_id", installId))
        val d = j.optJSONObject("device") ?: j
        return Device(d.getString("id"), j.optBoolean("existing", d.optBoolean("existing", false)))
    }

    /** Sends check results and the score only: never messages, contacts, call logs or app lists. */
    fun posture(deviceId: String, checks: Map<String, String>, score: Int) {
        val c = JSONObject()
        checks.forEach { (k, v) -> c.put(k, v) }
        post("/v1/devices/" + URLEncoder.encode(deviceId, "UTF-8") + "/posture", JSONObject().put("checks", c).put("score", score))
    }

    fun me(): Me {
        val j = get("/v1/me")
        val u = j.optJSONObject("user") ?: j
        return Me(u.optString("name").ifBlank { null }, u.optString("email").ifBlank { null },
            u.optBoolean("email_verified", false), u.optString("phone").ifBlank { null })
    }

    /**
     * The full intel blocklist (a gzip file of "<domain> <category>" lines). Returns null when the list has not
     * changed since [since] (304).
     */
    fun domains(since: String?): IntelList? {
        val q = if (since.isNullOrBlank()) "" else "?since=" + URLEncoder.encode(since, "UTF-8")
        val c = open("GET", "/v1/intel/domains$q", auth = false)
        if (!since.isNullOrBlank()) c.setRequestProperty("If-None-Match", "\"$since\"")
        val code = c.responseCode
        if (code == 304) return null
        if (code !in 200..299) throw error(c, code)
        val raw = java.io.BufferedInputStream(c.inputStream)
        raw.mark(2)
        val gz = raw.read() == 0x1f && raw.read() == 0x8b
        raw.reset()
        val stream = if (gz) GZIPInputStream(raw) else raw
        var version = c.getHeaderField("x-intel-version") ?: c.getHeaderField("ETag")?.trim('"', 'W', '/')
        val out = ArrayList<String>(48_000)
        val trackers = ArrayList<String>(4_000)
        stream.bufferedReader().useLines { lines ->
            for (line in lines) {
                val t = line.trim()
                if (t.isEmpty()) continue
                if (t.startsWith("#")) {
                    if (version == null && t.startsWith("# version:")) version = t.substringAfter(':').trim()
                    continue
                }
                val d = t.substringBefore(' ').substringBefore('\t').lowercase()
                val category = t.substring(d.length).trim().lowercase()
                if (d.contains('.')) { if (category == "tracker") trackers += d else out += d }
            }
        }
        return IntelList(version, out, trackers)
    }

    fun number(e164: String): NumberIntel {
        val j = get("/v1/intel/number/" + URLEncoder.encode(e164, "UTF-8"), auth = false)
        return NumberIntel(j.optInt("score", 0), j.optInt("reports", 0), j.optString("label").ifBlank { null })
    }

    /** [category] is scam, spam, telemarketing, fraud or safe. */
    fun reportNumber(e164: String, category: String) {
        post("/v1/intel/number/report", JSONObject().put("e164", e164).put("category", category))
    }

    /** Checks the account's own verified email. */
    fun breaches(): BreachResult {
        val j = post("/v1/breach/email", JSONObject())
        if (!j.optBoolean("available", true)) return BreachResult(false, j.optString("reason").ifBlank { null }, emptyList())
        val arr = j.optJSONArray("breaches") ?: JSONArray()
        return BreachResult(true, null, (0 until arr.length()).map { i ->
            val b = arr.getJSONObject(i)
            val classes = b.optJSONArray("data_classes") ?: b.optJSONArray("DataClasses") ?: JSONArray()
            BreachHit(
                b.optString("name", b.optString("Name")), b.optString("date", b.optString("BreachDate")),
                (0 until classes.length()).map { classes.getString(it) },
                if (b.has("accounts")) b.optLong("accounts") else if (b.has("PwnCount")) b.optLong("PwnCount") else null,
            )
        })
    }

    // ---- plumbing ---------------------------------------------------------------------------------------------

    private fun open(method: String, path: String, auth: Boolean): HttpURLConnection {
        val c = URL(base.trimEnd('/') + path).openConnection() as HttpURLConnection
        c.requestMethod = method
        c.connectTimeout = connectTimeoutMs
        c.readTimeout = readTimeoutMs
        c.useCaches = false
        c.setRequestProperty("Accept", "application/json")
        c.setRequestProperty("User-Agent", "ExtraTunnel-Android/${BuildConfig.VERSION_NAME}")
        if (auth) token()?.let { c.setRequestProperty("Authorization", "Bearer $it") }
        return c
    }

    private fun get(path: String, auth: Boolean = true): JSONObject = read(open("GET", path, auth))

    private fun post(path: String, body: JSONObject, auth: Boolean = true): JSONObject {
        val c = open("POST", path, auth)
        c.doOutput = true
        c.setRequestProperty("Content-Type", "application/json")
        c.outputStream.use { it.write(body.toString().toByteArray()) }
        return read(c)
    }

    private fun read(c: HttpURLConnection): JSONObject {
        val code = try { c.responseCode } catch (e: IOException) { throw e }
        if (code !in 200..299) throw error(c, code)
        val text = c.inputStream.bufferedReader().use { it.readText() }
        return if (text.isBlank()) JSONObject() else JSONObject(text)
    }

    private fun error(c: HttpURLConnection, code: Int): CloudError {
        val text = runCatching { c.errorStream?.bufferedReader()?.use { it.readText() } }.getOrNull().orEmpty()
        val e = runCatching { JSONObject(text).optJSONObject("error") }.getOrNull()
        return CloudError(code, e?.optString("code") ?: "http_$code", e?.optString("message")?.ifBlank { null } ?: "The server said $code.")
    }
}

/**
 * Have I Been Pwned's Pwned Passwords, with k-anonymity: only the first 5 hex characters of the password's SHA-1
 * leave the phone; the match against the returned suffixes happens here.
 */
object PwnedPasswords {
    fun sha1Hex(s: String): String = MessageDigest.getInstance("SHA-1").digest(s.toByteArray(Charsets.UTF_8))
        .joinToString("") { "%02X".format(it) }

    /** How many times it appears in known breaches (0 = not found). */
    fun count(password: String): Int {
        val h = sha1Hex(password)
        val c = URL("https://api.pwnedpasswords.com/range/${h.take(5)}").openConnection() as HttpURLConnection
        c.connectTimeout = 6000
        c.readTimeout = 8000
        c.setRequestProperty("Add-Padding", "true")
        c.setRequestProperty("User-Agent", "ExtraTunnel-Android")
        if (c.responseCode != 200) throw IOException("Pwned Passwords said ${c.responseCode}")
        return match(h, c.inputStream.bufferedReader().use { it.readText() })
    }

    fun match(sha1: String, body: String): Int {
        val suffix = sha1.uppercase().drop(5)
        for (line in body.lineSequence()) {
            val i = line.indexOf(':')
            if (i == 35 && line.regionMatches(0, suffix, 0, 35, ignoreCase = true)) return line.substring(i + 1).trim().toIntOrNull() ?: 0
        }
        return 0
    }
}
