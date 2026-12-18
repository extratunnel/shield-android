// SPDX-License-Identifier: AGPL-3.0-only
// SPDX-FileCopyrightText: 2026 ExtraTunnel (Someet Shende, Shivansh Dwivedi)
package ai.extratunnel.phone.core

import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.qrcode.QRCodeWriter
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PairLinkTest {
    private val fp = "ab12" + "0".repeat(60)

    @Test fun parsesTheExampleFromPhonesMd() {
        val r = PairLink.parse(
            "extratunnel://pair?v=1&gw=http%3A%2F%2F192.168.1.20%3A8789&code=K7QM4XRT&name=Alex%E2%80%99s%20MacBook%20Pro&fp=$fp",
        )
        val link = (r as PairLink.Companion.Result.Ok).link
        assertEquals("http://192.168.1.20:8789", link.gateway)
        assertEquals("K7QM4XRT", link.code)
        assertEquals("Alex’s MacBook Pro", link.name)
        assertEquals(fp, link.fingerprint)
    }

    @Test fun acceptsPlusAsSpaceDashedCodeAndUpperCaseFingerprint() {
        val r = PairLink.parse("extratunnel://pair?gw=https%3A%2F%2Fgw.example.com%2F&code=k7qm-4xrt&name=Office+PC&fp=" + fp.uppercase().chunked(2).joinToString(":"))
        val link = (r as PairLink.Companion.Result.Ok).link
        assertEquals("https://gw.example.com", link.gateway)
        assertEquals("K7QM4XRT", link.code)
        assertEquals("Office PC", link.name)
        assertEquals(fp, link.fingerprint)
    }

    @Test fun rejectsOtherCodesAndDamagedOnes() {
        assertTrue(PairLink.parse("https://example.com/?code=K7QM4XRT") is PairLink.Companion.Result.Bad)
        assertTrue(PairLink.parse("extratunnel://pair?gw=http%3A%2F%2F1.2.3.4%3A8789&code=K7QM") is PairLink.Companion.Result.Bad)
        assertTrue(PairLink.parse("extratunnel://pair?code=K7QM4XRT") is PairLink.Companion.Result.Bad)
        assertTrue(PairLink.parse("extratunnel://pair?gw=ftp%3A%2F%2F1.2.3.4&code=K7QM4XRT") is PairLink.Companion.Result.Bad)
        val newer = PairLink.parse("extratunnel://pair?v=2&gw=http%3A%2F%2F1.2.3.4%3A8789&code=K7QM4XRT")
        assertTrue((newer as PairLink.Companion.Result.Bad).reason.contains("Update"))
    }

    @Test fun missingNameFallsBackToHostAndBadFingerprintIsDropped() {
        val r = PairLink.parse("extratunnel://pair?gw=http%3A%2F%2F10.0.0.5%3A8789&code=K7QM4XRT&fp=nothex")
        val link = (r as PairLink.Companion.Result.Ok).link
        assertEquals("10.0.0.5", link.name)
        assertNull(link.fingerprint)
    }
}

class PairCodeTest {
    @Test fun normalisesWhatPeopleType() {
        assertEquals("K7QM4XRT", PairCode.normalise("k7qm-4xrt"))
        assertEquals("K7QM4XRT", PairCode.normalise(" K7QM 4XRT "))
        assertEquals("K7QM4XRT", PairCode.normalise("K7QM–4XRT"))
        assertTrue(PairCode.isValid("K7QM4XRT"))
    }

    @Test fun explainsWhatIsWrong() {
        assertNull(PairCode.problem("k7qm-4xrt"))
        assertTrue(PairCode.problem("K7QM0XRT")!!.contains("0, O, 1, I or L"))
        assertTrue(PairCode.problem("K7QM4XR")!!.contains("This one has 7"))
        assertTrue(PairCode.problem("")!!.contains("8-character"))
        assertFalse(PairCode.isValid("K7QM4XRL"))
    }

    @Test fun displaysWithADash() {
        assertEquals("K7QM-4XRT", PairCode.display("K7QM4XRT"))
    }
}

