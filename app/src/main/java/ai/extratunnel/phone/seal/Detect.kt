// SPDX-License-Identifier: AGPL-3.0-only
// SPDX-FileCopyrightText: 2026 ExtraTunnel (Someet Shende, Shivansh Dwivedi)
package ai.extratunnel.phone.seal

/**
 * The on-phone detectors, ported from the desktop engine (app/extratunnel/engine/detect: secrets.py, patterns.py,
 * validators.py, structure.py). Pure Kotlin, no Android, so the unit tests run them as they are.
 *
 * What they find: email addresses, phone numbers, card numbers (Luhn), IBANs (mod 97), US SSNs, Aadhaar (Verhoeff)
 * and PAN, API keys and tokens (published key shapes, JWTs, bearer headers, private-key blocks, passwords in
 * connection strings and `password = ...`), IP addresses, dates of birth next to a birth word, and names that a
 * label makes obvious ("Name: Priya Sharma", "Dear Tom Baker", "Dr. Rao"), plus later mentions of those names.
 */
enum class SealType(val tag: String, val label: String) {
    SECRET("SECRET", "key or password"),
    EMAIL("EMAIL", "email"),
    ID("ID", "ID number"),
    CARD("CARD", "card number"),
    PHONE("PHONE", "phone number"),
    IP("IP", "IP address"),
    DATE("DATE", "date of birth"),
    NAME("NAME", "name");

    companion object {
        fun of(tag: String): SealType? = entries.firstOrNull { it.tag == tag }
    }
}

/** One private detail in a text: [start] inclusive, [end] exclusive. [kind] says which detector found it. */
data class Finding(val start: Int, val end: Int, val type: SealType, val kind: String) {
    val length: Int get() = end - start
    fun overlaps(o: Finding) = start < o.end && o.start < end
}

/**
 * A plain-language name for a finding, for chips and receipts ("IBAN", "API key", "email"). India's Aadhaar and PAN
 * are still found everywhere, but named "National ID" and "Tax ID" unless the phone is set to India.
 */
fun Finding.label(regional: Boolean = java.util.Locale.getDefault().country == "IN"): String = when (kind) {
    "iban" -> "IBAN"; "us_ssn" -> "SSN"
    "in_aadhaar" -> if (regional) "Aadhaar" else "National ID"
    "in_pan" -> if (regional) "PAN" else "Tax ID"
    "jwt" -> "token"; "auth_header", "url_secret" -> "token"; "pem_private_key" -> "private key"
    "connection_password", "assigned_secret", "stated_secret" -> "password"
    "high_entropy" -> "secret"
    else -> if (type == SealType.SECRET) "API key" else type.label
}

/** Check digits. Each takes the matched text (separators allowed). */
object Validators {
    fun digitsOf(s: String): String = buildString { s.forEach { if (it in '0'..'9') append(it) } }
    private fun alnumOf(s: String): String = buildString { s.forEach { if (it.isLetterOrDigit()) append(it.uppercaseChar()) } }

    fun luhn(s: String): Boolean {
        val d = digitsOf(s)
        if (d.length < 2) return false
        var total = 0
        d.reversed().forEachIndexed { i, ch ->
            var n = ch - '0'
            if (i % 2 == 1) { n *= 2; if (n > 9) n -= 9 }
            total += n
        }
        return total % 10 == 0
    }

    fun card(s: String): Boolean {
        val d = digitsOf(s)
        return d.length in 13..19 && d[0] in "23456" && d.toSet().size > 1 && luhn(d)
    }

