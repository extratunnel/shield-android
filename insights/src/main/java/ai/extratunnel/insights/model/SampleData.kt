// SPDX-License-Identifier: AGPL-3.0-only
// SPDX-FileCopyrightText: 2026 ExtraTunnel (Someet Shende, Shivansh Dwivedi)
package ai.extratunnel.insights.model

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.random.Random

/** Realistic, deterministic sample data for demos, previews and screenshots. Same seed, same data. */
object SampleData {

    private const val DAY = 86_400_000L
    private const val HOUR = 3_600_000L
    private const val GB = 1_073_741_824L
    private const val MB = 1_048_576L

    fun generate(seed: Long = 7L, nowMillis: Long = System.currentTimeMillis(), zone: ZoneId = ZoneId.systemDefault()): InsightsData {
        val r = Random(seed)
        val today = Instant.ofEpochMilli(nowMillis).atZone(zone).toLocalDate()
        val days90 = (89 downTo 0).map { today.minusDays(it.toLong()) }
        val days30 = days90.takeLast(30)

        val checks = sampleChecks()
        val score = SecurityScore.compute(checks)

        // Score climbs as the person fixes things, with a dip when a risky app arrived.
        val scoreHistory = days90.mapIndexed { i, d ->
            val t = i / 89f
            val base = 58f + (score - 58f) * (1f - exp(-3.2f * t)) / (1f - exp(-3.2f))
            val dip = if (i in 52..58) -9f * sin((i - 52) / 6f * PI.toFloat()) else 0f
            DayValue(d, (base + dip + r.nextFloat() * 3f - 1.5f).coerceIn(0f, 100f))
        }.toMutableList().also { it[it.lastIndex] = DayValue(today, score.toFloat()) }

        val events = sampleEvents(r, nowMillis)

        val callDays = days90.map { d ->
            val weekend = d.dayOfWeek.value >= 6
            val total = (if (weekend) 4 else 9) + r.nextInt(6)
            val spam = r.nextInt(0, 4)
            val scam = if (r.nextFloat() < 0.35f) r.nextInt(1, 3) else 0
            CallDay(d, total, screened = spam + scam + r.nextInt(0, 2), blocked = spam + scam, spam = spam, scamLikely = scam)
        }
        val durations = List(320) { (exp(r.gauss() * 0.9 + 4.6)).roundToInt().coerceIn(4, 3600) }

        val msgDays = days90.map { d ->
            val total = 25 + r.nextInt(40)
            val links = 3 + r.nextInt(9)
            val flagged = if (r.nextFloat() < 0.55f) r.nextInt(1, 5) else 0
            MessageDay(d, total, flagged, links, blockedLinks = (flagged * 0.7f).roundToInt())
        }

        val apps = sampleApps(r, nowMillis)
        val usage = days30.flatMap { d ->
            apps.take(12).mapIndexed { i, a ->
                val heavy = when (i) { 0 -> 900; 1 -> 650; 2 -> 420; 3 -> 300; else -> 160 - i * 8 }
                val wifi = (heavy * (0.5f + r.nextFloat()) * MB).toLong()
                val mobile = (heavy * 0.35f * r.nextFloat() * MB).toLong()
                AppDataUsage(a.packageName, a.label, d, wifi, mobile)
            }
        }

        val network = NetworkInfo(
            ssid = "Studio-5G",
            security = "WPA3",
            bssid = "a4:2b:b0:5c:11:7e",
            gateway = "192.168.1.1",
            dnsServers = listOf("1.1.1.1", "1.0.0.1"),
            privateDns = "dns.extratunnel.ai",
            vpnActive = true,
            lanDevices = sampleLan(nowMillis),
            openPorts = listOf(OpenPort(8080, "tcp", "HTTP dev server"), OpenPort(5353, "udp", "mDNS")),
            blockedDomains = sampleBlocked(r),
            dataUsage = usage,
        )

        val device = DeviceInfo(
            model = "Pixel 9",
            osVersion = "Android 16",
            patchDate = today.minusDays(41),
            storageTotalBytes = 256 * GB,
            storage = listOf(
                StorageSlice("Photos", 61 * GB), StorageSlice("Apps", 48 * GB), StorageSlice("Video", 34 * GB),
                StorageSlice("System", 22 * GB), StorageSlice("Audio", 9 * GB), StorageSlice("Documents", 6 * GB),
                StorageSlice("Other", 11 * GB),
            ),
            ramUsedBytes = (5.3 * GB).toLong(),
            ramTotalBytes = 12 * GB,
            batteryHistory = sampleBattery(r, nowMillis),
        )

        val breaches = listOf(
            Breach("FitTrack", today.minusDays(400), listOf("Email", "Password", "Date of birth"), 2_400_000),
            Breach("ShopMart", today.minusDays(210), listOf("Email", "Phone", "Address"), 11_800_000),
            Breach("PhotoVault", today.minusDays(95), listOf("Email", "Password"), 640_000),
            Breach("TravelNest", today.minusDays(18), listOf("Email", "Name", "Passport no."), 3_100_000),
        )

        val types = listOf("Email", "Name", "Phone", "Card", "Address", "API key", "Health")
        val typeWeights = listOf(14, 11, 7, 3, 4, 2, 1)
        val aiDays = days90.mapIndexed { i, d ->
            val ramp = 0.4f + 0.6f * (i / 89f)
            d to types.zip(typeWeights).associate { (t, w) -> t to (w * ramp * (0.5f + r.nextFloat())).roundToInt() }
        }.map { AiShieldDay(it.first, it.second) }
        val ai = AiShieldStats(
            aiDays,
            listOf(AiProvider("ChatGPT", 1840, 612), AiProvider("Claude", 1310, 388), AiProvider("Gemini", 720, 201),
                AiProvider("Copilot", 540, 230), AiProvider("Perplexity", 260, 41)),
        )

        val services = listOf("ChatGPT" to 9, "Gemini" to 5, "Claude" to 4, "Copilot" to 2, "Perplexity" to 1)
        val aiCalls = days90.mapIndexed { i, d ->
            val ramp = 0.5f + 0.5f * (i / 89f)
            AiCallDay(d, services.associate { (n, w) -> n to (w * ramp * (0.4f + r.nextFloat())).roundToInt() }.filterValues { it > 0 })
        }
        val aiApps = listOf(
            AiAppUse("com.openai.chatgpt", "ChatGPT", 212, listOf("ChatGPT"), 64),
            AiAppUse("com.android.chrome", "Chrome", 148, listOf("Gemini", "Claude", "Perplexity"), 31),
            AiAppUse("com.google.android.apps.bard", "Gemini", 96, listOf("Gemini"), 12),
            AiAppUse("com.microsoft.office.outlook", "Outlook", 41, listOf("Copilot"), 0),
            AiAppUse("com.notes.app", "Notes", 17, listOf("ChatGPT"), 3),
        )

        return InsightsData(
            score = score,
            scoreHistory = scoreHistory,
            events = events,
            callStats = CallStats(callDays, durations),
            messageStats = MessageStats(msgDays),
            appRisks = apps,
            network = network,
            device = device,
            breaches = breaches,
            aiShield = ai,
            receipts = 1472,
            checks = checks,
            funnel = FunnelStats(scanned = 214, flagged = 37, reviewed = 29, fixed = 22),
            nowMillis = nowMillis,
            aiActivity = AiActivityStats(aiCalls, aiApps),
        )
    }