class GatewayAddressTest {
    @Test fun addsSchemeAndDefaultPort() {
        assertEquals("http://192.168.1.20:8789", GatewayAddress.normalise("192.168.1.20"))
        assertEquals("http://192.168.1.20:18789", GatewayAddress.normalise("192.168.1.20:18789/"))
        assertEquals("http://192.168.1.20:8789", GatewayAddress.normalise("http://192.168.1.20:8789/phone/v1"))
        assertEquals("https://gw.extratunnel.ai", GatewayAddress.normalise("https://gw.extratunnel.ai"))
        assertEquals("https://gw.extratunnel.ai/team/a", GatewayAddress.normalise("https://gw.extratunnel.ai/team/a/"))
        assertNull(GatewayAddress.normalise(""))
        assertNull(GatewayAddress.normalise("not an address"))
        assertNull(GatewayAddress.normalise("ftp://x"))
        assertEquals("192.168.1.20", GatewayAddress.host("http://192.168.1.20:8789"))
    }

    @Test fun pacUrlGetsTheToken() {
        assertEquals("http://h:8789/phone/v1/proxy.pac?t=abc", PacUrl.resolve("/phone/v1/proxy.pac", "http://h:8789", "abc"))
        assertEquals("http://h:8789/phone/v1/proxy.pac?t=xyz", PacUrl.resolve("http://h:8789/phone/v1/proxy.pac?t=xyz", "http://h:8789", "abc"))
        assertEquals("http://h:8789/phone/v1/proxy.pac?t=a%2Bb", PacUrl.resolve("", "http://h:8789", "a+b"))
    }
}

class FormatTest {
    @Test fun timerIsMmSsUnderAnHourAndHMmSsAfter() {
        assertEquals("00:00", Format.elapsed(0))
        assertEquals("00:07", Format.elapsed(7))
        assertEquals("04:12", Format.elapsed(252))
        assertEquals("59:59", Format.elapsed(3599))
        assertEquals("1:00:00", Format.elapsed(3600))
        assertEquals("1:04:12", Format.elapsed(3852))
        assertEquals("26:00:01", Format.elapsed(93601))
        assertEquals("00:00", Format.elapsed(-5))
    }

    @Test fun countsReadLikeTheOtherApps() {
        assertEquals("12 requests sealed", Format.sealed(12))
        assertEquals("1 request sealed", Format.sealed(1))
        assertEquals("40 details kept", Format.kept(40))
        assertEquals("1 detail kept", Format.kept(1))
        assertEquals("1,204 requests sealed · 0 details kept", Format.notificationLine(1204, 0))
    }

    @Test fun clockUsesTheComputersTimeNotThePhones() {
        // The computer says the phone connected an hour ago; the phone's own clock is irrelevant.
        val clock = ConnectedClock.from(since = 1764230400, now = 1764234000, fetchedAtMonoMs = 50_000)
        assertEquals(3600, clock.elapsedAt(50_000))
        assertEquals(3612, clock.elapsedAt(62_500))
        assertEquals("1:00:12", Format.elapsed(clock.elapsedAt(62_000)))
        // setWhen: a phone whose wall clock reads 1,000,000 ms at mono 62,500 started 3,612.5 s earlier.
        assertEquals(1_000_000L - 3_612_500L, clock.startedAtWallMs(1_000_000L, 62_500))
        assertEquals("00:00", Format.elapsed(ConnectedClock.from(since = 200, now = 100, fetchedAtMonoMs = 0).elapsedAt(0)))
    }

    @Test fun ago() {
        assertEquals("now", Format.ago(100, 102))
        assertEquals("12s", Format.ago(100, 112))
        assertEquals("4m", Format.ago(0, 250))
        assertEquals("2h", Format.ago(0, 7300))
    }
}

class StatusTest {
    private val example = """
        {
          "connected": true, "since": 1764230400, "now": 1764234000, "state": "on", "headline": "Connected",
          "sub": "AI calls from this phone's browsers are sealed by Alex's MacBook Pro.",
          "gateway": {"name": "Alex's MacBook Pro", "kind": "computer", "stance": "protect", "stance_name": "Protect", "sandbox": false},
          "certificate": {"sha256": "AB12", "seen_trusted": true},
          "session": {"requests": 12, "kept": 40, "blocked": 0, "passed": 1},
          "today": {"requests": 30, "kept": 95, "blocked": 0},
          "events": [{"n": 7, "ts": 1764233990, "app": "Chrome", "host": "chatgpt.com", "verdict": "sealed", "kept": 3}],
          "last": 7,
          "skipped": [{"host": "api.openai.com", "why": "The app did not accept the certificate, so it is passed through unread."}]
        }
    """.trimIndent()