    private val ibanLen = mapOf("AD" to 24, "AE" to 23, "AL" to 28, "AT" to 20, "AZ" to 28, "BA" to 20, "BE" to 16, "BG" to 22,
        "BH" to 22, "BR" to 29, "BY" to 28, "CH" to 21, "CR" to 22, "CY" to 28, "CZ" to 24, "DE" to 22, "DK" to 18, "DO" to 28,
        "EE" to 20, "EG" to 29, "ES" to 24, "FI" to 18, "FO" to 18, "FR" to 27, "GB" to 22, "GE" to 22, "GI" to 23, "GL" to 18,
        "GR" to 27, "GT" to 28, "HR" to 21, "HU" to 28, "IE" to 22, "IL" to 23, "IQ" to 23, "IS" to 26, "IT" to 27, "JO" to 30,
        "KW" to 30, "KZ" to 20, "LB" to 28, "LC" to 32, "LI" to 21, "LT" to 20, "LU" to 20, "LV" to 21, "MC" to 27, "MD" to 24,
        "ME" to 22, "MK" to 19, "MR" to 27, "MT" to 31, "MU" to 30, "NL" to 18, "NO" to 15, "PK" to 24, "PL" to 28, "PS" to 29,
        "PT" to 25, "QA" to 29, "RO" to 24, "RS" to 22, "SA" to 24, "SC" to 31, "SE" to 24, "SI" to 19, "SK" to 24, "SM" to 27,
        "TN" to 24, "TR" to 26, "UA" to 29, "VA" to 22, "VG" to 24, "XK" to 20)

    /** ISO 7064 MOD 97-10, letters as 10..35, computed piecewise so long IBANs don't overflow. */
    fun mod97(s: String): Int {
        var r = 0
        for (ch in s) {
            val v = when (ch) { in '0'..'9' -> ch - '0'; in 'A'..'Z' -> ch - 'A' + 10; else -> return -1 }
            r = if (v >= 10) (r * 100 + v) % 97 else (r * 10 + v) % 97
        }
        return r
    }

    fun iban(s: String): Boolean {
        val a = alnumOf(s)
        if (a.length < 15 || !a[0].isLetter() || !a[1].isLetter() || !a[2].isDigit() || !a[3].isDigit()) return false
        ibanLen[a.take(2)]?.let { if (a.length != it) return false }
        return mod97(a.drop(4) + a.take(4)) == 1
    }

    fun usSsn(s: String): Boolean {
        val d = digitsOf(s)
        if (d.length != 9) return false
        val area = d.take(3).toInt(); val group = d.substring(3, 5).toInt(); val serial = d.takeLast(4).toInt()
        return area != 0 && area != 666 && area < 900 && group != 0 && serial != 0
    }

    private val vd = arrayOf(
        intArrayOf(0, 1, 2, 3, 4, 5, 6, 7, 8, 9), intArrayOf(1, 2, 3, 4, 0, 6, 7, 8, 9, 5), intArrayOf(2, 3, 4, 0, 1, 7, 8, 9, 5, 6),
        intArrayOf(3, 4, 0, 1, 2, 8, 9, 5, 6, 7), intArrayOf(4, 0, 1, 2, 3, 9, 5, 6, 7, 8), intArrayOf(5, 9, 8, 7, 6, 0, 4, 3, 2, 1),
        intArrayOf(6, 5, 9, 8, 7, 1, 0, 4, 3, 2), intArrayOf(7, 6, 5, 9, 8, 2, 1, 0, 4, 3), intArrayOf(8, 7, 6, 5, 9, 3, 2, 1, 0, 4),
        intArrayOf(9, 8, 7, 6, 5, 4, 3, 2, 1, 0))
    private val vp = arrayOf(
        intArrayOf(0, 1, 2, 3, 4, 5, 6, 7, 8, 9), intArrayOf(1, 5, 7, 6, 2, 8, 3, 0, 9, 4), intArrayOf(5, 8, 0, 3, 7, 9, 6, 1, 4, 2),
        intArrayOf(8, 9, 1, 6, 0, 4, 3, 5, 2, 7), intArrayOf(9, 4, 5, 3, 1, 2, 6, 8, 7, 0), intArrayOf(4, 2, 8, 6, 5, 7, 3, 9, 0, 1),
        intArrayOf(2, 7, 9, 3, 8, 0, 6, 4, 1, 5), intArrayOf(7, 0, 4, 6, 9, 1, 3, 2, 5, 8))

    fun verhoeff(s: String): Boolean {
        val d = digitsOf(s)
        if (d.isEmpty()) return false
        var c = 0
        d.reversed().forEachIndexed { i, ch -> c = vd[c][vp[i % 8][ch - '0']] }
        return c == 0
    }

    fun aadhaar(s: String): Boolean { val d = digitsOf(s); return d.length == 12 && d[0] in "23456789" && verhoeff(d) }

