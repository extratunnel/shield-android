<!-- SPDX-License-Identifier: CC-BY-4.0 -->
<!-- SPDX-FileCopyrightText: 2026 ExtraTunnel (Someet Shende, Shivansh Dwivedi) -->
# :insights

Analytics, infographics and per-law device readiness for ExtraTunnel on Android, as a Compose library.
Every chart is drawn by hand on Canvas (no chart library), animates in, and answers a tap or drag.

The module reads no system APIs. The host app maps what it measures into the plain data classes below
and passes them in. Everything has defaults; every chart copes with empty input.

## Add it

```kotlin
// settings.gradle.kts
include(":insights")
// app/build.gradle.kts
implementation(project(":insights"))
```

## Public API (stable)

```kotlin
// ai.extratunnel.insights.ui
@Composable fun InsightsScreen(
    data: InsightsData,
    onOpen: (Destination) -> Unit,
    modifier: Modifier = Modifier,
    dark: Boolean = isSystemInDarkTheme(),
    contentPadding: PaddingValues = PaddingValues(0.dp),
)

// Two-step Insights (what the app shows): a menu of section cards, then one section per screen.
@Composable fun InsightsHome(
    data: InsightsData,
    onOpenSection: (InsightsSection) -> Unit,   // show InsightsSectionScreen for it
    onOpenLaws: () -> Unit,                     // show ComplianceScreen
    modifier: Modifier = Modifier,
    dark: Boolean = isSystemInDarkTheme(),
    contentPadding: PaddingValues = PaddingValues(0.dp),
)

@Composable fun InsightsSectionScreen(
    data: InsightsData,
    section: InsightsSection,
    onOpen: (Destination) -> Unit,
    onBack: () -> Unit,                         // the back arrow; wire system back to the same thing
    modifier: Modifier = Modifier,
    dark: Boolean = isSystemInDarkTheme(),
    contentPadding: PaddingValues = PaddingValues(0.dp),
)

InsightsMenu.items(data): List<InsightsMenuItem>   // the menu's numbers, pure (headline, caption, spark, needsYou)
InsightsSection.menuTitle                          // "Overview", "Predict", "Calls & texts", ... "AI"

@Composable fun ComplianceScreen(
    checks: Map<String, CheckState>,
    onFix: (checkId: String) -> Unit,
    modifier: Modifier = Modifier,
    dark: Boolean = isSystemInDarkTheme(),
    contentPadding: PaddingValues = PaddingValues(0.dp),
)

// ai.extratunnel.insights.model
SampleData.generate(seed: Long = 7, nowMillis: Long = now): InsightsData   // demos and previews
SecurityScore.compute(checks): Int          // the 0..100 score; use it so the app and the charts agree
SecurityScore.breakdown(checks)             // points lost per group (drives the waterfall)

// ai.extratunnel.insights.compliance
LawControls.all: List<Law>                  // law -> controls -> check ids
Readiness.law(law, checks) / Readiness.all(checks)
```

Every chart is also a public composable in `ai.extratunnel.insights.charts` (see "Charts").
Wrap them in `InsightsTheme(dark) { ... }` when you use them outside the two screens.

## Data contract (`ai.extratunnel.insights.model`)

Timestamps are epoch millis (UTC). Days are `java.time.LocalDate` in the device zone. Bytes are `Long`.
Countries are ISO 3166-1 alpha-2 upper case. Lists can be in any order.

