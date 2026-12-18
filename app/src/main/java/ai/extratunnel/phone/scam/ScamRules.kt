// SPDX-License-Identifier: AGPL-3.0-only
// SPDX-FileCopyrightText: 2026 ExtraTunnel (Someet Shende, Shivansh Dwivedi)
package ai.extratunnel.phone.scam

import java.net.IDN
import java.net.URI
import java.util.Locale

enum class Risk(val label: String) { SAFE("Looks fine"), SUSPICIOUS("Be careful"), SCAM("Likely scam") }

data class UrlVerdict(val url: String, val host: String, val score: Int, val reasons: List<String>) {
    val risk: Risk get() = riskOf(score)
}

data class TextVerdict(val score: Int, val reasons: List<String>, val category: String?, val urls: List<UrlVerdict>) {
    val risk: Risk get() = riskOf(score)
}

fun riskOf(score: Int) = when { score >= 60 -> Risk.SCAM; score >= 30 -> Risk.SUSPICIOUS; else -> Risk.SAFE }

/**
 * On-device scam rules for texts, notifications and links. Nothing leaves the phone. Each rule adds points and a
 * short reason; 30+ is "be careful", 60+ is "likely scam". Pure Kotlin, so every rule is unit-tested.
 */
object ScamRules {
    private data class Pattern(val category: String, val reason: String, val points: Int, val regex: Regex)

    private fun rx(s: String) = Regex(s, setOf(RegexOption.IGNORE_CASE))

    private val patterns = listOf(
        Pattern("KYC", "Asks you to update KYC or ID", 35, rx("""\b(kyc|e-?kyc|pan ?card|aadha+r)\b.{0,60}\b(update|expir|block|suspend|verify|link|pending)|\b(update|complete|verify)\b.{0,30}\b(kyc|pan|aadha+r)\b""")),
        Pattern("Account", "Threatens to block your account", 25, rx("""\b(account|card|wallet|sim|number)\b.{0,40}\b(will be |has been |is )?(blocked|suspended|deactivated|frozen|closed|restricted|disabled)\b""")),
        Pattern("Parcel", "Parcel held, pay a fee", 35, rx("""\b(parcel|package|shipment|delivery|courier|consignment)\b.{0,80}\b(held|on hold|pending|failed|unable|re-?deliver|address|customs|fee|charges|undeliver)""")),
        Pattern("Bill", "Power cut threat", 40, rx("""\b(electricity|power|bijli|light)\b.{0,60}\b(disconnect|cut|discontinu)|\b(disconnect|cut)\w*\b.{0,40}\b(tonight|today|9[.:]30|10[.:]30)""")),
        Pattern("Prize", "Says you won a prize", 35, rx("""\b(you have won|you('ve| have)? won|winner|lottery|lucky draw|jackpot|prize money|congratulations[^.]{0,40}(won|selected|reward)|claim your (reward|prize|gift))""")),
        Pattern("OTP", "Asks for a code or OTP", 45, rx("""\b(share|send|forward|tell|give|read out)\b.{0,25}\b(otp|one[- ]time (pass)?code|verification code|pin|cvv)\b|\b(otp|code)\b.{0,20}\b(sent to you by mistake|by mistake)""")),
        Pattern("Loan", "Instant loan offer", 30, rx("""\b(instant|pre-?approved|guaranteed|easy)\b.{0,20}\bloan\b|\bloan\b.{0,40}\b(approved|without (cibil|documents|income proof)|low interest|disburs)""")),
        Pattern("Job", "Easy money job", 30, rx("""\b(part[- ]time|work from home|daily (income|payout)|earn (rs\.?|₹|\$)? ?\d|like (youtube )?videos|rate (hotels|products)|telegram task)""")),
        Pattern("Money", "Asks for gift cards or crypto", 30, rx("""\b(gift ?cards?|itunes card|google play card|bitcoin|btc|usdt|crypto wallet|western union|double your (money|investment))""")),
        Pattern("Refund", "Unexpected refund", 20, rx("""\b(refund|cashback|tax return)\b.{0,40}\b(pending|approved|click|claim|credited)""")),
        Pattern("Police", "Claims police or court action", 35, rx("""\b(digital arrest|arrest warrant|cbi|narcotics|customs officer|cyber ?cell|court notice|fedex.{0,20}(drugs|illegal))""")),
        Pattern("Remote", "Asks you to install a remote app", 40, rx("""\b(anydesk|teamviewer|quick ?support|rustdesk|airdroid)\b""")),
    )
    private val urgency = rx("""\b(urgent|immediately|within (24|48) ?(hours|hrs)|last (chance|warning|reminder)|final notice|act now|today only|expires? today)\b""")
    private val safeOtp = rx("""\b(do not|don't|never) (share|disclose)\b""")

