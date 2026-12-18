// SPDX-License-Identifier: AGPL-3.0-only
// SPDX-FileCopyrightText: 2026 ExtraTunnel (Someet Shende, Shivansh Dwivedi)
package ai.extratunnel.phone.core

import java.net.URI
import java.net.URLDecoder

/**
 * The pairing code, the link in the QR code and a typed-in gateway address (app/PHONES.md, "The pairing code").
 *
 *   extratunnel://pair?v=1&gw=<base address>&code=<8 characters>&name=<computer name>&fp=<SHA-256 hex>
 */
object PairCode {
    /** No 0/O, 1/I/L: the letters people mix up are not in the code. */
    const val ALPHABET = "ABCDEFGHJKMNPQRSTUVWXYZ23456789"
    const val LENGTH = 8

    /** Upper case, with dashes, spaces and dots the user typed taken out. Not checked: see [isValid]. */
    fun normalise(input: String): String =
        input.uppercase().filter { !it.isWhitespace() && it != '-' && it != '‐' && it != '–' && it != '—' && it != '.' && it != '_' }

    fun isValid(code: String): Boolean = code.length == LENGTH && code.all { it in ALPHABET }

    /** What is wrong with a typed code, in a plain sentence, or null when it is fine. */
    fun problem(input: String): String? {
        val code = normalise(input)
        return when {
            code.isEmpty() -> "Type the 8-character code shown on the computer."
            code.any { it in "0O1IL" } -> "The code doesn't use 0, O, 1, I or L. Check the code on the computer."
            code.any { it !in ALPHABET } -> "The code has only letters and numbers. Check the code on the computer."
            code.length < LENGTH -> "The code has 8 characters. This one has ${code.length}."
            code.length > LENGTH -> "The code has 8 characters. This one has ${code.length}."
            else -> null
        }
    }

    /** K7QM4XRT -> K7QM-4XRT, the way the computer shows it. */
    fun display(code: String): String = if (code.length == LENGTH) code.substring(0, 4) + "-" + code.substring(4) else code
}

object GatewayAddress {
    /** The phone link's port when the user types only an address: the gateway's own port + 2 (8787 + 2). */
    const val DEFAULT_PORT = 8789

    /**
     * A base address from what the user typed: "192.168.1.20" -> "http://192.168.1.20:8789",
     * "192.168.1.20:8789/" -> "http://192.168.1.20:8789", "https://gw.example.com" stays https with no port.
     * A trailing "/phone/v1" is taken off. Null when it is not an address.
     */
    fun normalise(input: String): String? {
        var text = input.trim().trimEnd('/')
        if (text.isEmpty() || text.any { it.isWhitespace() }) return null
        val hasScheme = text.contains("://")
        if (!hasScheme) text = "http://$text"
        val uri = try { URI(text) } catch (e: Exception) { return null }
        val scheme = uri.scheme?.lowercase() ?: return null
        if (scheme != "http" && scheme != "https") return null
        val host = uri.host ?: return null
        if (host.isEmpty()) return null
        var port = uri.port
        if (port == -1 && !hasScheme) port = DEFAULT_PORT
        var path = (uri.rawPath ?: "").trimEnd('/')
        if (path.endsWith("/phone/v1")) path = path.removeSuffix("/phone/v1")
        val hostPart = if (host.contains(':') && !host.startsWith("[")) "[$host]" else host
        return scheme + "://" + hostPart + (if (port != -1) ":$port" else "") + path
    }

    /** The host part, for "Can't reach 192.168.1.20" and for proxy exclusions. */
    fun host(base: String): String = try { URI(base).host ?: base } catch (e: Exception) { base }
}

object Fingerprint {
    /** "AB:12:…" or "ab12…" -> "ab12…" (lower-case hex, no separators). */
    fun normalise(fp: String): String = fp.lowercase().filter { it in "0123456789abcdef" }

    fun same(a: String?, b: String?): Boolean {
        if (a.isNullOrBlank() || b.isNullOrBlank()) return false
        val x = normalise(a)
        val y = normalise(b)
        return x.length == 64 && x == y
    }
}

/** What the QR code (or a tapped extratunnel:// link) carries. */
data class PairLink(
    val gateway: String,
    val code: String,
    val name: String,
    val fingerprint: String?,
) {
    companion object {
        const val VERSION = 1

        sealed class Result {
            data class Ok(val link: PairLink) : Result()
            data class Bad(val reason: String) : Result()
        }

        /** Parses `extratunnel://pair?...`. Anything else is a [Result.Bad] with a sentence for the user. */
        fun parse(text: String): Result {
            val raw = text.trim()
            val notOurs = Result.Bad("That QR code is not an ExtraTunnel pairing code. On the computer, open ExtraTunnel and choose Add a phone.")
            val prefix = "extratunnel://pair"
            if (!raw.lowercase().startsWith(prefix)) return notOurs
            val rest = raw.substring(prefix.length).trimStart('/')
            if (!rest.startsWith("?")) return notOurs
            val query = parseQuery(rest.substring(1))
            val version = query["v"]?.toIntOrNull() ?: VERSION
            if (version > VERSION) return Result.Bad("This pairing code is newer than this app. Update ExtraTunnel on this phone, then scan again.")
            val gw = query["gw"]?.let { GatewayAddress.normalise(it) }
                ?: return Result.Bad("The pairing code has no computer address in it. Make a new code on the computer.")
            val code = PairCode.normalise(query["code"] ?: "")
            if (!PairCode.isValid(code)) return Result.Bad("The pairing code is damaged. Make a new code on the computer.")
            val name = query["name"]?.takeIf { it.isNotBlank() } ?: GatewayAddress.host(gw)
            val fp = query["fp"]?.let { Fingerprint.normalise(it) }?.takeIf { it.length == 64 }
            return Result.Ok(PairLink(gw, code, name, fp))
        }

        fun parseQuery(q: String): Map<String, String> {
            val out = LinkedHashMap<String, String>()
            for (part in q.split('&')) {
                if (part.isEmpty()) continue
                val i = part.indexOf('=')
                val key = decode(if (i < 0) part else part.substring(0, i))
                val value = if (i < 0) "" else decode(part.substring(i + 1))
                if (key !in out) out[key] = value
            }
            return out
        }

        private fun decode(s: String): String = try { URLDecoder.decode(s, "UTF-8") } catch (e: Exception) { s }
    }
}