    fun pan(s: String): Boolean {
        val a = alnumOf(s)
        return a.length == 10 && a.take(5).all { it.isLetter() } && a.substring(5, 9).all { it.isDigit() } && a[9].isLetter() && a[3] in "PCHFATBLJG"
    }

    fun ipv4(s: String): Boolean {
        val p = s.split('.')
        return p.size == 4 && p.all { it.isNotEmpty() && it.length <= 3 && it.all(Char::isDigit) && it.toInt() <= 255 && (it == "0" || !it.startsWith("0")) }
    }

    /** Shannon entropy in bits per character. */
    fun shannon(s: String): Double {
        if (s.isEmpty()) return 0.0
        val n = s.length.toDouble()
        return s.groupingBy { it }.eachCount().values.sumOf { val p = it / n; -p * (Math.log(p) / Math.log(2.0)) }
    }
}

object Detect {
    // ---- secrets (secrets.py) ----------------------------------------------------------------------------------
    private val keys = listOf(
        "aws_access_key" to """(?:AKIA|ASIA|AGPA|AIDA|AROA|AIPA|ANPA|ANVA)[0-9A-Z]{16}""",
        "github_token" to """gh[pousr]_[A-Za-z0-9]{20,255}""",
        "github_fine_pat" to """github_pat_[A-Za-z0-9_]{22,255}""",
        "gitlab_token" to """gl(?:pat|dt|rt|cbt|ptt|ft|soat|imt|agent)-[A-Za-z0-9_-]{20,}""",
        "slack_token" to """xox[abeoprs]-[A-Za-z0-9-]{10,}""",
        "stripe_key" to """(?:sk|rk|pk)_(?:live|test)_[A-Za-z0-9]{10,}""",
        "stripe_webhook" to """whsec_[A-Za-z0-9]{16,}""",
        "anthropic_key" to """sk-ant-[A-Za-z0-9_-]{20,}""",
        "openai_key" to """sk-(?:proj|svcacct|admin|None)-[A-Za-z0-9_-]{20,}|sk-[A-Za-z0-9]{32,}""",
        "generic_sk" to """(?:sk|pk|rk)-[A-Za-z0-9_-]{8,}""",
        "google_api_key" to """AIza[0-9A-Za-z_-]{35}""",
        "google_oauth" to """ya29\.[0-9A-Za-z_-]{20,}""",
        "sendgrid_key" to """SG\.[A-Za-z0-9_-]{16,}\.[A-Za-z0-9_-]{16,}""",
        "twilio_key" to """(?:SK|AC)[0-9a-f]{32}""",
        "npm_token" to """npm_[A-Za-z0-9]{36}""",
        "huggingface_token" to """hf_[A-Za-z0-9]{30,}""",
        "digitalocean_token" to """do[opr]_v1_[a-f0-9]{64}""",
        "shopify_token" to """shp(?:at|ca|pa|ss)_[a-fA-F0-9]{32}""",
        "telegram_bot" to """\d{8,10}:AA[A-Za-z0-9_-]{33}""",
        "databricks_token" to """dapi[0-9a-f]{32}""",
        "linear_key" to """lin_api_[A-Za-z0-9]{40}""",
        "jwt" to """eyJ[A-Za-z0-9_-]{8,}\.eyJ[A-Za-z0-9_-]{8,}\.[A-Za-z0-9_-]{8,}|eyJ[A-Za-z0-9_-]{10,}\.[A-Za-z0-9_-]{10,}\.[A-Za-z0-9_-]{10,}""",
    ).map { (n, rx) -> n to Regex("""(?<![A-Za-z0-9_-])(?:$rx)(?![A-Za-z0-9_-])""") }
    private val pem = Regex("""-----BEGIN (?:[A-Z0-9]+ )*PRIVATE KEY(?: BLOCK)?-----[\s\S]*?(?:-----END (?:[A-Z0-9]+ )*PRIVATE KEY(?: BLOCK)?-----|\z)""")
    private val conn = Regex("""(?<![A-Za-z0-9+.-])([A-Za-z][A-Za-z0-9+.-]{1,30})://([^\s:/@"'<>]{1,128}):([^\s/@"'<>]{1,256})@([A-Za-z0-9.\-_\[\]:]+)""")
    private val authHeader = Regex("""(?<![A-Za-z])(?:Bearer|Basic|Token)\s+([A-Za-z0-9._~+/=-]{16,})(?![A-Za-z0-9])""")
    private val urlSecret = Regex("""[?&](?:api[_-]?key|apikey|key|token|access[_-]?token|auth|secret|signature|sig|password|pwd)=([^&\s"'#<>]{6,})""", RegexOption.IGNORE_CASE)
    private val assign = Regex(
        """(?<![A-Za-z0-9])(?:[A-Za-z0-9]+[_.\- ]){0,3}?(?:password|passwd|passphrase|pwd|secret|token|api[_ -]?key|apikey|access[_ -]?key|private[_ -]?key|client[_ -]?secret|auth[_ -]?token)["']?\s*(?:=>|:=|=|:)\s*(?:"([^"\n]{3,512})"|'([^'\n]{3,512})'|([^\s,;"'`)\]}]{3,512}))""",
        RegexOption.IGNORE_CASE)
    private val prose = Regex("""(?<![A-Za-z0-9_])(?:password|passcode|passphrase|pin|otp|cvv)(?:\s+(?:is|was))\s+([^\s,;"'=:]{3,64})""", RegexOption.IGNORE_CASE)
    private val notAValue = setOf("none", "null", "nil", "true", "false", "undefined", "required", "optional", "string", "changeme",
        "redacted", "hidden", "xxx", "xxxx", "todo", "tbd", "yes", "no", "here", "below", "above", "same", "wrong", "correct", "the", "my", "your", "a")
    private val highEntropy = Regex("""(?<![A-Za-z0-9+/_-])[A-Za-z0-9+/_-]{24,512}={0,2}(?![A-Za-z0-9+/_-])""")
    private val uuid = Regex("""^[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}$""")