    private val urlRegex = Regex("""(?i)\b((?:https?://|www\.)[^\s<>"')\]]+|(?:[a-z0-9-]+\.)+(?:com|net|org|in|co|io|info|xyz|top|ly|gl|gd|me|app|link|live|site|online|club|shop|icu|vip|cc|tk|ml|ga|cf|gq|ru|cn|buzz|cyou|rest|click|support)(?:/[^\s<>"')\]]*)?)""")

    val shorteners = setOf(
        "bit.ly", "bitly.com", "tinyurl.com", "goo.gl", "is.gd", "v.gd", "cutt.ly", "rb.gy", "shorturl.at", "tiny.cc",
        "ow.ly", "buff.ly", "rebrand.ly", "s.id", "t.ly", "short.gy", "qr.ae", "t.co", "lnkd.in", "shorte.st", "adf.ly",
        "bl.ink", "clck.ru", "u.to", "urlz.fr", "tinu.be", "linktr.ee", "surl.li", "shrtco.de", "zpr.io", "kutt.it",
    )

    private val riskyTlds = setOf(
        "top", "xyz", "icu", "click", "live", "buzz", "cyou", "rest", "tk", "ml", "ga", "cf", "gq", "work", "support",
        "online", "site", "vip", "loan", "win", "bid", "monster", "sbs", "cfd", "quest", "zip", "mov", "lol",
    )

    /** Brands scammers copy most, with the registrable domains that really belong to them. */
    val brands: Map<String, Set<String>> = mapOf(
        "paypal" to setOf("paypal.com", "paypal.me"), "google" to setOf("google.com", "google.co.in", "goo.gl", "youtube.com"),
        "amazon" to setOf("amazon.com", "amazon.in", "amazon.co.uk", "amzn.to", "amazon.de"), "apple" to setOf("apple.com", "icloud.com"),
        "icloud" to setOf("icloud.com", "apple.com"), "microsoft" to setOf("microsoft.com", "live.com", "office.com", "outlook.com"),
        "netflix" to setOf("netflix.com"), "whatsapp" to setOf("whatsapp.com", "wa.me"), "instagram" to setOf("instagram.com"),
        "facebook" to setOf("facebook.com", "fb.com", "fb.me"), "sbi" to setOf("sbi.co.in", "onlinesbi.sbi", "sbi.bank.in", "onlinesbi.com"),
        "hdfc" to setOf("hdfcbank.com", "hdfc.com", "hdfcbank.bank.in"), "icici" to setOf("icicibank.com", "icici.bank.in"),
        "axis" to setOf("axisbank.com", "axis.bank.in"), "kotak" to setOf("kotak.com", "kotak.bank.in"),
        "paytm" to setOf("paytm.com", "paytm.in"), "phonepe" to setOf("phonepe.com"), "flipkart" to setOf("flipkart.com"),
        "indiapost" to setOf("indiapost.gov.in"), "usps" to setOf("usps.com"), "fedex" to setOf("fedex.com"), "dhl" to setOf("dhl.com", "dhl.de"),
        "irs" to setOf("irs.gov"), "chase" to setOf("chase.com"), "wellsfargo" to setOf("wellsfargo.com"),
        "bankofamerica" to setOf("bankofamerica.com", "bofa.com"), "coinbase" to setOf("coinbase.com"), "binance" to setOf("binance.com"),
        "airtel" to setOf("airtel.in", "airtel.com"), "jio" to setOf("jio.com"), "epfo" to setOf("epfindia.gov.in"),
        "incometax" to setOf("incometax.gov.in"), "linkedin" to setOf("linkedin.com", "lnkd.in"),
    )

    /** Letters scammers swap in: digits, look-alike pairs and Cyrillic/Greek characters that render like Latin ones. */
    private val homoglyphs = mapOf(
        '0' to 'o', '1' to 'l', '3' to 'e', '4' to 'a', '5' to 's', '7' to 't', '8' to 'b', '@' to 'a', '$' to 's', '|' to 'l', '!' to 'i',
        'а' to 'a', 'е' to 'e', 'о' to 'o', 'р' to 'p', 'с' to 'c', 'у' to 'y', 'х' to 'x', 'і' to 'i', 'ј' to 'j', 'ѕ' to 's',
        'ԁ' to 'd', 'ɡ' to 'g', 'ո' to 'n', 'ս' to 'u', 'ο' to 'o', 'α' to 'a', 'ε' to 'e', 'ι' to 'i', 'κ' to 'k', 'ν' to 'v', 'τ' to 't',
    )

    fun skeleton(s: String): String {
        val mapped = s.lowercase(Locale.ROOT).map { homoglyphs[it] ?: it }.joinToString("")
        return mapped.replace("rn", "m").replace("vv", "w").replace("cl", "d")
    }

    fun extractUrls(text: String): List<String> = urlRegex.findAll(text).map { it.value.trimEnd('.', ',', ';', ':', '!', '?') }
        .filter { it.contains('.') && !it.contains("@") }.distinct().toList()