    @Test fun parsesTheExampleFromPhonesMd() {
        val s = Status.parse(example)
        assertTrue(s.connected)
        assertEquals(1764230400, s.since)
        assertEquals(1764234000, s.now)
        assertEquals("on", s.state)
        assertEquals("Alex's MacBook Pro", s.gateway.name)
        assertEquals("Protect", s.gateway.stanceName)
        assertEquals("ab12", s.certificate.sha256)
        assertTrue(s.certificate.seenTrusted)
        assertEquals(Counts(12, 40, 0, 1), s.session)
        assertEquals(30, s.today.requests)
        assertEquals(95, s.today.kept)
        assertEquals(1, s.events.size)
        assertEquals(Event(7, 1764233990, "Chrome", "chatgpt.com", "sealed", 3), s.events[0])
        assertEquals(7, s.last)
        assertEquals("api.openai.com", s.skipped[0].host)
    }

    @Test fun missingFieldsGetSafeDefaults() {
        val s = Status.parse("""{"connected": false}""")
        assertFalse(s.connected)
        assertEquals("off", s.state)
        assertEquals(0, s.session.requests)
        assertTrue(s.events.isEmpty())
        assertFalse(s.certificate.seenTrusted)
        val needs = Status.parse("""{"connected": true, "state": "needs", "events": [{"n": 3}, {"n": 1}]}""")
        assertEquals("needs", needs.state)
        assertEquals(listOf(1L, 3L), needs.events.map { it.n })
        assertEquals(3, needs.last)
    }

    @Test fun theRealGatewaysNullsAndExtraFieldsAreFine() {
        // app/extratunnel/phones.py sends "since": null while not connected, and a "device" object.
        val s = Status.parse("""{"connected": false, "since": null, "now": 1795729532, "state": "off", "device": {"id": "ph_1"},
            "gateway": {"name": "Mac", "stance": null, "stance_name": null}, "certificate": {"sha256": null, "seen_trusted": false}, "events": [], "last": 0}""")
        assertFalse(s.connected)
        assertEquals(0, s.since)
        assertEquals("", s.certificate.sha256)
        assertEquals("", s.gateway.stance)
        assertEquals("", s.gateway.stanceName)
        assertEquals("Mac", s.gateway.name)
    }

    @Test fun eventsMergeAcrossPollsNewestLastAtMostTwenty() {
        val old = (1L..15L).map { Event(it, it, "Chrome", "h$it", "sealed", 0) }
        val next = Status(events = (14L..30L).map { Event(it, it, "Chrome", "h$it", "sealed", 1) })
        val merged = next.mergeEvents(old)
        assertEquals(20, merged.size)
        assertEquals(11L, merged.first().n)
        assertEquals(30L, merged.last().n)
        assertEquals(1L, merged.first { it.n == 14L }.kept)
    }

    @Test fun pairAnswerAndErrors() {
        val p = PairResult.parse(
            """{"device_id": "d1", "token": "t0k", "gateway": {"name": "Mac", "kind": "computer"},
               "ca": {"pem": "-----BEGIN CERTIFICATE-----\nAAAA\n-----END CERTIFICATE-----\n", "sha256": "AB:CD", "name": "ExtraTunnel"},
               "pac_url": "http://192.168.1.20:8789/phone/v1/proxy.pac?t=t0k", "proxy": {"host": "192.168.1.20", "port": 8790}}""",
        )
        assertEquals("t0k", p.token)
        assertEquals("abcd", p.caSha256)
        assertEquals(8790, p.proxyPort)
        assertEquals("Mac", p.gateway.name)
        val e = ApiErrorBody.parse("""{"error": "That code is wrong.", "code": "bad_code"}""")!!
        assertEquals("bad_code", e.code)
        assertNull(ApiErrorBody.parse("<html>"))
        assertTrue(GatewayError(401, "unpaired", "x").unpaired)
        assertFalse(GatewayError(400, "bad_code", "x").unpaired)
    }

