// SPDX-License-Identifier: AGPL-3.0-only
// SPDX-FileCopyrightText: 2026 ExtraTunnel (Someet Shende, Shivansh Dwivedi)
package ai.extratunnel.phone.browser

import ai.extratunnel.phone.scam.ScamRules
import java.net.IDN
import java.net.URI
import java.net.URLEncoder
import java.util.Locale

enum class SearchEngine(val label: String, private val template: String) {
    DUCKDUCKGO("DuckDuckGo", "https://duckduckgo.com/?q=%s"),
    GOOGLE("Google", "https://www.google.com/search?q=%s");

    fun url(query: String): String = template.replace("%s", URLEncoder.encode(query.trim(), "UTF-8"))

    companion object {
        fun of(name: String?) = entries.firstOrNull { it.name == name } ?: DUCKDUCKGO
    }
}

enum class LinkAction { ALLOW, WARN, BLOCK }

/** What the browser does with a page before it loads. [category] is "phishing", "intel" or "test" when a list has it. */
data class LinkCheck(val url: String, val host: String, val action: LinkAction, val score: Int, val reasons: List<String>, val category: String?) {
    /** The interstitial's headline word. */
    val kind: String get() = when {
        category == "test" -> "test site"
        category != null -> "phishing"
        reasons.any { it.startsWith("Pretends to be") || it.startsWith("Uses look-alike") } -> "look-alike site"
        else -> "risky site"
    }
}

/**
 * The browser's rules, pure so they are unit-tested: turning what was typed into a URL, upgrading to HTTPS,
 * the safe-link check before a page loads (blocklists, look-alike and punycode names, newly seen domains, via
 * [ScamRules.checkUrl]), and which sub-requests count as third-party trackers.
 */
object UrlGuard {
    private val scheme = Regex("^[a-zA-Z][a-zA-Z0-9+.-]*:")
    private val hostLike = Regex("""^(?:[\p{L}\p{N}-]+\.)+[\p{L}]{2,}(?::\d{1,5})?(?:[/?#].*)?$""")
    private val ipLike = Regex("""^\d{1,3}(\.\d{1,3}){3}(?::\d{1,5})?(?:[/?#].*)?$""")

    /** Address bar text to a URL: a URL stays one (https added), anything else becomes a search. */
    fun toUrl(input: String, engine: SearchEngine): String {
        val t = input.trim()
        if (t.isEmpty()) return ""
        if (t.contains(' ')) return engine.url(t)
        if (t.startsWith("http://", true) || t.startsWith("https://", true)) return t
        if (t.startsWith("about:", true) || t.startsWith("upi:", true)) return t
        if (t.startsWith("localhost", true)) return "http://$t"
        if (ipLike.matches(t)) return "http://$t"
        if (hostLike.matches(t)) return "https://$t"
        if (scheme.containsMatchIn(t) && !t.contains('.')) return engine.url(t)
        return engine.url(t)
    }

    fun hostOf(url: String): String = runCatching { URI(url).host?.lowercase(Locale.ROOT)?.trimEnd('.') }.getOrNull()
        ?: ScamRules.hostOf(url) ?: ""

    /** True for hosts that never have HTTPS: this phone, the LAN, and raw private addresses. */
    fun isLocal(host: String): Boolean {
        if (host == "localhost" || host.endsWith(".local") || host.endsWith(".lan") || host.endsWith(".home.arpa")) return true
        val p = host.split('.').mapNotNull { it.toIntOrNull() }
        if (p.size != 4) return false
        return p[0] == 10 || p[0] == 127 || (p[0] == 192 && p[1] == 168) || (p[0] == 172 && p[1] in 16..31) || (p[0] == 169 && p[1] == 254)
    }

    /** The https:// version of an http:// page, or null when it should load as it is. */
    fun httpsUpgrade(url: String, allowedHttp: Set<String>): String? {
        if (!url.startsWith("http://", true)) return null
        val host = hostOf(url)
        if (host.isEmpty() || isLocal(host) || host in allowedHttp) return null
        return "https://" + url.substring(7)
    }

    /**
     * The safe-link check. [blocked] gives the phishing, intel or test list that holds a host (never trackers: a
     * page you chose to open is not blocked for being an ad domain); [seenBefore] whether this phone has met the
     * registrable domain before.
     */
    fun check(url: String, blocked: (String) -> String?, seenBefore: (String) -> Boolean): LinkCheck {
        val host = hostOf(url)
        if (host.isEmpty() || isLocal(host)) return LinkCheck(url, host, LinkAction.ALLOW, 0, emptyList(), null)
        val category = blocked(host)
        val v = ScamRules.checkUrl(url, blocked = { h -> blocked(h)?.let { labelOf(it) } }, seenBefore = seenBefore)
        val action = when {
            category != null -> LinkAction.BLOCK
            v.score >= 60 -> LinkAction.BLOCK
            // A page you are about to type a password into: a brand look-alike plus any other sign is enough.
            v.score >= 45 && v.reasons.any { it.startsWith("Pretends to be") } -> LinkAction.BLOCK
            v.score >= 30 -> LinkAction.WARN
            else -> LinkAction.ALLOW
        }
        return LinkCheck(url, host, action, v.score, v.reasons, category)
    }

    fun labelOf(category: String) = when (category) {
        "intel" -> "ExtraTunnel threat list"
        else -> category
    }

    /** The site's own domain and its sub-domains are first party; trackers are blocked only on other domains. */
    fun isThirdParty(requestHost: String, pageHost: String): Boolean {
        if (pageHost.isEmpty()) return true
        return ScamRules.registrable(requestHost.lowercase(Locale.ROOT)) != ScamRules.registrable(pageHost.lowercase(Locale.ROOT))
    }

    /** "example.com" for the address bar: no scheme, no www., punycode shown as is so look-alikes stay visible. */
    fun displayHost(url: String): String {
        val h = hostOf(url).removePrefix("www.")
        return h.ifEmpty { url.take(60) }
    }

    fun unicodeHost(host: String): String = runCatching { IDN.toUnicode(host) }.getOrDefault(host)

    // ---- downloads -------------------------------------------------------------------------------------------

    fun isApk(url: String, mime: String?, contentDisposition: String?): Boolean {
        if (mime.equals("application/vnd.android.package-archive", true)) return true
        val name = Regex("""(?i)filename\*?=(?:UTF-8'')?"?([^";]+)""").find(contentDisposition ?: "")?.groupValues?.get(1)
        if (name != null && name.lowercase(Locale.ROOT).trim().endsWith(".apk")) return true
        return url.substringBefore('?').substringBefore('#').lowercase(Locale.ROOT).endsWith(".apk")
    }

    /** Sites that publish signed apps. An APK from anywhere else gets a warning first. */
    val trustedApkSources = setOf(
        "play.google.com", "f-droid.org", "github.com", "githubusercontent.com", "gitlab.com", "extratunnel.ai",
        "apkmirror.com", "signal.org", "telegram.org", "mozilla.org", "videolan.org", "proton.me",
    )

    fun apkSourceTrusted(url: String): Boolean {
        val host = hostOf(url)
        val reg = ScamRules.registrable(host)
        return trustedApkSources.any { host == it || reg == it || host.endsWith(".$it") }
    }
}
