// SPDX-License-Identifier: AGPL-3.0-only
// SPDX-FileCopyrightText: 2026 ExtraTunnel (Someet Shende, Shivansh Dwivedi)
package ai.extratunnel.phone.core

import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.Proxy
import java.net.URL
import java.security.MessageDigest
import java.util.Base64

/** The gateway answered with an error (`{"error", "code"}` and a 4xx status). */
class GatewayError(val status: Int, val code: String, message: String) : Exception(message) {
    val unpaired get() = status == 401 && (code == "unpaired" || code.isEmpty())
}

/** The gateway could not be reached at all (no answer, wrong Wi-Fi, computer asleep). */
class Unreachable(cause: Throwable) : IOException(cause.message, cause)

/**
 * The `/phone/v1` routes over plain HttpURLConnection, so the app carries no HTTP library.
 * Always direct (no proxy), so the app's own calls never go through the tunnel it controls.
 * [base] is the gateway's base address: http on this network (sent through [LanHttp], which refuses any address
 * that isn't private), or https for a computer elsewhere.
 */
class PhoneApi(private val base: String, private val token: String? = null) {
    var connectTimeoutMs = 4000
    var readTimeoutMs = 8000

    fun hello(): JSONObject = JSONObject(call("GET", "/phone/v1/hello", null, auth = false))

    fun pair(code: String, name: String, model: String): PairResult {
        val body = JSONObject().put("code", code).put("name", name).put("platform", "android").put("model", model)
        return PairResult.parse(call("POST", "/phone/v1/pair", body, auth = false))
    }

    /** `name` is extra: the contract's body is `{}`. A gateway that ignores it loses nothing. */
    fun connect(name: String?): Status {
        val body = JSONObject()
        if (!name.isNullOrBlank()) body.put("name", name)
        return Status.parse(call("POST", "/phone/v1/connect", body))
    }

    fun disconnect(): Status = Status.parse(call("POST", "/phone/v1/disconnect", JSONObject()))

    fun status(after: Long): Status = Status.parse(call("GET", "/phone/v1/status?after=$after", null))

    fun unpair() { call("DELETE", "/phone/v1/device", null) }

    fun caPem(): String = call("GET", "/phone/v1/ca.pem", null, auth = false)

    private fun callLan(method: String, path: String, body: JSONObject?, auth: Boolean): String = callLanImpl(base, token, method, path, body, auth)

    private fun call(method: String, path: String, body: JSONObject?, auth: Boolean = true): String {
        if (base.startsWith("http://", ignoreCase = true)) return callLan(method, path, body, auth)
        val url = URL(base.trimEnd('/') + path)
        val conn = try {
            url.openConnection(Proxy.NO_PROXY) as HttpURLConnection
        } catch (e: IOException) {
            throw Unreachable(e)
        }
        try {
            conn.requestMethod = method
            conn.connectTimeout = connectTimeoutMs
            conn.readTimeout = readTimeoutMs
            conn.useCaches = false
            conn.instanceFollowRedirects = false
            conn.setRequestProperty("Accept", "application/json")
            conn.setRequestProperty("User-Agent", "ExtraTunnel-Android/${ai.extratunnel.phone.BuildConfig.VERSION_NAME}")
            if (auth && token != null) conn.setRequestProperty("Authorization", "Bearer $token")
            if (body != null) {
                val bytes = body.toString().toByteArray(Charsets.UTF_8)
                conn.doOutput = true
                conn.setRequestProperty("Content-Type", "application/json")
                conn.setFixedLengthStreamingMode(bytes.size)
                conn.outputStream.use { it.write(bytes) }
            }
            val status = conn.responseCode
            if (status in 200..299) {
                return conn.inputStream.use { it.readBytes().toString(Charsets.UTF_8) }
            }
            val text = conn.errorStream?.use { it.readBytes().toString(Charsets.UTF_8) }
            val err = ApiErrorBody.parse(text)
            val message = err?.error?.takeIf { it.isNotBlank() } ?: "The computer answered with an error ($status)."
            throw GatewayError(status, err?.code ?: "", message)
        } catch (e: GatewayError) {
            throw e
        } catch (e: IOException) {
            throw Unreachable(e)
        } finally {
            conn.disconnect()
        }
    }
}

/** The same call over plain http, for a computer on this network only (see [LanHttp]). */
private fun PhoneApi.callLanImpl(base: String, token: String?, method: String, path: String, body: JSONObject?, auth: Boolean): String {
    val headers = linkedMapOf("Accept" to "application/json", "User-Agent" to "ExtraTunnel-Android/${ai.extratunnel.phone.BuildConfig.VERSION_NAME}")
    if (auth && token != null) headers["Authorization"] = "Bearer $token"
    val bytes = body?.toString()?.toByteArray(Charsets.UTF_8)
    if (bytes != null) headers["Content-Type"] = "application/json"
    val r = try {
        LanHttp.request(base.trimEnd('/') + path, method, headers, bytes, connectTimeoutMs, readTimeoutMs)
    } catch (e: IOException) {
        throw Unreachable(e)
    }
    if (r.status in 200..299) return r.body
    val err = ApiErrorBody.parse(r.body)
    val message = err?.error?.takeIf { it.isNotBlank() } ?: "The computer answered with an error (${r.status})."
    throw GatewayError(r.status, err?.code ?: "", message)
}

object Certificates {
    /** The DER bytes inside a PEM certificate, or null. */
    fun derFromPem(pem: String): ByteArray? {
        val begin = pem.indexOf("-----BEGIN CERTIFICATE-----")
        val end = pem.indexOf("-----END CERTIFICATE-----")
        if (begin < 0 || end < begin) return null
        val b64 = pem.substring(begin + 27, end).filter { !it.isWhitespace() }
        return try { Base64.getDecoder().decode(b64) } catch (e: IllegalArgumentException) { null }
    }

    fun sha256Hex(bytes: ByteArray): String =
        MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }

    /** SHA-256 of the certificate in a PEM, as lower-case hex (what `ca.sha256` and the QR's `fp` hold). */
    fun pemSha256(pem: String): String? = derFromPem(pem)?.let { sha256Hex(it) }
}

/** Where the PAC file is: the `pac_url` from pairing, made absolute and carrying the token (`?t=`). */
object PacUrl {
    fun resolve(pacUrl: String, base: String, token: String): String {
        var url = pacUrl.trim()
        if (url.isEmpty()) url = "/phone/v1/proxy.pac"
        if (url.startsWith("/")) url = base.trimEnd('/') + url
        val hasToken = PairLink.parseQuery(url.substringAfter('?', "")).containsKey("t")
        if (!hasToken) url += (if (url.contains('?')) "&" else "?") + "t=" + java.net.URLEncoder.encode(token, "UTF-8")
        return url
    }
}