    fun hostOf(url: String): String? = runCatching {
        val withScheme = if (url.contains("://")) url else "http://$url"
        URI(withScheme.replace(" ", "%20")).host?.lowercase(Locale.ROOT)?.trimEnd('.')
    }.getOrNull() ?: Regex("""(?i)^(?:[a-z]+://)?([^/:?#]+)""").find(url)?.groupValues?.get(1)?.lowercase(Locale.ROOT)

    /** example.co.in -> example.co.in, a.b.example.com -> example.com (a short public-suffix rule set). */
    fun registrable(host: String): String {
        val parts = host.split('.').filter { it.isNotEmpty() }
        if (parts.size <= 2) return host
        val twoLevel = setOf("co.in", "co.uk", "com.au", "co.jp", "com.br", "gov.in", "org.in", "net.in", "ac.in", "bank.in", "com.sg", "co.za", "com.mx")
        val last2 = parts.takeLast(2).joinToString(".")
        return if (last2 in twoLevel && parts.size >= 3) parts.takeLast(3).joinToString(".") else last2
    }

    private fun editDistance(a: String, b: String): Int {
        val d = IntArray(b.length + 1) { it }
        for (i in 1..a.length) {
            var prev = d[0]; d[0] = i
            for (j in 1..b.length) {
                val tmp = d[j]
                d[j] = minOf(d[j] + 1, d[j - 1] + 1, prev + if (a[i - 1] == b[j - 1]) 0 else 1)
                prev = tmp
            }
        }
        return d[b.length]
    }

    /**
     * Scores one link. [blocked] says whether a blocklist has the host (and why); [seenBefore] whether this phone
     * has met the domain before.
     */
    fun checkUrl(url: String, blocked: (String) -> String? = { null }, seenBefore: (String) -> Boolean = { true }): UrlVerdict {
        val host = hostOf(url) ?: return UrlVerdict(url, "", 0, emptyList())
        val reasons = mutableListOf<String>()
        var score = 0
        val reg = registrable(host)
        blocked(host)?.let { score += 80; reasons += "On the $it blocklist" }
        if (host in shorteners || reg in shorteners) { score += 25; reasons += "Short link hides where it goes" }
        if (Regex("""^\d{1,3}(\.\d{1,3}){3}$""").matches(host)) { score += 35; reasons += "Raw IP address, not a name" }
        val unicode = runCatching { IDN.toUnicode(host) }.getOrDefault(host)
        if (host.split('.').any { it.startsWith("xn--") }) {
            score += 30; reasons += "Uses look-alike letters ($unicode)"
        } else if (unicode.any { it.code > 0x7f }) {
            score += 30; reasons += "Uses look-alike letters"
        }
        val tld = host.substringAfterLast('.')
        if (tld in riskyTlds) { score += 15; reasons += ".$tld is common in scams" }
        val label = reg.substringBefore('.')
        val sk = skeleton(unicode)
        for ((brand, official) in brands) {
            if (official.any { host == it || host.endsWith(".$it") }) continue
            val regLabel = skeleton(label)
            val inHost = sk.contains(brand) && brand.length >= 4
            val close = brand.length >= 5 && regLabel.length >= 4 && editDistance(regLabel, brand) in 1..2
            val exactSkeleton = regLabel == brand && label != brand
            if (inHost || close || exactSkeleton) {
                score += if (close || exactSkeleton) 45 else 35
                reasons += "Pretends to be ${brand.replaceFirstChar { it.uppercase() }}"
                break
            }
        }
        if (host.count { it == '.' } >= 4) { score += 10; reasons += "Many sub-domains" }
        if (url.startsWith("http://", ignoreCase = true)) { score += 5; reasons += "Not encrypted (http)" }
        if (Regex("""(?i)(login|verify|secure|update|kyc|wallet|unlock|confirm)[-.]""").containsMatchIn(host)) { score += 15; reasons += "Login bait in the name" }
        if (!seenBefore(reg)) { score += 10; reasons += "First time this phone has seen it" }
        return UrlVerdict(url, host, score.coerceAtMost(100), reasons.distinct())
    }

    fun scanText(text: String, blocked: (String) -> String? = { null }, seenBefore: (String) -> Boolean = { true }): TextVerdict {
        val reasons = mutableListOf<String>()
        var score = 0
        var category: String? = null
        val isSafeOtp = safeOtp.containsMatchIn(text)
        for (p in patterns) {
            if (p.category == "OTP" && isSafeOtp) continue
            if (p.regex.containsMatchIn(text)) {
                score += p.points; reasons += p.reason
                if (category == null) category = p.category
            }
        }
        if (urgency.containsMatchIn(text)) { score += 15; reasons += "Rushes you" }
        val urls = extractUrls(text).map { checkUrl(it, blocked, seenBefore) }
        val worst = urls.maxByOrNull { it.score }
        if (worst != null) {
            score += (worst.score * 0.8).toInt()
            reasons += worst.reasons.take(2)
            // A link plus pressure is the classic shape of a scam text.
            if (score >= 20 && worst.score >= 20) score += 10
        }
        return TextVerdict(score.coerceAtMost(100), reasons.distinct(), category, urls)
    }
}
