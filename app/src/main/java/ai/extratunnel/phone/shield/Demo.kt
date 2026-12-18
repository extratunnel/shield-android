// SPDX-License-Identifier: AGPL-3.0-only
// SPDX-FileCopyrightText: 2026 ExtraTunnel (Someet Shende, Shivansh Dwivedi)
package ai.extratunnel.phone.shield

import ai.extratunnel.phone.data.Receipt

/**
 * Demo mode: sample receipts so an empty phone shows what the shields look like at work. Every row is
 * marked demo (a separate receipt chain), every screen that shows one says "Demo", and turning demo mode off
 * deletes them. Only debug and demo builds (ai.extratunnel.phone.demo) can turn it on; the store build can't.
 */
object Demo {
    const val CODE = "123456"

    private data class S(val shield: ShieldId, val kind: String, val sev: Int, val title: String, val detail: String, val subject: String? = null, val app: String? = null)

    private val samples = listOf(
        S(ShieldId.CALLS, "flagged", 2, "Silenced +1 900 555 0199", "Premium-rate number · US and Canada premium-rate (900): calling back can cost a lot", "+19005550199"),
        S(ShieldId.MESSAGES, "blocked", 3, "Likely scam from +1 415 555 0134", "Unpaid toll threat · Rushes you · Short link hides where it goes", "bit.ly", "Messages"),
        S(ShieldId.DNS, "blocked", 3, "Blocked paypal-verify-account.top", "phishing · Chrome", "paypal-verify-account.top", "Chrome"),
        S(ShieldId.DNS, "blocked", 0, "Blocked graph.adnetwork.biz", "tracker · Weather Live", "graph.adnetwork.biz", "Weather Live"),
        S(ShieldId.NOTIFS, "flagged", 2, "Be careful from WhatsApp", "Says you won a prize · First time this phone has seen it", "lucky-draw.win", "WhatsApp"),
        S(ShieldId.LINKS, "flagged", 3, "QR link: dhl-parcel-fee.top", "Likely scam · copies a courier · new domain", "dhl-parcel-fee.top"),
        S(ShieldId.APPS, "flagged", 3, "QR Scanner Free is high risk", "Not from an app store · Can read and tap your screen", "com.qrscan.free", "QR Scanner Free"),
        S(ShieldId.WIFI, "flagged", 2, "New device on Studio-5G", "192.168.1.67 · Espressif", "192.168.1.67"),
        S(ShieldId.AI, "sealed", 1, "Sealed 3 details to ChatGPT", "name, email, card · Chrome", "chatgpt.com", "Chrome"),
        S(ShieldId.CALLS, "blocked", 3, "Blocked +1 202 555 0147", "Blocked by you · On your block list", "+12025550147"),
        S(ShieldId.IDENTITY, "flagged", 3, "A password is in 3 leaks", "Checked with k-anonymity (5 of 40 hex sent)", null),
        S(ShieldId.DNS, "blocked", 1, "Per-app rule stopped Puzzle Blast", "ads.example-cdn.net on mobile data", "ads.example-cdn.net", "Puzzle Blast"),
    )

    suspend fun seed() {
        val now = System.currentTimeMillis()
        val n = samples.size * 3
        repeat(n) { i ->
            val s = samples[i % samples.size]
            val ts = now - (n - i) * 271L * 60_000 - (i * 7919L % 1800_000)
            Shield.receipts.write(Receipt(ts = ts, shield = s.shield.key, kind = s.kind, severity = s.sev,
                title = s.title, detail = s.detail, subject = s.subject, app = s.app, demo = true))
        }
    }
}