    fun looksRandom(v: String, minLen: Int = 20): Boolean {
        if (v.length < minLen || v.contains(' ')) return false
        if (v.all { it.isDigit() || it in 'a'..'f' || it in 'A'..'F' }) return false
        val classes = listOf(v.any { it.isLowerCase() }, v.any { it.isUpperCase() }, v.any { it.isDigit() }).count { it }
        return classes >= 2 && Validators.shannon(v) >= 3.6
    }

    private fun wordy(v: String): Boolean {
        val parts = v.split(Regex("[_\\-./:]+")).filter { it.isNotEmpty() }
        if (parts.size < 3) return false
        val words = parts.filter { it.length >= 2 && it.all(Char::isLetter) }.sumOf { it.length }
        return words >= 0.6 * parts.sumOf { it.length }
    }

    /** Build ids and paths ("google/sdk_gphone64/emu64a", "6.6.30-android15-8-gdd9c02"): short lower-case pieces, not a key. */
    private fun segmented(v: String): Boolean {
        val segs = v.split(Regex("[_\\-./]")).filter { it.isNotEmpty() }
        return segs.size >= 3 && segs.all { it.length <= 16 && it == it.lowercase() }
    }

    private fun secrets(t: String, out: MutableList<Finding>) {
        if ("-----BEGIN" in t) pem.findAll(t).forEach { out += Finding(it.range.first, it.range.last + 1, SealType.SECRET, "pem_private_key") }
        for ((name, rx) in keys) rx.findAll(t).forEach { out += Finding(it.range.first, it.range.last + 1, SealType.SECRET, name) }
        if ("://" in t) {
            conn.findAll(t).forEach { m ->
                val pw = m.groups[3]!!
                if (!(m.groupValues[1].lowercase() in setOf("http", "https") && pw.value.length < 3)) out += Finding(pw.range.first, pw.range.last + 1, SealType.SECRET, "connection_password")
            }
            urlSecret.findAll(t).forEach { m -> val g = m.groups[1]!!; out += Finding(g.range.first, g.range.last + 1, SealType.SECRET, "url_secret") }
        }
        authHeader.findAll(t).forEach { m -> val g = m.groups[1]!!; out += Finding(g.range.first, g.range.last + 1, SealType.SECRET, "auth_header") }
        assign.findAll(t).forEach { m ->
            val g = m.groups[1] ?: m.groups[2] ?: m.groups[3] ?: return@forEach
            var e = g.range.last + 1
            if (m.groups[3] != null) while (e > g.range.first && t[e - 1] in ".,;:)]}") e--
            val v = t.substring(g.range.first, e)
            if (v.length < 3 || v.lowercase() in notAValue || v.startsWith("\${") || v.startsWith("process.env") || v.all { it == '*' || it == 'x' }) return@forEach
            out += Finding(g.range.first, e, SealType.SECRET, "assigned_secret")
        }
        prose.findAll(t).forEach { m ->
            val g = m.groups[1]!!
            var e = g.range.last + 1
            while (e > g.range.first && t[e - 1] in ".,;:?)]}\"'") e--
            val v = t.substring(g.range.first, e)
            if (v.isEmpty() || v.lowercase() in notAValue) return@forEach
            out += Finding(g.range.first, e, SealType.SECRET, "stated_secret")
        }
        highEntropy.findAll(t).forEach { m ->
            val v = m.value
            if (!looksRandom(v, 24) || v.startsWith("sha256-") || uuid.matches(v) || wordy(v) || segmented(v)) return@forEach
            val digits = v.count(Char::isDigit)
            val pathish = v.count { it == '/' } >= 2 && digits < 6
            if (digits >= 2 && !pathish) out += Finding(m.range.first, m.range.last + 1, SealType.SECRET, "high_entropy")
        }
    }

