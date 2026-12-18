// SPDX-License-Identifier: AGPL-3.0-only
// SPDX-FileCopyrightText: 2026 ExtraTunnel (Someet Shende, Shivansh Dwivedi)
package ai.extratunnel.phone.ai

import ai.extratunnel.phone.data.AiCallRow
import ai.extratunnel.phone.shield.CheckState
import ai.extratunnel.phone.shield.PhoneFormat
import ai.extratunnel.phone.shield.InfoGroup
import ai.extratunnel.phone.shield.InfoRow
import ai.extratunnel.phone.shield.Shield
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneOffset

class AiTest {

    private fun id(name: String) = AiServices.match(name)?.id

    @Test fun matchesMainServices() {
        assertEquals("openai", id("api.openai.com"))
        assertEquals("openai", id("chatgpt.com"))
        assertEquals("openai", id("files.oaiusercontent.com"))
        assertEquals("anthropic", id("claude.ai"))
        assertEquals("anthropic", id("api.anthropic.com"))
        assertEquals("gemini", id("gemini.google.com"))
        assertEquals("gemini", id("generativelanguage.googleapis.com"))
        assertEquals("perplexity", id("www.perplexity.ai"))
        assertEquals("deepseek", id("chat.deepseek.com"))
        assertEquals("mistral", id("chat.mistral.ai"))
        assertEquals("xai", id("grok.com"))
        assertEquals("huggingface", id("huggingface.co"))
        assertEquals("openrouter", id("openrouter.ai"))
    }

    @Test fun matchIgnoresCaseAndTrailingDot() {
        assertEquals("openai", id("API.OpenAI.com."))
    }

    @Test fun doesNotMatchLookalikesOrPlainGoogle() {
        assertNull(id("www.google.com"))
        assertNull(id("googleapis.com"))
        assertNull(id("notopenai.com"))
        assertNull(id("openai.com.evil.example"))
        assertNull(id("com"))
    }

    @Test fun knowsAppPackages() {
        assertEquals("openai", AiServices.forPackage("com.openai.chatgpt")?.id)
        assertEquals("anthropic", AiServices.forPackage("com.anthropic.claude")?.id)
        assertNull(AiServices.forPackage("com.android.chrome"))
    }

    private val zone = ZoneOffset.UTC
    private val today = LocalDate.of(2026, 12, 17)
    private fun at(day: LocalDate, h: Int) = day.atStartOfDay(zone).toInstant().toEpochMilli() + h * 3_600_000L

    private val rows = listOf(
        AiCallRow(1, at(today, 9), "openai", "chatgpt.com", "com.android.chrome", "Chrome", 3),
        AiCallRow(2, at(today, 10), "gemini", "gemini.google.com", "com.android.chrome", "Chrome", 1),
        AiCallRow(3, at(today.minusDays(1), 8), "openai", "api.openai.com", "com.openai.chatgpt", "ChatGPT", 5),
        AiCallRow(4, at(today.minusDays(9), 8), "anthropic", "claude.ai", null, null, 2),
    )

    @Test fun countsPerServiceAndApp() {
        val since = at(today.minusDays(6), 0)
        val s = AiStats.byService(rows, since)
        // A row is one call however many lookups it folded.
        assertEquals(listOf("openai" to 2, "gemini" to 1), s.map { it.serviceId to it.calls })
        val a = AiStats.byApp(rows, 0)
        assertEquals("Chrome", a.first().label)
        assertEquals(2, a.first().calls)
        assertEquals(listOf("openai", "gemini"), a.first { it.label == "Chrome" }.services)
        assertTrue(a.any { it.label == "Unknown app" && it.calls == 1 })
    }

    @Test fun perDayIsOldestFirst() {
        assertEquals(listOf(0, 1, 2), AiStats.perDay(rows, today, 3, zone))
        val by = AiStats.perDayByService(rows, today, 2, zone)
        assertEquals(today, by.last().first)
        assertEquals(mapOf("ChatGPT" to 1, "Gemini" to 1), by.last().second)
    }

    // ---- AI check: sealing on this phone (or a paired computer) passes; watching alone doesn't

    @Test fun aiCheckPassesWithoutComputer() {
        val watchingOnly = Shield.aiCheck(watching = true, sealUsed = false, sealTotal = 0, computerOn = false, computer = null)
        assertEquals(CheckState.FAIL, watchingOnly.state)
        assertEquals("Watching AI calls · nothing sealed yet", watchingOnly.detail)
        assertEquals(CheckState.PASS, Shield.aiCheck(watching = false, sealUsed = true, sealTotal = 4, computerOn = false, computer = null).state)
        assertEquals(CheckState.PASS, Shield.aiCheck(watching = false, sealUsed = false, sealTotal = 0, computerOn = true, computer = "Mac").state)
        val off = Shield.aiCheck(watching = false, sealUsed = false, sealTotal = 0, computerOn = false, computer = null)
        assertEquals(CheckState.FAIL, off.state)
        assertEquals("Not set up on this phone", off.detail)
    }

    // ---- "This phone" formatting

    @Test fun formatsDeviceNumbers() {
        assertEquals("0 B", PhoneFormat.bytes(0))
        assertEquals("512 MB", PhoneFormat.bytes(512L shl 20))
        assertEquals("7.6 GB", PhoneFormat.bytes(8_160_000_000))
        assertEquals("2d 3h 4m", PhoneFormat.uptime(((2 * 24 + 3) * 60 + 4) * 60_000L))
        assertEquals("12m", PhoneFormat.uptime(12 * 60_000L))
        assertEquals("120 Hz", PhoneFormat.hz(119.9f))
        assertEquals("31.5 °C", PhoneFormat.tempC(315))
        assertEquals("2.84 GHz", PhoneFormat.ghz(2_841_600))
        assertEquals("900 MHz", PhoneFormat.ghz(900_000))
        assertEquals("xxhdpi", PhoneFormat.densityBucket(420))
        assertEquals("6.3 in", PhoneFormat.inches(1080, 2400, 416f, 416f))
        assertEquals("Android 16 (API 36)", PhoneFormat.android("16", 36))
    }

    @Test fun formatsPatchAge() {
        assertEquals("5 Nov 2026 · 42 days old", PhoneFormat.patch(LocalDate.of(2026, 11, 5), today))
        assertEquals("17 Dec 2026 · this month", PhoneFormat.patch(today, today))
        assertNull(PhoneFormat.patch(null, today))
    }

    @Test fun exportSaysWhatIsHidden() {
        val text = PhoneFormat.export(listOf(
            InfoGroup("ids", "Identifiers", listOf(
                InfoRow("IMEI", null, "Android hides this from apps", hidden = true),
                InfoRow("Android ID", "a1b2c3"),
            )),
        ), "Pixel 9 · Android 16", "17 Dec 2026")
        assertTrue(text.startsWith("Pixel 9 · Android 16\n17 Dec 2026\n"))
        assertTrue(text.contains("  IMEI: Android hides this from apps\n"))
        assertTrue(text.contains("  Android ID: a1b2c3\n"))
    }
}