    /** A believable phone: well set up, a few gaps on the network and in identity. */
    fun sampleChecks(): Map<String, CheckState> = CheckIds.ALL.associateWith { CheckState.PASS } + mapOf(
        CheckIds.LAN_NO_UNKNOWN to CheckState.FAIL,
        CheckIds.DEV_OPTIONS_OFF to CheckState.FAIL,
        CheckIds.NO_OPEN_PORTS to CheckState.FAIL,
        CheckIds.PASSWORD_SAFE to CheckState.FAIL,
        CheckIds.USB_DEBUG_OFF to CheckState.UNKNOWN,
    )

    private val countries = listOf(
        "US" to 30, "CN" to 14, "RU" to 11, "NL" to 7, "DE" to 6, "SG" to 5, "IN" to 4, "BR" to 4, "VN" to 3,
        "UA" to 2, "GB" to 4, "FR" to 3, "IE" to 3, "JP" to 2, "KR" to 2, "HK" to 3, "TR" to 2, "NG" to 2,
        "ID" to 2, "IR" to 2, "RO" to 1, "ZA" to 1, "CA" to 2, "AU" to 1, "MX" to 1, "AR" to 1,
    )
    private val domains = listOf(
        "ads.doubleclick-cdn.net", "track.appmetric.io", "t.sdk-analytics.com", "cdn.fastpixel.co", "login-verify-acct.com",
        "secure-bank-update.info", "pool.minexmr.to", "telemetry.vendor-os.net", "graph.adnetwork.biz", "pay-parcel-fee.top",
        "metrics.chatapp.io", "crash.reporting.dev", "beacon.shopkit.com", "rtb.bidstream.io", "c2.botnet-relay.ru",
    )
    private val appNames = listOf("Chrome", "WhatsApp", "Instagram", "QR Scanner Free", "Weather Live", "Flashlight Pro",
        "Spotify", "Maps", "Slack", "PDF Reader+")