    // ---- contact details ---------------------------------------------------------------------------------------
    private val email = Regex("""(?<![\w.+%-])[A-Za-z0-9][A-Za-z0-9._%+-]{0,63}@[A-Za-z0-9](?:[A-Za-z0-9-]{0,62}[A-Za-z0-9])?(?:\.[A-Za-z0-9](?:[A-Za-z0-9-]{0,62}[A-Za-z0-9])?)*\.[A-Za-z]{2,24}(?![\w-])""")
    private val phoneIntl = Regex("""(?<![\w+])\+\d{1,3}(?:[\s.-]?\(?\d{1,5}\)?){1,5}(?![\w])""")
    private val phoneNa = Regex("""(?<![\w+(])(?:\(\d{3}\)\s?|\d{3}[\s.-])\d{3}[\s.-]\d{4}(?![\w])""")
    private val phoneIn = Regex("""(?<![\w+.-])(?:0)?[6-9]\d{4}[\s-]?\d{5}(?![\w.-])""")
    private val phoneLabelled = Regex("""(?i)\b(?:phone|mobile|mob|tel|telephone|cell|whatsapp|contact(?:\s+(?:no|number))?|ph)\b\.?\s*(?:no\.?|number|#)?\s*[:=\-]?\s*(\+?\(?\d[\d\s().-]{6,18}\d)""")

    private fun phones(t: String, out: MutableList<Finding>) {
        fun add(s: Int, e: Int, kind: String) {
            var end = e
            while (end > s && !t[end - 1].isDigit()) end--
            val d = Validators.digitsOf(t.substring(s, end))
            if (d.length in 8..15 && d.toSet().size > 2) out += Finding(s, end, SealType.PHONE, kind)
        }
        phoneIntl.findAll(t).forEach { add(it.range.first, it.range.last + 1, "intl") }
        phoneNa.findAll(t).forEach { add(it.range.first, it.range.last + 1, "na") }
        phoneIn.findAll(t).forEach { add(it.range.first, it.range.last + 1, "in_mobile") }
        phoneLabelled.findAll(t).forEach { m -> val g = m.groups[1]!!; add(g.range.first, g.range.last + 1, "labelled") }
    }

    // ---- money and national numbers ----------------------------------------------------------------------------
    private val cardRx = Regex("""(?<![\d.,-])(?:\d[ -]?){12,18}\d(?![\d-]|[.,]\d)""")  // "4111…1111, call me" ends at the comma
    private val ibanCompact = Regex("""(?<![A-Za-z0-9])[A-Z]{2}\d{2}[A-Z0-9]{11,30}(?![A-Za-z0-9])""")
    private val ibanSpaced = Regex("""(?<![\w])[A-Za-z]{2}\d{2}(?:[ -][A-Za-z0-9]{4}){2,7}(?:[ -][A-Za-z0-9]{1,4})?(?![\w])""")
    private val ssnDashed = Regex("""(?<![\d-])\d{3}-\d{2}-\d{4}(?![\d-])""")
    private val ssnLabelled = Regex("""(?i)\b(?:ssn|social\s+security(?:\s+(?:no|number|#))?)\s*[:#=\-]?\s*(\d{3}[ -]?\d{2}[ -]?\d{4})(?!\d)""")
    private val aadhaarRx = Regex("""(?<![\d-]|\d[ -])[2-9]\d{3}[ -]?\d{4}[ -]?\d{4}(?![\d-]|[ -]\d)""")  // not the first 12 of a grouped card
    private val panRx = Regex("""(?<![A-Za-z0-9])[A-Za-z]{5}\d{4}[A-Za-z](?![A-Za-z0-9])""")

