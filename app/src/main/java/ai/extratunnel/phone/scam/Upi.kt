// SPDX-License-Identifier: AGPL-3.0-only
// SPDX-FileCopyrightText: 2026 ExtraTunnel (Someet Shende, Shivansh Dwivedi)
package ai.extratunnel.phone.scam

import java.net.URLDecoder

/** A UPI payment request from a QR code: upi://pay?pa=<vpa>&pn=<name>&am=<amount>&tn=<note>. */
data class UpiPayment(
    val vpa: String,
    val payee: String?,
    val amount: String?,
    val note: String?,
    val merchantCode: String?,
    val flags: List<String>,
) {
    val handle: String get() = vpa.substringAfter('@', "")
}

object Upi {
    /** The bank and app handles in common use (NPCI's list moves; an unknown handle is a hint, not proof). */
    val knownHandles = setOf(
        "upi", "ybl", "ibl", "axl", "okaxis", "okhdfcbank", "oksbi", "okicici", "paytm", "ptyes", "ptaxis", "pthdfc", "ptsbi",
        "apl", "yapl", "rapl", "fbl", "axisbank", "hdfcbank", "icici", "sbi", "kotak", "kmbl", "barodampay", "aubank",
        "idfcbank", "idfcfirst", "indus", "federal", "rbl", "airtel", "jio", "freecharge", "waaxis", "wahdfcbank", "wasbi",
        "waicici", "pnb", "boi", "cnrb", "unionbank", "uboi", "yesbank", "yesbankltd", "abfspay", "axisb", "dbs", "hsbc",
        "sc", "citi", "citigold", "idbi", "indianbank", "mahb", "cbin", "ikwik", "postbank", "slice", "jupiteraxis",
        "fifederal", "naviaxis", "superyes", "tapicici", "timecosmos", "pingpay", "dlb", "kbl", "tjsb", "equitas", "ujjivan",
    )

    fun parse(text: String): UpiPayment? {
        val t = text.trim()
        if (!t.startsWith("upi://", ignoreCase = true)) return null
        val query = t.substringAfter('?', "")
        val params = query.split('&').mapNotNull {
            val k = it.substringBefore('=', "").lowercase()
            if (k.isEmpty()) null else k to runCatching { URLDecoder.decode(it.substringAfter('=', ""), "UTF-8") }.getOrDefault(it.substringAfter('='))
        }.toMap()
        val vpa = params["pa"]?.trim() ?: return null
        val payee = params["pn"]?.trim()?.ifBlank { null }
        val amount = params["am"]?.trim()?.ifBlank { null }
        val flags = mutableListOf<String>()
        val handle = vpa.substringAfter('@', "").lowercase()
        if (!vpa.contains('@') || handle.isEmpty()) flags += "The UPI ID is malformed"
        else if (handle !in knownHandles) flags += "Unfamiliar UPI handle @$handle"
        if (payee == null) flags += "No payee name in the code"
        else if (nameMismatch(payee, vpa)) flags += "Name and UPI ID don't match"
        if (amount != null) flags += "Sends $amount from you. Scanning a QR only sends money"
        val pnLower = (payee ?: "").lowercase()
        if (Regex("(?i)(refund|reward|cashback|prize|kyc|customer care|helpline|support)").containsMatchIn(pnLower + " " + (params["tn"] ?: "")))
            flags += "Payee claims to be a refund, prize or helpline"
        return UpiPayment(vpa, payee, amount, params["tn"], params["mc"], flags)
    }

    /** True when no word of the name appears in the UPI ID and the ID is not just a phone number. */
    fun nameMismatch(name: String, vpa: String): Boolean {
        val local = vpa.substringBefore('@').lowercase().filter { it.isLetterOrDigit() }
        if (local.all { it.isDigit() }) return false
        val words = name.lowercase().split(Regex("[^a-z0-9]+")).filter { it.length >= 3 }
        if (words.isEmpty()) return false
        return words.none { w -> local.contains(w.take(4)) }
    }
}