    private fun Random.gauss(): Double {
        val u = nextDouble().coerceAtLeast(1e-9)
        val v = nextDouble()
        return kotlin.math.sqrt(-2.0 * kotlin.math.ln(u)) * kotlin.math.cos(2.0 * PI * v)
    }

    private fun <T> Random.weighted(items: List<Pair<T, Int>>): T {
        var x = nextInt(items.sumOf { it.second })
        for ((v, w) in items) { if (x < w) return v; x -= w }
        return items.last().first
    }

    private fun sampleEvents(r: Random, now: Long): List<SecurityEvent> {
        val out = ArrayList<SecurityEvent>(3200)
        val hourWeight = IntArray(24) { h -> when (h) { in 0..5 -> 1; in 6..8 -> 4; in 9..12 -> 7; in 13..17 -> 6; in 18..22 -> 9; else -> 3 } }
        val shields = listOf(Shield.DNS to 34, Shield.FIREWALL to 16, Shield.AI to 15, Shield.MESSAGES to 10, Shield.CALLS to 8,
            Shield.NOTIFICATIONS to 6, Shield.APPS to 5, Shield.NETWORK to 4, Shield.IDENTITY to 1, Shield.DEVICE to 1)
        for (d in 0 until 90) {
            val dayStart = now - (d + 1) * DAY
            val burst = if (d in 31..36) 2.2f else 1f
            val weekly = if ((d + 3) % 7 < 2) 0.55f else 1f
            val n = ((10 + r.nextInt(34)) * burst * weekly * (1f - d / 300f)).roundToInt()
            repeat(n) {
                val h = r.weighted((0 until 24).map { it to hourWeight[it] })
                val t = dayStart + h * HOUR + r.nextLong(HOUR)
                if (t > now) return@repeat
                val shield = r.weighted(shields)
                val kind = when (shield) {
                    Shield.AI -> if (r.nextFloat() < 0.85f) EventKind.SEALED else EventKind.ALLOWED
                    Shield.DNS, Shield.FIREWALL -> if (r.nextFloat() < 0.82f) EventKind.BLOCKED else EventKind.ALLOWED
                    Shield.APPS, Shield.DEVICE -> r.weighted(listOf(EventKind.SCANNED to 5, EventKind.FLAGGED to 2, EventKind.FIXED to 3))
                    else -> r.weighted(listOf(EventKind.BLOCKED to 5, EventKind.FLAGGED to 3, EventKind.ALLOWED to 2))
                }
                val sev = r.weighted(listOf(Severity.INFO to 30, Severity.LOW to 35, Severity.MEDIUM to 22, Severity.HIGH to 10, Severity.CRITICAL to 3))
                val net = shield == Shield.DNS || shield == Shield.FIREWALL || shield == Shield.AI
                out += SecurityEvent(
                    timeMillis = t, shield = shield, kind = kind, severity = sev,
                    app = appNames[r.nextInt(appNames.size)],
                    domain = if (net) domains[r.nextInt(domains.size)] else null,
                    country = if (net) r.weighted(countries) else null,
                )
            }
        }
        return out.sortedBy { it.timeMillis }
    }