    @Test fun fingerprintOfAPem() {
        // DER bytes "AAAA" base64 -> 0x00 0x00 0x00; its SHA-256 is fixed.
        val pem = "-----BEGIN CERTIFICATE-----\nAAAA\n-----END CERTIFICATE-----\n"
        assertEquals("709e80c88487a2411e1ee4dfb9f22a861492d20c4765150c0c794abd70f8147c", Certificates.pemSha256(pem))
        assertNull(Certificates.pemSha256("nothing"))
        assertTrue(Fingerprint.same("70:9E:80:C8:84:87:A2:41:1E:1E:E4:DF:B9:F2:2A:86:14:92:D2:0C:47:65:15:0C:0C:79:4A:BD:70:F8:14:7C",
            "709e80c88487a2411e1ee4dfb9f22a861492d20c4765150c0c794abd70f8147c"))
        assertFalse(Fingerprint.same("ab", "ab"))
    }
}

class QrDecoderTest {
    @Test fun readsAPairingQrFromALuminancePlane() {
        val text = "extratunnel://pair?v=1&gw=http%3A%2F%2F192.168.1.20%3A8789&code=K7QM4XRT&name=Mac&fp=" + "ab".repeat(32)
        val matrix = QRCodeWriter().encode(text, BarcodeFormat.QR_CODE, 300, 300, mapOf(EncodeHintType.MARGIN to 4))
        // A camera-like plane: rows padded to a stride wider than the image.
        val stride = 320
        val plane = ByteArray(stride * 300) { 0x80.toByte() }
        for (y in 0 until 300) for (x in 0 until 300) plane[y * stride + x] = if (matrix.get(x, y)) 20 else 235.toByte()
        assertEquals(text, QrDecoder.decode(plane, stride, 300, 300))
        // Light on dark (a dark-mode screen) reads too.
        for (y in 0 until 300) for (x in 0 until 300) plane[y * stride + x] = if (matrix.get(x, y)) 235.toByte() else 20
        assertEquals(text, QrDecoder.decode(plane, stride, 300, 300))
        assertNull(QrDecoder.decode(ByteArray(stride * 300), stride, 300, 300))
    }
}

/** H21: plain http only to this network, and a response parser that copes with what small servers send. */
class LanHttpTest {
    private fun addr(s: String) = java.net.InetAddress.getByName(s)

    @Test fun privateRangesOnly() {
        for (a in listOf("10.0.0.5", "172.16.4.1", "172.31.255.1", "192.168.1.20", "169.254.3.3", "100.64.0.1", "100.127.255.1", "127.0.0.1", "fd00::1", "fe80::1", "::1")) {
            assertTrue(a, LanHttp.isPrivate(addr(a)))
        }
        for (a in listOf("8.8.8.8", "1.1.1.1", "172.32.0.1", "100.128.0.1", "192.169.0.1", "2001:4860:4860::8888")) {
            assertFalse(a, LanHttp.isPrivate(addr(a)))
        }
    }

    @Test fun refusesPublicHostBeforeConnecting() {
        try {
            LanHttp.request("http://8.8.8.8:8789/phone/v1/hello", "GET", emptyMap(), null, 100, 100)
            throw AssertionError("should have refused")
        } catch (e: LanHttp.NotLocal) {
            assertTrue(e.message!!.contains("https://"))
        }
    }

    @Test fun parsesContentLength() {
        val r = LanHttp.parse("HTTP/1.1 200 OK\r\nContent-Type: application/json\r\nContent-Length: 11\r\n\r\n{\"ok\":true}extra".byteInputStream())
        assertEquals(200, r.status)
        assertEquals("{\"ok\":true}", r.body)
    }

    @Test fun parsesChunkedAndReadToEnd() {
        val chunked = LanHttp.parse("HTTP/1.1 401 Unauthorized\r\nTransfer-Encoding: chunked\r\n\r\n5\r\n{\"err\r\n6\r\nor\":1}\r\n0\r\n\r\n".byteInputStream())
        assertEquals(401, chunked.status)
        assertEquals("{\"error\":1}", chunked.body)
        val eof = LanHttp.parse("HTTP/1.0 200 OK\r\nServer: x\r\n\r\nhello".byteInputStream())
        assertEquals("hello", eof.body)
    }

    @Test fun requestHead() {
        val h = LanHttp.requestHead("POST", "/phone/v1/pair", "192.168.1.20:8789", mapOf("Accept" to "application/json"), 2)
        assertTrue(h.startsWith("POST /phone/v1/pair HTTP/1.1\r\nHost: 192.168.1.20:8789\r\nConnection: close\r\n"))
        assertTrue(h.endsWith("Content-Length: 2\r\n\r\n"))
    }
}