    /** Card numbers are written whole or in the printed groups (4-4-4-4, Amex 4-6-5); "260400-1044288524" is not one. */
    private fun cardGroups(v: String): Boolean {
        val groups = v.split(' ', '-').filter { it.isNotEmpty() }.map { it.length }
        if (groups.size == 1) return true
        if (groups == listOf(4, 6, 5) || groups == listOf(4, 6, 4)) return true
        return groups.dropLast(1).all { it == 4 } && groups.last() in 1..4
    }

    private fun numbers(t: String, out: MutableList<Finding>) {
        cardRx.findAll(t).forEach { m ->
            var e = m.range.last + 1
            while (e > m.range.first && !t[e - 1].isDigit()) e--
            val v = t.substring(m.range.first, e)
            if (Validators.card(v) && cardGroups(v)) out += Finding(m.range.first, e, SealType.CARD, "card")
        }
        ibanCompact.findAll(t).forEach { if (Validators.iban(it.value)) out += Finding(it.range.first, it.range.last + 1, SealType.ID, "iban") }
        ibanSpaced.findAll(t).forEach { if (Validators.iban(it.value)) out += Finding(it.range.first, it.range.last + 1, SealType.ID, "iban") }
        ssnDashed.findAll(t).forEach { if (Validators.usSsn(it.value)) out += Finding(it.range.first, it.range.last + 1, SealType.ID, "us_ssn") }
        ssnLabelled.findAll(t).forEach { m -> val g = m.groups[1]!!; if (Validators.usSsn(g.value)) out += Finding(g.range.first, g.range.last + 1, SealType.ID, "us_ssn") }
        aadhaarRx.findAll(t).forEach { if (Validators.aadhaar(it.value)) out += Finding(it.range.first, it.range.last + 1, SealType.ID, "in_aadhaar") }
        panRx.findAll(t).forEach { val v = it.value; if (v.uppercase() == v && Validators.pan(v)) out += Finding(it.range.first, it.range.last + 1, SealType.ID, "in_pan") }
    }

    // ---- network ------------------------------------------------------------------------------------------------
    private val ipv4 = Regex("""(?<![\w.])(?:\d{1,3}\.){3}\d{1,3}(?![\w]|\.\d)""")
    private val mac = Regex("""(?:[0-9A-Fa-f]{2}:){5}[0-9A-Fa-f]{2}""")
    private val ipv6 = Regex("""(?<![\w:.])(?:[0-9A-Fa-f]{0,4}:){2,7}[0-9A-Fa-f]{0,4}(?![\w:])""")

    private fun ips(t: String, out: MutableList<Finding>) {
        ipv4.findAll(t).forEach { m ->
            if (!Validators.ipv4(m.value)) return@forEach
            val before = t.substring(maxOf(0, m.range.first - 8), m.range.first).lowercase()
            if (before.endsWith("v") || before.contains("version")) return@forEach
            // "1.0.0.0" and other whole-network addresses read like version numbers and point at no one.
            if (m.value.substringAfter('.') == "0.0.0") return@forEach
            out += Finding(m.range.first, m.range.last + 1, SealType.IP, "ipv4")
        }
        ipv6.findAll(t).forEach { m ->
            val v = m.value.trimEnd(':')
            if (mac.matches(v)) return@forEach  // a hardware address (02:15:b2:00:00:01), not an IP
            val groups = v.split(':').filter { it.isNotEmpty() }
            val hexy = groups.any { g -> g.length >= 3 || g.any { it.isLetter() } }
            if (groups.size >= 2 && hexy && (v.contains("::") || groups.size >= 5)) out += Finding(m.range.first, m.range.first + v.length, SealType.IP, "ipv6")
        }
    }