    private fun sampleApps(r: Random, now: Long): List<AppRisk> {
        data class A(val pkg: String, val label: String, val risk: Int, val reasons: List<String>, val perms: Int, val installer: String, val sizeMb: Int)
        val list = listOf(
            A("com.android.chrome", "Chrome", 8, emptyList(), 14, "Play Store", 410),
            A("com.whatsapp", "WhatsApp", 14, listOf("Reads contacts"), 22, "Play Store", 380),
            A("com.instagram.android", "Instagram", 31, listOf("Camera + mic", "Location"), 26, "Play Store", 520),
            A("com.spotify.music", "Spotify", 9, emptyList(), 12, "Play Store", 290),
            A("com.google.android.apps.maps", "Maps", 18, listOf("Precise location"), 18, "Preinstalled", 240),
            A("com.slack", "Slack", 12, emptyList(), 15, "Play Store", 210),
            A("com.qrscan.free", "QR Scanner Free", 81, listOf("Sideloaded", "Accessibility service", "Reads SMS"), 31, "Sideloaded", 38),
            A("com.flashlight.pro", "Flashlight Pro", 74, listOf("Contacts for a torch", "Ad SDKs x7"), 27, "Play Store", 24),
            A("com.weatherlive", "Weather Live", 46, listOf("Background location", "Ad SDKs x4"), 20, "Play Store", 66),
            A("com.pdfreader.plus", "PDF Reader+", 58, listOf("All files access", "Overlay"), 19, "Play Store", 52),
            A("com.google.android.gm", "Gmail", 6, emptyList(), 13, "Preinstalled", 180),
            A("com.uber", "Uber", 22, listOf("Location"), 17, "Play Store", 310),
            A("com.banking.app", "My Bank", 5, emptyList(), 9, "Play Store", 140),
            A("com.zoom.videomeetings", "Zoom", 27, listOf("Screen capture"), 21, "Play Store", 260),
            A("com.games.puzzle", "Puzzle Blast", 39, listOf("Ad SDKs x9"), 11, "Play Store", 450),
            A("com.vpn.freefast", "Free Fast VPN", 88, listOf("Sideloaded", "Installs certificates", "Unknown developer"), 24, "Sideloaded", 31),
            A("com.notes.simple", "Notes", 4, emptyList(), 5, "Play Store", 18),
            A("com.fitness.tracker", "FitTrack", 35, listOf("Body sensors", "Breached in the past"), 16, "Play Store", 120),
            A("com.photo.editor", "Photo Editor AI", 52, listOf("Uploads photos", "All files access"), 18, "Play Store", 95),
            A("com.keyboard.emoji", "Emoji Keyboard", 69, listOf("Custom keyboard", "Network access"), 14, "Play Store", 42),
        )
        return list.mapIndexed { i, a ->
            AppRisk(
                a.pkg, a.label, a.risk, a.reasons,
                permissions = List(a.perms) { "android.permission.P$it" },
                installer = a.installer,
                sizeBytes = a.sizeMb * MB,
                lastUsedMillis = now - (r.nextInt(1, 30 * 24) * HOUR) / (i % 4 + 1),
            )
        }
    }