| Class | Fields | Feeds |
|---|---|---|
| `InsightsData` | `score`, `scoreHistory: List<DayValue>`, `events`, `callStats`, `messageStats`, `appRisks`, `network`, `device`, `breaches`, `aiShield`, `receipts`, `checks: Map<String, CheckState>`, `funnel: FunnelStats?`, `nowMillis`, `aiActivity` | everything |
| `SecurityEvent` | `timeMillis`, `shield: Shield`, `kind: EventKind`, `severity: Severity`, `app?`, `domain?`, `country?`, `title?` | heatmaps, stream, sankey, timeline, world map |
| `CallStats` | `daily: List<CallDay(day, total, screened, blocked, spam, scamLikely)>`, `durationsSec: List<Int>` | calls section |
| `MessageStats` | `daily: List<MessageDay(day, total, flagged, links, blockedLinks)>` | messages section |
| `AppRisk` | `packageName`, `label`, `riskScore 0..100`, `reasons`, `permissions`, `installer?`, `sizeBytes`, `lastUsedMillis?` | apps section |
| `NetworkInfo` | `ssid?`, `security?` ("WPA3", "WPA2", "WEP", "OPEN"), `bssid?`, `gateway?`, `dnsServers`, `privateDns?`, `vpnActive`, `lanDevices: List<LanDevice(ip, mac?, vendor?, hostname?, firstSeenMillis?, isGateway, isThisDevice, known)>`, `openPorts: List<OpenPort(port, protocol, service?, host?)>`, `blockedDomains: List<BlockedDomain(domain, count, category, country?)>`, `dataUsage: List<AppDataUsage(packageName, label, day, wifiBytes, mobileBytes)>` | network section |
| `DeviceInfo` | `model?`, `osVersion?`, `patchDate?`, `storageTotalBytes`, `storage: List<StorageSlice(category, bytes)>`, `ramUsedBytes`, `ramTotalBytes`, `batteryHistory: List<BatteryPoint(timeMillis, percent, charging, tempC?)>` | device section |
| `Breach` | `name`, `date`, `dataClasses`, `accounts?` | identity section |
| `AiShieldStats` | `daily: List<AiShieldDay(day, sealedByType: Map<String, Int>)>`, `providers: List<AiProvider(name, requests, sealed)>` | AI shield section |
| `AiActivityStats` | `daily: List<AiCallDay(day, byService: Map<String, Int>)>`, `apps: List<AiAppUse(packageName?, label, calls, services, sealed)>`. Which apps reached which AI services, seen from DNS: not what was said | AI section ("AI calls by service", "Apps that used AI"), AI menu card |
| `FunnelStats` | `scanned`, `flagged`, `reviewed`, `fixed` (null = derived from events) | funnel |

Enums: `CheckState { PASS, FAIL, UNKNOWN, NOT_APPLICABLE }`,
`Shield { CALLS, MESSAGES, NOTIFICATIONS, APPS, NETWORK, DNS, FIREWALL, DEVICE, IDENTITY, AI }`,
`EventKind { BLOCKED, SEALED, ALLOWED, FLAGGED, FIXED, SCANNED }`,
`Severity { INFO, LOW, MEDIUM, HIGH, CRITICAL }`.

`Destination` (what `onOpen` receives): `Check(checkId)`, `App(packageName)`, `Domain(domain)`,
`LanHost(ip)`, `BreachDetail(name)`, `Compliance`, `Receipts`.

### Check ids (`CheckIds`)

`screen_lock`, `encryption`, `patch_recent`, `no_root`, `bootloader_locked`, `play_protect`,
`usb_debug_off`, `dev_options_off`, `unknown_sources_off`, `wifi_secure`, `private_dns`,
`dns_shield_on`, `firewall_on`, `call_screening_on`, `notif_guard_on`, `no_risky_apps`,
`no_screen_share_running`, `breach_clear`, `password_safe`, `ai_shield_on`, `lan_no_unknown`,
`no_open_ports`, `tls_not_intercepted`.

Report `NOT_APPLICABLE` for checks that cannot apply (e.g. `wifi_secure` on mobile data) and
`UNKNOWN` for checks you could not measure. A check you leave out of the map counts as not reported:
it is left out of the score and shows as "not checked yet" on the compliance screen.

### Scoring

Weights live in `CheckCatalog` and add up to 100. PASS earns the full weight, UNKNOWN half, FAIL none;
NOT_APPLICABLE and missing checks leave the total and the rest is rescaled to 100.

### Compliance

This is device readiness for each law's security expectations, not legal compliance. Each law has
controls; each control lists check ids. A control is met when all its applicable checks pass. A law is
ready (tick) when all controls are met, partial (amber) at 60 % or more, otherwise not ready (cross).
The mapping is in `compliance/LawControls.kt`; citations stay at article / section level.

## Look

Light is the default; dark is neutral black (no navy). The only colours are ink, greys, white and the
brand orange `#FF5A1F` (plus amber for "partial" and a small green dot for "ok"). Orange always means
"needs you" or "could have hurt you"; ink means fine. There is no blue, violet or rainbow anywhere.
Axis labels are 12sp, lines 2-2.5dp, bars have rounded ends, and series are named on the chart
instead of in a legend wherever there is room. Icons are `InsightsIcons` (`ai.extratunnel.insights.ui`),
copied from the site's icon set (1.7 stroke, round caps).