    // ---- dates of birth -----------------------------------------------------------------------------------------
    private const val MONTHS = "jan|feb|mar|apr|may|jun|jul|aug|sep|sept|oct|nov|dec|january|february|march|april|june|july|august|september|october|november|december"
    private val dobCue = Regex("""(?i)\b(?:d\.?o\.?b\.?|date\s+of\s+birth|birth\s*date|birthday|born(?:\s+on)?)\b""")
    private val dateRx = Regex(
        """(?i)\d{1,2}[/.-]\d{1,2}[/.-](?:\d{4}|\d{2})(?!\d)|\d{4}-\d{1,2}-\d{1,2}(?!\d)|\d{1,2}(?:st|nd|rd|th)?\s+(?:of\s+)?(?:$MONTHS)\.?,?\s+\d{4}|(?:$MONTHS)\.?\s+\d{1,2}(?:st|nd|rd|th)?,?\s+\d{4}""")

    private val gapWords = setOf("is", "was", "on", "of", "the")

    private fun births(t: String, out: MutableList<Finding>) {
        dobCue.findAll(t).forEach { cue ->
            val from = cue.range.last + 1
            val window = t.substring(from, minOf(t.length, from + 32))
            val m = dateRx.find(window) ?: return@forEach
            // Only a date that follows the cue closely: "DOB: 12/03/1990", "born on 4 May 1988".
            val gap = window.substring(0, m.range.first)
            if (gap.length > 12 || Regex("[A-Za-z]+").findAll(gap).any { it.value.lowercase() !in gapWords }) return@forEach
            out += Finding(from + m.range.first, from + m.range.last + 1, SealType.DATE, "dob")
        }
    }

    // ---- names --------------------------------------------------------------------------------------------------
    private const val WORD = """\p{Lu}[\p{L}'’\-]+"""
    private val nameLabel = Regex(
        """(?i:\b(?:full\s+name|first\s+name|last\s+name|surname|given\s+name|name|patient(?:\s+name)?|customer(?:\s+name)?|client(?:\s+name)?|employee(?:\s+name)?|""" +
            """account\s+holder(?:\s+name)?|card\s?holder(?:\s+name)?|beneficiary(?:\s+name)?|applicant(?:\s+name)?|contact\s+(?:person|name)|""" +
            """father'?s\s+name|mother'?s\s+name|spouse(?:\s+name)?|guardian(?:\s+name)?|candidate(?:\s+name)?|student(?:\s+name)?|tenant(?:\s+name)?|from|to|attn))""" +
            """[ \t]*[:=\-–][ \t]*($WORD(?:[ \t]+$WORD){0,3})""")
    private val nameIntro = Regex("""(?:(?i:\bmy\s+name\s+is|\bi\s+am\s+called)|\b(?:Dear|Hi|Hello|Hey|Regards,|Thanks,|Sincerely,|Cheers,))[ \t\n]+($WORD(?:[ \t]+$WORD){0,2})""")
    private val honorific = Regex("""\b(?:Mr|Mrs|Ms|Miss|Mx|Dr|Prof|Shri|Smt)\.?[ \t]+($WORD(?:[ \t]+$WORD){0,2})""")
    private val notNames = setOf("Team", "All", "There", "Everyone", "Sir", "Madam", "Guys", "Folks", "Customer", "Friend", "Friends", "Support",
        "Hiring", "Manager", "Doctor", "Please", "The", "This", "That", "Thanks", "Thank", "Regards", "Good", "Morning", "Evening", "Afternoon",
        "Not", "Going", "Sorry", "Here", "Just", "Also", "Yes", "No", "Ok", "Okay", "Sure", "Writing", "Looking", "Trying", "Unknown", "None",
        "ChatGPT", "Claude", "Gemini", "Copilot", "Google", "Apple", "Microsoft", "Amazon", "Monday", "Tuesday", "Wednesday", "Thursday",
        "Friday", "Saturday", "Sunday", "January", "February", "March", "April", "May", "June", "July", "August", "September", "October",
        "November", "December", "I", "A", "An", "My", "Your", "Our", "We", "You", "He", "She", "They", "It", "In", "On", "At", "For", "And")

