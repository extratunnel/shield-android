// SPDX-License-Identifier: AGPL-3.0-only
// SPDX-FileCopyrightText: 2026 ExtraTunnel (Someet Shende, Shivansh Dwivedi)
package ai.extratunnel.phone.seal

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SealTest {

    private fun types(text: String) = Detect.scan(text).map { it.type to text.substring(it.start, it.end) }

    private fun found(text: String, type: SealType, value: String) {
        val t = types(text)
        assertTrue("expected $type '$value' in $t", t.contains(type to value))
    }

    private fun none(text: String) = assertEquals(emptyList<Pair<SealType, String>>(), types(text))

    // ---- validators

    @Test fun luhnAndCards() {
        assertTrue(Validators.luhn("4111111111111111"))
        assertFalse(Validators.luhn("4111111111111112"))
        assertTrue(Validators.card("4111 1111 1111 1111"))
        assertFalse(Validators.card("1234 5678 9012 3456"))
    }

    @Test fun cardBeforeCommaAndNotAadhaar() {
        found("card 4111111111111111, call me", SealType.CARD, "4111111111111111")
        found("Card 4111 1111 1111 1111, expires soon", SealType.CARD, "4111 1111 1111 1111")
        // The first 12 digits of a grouped card must never be read as an Aadhaar number.
        for (c in listOf("4111 1111 1111 1111", "5500 0000 0000 0004", "4000 0566 5566 5556", "5555 5555 5555 4444", "4242 4242 4242 4242")) {
            val t = types("pay with $c today")
            assertTrue("card $c in $t", t.contains(SealType.CARD to c))
            assertFalse("no ID inside $c: $t", t.any { it.first == SealType.ID })
        }
        none("1,234,567,890,123,456")
    }

    @Test fun ibanChecksum() {
        assertTrue(Validators.iban("GB82 WEST 1234 5698 7654 32"))
        assertTrue(Validators.iban("DE89370400440532013000"))
        assertFalse(Validators.iban("GB82 WEST 1234 5698 7654 33"))
    }

    @Test fun ssnRules() {
        assertTrue(Validators.usSsn("536-22-1234"))
        assertFalse(Validators.usSsn("000-12-3456"))
        assertFalse(Validators.usSsn("666-12-3456"))
        assertFalse(Validators.usSsn("900-12-3456"))
    }

    @Test fun aadhaarAndPan() {
        assertTrue(Validators.verhoeff("2363"))
        assertFalse(Validators.verhoeff("2364"))
        assertTrue(Validators.pan("ABCPE1234F"))
        assertFalse(Validators.pan("ABCXE1234F"))
    }

    @Test fun ipv4Bounds() {
        assertTrue(Validators.ipv4("192.168.1.20"))
        assertFalse(Validators.ipv4("256.1.1.1"))
    }

    // ---- detectors

    @Test fun findsEmailPhoneCard() {
        val s = "Mail priya.sharma@example.com or call +1 415 555 0134. Card 4111 1111 1111 1111 exp 09/29."
        found(s, SealType.EMAIL, "priya.sharma@example.com")
        found(s, SealType.PHONE, "+1 415 555 0134")
        found(s, SealType.CARD, "4111 1111 1111 1111")
    }

    @Test fun rejectsCardThatFailsLuhn() {
        assertFalse(types("Order 4111 1111 1111 1112 shipped").any { it.first == SealType.CARD })
    }

    @Test fun findsKeysAndTokens() {
        found("export OPENAI_API_KEY=sk-proj-4f9aB2cD8eF1gH7iJ3kL6mN0pQ5rS9tU", SealType.SECRET, "sk-proj-4f9aB2cD8eF1gH7iJ3kL6mN0pQ5rS9tU")
        found("aws key AKIAIOSFODNN7EXAMPLE here", SealType.SECRET, "AKIAIOSFODNN7EXAMPLE")
        found("token ghp_16C7e42F292c6912E7710c838347Ae178B4a ok", SealType.SECRET, "ghp_16C7e42F292c6912E7710c838347Ae178B4a")
        val jwt = "eyJhbGciOiJIUzI1NiJ9.eyJzdWIiOiIxMjM0NTY3ODkwIn0.dozjgNryP4J3jVmNHl0w5N_XgL0n3I9PlFUP0THsR8U"
        assertTrue(types("Bearer-less $jwt").any { it.first == SealType.SECRET && it.second.contains("eyJhbGciOiJIUzI1NiJ9") })
    }

    @Test fun findsIbanSsnAadhaarPan() {
        found("Pay to GB82 WEST 1234 5698 7654 32 today", SealType.ID, "GB82 WEST 1234 5698 7654 32")
        found("SSN: 536-22-1234", SealType.ID, "536-22-1234")
        found("PAN ABCPE1234F on file", SealType.ID, "ABCPE1234F")
    }

    @Test fun findsIpButNotVersions() {
        found("server at 10.0.4.17 is down", SealType.IP, "10.0.4.17")
        assertFalse(types("Updated to version 1.2.3.4 today").any { it.first == SealType.IP })
    }

    @Test fun findsDobNearCue() {
        assertTrue(types("Date of birth: 14/03/1988").any { it.first == SealType.DATE })
        assertFalse(types("The meeting is on 14/03/2026").any { it.first == SealType.DATE })
    }

    @Test fun findsLabelledNamesAndLaterMentions() {
        val s = "Name: Priya Sharma\nPriya asked about her refund."
        found(s, SealType.NAME, "Priya Sharma")
        found(s, SealType.NAME, "Priya")
    }

    @Test fun plainProseHasNothing() {
        none("Can you summarise this article about rainfall in the Western Ghats?")
    }

    @Test fun findingsDoNotOverlap() {
        val f = Detect.scan("Email me: a.b@example.com, card 4111111111111111, ip 8.8.8.8")
        f.zipWithNext().forEach { (a, b) -> assertTrue("$a overlaps $b", a.end <= b.start) }
    }

    // ---- sealing round trip

    @Test fun sealRestoreRoundTrip() {
        val v = SealVault()
        val text = "Hi, I'm writing for Name: Priya Sharma, email priya@example.com, card 4111 1111 1111 1111."
        val r = Sealer.seal(text, v)
        assertTrue(r.count >= 3)
        assertFalse(r.text.contains("priya@example.com"))
        assertFalse(r.text.contains("4111"))
        assertTrue(r.text.contains("⟦EMAIL_1⟧"))
        assertEquals(text, Sealer.restore(r.text, v).text)
    }

    @Test fun sameValueGetsSameStandIn() {
        val v = SealVault()
        val a = Sealer.seal("mail a@example.com", v)
        val b = Sealer.seal("again a@example.com and b@example.com", v)
        assertTrue(a.text.contains("⟦EMAIL_1⟧"))
        assertTrue(b.text.contains("⟦EMAIL_1⟧"))
        assertTrue(b.text.contains("⟦EMAIL_2⟧"))
    }

    @Test fun restoreAcceptsLooseForms() {
        val v = SealVault()
        Sealer.seal("email a@example.com", v)
        assertEquals("Write to a@example.com, a@example.com, a@example.com.",
            Sealer.restore("Write to [EMAIL_1], ⟦ EMAIL_1 ⟧, EMAIL_1.", v).text)
        val r = Sealer.restore("Unknown ⟦EMAIL_9⟧ stays", v)
        assertEquals("Unknown ⟦EMAIL_9⟧ stays", r.text)
        assertEquals(listOf("EMAIL_9"), r.unknown)
        assertTrue(Sealer.hasHandles("x ⟦NAME_2⟧"))
        assertFalse(Sealer.hasHandles("plain text"))
    }

    @Test fun vaultSurvivesJson() {
        val v = SealVault()
        val sealed = Sealer.seal("card 4111 1111 1111 1111, mail z@example.org", v).text
        val back = SealVault.fromJson(v.toJson())
        assertEquals(Sealer.restore(sealed, v).text, Sealer.restore(sealed, back).text)
        // New handles keep counting after a reload.
        val next = Sealer.seal("mail y@example.org", back).text
        assertTrue(next, next.contains("⟦EMAIL_2⟧"))
    }

    @Test fun vaultTrimKeepsNewest() {
        val v = SealVault()
        (1..10).forEach { v.handleFor(SealType.EMAIL, "u$it@example.com", now = it.toLong()) }
        v.trim(4)
        assertEquals(4, v.entries().size)
        assertEquals("u10@example.com", v.entries().last().text)
    }

    @Test fun summaryCountsKinds() {
        val r = Sealer.seal("a@example.com b@example.com 4111 1111 1111 1111", SealVault())
        assertEquals("email" to 2, r.summary().first())
    }

    // ---- a device report (This phone › Export) holds things that only look private

    private val deviceReport = """Google sdk_gphone64_arm64 · Android 15 (API 35)
From ExtraTunnel, 17 Dec 2026 20:40

Device
  Model: sdk_gphone64_arm64
  Manufacturer: Google
  Brand: Google
  Device name: sdk_gphone64_arm64
  Codename: emu64a · sdk_gphone64_arm64
  Hardware: ranchu · board goldfish_arm64
  Chip (SoC): AOSP ranchu

Software
  Android version: Android 15 (API 35)
  Security patch: 5 Sep 2024 · 833 days old
  Build number: AE3A.240806.036
  Build fingerprint: google/sdk_gphone64_arm64/emu64a:15/AE3A.240806.036/12592187:user/release-keys
  Build type: user · release-keys
  Kernel: 6.6.30-android15-8-gdd9c02ccfe27-ab11987101-4k
  Baseband (radio): 1.0.0.0
  Google Play services: 26.49.34 (260400-1044288524)
  Google Play Store: 55.0.19-34 [0] [PR] 1042324153
  ExtraTunnel: 1.2.0 (4)

Identifiers
  IMEI: Android hides this from apps since Android 10. Dial *#06# or open About phone to see it.
  Android ID (this app): b39eee3c331771f0

SIM and phone number
  Mobile network: T-Mobile
  SIM 1 · phone number: +15551234567
  SIM 1 · carrier: T-Mobile · US · 310-260
  SIM 1 · name: T-Mobile
Network
  Wi-Fi name: AndroidWifi
  Router (BSSID): 02:15:b2:00:00:01
  Gateway: 10.0.2.2
  Bluetooth name: Pixel of Alex
Time and region
  Time zone: Asia/Kolkata
  Language: English (United States)
"""

    @Test fun deviceReportKeepsOnlyRealDetails() {
        val f = types(deviceReport)
        assertTrue(f.toString(), f.contains(SealType.PHONE to "+15551234567"))
        assertTrue(f.toString(), f.contains(SealType.IP to "10.0.2.2"))
        // "Wi-Fi name:", "SIM 1 · name:" and "Device name:" are not people; build ids are not keys or cards;
        // a MAC is not an IP; 1.0.0.0 is a version.
        assertFalse(f.toString(), f.any { it.first == SealType.NAME && it.second in setOf("T-Mobile", "AndroidWifi") })
        assertFalse(f.toString(), f.any { it.first == SealType.SECRET || it.first == SealType.CARD })
        assertFalse(f.toString(), f.any { it.second == "02:15:b2:00:00:01" || it.second == "1.0.0.0" })
    }

    @Test fun bareNameLabelStillWorksAtLineStart() {
        found("Order notes\nName: Rahul Verma\nCity: Pune", SealType.NAME, "Rahul Verma")
        found("- name: Rahul Verma", SealType.NAME, "Rahul Verma")
        found("My name: Rahul Verma", SealType.NAME, "Rahul Verma")
        assertFalse(types("Device name: Pixel Fold").any { it.first == SealType.NAME })
    }

    @Test fun cardGroupingMatters() {
        found("card 4111-1111-1111-1111 ok", SealType.CARD, "4111-1111-1111-1111")
        found("amex 3782 822463 10005 ok", SealType.CARD, "3782 822463 10005")
        assertFalse(types("ref 260400-1044288524").any { it.first == SealType.CARD })
    }
}