Cards: `ChartCard(title, subtitle = ..., footer = ...)` gives title 15/500, a muted subtitle, the chart
and an optional footer stat under a hairline. `KpiTile(label, value, delta = 0.12f, goodWhenUp = false,
spark = ..., icon = InsightsIcons.alert, needsYou = true, hint = "vs prev 7d")` is the big-number tile
with a delta chip (orange when worse, ink when better) and a sparkline.

## Live radar

```kotlin
// ai.extratunnel.insights.ui
@Composable fun LiveRadar(
    events: List<SecurityEvent>,
    modifier: Modifier = Modifier,
    nowMillis: Long = System.currentTimeMillis(),
    windowMillis: Long = 24h,
    dark: Boolean = isSystemInDarkTheme(),
    maxBlips: Int = 60,
)
```

A square radar that never stops moving: hairline rings (1h, 6h, 24h) and crosshair, an orange sweep
that turns once every 4 s with a fading wedge behind it, and one blip per BLOCKED, FLAGGED or SEALED
event. Each blip sits in its sector (`RadarSector`: Calls, Messages, Apps, Network, Web, AI, mapped
from `Shield` by `RadarSector.of`) at a distance set by how long ago it happened (newest near the
centre). Blips flash orange as the sweep passes and fade back to ink. Tap a blip to see what it was.
With the system's "remove animations" on, the sweep stops and nothing flashes.

It themes itself when used on its own (the app's Home screen can drop it in directly); inside
`InsightsTheme` it uses the surrounding colours. It sits at the top of Overview, and the posture
spider chart below it (`RadarChart(..., breathe = true)`) swells gently and animates between snapshots.

## Predictive

The Predictive tab (`InsightsSection.PREDICTIVE`, after Overview) shows a 7-day forecast of threats
and of the score, a "risk next week" tile and a "most likely next threat" ranking with reasons. It is
labelled as a forecast everywhere: the projection is dashed, the band is the 80 % range.

```kotlin
// ai.extratunnel.insights.predict
Forecast.holt(history, horizon = 7, alpha = 0.5f, beta = 0.2f, damping = 0.92f, min = 0f, max = null): Forecast.Result
//   damped Holt smoothing; ahead: List<Point(value, low, high)>, total / totalBand for "next 7 days"
Forecast.linear(ys): Pair<slope, intercept>
Forecast.nextThreats(events, nowMillis, zone): List<ThreatOdds>
//   per kind (web, network, ai, text, call, app, identity): share, perDay, chanceToday,
//   last7 vs prev7, peak hour and weekday; shares add up to 1, sorted most likely first

// ai.extratunnel.insights.charts
@Composable fun ForecastChart(history, historyLabels, forecast: List<Forecast.Point>, forecastLabels, ...)
```

## Compliance map

Grey dot world, covered jurisdictions in orange. Each law is a flag pin with a badge: ink tick on
white (ready), orange cross (not ready), amber (partial). Pins are placed by a small collision solver
(`map/PinLayout.kt`) so none overlap at the default zoom on any phone width (unit tested at 300, 328
and 400 dp). Tap a pin for the law sheet: a readiness ring and one row per control with its icon,
citation and a Fix button.

## Charts

All in `ai.extratunnel.insights.charts`, all interactive (tap or drag for a tooltip or crosshair):
LineChart, MultiLineChart, AreaChart, StackedAreaChart, StreamGraph, StepLineChart, Sparkline,
BarChart, HorizontalBarChart, StackedBarChart, GroupedBarChart, DivergingBarChart, DonutChart, PieChart,
ScoreGauge, RadialBarChart, RoseChart, RadarChart, CalendarHeatmap, HourWeekHeatmap, Treemap,
SunburstChart, SankeyChart, BubbleChart, Histogram, BoxPlot, BulletChart, WaterfallChart, FunnelChart,
EventTimeline, NetworkGraph, WorldMap (dot-matrix choropleth + bubbles), ForecastChart, KpiTile, DotMatrixBars.

## Demo

`:insights-demo` (`ai.extratunnel.insights.demo`) shows the screens with `SampleData.generate()`.
It opens on the two-step menu (`screen=menu`, the default; add `section=AI` to open a section directly);
`screen=insights` shows the single scrolling page and `screen=compliance` the laws.
See `THIRD_PARTY.md` for the map and flag credits.