    /** Trims trailing words that aren't names ("Priya Sharma Thanks" -> "Priya Sharma"). Returns null when nothing is left. */
    private fun cleanName(t: String, s: Int, e: Int): Pair<Int, Int>? {
        val words = Regex(WORD).findAll(t.substring(s, e)).toList()
        val kept = words.takeWhile { it.value !in notNames }
        if (kept.isEmpty()) return null
        return s + kept.first().range.first to s + kept.last().range.last + 1
    }

    private val thingWords = setOf("device", "wi-fi", "wifi", "network", "bluetooth", "file", "filename", "host", "domain", "app", "application",
        "product", "brand", "model", "company", "business", "project", "sim", "carrier", "operator", "display", "screen", "folder", "server",
        "computer", "phone", "bank", "field", "variable", "column", "table", "package", "event", "team", "group", "channel", "ssid", "printer",
        "router", "store", "shop", "street", "city", "place", "pet", "dog", "cat", "repo", "repository", "branch", "class", "function", "method",
        "key", "bucket", "database", "db", "cluster", "service", "region", "zone", "font", "theme", "image", "video", "song", "album", "game",
        "course", "item", "product's", "device's", "code", "plan", "role", "tag", "label", "queue", "topic", "node", "pod", "container", "volume")

    private fun names(t: String, out: MutableList<Finding>) {
        val found = ArrayList<Finding>()
        fun add(r: IntRange, kind: String) { cleanName(t, r.first, r.last + 1)?.let { (s, e) -> if (e - s >= 2) found += Finding(s, e, SealType.NAME, kind) } }
        nameLabel.findAll(t).forEach { m ->
            val label = m.value.substringBefore(m.groupValues[1]).lowercase()
            // "From:" / "To:" only count in an email-like header at the start of a line.
            if ((label.startsWith("from") || label.startsWith("to")) && m.range.first > 0 && t[m.range.first - 1] != '\n') return@forEach
            // A bare "name:" after a thing is not a person: "Wi-Fi name:", "Device name:", "SIM 1 · name:".
            if (label.trim().trimEnd(':', '=', '-', '–').trim() == "name") {
                val lineStart = t.lastIndexOf('\n', m.range.first - 1) + 1
                val prev = t.substring(lineStart, m.range.first).trimEnd().split(Regex("\\s+")).lastOrNull()?.lowercase()?.trim(',', ';') ?: ""
                if (prev in thingWords || prev == "·" || prev == "|") return@forEach
            }
            add(m.groups[1]!!.range, "labelled")
        }
        nameIntro.findAll(t).forEach { m -> add(m.groups[1]!!.range, "intro") }
        honorific.findAll(t).forEach { m -> add(m.groups[1]!!.range, "honorific") }
        // Later mentions of the same people: the full name again, and each part of it on its own.
        val texts = found.map { t.substring(it.start, it.end) }.toSet()
        val parts = texts.flatMap { it.split(Regex("\\s+")) }.filter { it.length >= 3 && it !in notNames }.toSet()
        for (n in texts + parts) {
            Regex("""(?<![\p{L}\d])${Regex.escape(n)}(?![\p{L}\d])""").findAll(t).forEach { m -> found += Finding(m.range.first, m.range.last + 1, SealType.NAME, "mention") }
        }
        out += found
    }

    /** Every finding in [text], without overlaps, in reading order. */
    fun scan(text: String): List<Finding> {
        if (text.isBlank()) return emptyList()
        val all = ArrayList<Finding>()
        secrets(text, all)
        all += email.findAll(text).map { Finding(it.range.first, it.range.last + 1, SealType.EMAIL, "email") }
        numbers(text, all)
        phones(text, all)
        ips(text, all)
        births(text, all)
        names(text, all)
        // Who claims a piece of text first: secrets, emails, IDs, cards, phones, IPs, dates, names (as on the desktop).
        // Within a type the longer match wins.
        val ordered = all.sortedWith(compareBy<Finding>({ it.type.ordinal }, { -it.length }, { it.start }))
        val kept = ArrayList<Finding>()
        for (f in ordered) if (kept.none { it.overlaps(f) }) kept += f
        return kept.sortedBy { it.start }
    }
}