    private fun sampleLan(now: Long) = listOf(
        LanDevice("192.168.1.1", "a4:2b:b0:5c:11:7e", "TP-Link", "router", now - 400 * DAY, isGateway = true, known = true),
        LanDevice("192.168.1.23", "3c:22:fb:01:9a:10", "Google", "this phone", now - 300 * DAY, isThisDevice = true, known = true),
        LanDevice("192.168.1.10", "f0:18:98:aa:21:03", "Apple", "macbook-pro", now - 280 * DAY, known = true),
        LanDevice("192.168.1.11", "f0:18:98:aa:51:44", "Apple", "ipad", now - 200 * DAY, known = true),
        LanDevice("192.168.1.30", "a8:23:fe:10:00:9c", "LG", "living-room-tv", now - 150 * DAY, known = true),
        LanDevice("192.168.1.31", "34:7e:5c:12:af:02", "Sonos", "sonos-one", now - 140 * DAY, known = true),
        LanDevice("192.168.1.44", "18:b4:30:55:ab:cd", "Nest", "thermostat", now - 120 * DAY, known = true),
        LanDevice("192.168.1.52", "ac:63:be:7d:33:21", "Amazon", "echo-dot", now - 90 * DAY, known = true),
        LanDevice("192.168.1.67", "24:0a:c4:9e:11:5f", "Espressif", null, now - 3 * DAY, known = false),
        LanDevice("192.168.1.71", "d8:1f:12:40:aa:09", "Tuya", "smart-plug", now - 26 * HOUR, known = false),
        LanDevice("192.168.1.80", "b8:27:eb:61:20:7a", "Raspberry Pi", "pi-hole", now - 60 * DAY, known = true),
    )

    private fun sampleBlocked(r: Random): List<BlockedDomain> {
        val cats = listOf("Ads", "Trackers", "Malware", "Phishing", "Crypto mining", "Telemetry")
        val names = listOf(
            "ads.doubleclick-cdn.net" to 0, "track.appmetric.io" to 1, "t.sdk-analytics.com" to 1, "cdn.fastpixel.co" to 0,
            "login-verify-acct.com" to 3, "secure-bank-update.info" to 3, "pool.minexmr.to" to 4, "telemetry.vendor-os.net" to 5,
            "graph.adnetwork.biz" to 0, "pay-parcel-fee.top" to 3, "metrics.chatapp.io" to 5, "crash.reporting.dev" to 5,
            "beacon.shopkit.com" to 1, "rtb.bidstream.io" to 0, "c2.botnet-relay.ru" to 2, "dl.apk-mirror-free.xyz" to 2,
            "pixel.socialads.net" to 1, "stats.gamekit.io" to 5, "promo.coin-drop.app" to 4, "geo.adserve.co" to 0,
        )
        val country = listOf("US", "US", "US", "NL", "RU", "RU", "CN", "US", "US", "CN", "US", "IE", "US", "DE", "RU", "VN", "US", "SG", "HK", "US")
        return names.mapIndexed { i, (d, c) ->
            val base = when (c) { 0 -> 900; 1 -> 650; 5 -> 380; 3 -> 40; 2 -> 25; else -> 60 }
            BlockedDomain(d, max(3, (base * (0.3f + r.nextFloat()) / (1 + i / 6f)).roundToInt()), cats[c], country[i])
        }
    }

    private fun sampleBattery(r: Random, now: Long): List<BatteryPoint> {
        val out = ArrayList<BatteryPoint>()
        var pct = 80f
        var charging = false
        val start = now - 7 * DAY
        var t = start
        while (t <= now) {
            val hour = ((t / HOUR) % 24).toInt()
            if (!charging && (pct < 18f || (hour == 23 && pct < 60f))) charging = true
            if (charging && pct >= 100f) charging = false
            pct = if (charging) (pct + 22f).coerceAtMost(100f) else (pct - (if (hour in 7..23) 5.5f else 1.2f) * (0.6f + r.nextFloat() * 0.8f)).coerceAtLeast(3f)
            out += BatteryPoint(t, pct.roundToInt(), charging, 28f + r.nextFloat() * 8f + if (charging) 4f else 0f)
            t += HOUR
        }
        return out
    }
}
