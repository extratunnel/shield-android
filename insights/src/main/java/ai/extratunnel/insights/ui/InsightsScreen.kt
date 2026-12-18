// SPDX-License-Identifier: AGPL-3.0-only
// SPDX-FileCopyrightText: 2026 ExtraTunnel (Someet Shende, Shivansh Dwivedi)
package ai.extratunnel.insights.ui

import ai.extratunnel.insights.charts.AreaChart
import ai.extratunnel.insights.charts.BarChart
import ai.extratunnel.insights.charts.BoxGroup
import ai.extratunnel.insights.charts.BoxPlot
import ai.extratunnel.insights.charts.Bubble
import ai.extratunnel.insights.charts.BubbleChart
import ai.extratunnel.insights.charts.Bullet
import ai.extratunnel.insights.charts.BulletChart
import ai.extratunnel.insights.charts.CalendarHeatmap
import ai.extratunnel.insights.charts.DivergingBarChart
import ai.extratunnel.insights.charts.DivergingRow
import ai.extratunnel.insights.charts.DonutChart
import ai.extratunnel.insights.charts.DotMatrixBars
import ai.extratunnel.insights.charts.EventTimeline
import ai.extratunnel.insights.charts.ForecastChart
import ai.extratunnel.insights.charts.FunnelChart
import ai.extratunnel.insights.charts.GroupedBarChart
import ai.extratunnel.insights.charts.Histogram
import ai.extratunnel.insights.charts.HorizontalBarChart
import ai.extratunnel.insights.charts.HourWeekHeatmap
import ai.extratunnel.insights.charts.LineChart
import ai.extratunnel.insights.charts.MultiLineChart
import ai.extratunnel.insights.charts.NetworkGraph
import ai.extratunnel.insights.charts.RadarChart
import ai.extratunnel.insights.charts.SankeyChart
import ai.extratunnel.insights.charts.SankeyLink
import ai.extratunnel.insights.charts.SankeyNode
import ai.extratunnel.insights.charts.ScoreGauge
import ai.extratunnel.insights.charts.Series
import ai.extratunnel.insights.charts.Slice
import ai.extratunnel.insights.charts.StackedAreaChart
import ai.extratunnel.insights.charts.StackedBarChart
import ai.extratunnel.insights.charts.StepLineChart
import ai.extratunnel.insights.charts.TipLine
import ai.extratunnel.insights.charts.Treemap
import ai.extratunnel.insights.charts.WaterfallChart
import ai.extratunnel.insights.charts.WaterfallStep
import ai.extratunnel.insights.charts.bytes
import ai.extratunnel.insights.charts.compact
import ai.extratunnel.insights.charts.shieldLabel
import ai.extratunnel.insights.compliance.LawStatus
import ai.extratunnel.insights.compliance.Readiness
import ai.extratunnel.insights.map.WorldMap
import ai.extratunnel.insights.model.CheckCatalog
import ai.extratunnel.insights.model.CheckGroup
import ai.extratunnel.insights.model.CheckState
import ai.extratunnel.insights.model.Destination
import ai.extratunnel.insights.model.EventKind
import ai.extratunnel.insights.model.FunnelStats
import ai.extratunnel.insights.model.InsightsData
import ai.extratunnel.insights.model.SecurityEvent
import ai.extratunnel.insights.model.SecurityScore
import ai.extratunnel.insights.model.Shield
import ai.extratunnel.insights.predict.Forecast
import ai.extratunnel.insights.theme.InsightsColors
import ai.extratunnel.insights.theme.InsightsTheme
import ai.extratunnel.insights.theme.InsightsType
import ai.extratunnel.insights.theme.ix
import ai.extratunnel.insights.theme.rememberReducedMotion
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import java.time.DayOfWeek
import java.time.Instant
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle as JTextStyle
import java.time.temporal.ChronoUnit
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

/** The sections of the Insights screen, in order. [menuTitle] is the name on the Insights menu and detail screen. */
enum class InsightsSection(val title: String, val menuTitle: String = title) {
    OVERVIEW("Overview"), PREDICTIVE("Predictive", "Predict"), CALLS("Calls + texts", "Calls & texts"), APPS("Apps"), NETWORK("Network"),
    DEVICE("Device"), IDENTITY("Identity"), AI("AI shield", "AI")
}

/** True inside a single-section screen: section headers drop their eyebrow, the top bar already names the section. */
private val LocalSingleSection = compositionLocalOf { false }

/**
 * One Insights section on its own screen, with a back arrow: the second step after [InsightsHome].
 * The host handles system back too (it calls [onBack] for both).
 */
@Composable
fun InsightsSectionScreen(
    data: InsightsData,
    section: InsightsSection,
    onOpen: (Destination) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    dark: Boolean = isSystemInDarkTheme(),
    contentPadding: PaddingValues = PaddingValues(0.dp),
) {
    InsightsTheme(dark) {
        val c = ix
        val ovRange = rememberSaveable { mutableStateOf(TimeRange.D7) }
        val callRange = rememberSaveable { mutableStateOf(DayRange.D30) }
        val netRange = rememberSaveable { mutableStateOf(TimeRange.D7) }
        val aiRange = rememberSaveable { mutableStateOf(DayRange.D30) }
        Column(modifier.fillMaxSize().background(c.bg).padding(top = contentPadding.calculateTopPadding())) {
            DetailBar(section.menuTitle, listOfNotNull(data.device.model, Derive.today(data).short()).joinToString(" · "), onBack)
            val layoutDir = LocalLayoutDirection.current
            val inner = PaddingValues(
                start = contentPadding.calculateStartPadding(layoutDir), end = contentPadding.calculateEndPadding(layoutDir),
                bottom = contentPadding.calculateBottomPadding(),
            )
            CompositionLocalProvider(LocalSingleSection provides true) {
                LazyColumn(contentPadding = inner, modifier = Modifier.fillMaxSize().clipToBounds()) {
                    when (section) {
                        InsightsSection.OVERVIEW -> overview(data, onOpen, ovRange)
                        InsightsSection.PREDICTIVE -> predictive(data)
                        InsightsSection.CALLS -> calls(data, callRange)
                        InsightsSection.APPS -> apps(data, onOpen)
                        InsightsSection.NETWORK -> network(data, onOpen, netRange)
                        InsightsSection.DEVICE -> device(data)
                        InsightsSection.IDENTITY -> identity(data, onOpen)
                        InsightsSection.AI -> ai(data, onOpen, aiRange)
                    }
                    item(key = "foot") { Spacer(Modifier.height(40.dp)) }
                }
            }
        }
    }
}

/** Back arrow, title and one muted line. Shared by the section screens. */
@Composable
internal fun DetailBar(title: String, subtitle: String?, onBack: () -> Unit) {
    val c = ix
    Row(Modifier.fillMaxWidth().padding(start = 6.dp, end = 16.dp, top = 6.dp, bottom = 2.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(48.dp).clip(CircleShape).clickable(onClickLabel = "Back") { onBack() }, contentAlignment = Alignment.Center) {
            androidx.compose.material3.Icon(InsightsIcons.back, contentDescription = "Back", tint = c.ink, modifier = Modifier.size(24.dp))
        }
        Column(Modifier.padding(start = 4.dp).weight(1f)) {
            Text(title, style = InsightsType.title, color = c.ink, maxLines = 1)
            if (!subtitle.isNullOrBlank()) Text(subtitle, style = InsightsType.tiny, color = c.muted, maxLines = 1)
        }
    }
}

/**
 * The analytics screen: a live radar, the score, a 7-day forecast and breakdowns for every shield.
 * Every chart answers a tap or a sideways drag. [onOpen] is called when the person taps through.
 */
@Composable
fun InsightsScreen(
    data: InsightsData,
    onOpen: (Destination) -> Unit,
    modifier: Modifier = Modifier,
    dark: Boolean = isSystemInDarkTheme(),
    contentPadding: PaddingValues = PaddingValues(0.dp),
    initialSection: InsightsSection = InsightsSection.OVERVIEW,
) {
    InsightsTheme(dark) {
        val c = ix
        val list = rememberLazyListState()
        val scope = rememberCoroutineScope()
        val starts = remember { HashMap<InsightsSection, Int>() }
        var jumped by remember { mutableStateOf(false) }
        val ovRange = rememberSaveable { mutableStateOf(TimeRange.D7) }
        val callRange = rememberSaveable { mutableStateOf(DayRange.D30) }
        val netRange = rememberSaveable { mutableStateOf(TimeRange.D7) }
        val aiRange = rememberSaveable { mutableStateOf(DayRange.D30) }
        val current by remember {
            derivedStateOf {
                val first = list.firstVisibleItemIndex
                InsightsSection.entries.lastOrNull { (starts[it] ?: Int.MAX_VALUE) <= first + 1 } ?: InsightsSection.OVERVIEW
            }
        }
        Box(modifier.fillMaxSize().background(c.bg)) {
            val layoutDir = LocalLayoutDirection.current
            val inner = PaddingValues(
                start = contentPadding.calculateStartPadding(layoutDir), end = contentPadding.calculateEndPadding(layoutDir),
                bottom = contentPadding.calculateBottomPadding(),
            )
            LazyColumn(state = list, contentPadding = inner, modifier = Modifier.fillMaxSize().padding(top = contentPadding.calculateTopPadding()).clipToBounds()) {
                item(key = "head") { Header(data) }
                stickyHeader(key = "tabs") {
                    Box(Modifier.fillMaxWidth().background(c.bg).padding(vertical = 8.dp)) {
                        SectionTabs(InsightsSection.entries.map { it.title }, current.ordinal, onSelect = { i ->
                            scope.launch { list.animateScrollToItem(starts[InsightsSection.entries[i]] ?: 0) }
                        })
                    }
                }
                var idx = 2
                starts[InsightsSection.OVERVIEW] = idx; idx += overview(data, onOpen, ovRange)
                starts[InsightsSection.PREDICTIVE] = idx; idx += predictive(data)
                starts[InsightsSection.CALLS] = idx; idx += calls(data, callRange)
                starts[InsightsSection.APPS] = idx; idx += apps(data, onOpen)
                starts[InsightsSection.NETWORK] = idx; idx += network(data, onOpen, netRange)
                starts[InsightsSection.DEVICE] = idx; idx += device(data)
                starts[InsightsSection.IDENTITY] = idx; idx += identity(data, onOpen)
                starts[InsightsSection.AI] = idx; idx += ai(data, onOpen, aiRange)
                item(key = "foot") { Spacer(Modifier.height(40.dp)) }
            }
        }
        LaunchedEffect(initialSection) {
            if (!jumped && initialSection != InsightsSection.OVERVIEW) { jumped = true; list.scrollToItem(starts[initialSection] ?: 0) }
        }
    }
}

private fun rolling(v: List<Float>, w: Int = 3): List<Float> = v.indices.map { i ->
    val a = (i - w + 1).coerceAtLeast(0)
    var s = 0f; for (j in a..i) s += v[j]; s / (i - a + 1)
}

private fun LazyListScope.card(key: String, content: @Composable () -> Unit) {
    item(key = key) { Box(Modifier.padding(horizontal = 16.dp, vertical = 6.dp)) { content() } }
}

@Composable
private fun Header(d: InsightsData) {
    val c = ix
    Column(Modifier.padding(start = 20.dp, end = 20.dp, top = 18.dp)) {
        Text("Insights", style = InsightsType.big.copy(fontWeight = FontWeight.Medium), color = c.ink)
        val today = Derive.today(d)
        Text(listOfNotNull(d.device.model, d.device.osVersion, today.short()).joinToString(" · "), style = InsightsType.label, color = c.muted)
    }
}

@Composable
private fun SectionTitle(eyebrow: String, title: String, trailing: (@Composable () -> Unit)? = null) {
    if (LocalSingleSection.current) {
        Row(Modifier.fillMaxWidth().padding(start = 20.dp, end = 16.dp, top = 8.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(title, style = InsightsType.label, color = ix.muted, modifier = Modifier.weight(1f))
            trailing?.invoke()
        }
    } else Box(Modifier.padding(horizontal = 16.dp)) { SectionHeader(eyebrow, title, trailing = trailing) }
}

/** "Live" pill with a pulsing orange dot (static under reduced motion). */
@Composable
private fun LivePill() {
    val c = ix
    val reduced = rememberReducedMotion()
    val a = if (reduced) null else rememberInfiniteTransition(label = "live").animateFloat(1f, 0.25f,
        infiniteRepeatable(tween(900, easing = LinearEasing), RepeatMode.Reverse), label = "a")
    Row(Modifier.clip(RoundedCornerShape(50)).background(c.orangeSoft).padding(horizontal = 9.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(7.dp).alpha(a?.value ?: 1f).clip(CircleShape).background(c.orange))
        Text("Live", style = InsightsType.tiny.copy(fontWeight = FontWeight.SemiBold), color = c.orange, modifier = Modifier.padding(start = 6.dp))
    }
}

private val hhmm = DateTimeFormatter.ofPattern("HH:mm", Locale.getDefault())

private fun eventLine(e: SecurityEvent): String {
    val what = when (e.kind) { EventKind.BLOCKED -> "Blocked"; EventKind.SEALED -> "Sealed"; EventKind.FLAGGED -> "Flagged"; else -> e.kind.name.lowercase() }
    val where = e.title ?: e.domain ?: e.app ?: shieldLabel(e.shield)
    // Hosts often write the verb into the title already ("Sealed 2 details for Notes"); don't say it twice.
    if (where.startsWith(what, ignoreCase = true)) return "$where at ${Instant.ofEpochMilli(e.timeMillis).atZone(Derive.zone).format(hhmm)}"
    return "$what $where at ${Instant.ofEpochMilli(e.timeMillis).atZone(Derive.zone).format(hhmm)}"
}

// ---------------------------------------------------------------- Overview

private fun LazyListScope.overview(d: InsightsData, onOpen: (Destination) -> Unit, range: MutableState<TimeRange>): Int {
    var n = 0
    item(key = "ov-h") { SectionTitle("Overview", "At a glance") { Chips(TimeRange.entries, range.value, { range.value = it }, { it.label }) } }; n++
    card("ov-radar-live") {
        val latest = remember(d.events) { d.events.filter { isBlip(it) && it.timeMillis <= d.nowMillis }.maxByOrNull { it.timeMillis } }
        val n24 = remember(d.events) { d.events.count { isBlip(it) && it.timeMillis in (d.nowMillis - DAY_MS)..d.nowMillis } }
        ChartCard("Live radar", subtitle = "$n24 threats in 24 hours, newest near the centre", trailing = { LivePill() },
            footer = latest?.let { "Latest: " + eventLine(it) }) {
            LiveRadar(d.events, Modifier.align(Alignment.CenterHorizontally), nowMillis = d.nowMillis, dark = ix.isDark)
        }
    }; n++
    item(key = "ov-hero") { Box(Modifier.padding(horizontal = 16.dp, vertical = 6.dp)) { Hero(d, onOpen) } }; n++
    item(key = "ov-kpi") { Box(Modifier.padding(horizontal = 16.dp, vertical = 6.dp)) { Kpis(d, range.value, onOpen) } }; n++
    card("ov-areas") {
        val c = ix
        val g = remember(d.checks) { SecurityScore.groupScores(d.checks) }
        val rows = CheckGroup.entries.mapNotNull { grp -> g[grp]?.let { v -> Slice(grp.label, v * 100f, if (v < 0.6f) c.orange else c.ink, grp.name) } }
        val weakest = rows.minByOrNull { it.value }
        ChartCard("Areas at a glance", subtitle = "How fully each area is covered. Tap a bar",
            footer = weakest?.let { "Weakest: ${it.label}, ${it.value.roundToInt()}%" }) {
            HorizontalBarChart(rows, valueFmt = { "${it.roundToInt()}%" }, detail = { s ->
                val grp = CheckGroup.valueOf(s.key)
                val bad = CheckCatalog.all.filter { it.group == grp && d.checks[it.id] == CheckState.FAIL }.map { it.title }
                if (bad.isEmpty()) "Nothing failing here" else "Failing: " + bad.joinToString(", ")
            })
        }
    }; n++
    card("ov-score") {
        val hist = d.scoreHistory.sortedBy { it.day }
        val vals = hist.map { it.value }
        val lowIdx = (vals.size / 3 until vals.size - 3).minByOrNull { vals[it] } ?: -1
        val first = vals.firstOrNull() ?: 0f
        val diff = (d.score - first).roundToInt()
        ChartCard("Score, 90 days", subtitle = (if (diff >= 0) "Up $diff" else "Down ${-diff}") + " points since ${hist.firstOrNull()?.day?.short() ?: ""}") {
            AreaChart(vals, hist.map { it.day.short() }, name = "Score", color = ix.ink, yMax = 100f,
                markers = if (lowIdx > 0 && lowIdx < vals.size - 3) mapOf(lowIdx to "Low ${vals[lowIdx].roundToInt()}") else emptyMap())
        }
    }; n++
    card("ov-posture") {
        val g = remember(d.checks) { SecurityScore.groupScores(d.checks) }
        val axes = CheckGroup.entries
        ChartCard("Posture by area", subtitle = "Live shape of your cover. Tap an axis") {
            RadarChart(axes.map { it.label.substringBefore(" +").substringBefore(" shield") }, listOf(Series("Now", ix.ink, axes.map { g[it] ?: 0f })), breathe = true)
        }
    }; n++
    card("ov-waterfall") {
        val b = remember(d.checks) { SecurityScore.breakdown(d.checks) }
        val c = ix
        ChartCard("What moves your score", subtitle = "Points lost by area") {
            val steps = listOf(WaterfallStep("Max", 100f, true)) + b.losses.map { WaterfallStep(it.group.label.substringBefore(' '), -it.lost) } +
                WaterfallStep("Score", 0f, true)
            WaterfallChart(steps, yMax = 100f, yMin = (kotlin.math.floor((b.exact - 8f) / 10f) * 10f).coerceIn(0f, 80f))
            Column(Modifier.padding(top = 8.dp)) {
                b.losses.flatMap { it.failed }.take(3).forEach { id ->
                    Row(Modifier.fillMaxWidth().padding(vertical = 5.dp), verticalAlignment = Alignment.CenterVertically) {
                        StatusMark(Mark.CROSS, size = 18.dp)
                        Text(CheckCatalog.title(id), style = InsightsType.label, color = c.ink, modifier = Modifier.padding(start = 10.dp).weight(1f))
                        FixButton { onOpen(Destination.Check(id)) }
                    }
                }
            }
        }
    }; n++
    card("ov-activity") {
        val r = range.value
        val vals = remember(d.events, r) { Derive.bucketCounts(d.events, d.nowMillis, r) { it.kind == EventKind.BLOCKED || it.kind == EventKind.FLAGGED } }
        val peak = vals.indices.maxByOrNull { vals[it] } ?: -1
        ChartCard("Threat activity", subtitle = "Blocked or flagged, last ${r.label}", footer = "${compact(vals.sum())} threats in ${r.label}") {
            AreaChart(vals, Derive.bucketLabels(d.nowMillis, r), name = "Threats", color = ix.orange,
                markers = if (peak in 1 until vals.size - 1) mapOf(peak to "Peak ${compact(vals[peak])}") else emptyMap())
        }
    }; n++
    card("ov-sources") {
        val c = ix
        val r = range.value
        val rows = remember(d.events, r) {
            Derive.inRange(d.events, d.nowMillis, r).filter { it.kind == EventKind.BLOCKED || it.kind == EventKind.FLAGGED }
                .groupingBy { it.shield }.eachCount().entries.sortedByDescending { it.value }.take(6)
        }
        ChartCard("Where threats came from", subtitle = "By shield, last ${r.label}") {
            HorizontalBarChart(rows.mapIndexed { i, e -> Slice(shieldLabel(e.key), e.value.toFloat(), if (i == 0) c.orange else c.ink) })
        }
    }; n++
    card("ov-cal") {
        val counts = remember(d.events) { Derive.dailyThreats(d.events) }
        ChartCard("Threats per day", subtitle = "Blocked or flagged, 18 weeks. Tap a day") { CalendarHeatmap(counts, Derive.today(d)) }
    }; n++
    card("ov-timeline") {
        val r = range.value
        val c = ix
        ChartCard("Every event", subtitle = "Last ${r.label}, sized by severity") {
            EventTimeline(d.events, d.nowMillis - r.millis, d.nowMillis, lanes = listOf(Shield.DNS, Shield.FIREWALL, Shield.AI, Shield.MESSAGES, Shield.CALLS, Shield.NOTIFICATIONS, Shield.APPS))
            Legend(listOf(Slice("Blocked", 0f, c.orange), Slice("Flagged", 0f, c.peach), Slice("Sealed or fixed", 0f, c.ink), Slice("Scanned", 0f, c.dim)))
        }
    }; n++
    return n
}

@Composable
private fun Hero(d: InsightsData, onOpen: (Destination) -> Unit) {
    val c = ix
    val ready = remember(d.checks) { Readiness.all(d.checks) }
    val readyN = ready.count { it.status == LawStatus.READY }
    val counts = d.checks.values.groupingBy { it }.eachCount()
    Column(Modifier.fillMaxWidth().insightsCard().padding(16.dp)) {
        ScoreGauge(d.score, details = listOf(
            TipLine("${counts[CheckState.PASS] ?: 0} checks pass", c.ink),
            TipLine("${counts[CheckState.FAIL] ?: 0} need you", c.orange),
            TipLine("${counts[CheckState.UNKNOWN] ?: 0} not checked yet", c.dim)))
        Row(
            Modifier.fillMaxWidth().padding(top = 10.dp).clip(RoundedCornerShape(12.dp)).background(c.surface2).clickable { onOpen(Destination.Compliance) }
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconTile(InsightsIcons.law, size = 30.dp)
            Column(Modifier.weight(1f).padding(start = 12.dp)) {
                Text("Device controls met for $readyN of ${ready.size} privacy laws", style = InsightsType.label, color = c.ink)
                SplitBar(listOf(
                    Slice("ready", readyN.toFloat(), c.ink),
                    Slice("partial", ready.count { it.status == LawStatus.PARTIAL }.toFloat(), c.amber),
                    Slice("not", ready.count { it.status == LawStatus.NOT_READY || it.status == LawStatus.UNKNOWN }.toFloat(), c.orange),
                ), Modifier.padding(top = 8.dp), height = 6.dp)
            }
            Text("Map →", style = InsightsType.label.copy(fontWeight = FontWeight.SemiBold), color = c.orange, modifier = Modifier.padding(start = 12.dp))
        }
    }
}

@Composable
private fun Kpis(d: InsightsData, r: TimeRange, onOpen: (Destination) -> Unit) {
    val c = ix
    val now = remember(d.events, r) { Derive.inRange(d.events, d.nowMillis, r) }
    val before = remember(d.events, r) { Derive.inRange(d.events, d.nowMillis, r, back = 1) }
    val vs = "vs prev ${r.label}"
    fun pair(k: EventKind) = Derive.countKind(now, k) to Derive.countKind(before, k)
    val (bN, bB) = pair(EventKind.BLOCKED); val (sN, sB) = pair(EventKind.SEALED)
    val (fN, fB) = pair(EventKind.FLAGGED); val (xN, xB) = pair(EventKind.FIXED)
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(Modifier.height(IntrinsicSize.Max), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            KpiTile("Threats blocked", compact(bN.toFloat()), Modifier.weight(1f).fillMaxHeight(), Derive.delta(bN, bB), goodWhenUp = false,
                spark = Derive.bucketCounts(d.events, d.nowMillis, r) { it.kind == EventKind.BLOCKED }, accent = c.orange, icon = InsightsIcons.shield, deltaSuffix = vs)
            KpiTile("Data sealed", compact(sN.toFloat()), Modifier.weight(1f).fillMaxHeight(), Derive.delta(sN, sB),
                spark = Derive.bucketCounts(d.events, d.nowMillis, r) { it.kind == EventKind.SEALED }, icon = InsightsIcons.lock, deltaSuffix = vs)
        }
        Row(Modifier.height(IntrinsicSize.Max), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            KpiTile("Flagged for you", compact(fN.toFloat()), Modifier.weight(1f).fillMaxHeight(), Derive.delta(fN, fB), goodWhenUp = false,
                spark = Derive.bucketCounts(d.events, d.nowMillis, r) { it.kind == EventKind.FLAGGED }, accent = c.orange, icon = InsightsIcons.alert,
                needsYou = fN > 0, deltaSuffix = vs)
            KpiTile("Fixed", compact(xN.toFloat()), Modifier.weight(1f).fillMaxHeight().clickable { onOpen(Destination.Receipts) }, Derive.delta(xN, xB),
                spark = Derive.bucketCounts(d.events, d.nowMillis, r) { it.kind == EventKind.FIXED }, icon = InsightsIcons.check, deltaSuffix = vs)
        }
    }
}

// ---------------------------------------------------------------- Predictive

private fun LazyListScope.predictive(d: InsightsData): Int {
    var n = 0
    item(key = "pr-h") { SectionTitle("Predictive", "The next 7 days") }; n++
    item(key = "pr-note") {
        Text("Forecasts from your last 30 days. A forecast, not a promise.", style = InsightsType.tiny, color = ix.muted,
            modifier = Modifier.padding(start = 20.dp, end = 20.dp, bottom = 4.dp))
    }; n++
    item(key = "pr-kpi") {
        val c = ix
        val today = Derive.today(d)
        val daily = remember(d.events) { Derive.dailyThreats(d.events) }
        val hist = remember(daily, today) { (29 downTo 0).map { (daily[today.minusDays(it.toLong())] ?: 0).toFloat() } }
        val f = remember(hist) { Forecast.holt(hist, alpha = 0.3f, beta = 0.1f) }
        val week = f.total
        val last7 = hist.takeLast(7).sum()
        val scoreHist = remember(d.scoreHistory) { d.scoreHistory.sortedBy { it.day }.takeLast(30).map { it.value } }
        val sf = remember(scoreHist) { Forecast.holt(scoreHist, min = 0f, max = 100f) }
        val score7 = sf.ahead.lastOrNull()?.value ?: d.score.toFloat()
        Row(Modifier.padding(horizontal = 16.dp, vertical = 6.dp).height(IntrinsicSize.Max), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            KpiTile("Risk next week", compact(week.value), Modifier.weight(1f).fillMaxHeight(),
                delta = if (last7 > 0f) (week.value - last7) / last7 else null, goodWhenUp = false, deltaSuffix = "vs this week",
                spark = hist.takeLast(14) + f.ahead.map { it.value }, accent = c.orange, icon = InsightsIcons.alert, needsYou = week.value > last7 * 1.1f)
            KpiTile("Score in 7 days", "${score7.roundToInt()}", Modifier.weight(1f).fillMaxHeight(),
                delta = if (d.score > 0) (score7 - d.score) / d.score else null, goodWhenUp = true, deltaSuffix = "vs today",
                spark = scoreHist.takeLast(14) + sf.ahead.map { it.value }, icon = InsightsIcons.shield)
        }
    }; n++
    card("pr-threats") {
        val today = Derive.today(d)
        val daily = remember(d.events) { Derive.dailyThreats(d.events) }
        val days = (29 downTo 0).map { today.minusDays(it.toLong()) }
        val hist = remember(daily, today) { days.map { (daily[it] ?: 0).toFloat() } }
        val f = remember(hist) { Forecast.holt(hist, alpha = 0.3f, beta = 0.1f) }
        val w = f.total
        val last7 = hist.takeLast(7).sum()
        val trend = when { w.value > last7 * 1.1f -> "more than"; w.value < last7 * 0.9f -> "fewer than"; else -> "about the same as" }
        ChartCard("Threats per day, with forecast", subtitle = "Dashed line and band: the likely range",
            footer = "Likely ${compact(w.low)} to ${compact(w.high)} threats next week, $trend this week (${compact(last7)}).") {
            ForecastChart(hist, days.map { it.short() }, f.ahead, (1..7).map { today.plusDays(it.toLong()).short() }, name = "Threats")
        }
    }; n++
    card("pr-score") {
        val hist = d.scoreHistory.sortedBy { it.day }.takeLast(30)
        val vals = hist.map { it.value }
        val f = remember(vals) { Forecast.holt(vals, min = 0f, max = 100f) }
        val last = hist.lastOrNull()?.day ?: Derive.today(d)
        val lo = ((minOf(vals.minOrNull() ?: 0f, f.ahead.minOfOrNull { it.low } ?: 0f) - 5f) / 10f).toInt() * 10f
        ChartCard("Score, with forecast", subtitle = "If nothing changes", footer = f.ahead.lastOrNull()?.let {
            "Likely ${it.low.roundToInt()} to ${it.high.roundToInt()} in 7 days. Fixing what needs you lifts it."
        }) {
            ForecastChart(vals, hist.map { it.day.short() }, f.ahead, (1..7).map { last.plusDays(it.toLong()).short() }, name = "Score",
                yMin = lo.coerceIn(0f, 90f), yMax = 100f, valueFmt = { "${it.roundToInt()}" })
        }
    }; n++
    card("pr-next") {
        val odds = remember(d.events) { Forecast.nextThreats(d.events, d.nowMillis) }
        ChartCard("Most likely next threat", subtitle = "Ranked by the recent rate and its trend") {
            odds.take(5).forEachIndexed { i, o -> ThreatRow(i, o) }
        }
    }; n++
    return n
}

private fun threatIcon(id: String) = when (id) {
    "web" -> InsightsIcons.globe; "network" -> InsightsIcons.wifi; "ai" -> InsightsIcons.shieldAi; "text" -> InsightsIcons.chat
    "call" -> InsightsIcons.phone; "app" -> InsightsIcons.apps; else -> InsightsIcons.fingerprint
}

private fun reasonFor(o: Forecast.ThreatOdds): String {
    val parts = ArrayList<String>()
    parts += "${o.last7} in the last 7 days" + (o.change?.let { ch ->
        val p = (abs(ch) * 100).roundToInt()
        if (p < 5) ", steady" else if (ch > 0) ", up $p%" else ", down $p%"
    } ?: "")
    if (o.peakDay != null && o.peakHour != null) {
        parts += "most often ${o.peakDay.getDisplayName(JTextStyle.SHORT, Locale.getDefault())} around ${"%02d".format(o.peakHour)}:00"
    }
    return parts.joinToString("; ")
}

@Composable
private fun ThreatRow(rank: Int, o: Forecast.ThreatOdds) {
    val c = ix
    val top = rank == 0
    Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalAlignment = Alignment.Top) {
        IconTile(threatIcon(o.id), size = 34.dp, needsYou = top, soft = !top)
        Column(Modifier.weight(1f).padding(start = 12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(o.title, style = InsightsType.label.copy(fontWeight = FontWeight.SemiBold), color = c.ink, modifier = Modifier.weight(1f),
                    maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text("${(o.share * 100).roundToInt()}%", style = InsightsType.label.copy(fontWeight = FontWeight.SemiBold), color = if (top) c.orange else c.ink)
            }
            Box(Modifier.padding(top = 6.dp).fillMaxWidth().height(8.dp).clip(RoundedCornerShape(50)).background(c.surface2)) {
                Box(Modifier.fillMaxWidth(o.share.coerceIn(0.02f, 1f)).height(8.dp).clip(RoundedCornerShape(50)).background(if (top) c.orange else c.ink))
            }
            Text(reasonFor(o), style = InsightsType.tiny, color = c.muted, modifier = Modifier.padding(top = 5.dp))
        }
    }
}

// ---------------------------------------------------------------- Calls + texts

private fun LazyListScope.calls(d: InsightsData, range: MutableState<DayRange>): Int {
    var n = 0
    item(key = "ca-h") { SectionTitle("Calls + texts", "Scams stopped early") { Chips(DayRange.entries, range.value, { range.value = it }, { it.label }) } }; n++
    card("ca-stack") {
        val days = d.callStats.daily.sortedBy { it.day }.takeLast(range.value.days)
        val c = ix
        ChartCard("Calls each day", subtitle = "Tap a day for the split", footer = "${days.sumOf { it.blocked }} blocked of ${days.sumOf { it.total }} calls") {
            StackedBarChart(days.map { it.day.short() }, listOf(
                Series("Clean", c.dim2, days.map { (it.total - it.spam - it.scamLikely).coerceAtLeast(0).toFloat() }),
                Series("Spam", c.ink, days.map { it.spam.toFloat() }),
                Series("Scam", c.orange, days.map { it.scamLikely.toFloat() }),
            ))
            Legend(listOf(Slice("Clean", 0f, c.dim2), Slice("Spam", 0f, c.ink), Slice("Scam", 0f, c.orange)))
        }
    }; n++
    card("ca-lines") {
        val calls = d.callStats.daily.sortedBy { it.day }.takeLast(range.value.days)
        val msgs = d.messageStats.daily.sortedBy { it.day }.takeLast(range.value.days)
        val c = ix
        ChartCard("Screened, flagged, blocked", subtitle = "3-day average. Drag across to compare") {
            MultiLineChart(listOf(
                Series("Screened", c.ink, rolling(calls.map { it.screened.toFloat() })),
                Series("Flagged", c.dim, rolling(msgs.map { it.flagged.toFloat() })),
                Series("Blocked", c.orange, rolling(msgs.map { it.blockedLinks.toFloat() })),
            ), msgs.map { it.day.short() }, valueFmt = { "%.1f".format(it) })
        }
    }; n++
    card("ca-hw") {
        val m = remember(d.events) {
            Derive.hourWeek(d.events) { (it.shield == Shield.CALLS || it.shield == Shield.MESSAGES || it.shield == Shield.NOTIFICATIONS) && it.kind != EventKind.ALLOWED }
        }
        val peak = remember(m) { var best = Triple(0, 0, -1); m.forEachIndexed { dd, row -> row.forEachIndexed { h, v -> if (v > best.third) best = Triple(dd, h, v) } }; best }
        ChartCard("When scams arrive", subtitle = "Calls, texts and alerts by hour. Tap a cell",
            footer = "Busiest: ${DayOfWeek.of(peak.first + 1).getDisplayName(JTextStyle.FULL, Locale.getDefault())} around ${"%02d".format(peak.second)}:00") {
            HourWeekHeatmap(m, unit = "attempts")
        }
    }; n++
    card("ca-hist") {
        val mins = remember(d.callStats) { d.callStats.durationsSec.map { it / 60f } }
        ChartCard("Call length", subtitle = "${mins.size} answered calls") {
            Histogram(mins, bins = 14, binFmt = { if (it < 10f) "%.1fm".format(it) else "${it.roundToInt()}m" }, unit = "calls")
        }
    }; n++
    card("ca-donut") {
        val msgs = d.messageStats.daily.sortedBy { it.day }.takeLast(range.value.days)
        val c = ix
        val total = msgs.sumOf { it.total }; val flagged = msgs.sumOf { it.flagged }; val links = msgs.sumOf { it.links }; val blocked = msgs.sumOf { it.blockedLinks }
        val slices = listOf(
            Slice("Plain texts", (total - links - flagged).coerceAtLeast(0).toFloat(), c.dim2),
            Slice("Safe links", (links - blocked).coerceAtLeast(0).toFloat(), c.dim),
            Slice("Flagged", (flagged - blocked).coerceAtLeast(0).toFloat(), c.ink),
            Slice("Link blocked", blocked.toFloat(), c.orange),
        )
        ChartCard("Every text, checked", subtitle = "Last ${range.value.label}. Tap a slice") {
            DonutChart(slices, centerTitle = "texts", centerValue = compact(total.toFloat()))
            ValueRows(slices, valueFmt = ::compact)
        }
    }; n++
    return n
}

// ---------------------------------------------------------------- Apps

private fun LazyListScope.apps(d: InsightsData, onOpen: (Destination) -> Unit): Int {
    var n = 0
    item(key = "ap-h") { SectionTitle("Apps", "${d.appRisks.size} apps, ${d.appRisks.count { it.riskScore >= 60 }} need a look") }; n++
    card("ap-bars") {
        val c = ix
        val top = d.appRisks.sortedByDescending { it.riskScore }.take(6)
        ChartCard("Riskiest apps", subtitle = "Risk out of 100. Tap a bar for why") {
            HorizontalBarChart(top.map { Slice(it.label, it.riskScore.toFloat(), if (it.riskScore >= 60) c.orange else c.ink, it.packageName) },
                valueFmt = { "${it.roundToInt()}" }, detail = { s -> top.firstOrNull { it.packageName == s.key }?.reasons?.joinToString(" · ")?.ifEmpty { "No concerns" } ?: "" })
            top.filter { it.riskScore >= 60 }.take(2).forEach { a ->
                Row(Modifier.fillMaxWidth().padding(top = 8.dp).clip(RoundedCornerShape(12.dp)).background(c.orangeSoft)
                    .clickable { onOpen(Destination.App(a.packageName)) }.padding(horizontal = 12.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                    StatusMark(Mark.CROSS, size = 18.dp)
                    Text(a.label, style = InsightsType.label.copy(fontWeight = FontWeight.SemiBold), color = c.ink, modifier = Modifier.padding(start = 10.dp).weight(1f))
                    Text("Review →", style = InsightsType.label.copy(fontWeight = FontWeight.SemiBold), color = c.orange)
                }
            }
        }
    }; n++
    card("ap-bubble") {
        val c = ix
        val usage = remember(d.network.dataUsage) { d.network.dataUsage.groupBy { it.packageName }.mapValues { (_, v) -> v.sumOf { it.wifiBytes + it.mobileBytes } } }
        val pts = d.appRisks.map { a ->
            val col = when { a.riskScore >= 60 -> c.orange; a.riskScore >= 30 -> c.ink; else -> c.dim }
            Bubble(a.permissions.size.toFloat(), a.riskScore.toFloat(), (usage[a.packageName] ?: a.sizeBytes).toFloat(), col, a.label, a.packageName,
                detail = usage[a.packageName]?.let { "${bytes(it)} used, 30 days" } ?: "${bytes(a.sizeBytes)} installed")
        }
        ChartCard("Permissions vs risk", subtitle = "Bubble size = data used. Tap a bubble") {
            BubbleChart(pts, "permissions", "risk", xMax = 35f, yMax = 100f, dangerX = 18f, dangerY = 60f)
        }
    }; n++
    card("ap-box") {
        val c = ix
        val groups = d.appRisks.groupBy { it.installer ?: "Unknown" }.entries.sortedBy { (_, v) -> v.map { it.riskScore }.average() }
        ChartCard("Risk by where apps came from", subtitle = "Sideloaded apps carry the most risk") {
            BoxPlot(groups.map { (k, v) -> BoxGroup(k, v.map { it.riskScore.toFloat() }, if (v.map { it.riskScore }.average() >= 45) c.orange else c.ink) }, max = 100f)
        }
    }; n++
    card("ap-src") {
        val c = ix
        val counts = d.appRisks.groupingBy { it.installer ?: "Unknown" }.eachCount().entries.sortedByDescending { it.value }
        ChartCard("Install sources", subtitle = "Apps by where they came from") {
            HorizontalBarChart(counts.map { Slice(it.key, it.value.toFloat(), if (it.key.contains("Play")) c.ink else c.orange) })
        }
    }; n++
    card("ap-funnel") {
        val c = ix
        val f = d.funnel ?: FunnelStats(
            Derive.countKind(d.events, EventKind.SCANNED), Derive.countKind(d.events, EventKind.FLAGGED),
            Derive.countKind(d.events, EventKind.FLAGGED, EventKind.FIXED), Derive.countKind(d.events, EventKind.FIXED))
        ChartCard("From scan to fix", subtitle = "Last 90 days. Tap a stage") {
            FunnelChart(listOf(Slice("Scanned", f.scanned.toFloat(), c.dim2), Slice("Flagged", f.flagged.toFloat(), c.dim),
                Slice("Reviewed", f.reviewed.toFloat(), c.ink.copy(alpha = 0.7f)), Slice("Fixed", f.fixed.toFloat(), c.ink)))
        }
    }; n++
    return n
}

// ---------------------------------------------------------------- Network

@OptIn(ExperimentalLayoutApi::class)
private fun LazyListScope.network(d: InsightsData, onOpen: (Destination) -> Unit, range: MutableState<TimeRange>): Int {
    var n = 0
    item(key = "nw-h") { SectionTitle("Network", d.network.ssid?.let { "On $it" } ?: "Mobile data") { Chips(TimeRange.entries, range.value, { range.value = it }, { it.label }) } }; n++
    card("nw-lan") {
        val c = ix
        val net = d.network
        val unknown = net.lanDevices.filter { !it.known && !it.isGateway && !it.isThisDevice }
        ChartCard("Your network", subtitle = "${net.lanDevices.size} devices, ${unknown.size} unknown. Tap a device") {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                net.security?.let { val bad = it == "OPEN" || it == "WEP"; Pill(it, if (bad) c.orange else c.ink, dot = if (bad) c.orange else c.green) }
                Pill(if (net.privateDns != null) "Private DNS" else "DNS in clear", if (net.privateDns != null) c.ink else c.orange, dot = if (net.privateDns != null) c.green else c.orange)
                Pill(if (net.vpnActive) "Tunnel on" else "Tunnel off", c.ink, dot = if (net.vpnActive) c.green else c.dim)
                if (net.openPorts.isNotEmpty()) Pill("${net.openPorts.size} open ports", c.orange, dot = c.orange)
            }
            NetworkGraph(net.lanDevices, Modifier.padding(top = 6.dp))
            Legend(listOf(Slice("Router and this phone", 0f, c.ink), Slice("Known", 0f, c.dim), Slice("Unknown", 0f, c.orange)))
            unknown.firstOrNull()?.let { u ->
                Text("Review ${u.vendor ?: u.ip} →", style = InsightsType.label.copy(fontWeight = FontWeight.SemiBold), color = c.orange,
                    modifier = Modifier.padding(top = 10.dp).clickable { onOpen(Destination.LanHost(u.ip)) })
            }
        }
    }; n++
    card("nw-world") {
        val r = range.value
        val counts = remember(d.events, r) {
            Derive.inRange(d.events, d.nowMillis, r).filter { it.kind == EventKind.BLOCKED && it.country != null }.groupingBy { it.country!! }.eachCount()
        }
        val top = counts.entries.sortedByDescending { it.value }.take(3)
        ChartCard("Where blocked traffic was headed", subtitle = "Tap a circle", footer = "Top: " + top.joinToString("  ·  ") { "${it.key} ${it.value}" }) { WorldMap(counts) }
    }; n++
    card("nw-cat") {
        val c = ix
        val cats = d.network.blockedDomains.groupBy { it.category }.mapValues { (_, v) -> v.sumOf { it.count } }.entries.sortedByDescending { it.value }
        val danger = setOf("Phishing", "Malware", "Crypto mining")
        ChartCard("Blocked by category", subtitle = "Orange = could have hurt you", footer = "${compact(cats.sumOf { it.value }.toFloat())} domains blocked") {
            HorizontalBarChart(cats.map { Slice(it.key, it.value.toFloat(), if (it.key in danger) c.orange else c.ink) })
        }
    }; n++
    card("nw-sankey") {
        val r = range.value
        val c = ix
        val (nodes, links) = remember(d.events, r, c) { sankeyOf(Derive.inRange(d.events, d.nowMillis, r), c) }
        ChartCard("How traffic was handled", subtitle = "App → shield → outcome. Tap a node") { SankeyChart(nodes, links) }
    }; n++
    card("nw-bars") {
        val r = range.value
        val vals = remember(d.events, r) { Derive.bucketCounts(d.events, d.nowMillis, r) { it.kind == EventKind.BLOCKED && (it.shield == Shield.DNS || it.shield == Shield.FIREWALL) } }
        ChartCard("Blocked connections", subtitle = "DNS shield and per-app rules, last ${r.label}. Tap a bar") {
            BarChart(vals, Derive.bucketLabels(d.nowMillis, r), name = "Blocked", color = ix.orange)
        }
    }; n++
    card("nw-tree") {
        val r = range.value
        val c = ix
        val days = when (r) { TimeRange.H24 -> 1; TimeRange.D7 -> 7; TimeRange.D30 -> 30 }
        val since = Derive.today(d).minusDays(days.toLong() - 1)
        val per = d.network.dataUsage.filter { !it.day.isBefore(since) }.groupBy { it.label }.mapValues { (_, v) -> v.sumOf { it.wifiBytes + it.mobileBytes } }
            .entries.sortedByDescending { it.value }
        val cols = listOf(c.ink, c.ink.copy(alpha = 0.78f), c.dim, c.dim.copy(alpha = 0.75f), c.dim2, c.dim2.copy(alpha = 0.7f))
        ChartCard("Data by app", subtitle = "${bytes(per.sumOf { it.value })} in ${r.label}. Tap a tile") {
            Treemap(per.mapIndexed { i, e -> Slice(e.key, e.value.toFloat(), cols[i.coerceAtMost(cols.lastIndex)]) }, valueFmt = { bytes(it.toLong()) })
        }
    }; n++
    card("nw-div") {
        val r = range.value
        val c = ix
        val days = when (r) { TimeRange.H24 -> 1; TimeRange.D7 -> 7; TimeRange.D30 -> 30 }
        val since = Derive.today(d).minusDays(days.toLong() - 1)
        val rows = d.network.dataUsage.filter { !it.day.isBefore(since) }.groupBy { it.label }
            .map { (k, v) -> DivergingRow(k, v.sumOf { it.mobileBytes }.toFloat(), v.sumOf { it.wifiBytes }.toFloat()) }
            .sortedByDescending { it.left + it.right }.take(7)
        ChartCard("Mobile data vs Wi-Fi", subtitle = "Per app. Tap a row") {
            DivergingBarChart(rows, "Mobile", "Wi-Fi", leftColor = c.orange, rightColor = c.ink, valueFmt = { bytes(it.toLong()) })
        }
    }; n++
    return n
}

private fun sankeyOf(events: List<SecurityEvent>, c: InsightsColors): Pair<List<SankeyNode>, List<SankeyLink>> {
    val ev = events.filter { it.shield in setOf(Shield.DNS, Shield.FIREWALL, Shield.AI, Shield.MESSAGES, Shield.CALLS) }
    val topApps = ev.groupingBy { it.app ?: "System" }.eachCount().entries.sortedByDescending { it.value }.take(4).map { it.key }.toSet()
    fun src(e: SecurityEvent) = (e.app ?: "System").let { if (it in topApps) it else "Other apps" }
    fun out(e: SecurityEvent) = when (e.kind) { EventKind.BLOCKED -> "Blocked"; EventKind.SEALED -> "Sealed"; EventKind.FLAGGED -> "Flagged"; else -> "Allowed" }
    val nodes = ArrayList<SankeyNode>()
    (topApps.toList() + "Other apps").forEach { a -> nodes += SankeyNode("s:$a", a, 0, c.dim) }
    val shields = ev.map { it.shield }.distinct().sortedBy { it.ordinal }
    shields.forEach { nodes += SankeyNode("m:${it.name}", shieldLabel(it), 1, c.ink) }
    listOf("Blocked" to c.orange, "Sealed" to c.ink, "Flagged" to c.peach, "Allowed" to c.dim2).forEach { (k, col) -> nodes += SankeyNode("o:$k", k, 2, col) }
    val l1 = ev.groupingBy { "s:${src(it)}" to "m:${it.shield.name}" }.eachCount()
    val l2 = ev.groupingBy { "m:${it.shield.name}" to "o:${out(it)}" }.eachCount()
    val links = (l1 + l2).map { (k, v) -> SankeyLink(k.first, k.second, v.toFloat()) }
    val used = links.flatMap { listOf(it.from, it.to) }.toSet()
    return nodes.filter { it.id in used } to links
}

// ---------------------------------------------------------------- Device

private fun LazyListScope.device(d: InsightsData): Int {
    var n = 0
    item(key = "dv-h") { SectionTitle("Device", d.device.model ?: "This phone") }; n++
    val dev = d.device
    card("dv-glance") {
        val c = ix
        val used = dev.storage.sumOf { it.bytes }
        val patchAge = dev.patchDate?.let { ChronoUnit.DAYS.between(it, Derive.today(d)).toInt() } ?: 180
        val battery = dev.batteryHistory.maxByOrNull { it.timeMillis }?.percent ?: 0
        val freeStorage = if (dev.storageTotalBytes > 0) 100f * (dev.storageTotalBytes - used) / dev.storageTotalBytes else 0f
        val freeRam = if (dev.ramTotalBytes > 0) 100f * (dev.ramTotalBytes - dev.ramUsedBytes) / dev.ramTotalBytes else 0f
        val patchFresh = (100f * (1f - patchAge / 180f)).coerceIn(0f, 100f)
        val devChecks = CheckCatalog.all.filter { it.group == CheckGroup.DEVICE && d.checks[it.id] != null && d.checks[it.id] != CheckState.NOT_APPLICABLE }
        val passPct = if (devChecks.isEmpty()) 0f else 100f * devChecks.count { d.checks[it.id] == CheckState.PASS } / devChecks.size
        val rows = listOf(
            Slice("Device checks passing", passPct, if (passPct < 60f) c.orange else c.ink),
            Slice("Security patch freshness", patchFresh, if (patchAge > 90) c.orange else c.ink),
            Slice("Free storage", freeStorage, if (freeStorage < 15f) c.orange else c.ink),
            Slice("Free memory", freeRam, if (freeRam < 20f) c.orange else c.ink),
            Slice("Battery", battery.toFloat(), if (battery < 20) c.orange else c.ink),
        )
        ChartCard("Health at a glance", subtitle = "Higher is better. Orange needs you", footer = "Security patch is $patchAge days old") {
            HorizontalBarChart(rows, valueFmt = { "${it.roundToInt()}%" })
        }
    }; n++
    card("dv-storage") {
        val c = ix
        val by = dev.storage.associate { it.category to it.bytes.toFloat() }
        fun sum(vararg k: String) = k.sumOf { (by[it] ?: 0f).toDouble() }.toFloat()
        val free = (dev.storageTotalBytes - dev.storage.sumOf { it.bytes }).coerceAtLeast(0).toFloat()
        val parts = listOf(
            Slice("Photos, video, audio", sum("Photos", "Video", "Audio"), c.ink),
            Slice("Apps and system", sum("Apps", "System"), c.dim),
            Slice("Files", sum("Documents", "Other"), c.dim2),
            Slice("Free", free, c.surface2),
        ).filter { it.value > 0f }
        ChartCard("Storage", subtitle = "${bytes(dev.storage.sumOf { it.bytes })} used of ${bytes(dev.storageTotalBytes)}") {
            SplitBar(parts, height = 16.dp)
            ValueRows(parts, valueFmt = { bytes(it.toLong()) })
        }
    }; n++
    card("dv-battery") {
        val pts = dev.batteryHistory.sortedBy { it.timeMillis }
        val fmt = DateTimeFormatter.ofPattern("EEE HH:mm")
        ChartCard("Battery, 7 days", subtitle = "Drag to scrub") {
            LineChart(pts.map { it.percent.toFloat() }, pts.map { Instant.ofEpochMilli(it.timeMillis).atZone(Derive.zone).format(fmt) },
                name = "Battery", color = ix.ink, yMax = 100f, valueFmt = { "${it.roundToInt()}%" })
        }
    }; n++
    card("dv-bullet") {
        val patchAge = dev.patchDate?.let { ChronoUnit.DAYS.between(it, Derive.today(d)).toFloat() } ?: 0f
        val freePct = if (dev.storageTotalBytes > 0) 100f * (dev.storageTotalBytes - dev.storage.sumOf { it.bytes }) / dev.storageTotalBytes else 0f
        val ramFree = if (dev.ramTotalBytes > 0) 100f * (dev.ramTotalBytes - dev.ramUsedBytes) / dev.ramTotalBytes else 0f
        val temp = dev.batteryHistory.mapNotNull { it.tempC }.average().toFloat().takeIf { it.isFinite() } ?: 0f
        ChartCard("Against targets", subtitle = "Grey tick = target. Tap a row") {
            BulletChart(listOf(
                Bullet("Patch age", patchAge, 90f, 180f, good = false, valueText = "${patchAge.roundToInt()} days"),
                Bullet("Free storage", freePct, 15f, 100f, good = true, valueText = "${freePct.roundToInt()}%"),
                Bullet("Free memory", ramFree, 25f, 100f, good = true, valueText = "${ramFree.roundToInt()}%"),
                Bullet("Battery temperature", temp, 38f, 50f, good = false, valueText = "%.1f°C".format(temp)),
            ))
        }
    }; n++
    return n
}

// ---------------------------------------------------------------- Identity

private fun LazyListScope.identity(d: InsightsData, onOpen: (Destination) -> Unit): Int {
    var n = 0
    item(key = "id-h") { SectionTitle("Identity", "${d.breaches.size} breaches include you") }; n++
    card("id-step") {
        val today = Derive.today(d)
        val start = (d.breaches.minOfOrNull { it.date } ?: today.minusDays(365)).minusDays(30)
        val weeks = (ChronoUnit.WEEKS.between(start, today).toInt() + 1).coerceAtLeast(2)
        val sorted = d.breaches.sortedBy { it.date }
        val vals = List(weeks) { w ->
            val at = start.plusWeeks(w.toLong())
            sorted.filter { !it.date.isAfter(at) }.flatMap { it.dataClasses }.distinct().size.toFloat()
        }
        ChartCard("Exposure over time", subtitle = "Kinds of your data in known breaches") {
            StepLineChart(vals, List(weeks) { start.plusWeeks(it.toLong()).short() }, name = "Kinds exposed", color = ix.orange)
        }
    }; n++
    card("id-what") {
        val cls = d.breaches.flatMap { it.dataClasses }.groupingBy { it }.eachCount().entries.sortedByDescending { it.value }.take(6)
        val c = ix
        ChartCard("What leaked", subtitle = "Times each kind of data appeared") {
            HorizontalBarChart(cls.mapIndexed { i, e -> Slice(e.key, e.value.toFloat(), if (i == 0) c.orange else c.ink) })
        }
    }; n++
    card("id-list") {
        val c = ix
        ChartCard("Breaches", subtitle = "Newest first. Tap for what to do") {
            d.breaches.sortedByDescending { it.date }.forEach { b ->
                Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable { onOpen(Destination.BreachDetail(b.name)) }.padding(vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    IconTile(InsightsIcons.fingerprint, size = 34.dp, soft = true)
                    Column(Modifier.padding(start = 12.dp).weight(1f)) {
                        Text(b.name, style = InsightsType.label.copy(fontWeight = FontWeight.SemiBold), color = c.ink)
                        Text(b.dataClasses.joinToString(" · "), style = InsightsType.tiny, color = c.muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    Text(b.date.format(DateTimeFormatter.ofPattern("MMM yyyy")), style = InsightsType.tiny, color = c.muted)
                }
            }
        }
    }; n++
    return n
}

// ---------------------------------------------------------------- AI shield

private fun LazyListScope.ai(d: InsightsData, onOpen: (Destination) -> Unit, range: MutableState<DayRange>): Int {
    var n = 0
    item(key = "ai-h") { SectionTitle("AI shield", "Sealed before it leaves") { Chips(DayRange.entries, range.value, { range.value = it }, { it.label }) } }; n++
    card("ai-kpi") {
        val days = d.aiShield.daily.sortedBy { it.day }
        val cur = days.takeLast(range.value.days)
        val prev = days.dropLast(range.value.days).takeLast(range.value.days)
        val sealedNow = cur.sumOf { it.sealedByType.values.sum() }; val sealedPrev = prev.sumOf { it.sealedByType.values.sum() }
        val req = d.aiShield.providers.sumOf { it.requests }; val sealedP = d.aiShield.providers.sumOf { it.sealed }
        Row(Modifier.height(IntrinsicSize.Max), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            KpiTile("Sealed", compact(sealedNow.toFloat()), Modifier.weight(1f).fillMaxHeight(), Derive.delta(sealedNow, sealedPrev),
                spark = cur.map { it.sealedByType.values.sum().toFloat() }, icon = InsightsIcons.shieldAi, deltaSuffix = "vs prev")
            if (d.aiActivity.daily.isNotEmpty()) {
                // With AI calls known, show them: calls are counted, prompts are not, so no "% sealed" guess.
                val calls = d.aiActivity.daily.sortedBy { it.day }.takeLast(range.value.days)
                KpiTile("AI calls", compact(calls.sumOf { it.byService.values.sum() }.toFloat()), Modifier.weight(1f).fillMaxHeight().clickable { onOpen(Destination.Receipts) },
                    hint = "${d.aiActivity.apps.size} apps", spark = calls.map { it.byService.values.sum().toFloat() }, icon = InsightsIcons.globe)
            } else KpiTile("Prompts sealed", if (req > 0) "${100 * sealedP / req}%" else "–", Modifier.weight(1f).fillMaxHeight().clickable { onOpen(Destination.Receipts) },
                hint = "${compact(d.receipts.toFloat())} receipts", spark = cur.runningFold(0f) { a, x -> a + x.sealedByType.values.sum() }.drop(1), icon = InsightsIcons.lock)
        }
    }; n++
    if (d.aiActivity.daily.isNotEmpty()) {
        card("ai-calls") {
            val c = ix
            val days = d.aiActivity.daily.sortedBy { it.day }.takeLast(range.value.days)
            val names = days.flatMap { it.byService.keys }.distinct().sortedByDescending { n -> days.sumOf { it.byService[n] ?: 0 } }
            val main = names.take(3)
            val cols = listOf(c.ink, c.dim, c.dim2)
            val series = main.mapIndexed { i, n -> Series(n, cols[i], days.map { (it.byService[n] ?: 0).toFloat() }) } +
                (if (names.size > 3) listOf(Series("Other", c.muted, days.map { day -> names.drop(3).sumOf { day.byService[it] ?: 0 }.toFloat() })) else emptyList())
            val total = days.sumOf { it.byService.values.sum() }
            ChartCard("AI calls by service", subtitle = "Apps reaching AI services each day. What was said stays unseen",
                footer = "${compact(total.toFloat())} calls in ${range.value.label}" + (main.firstOrNull()?.let { ", most to $it" } ?: "")) {
                StackedBarChart(days.map { it.day.short() }, series, labelEvery = if (days.size > 14) 7 else 2)
                Legend(series.map { Slice(it.name, 0f, it.color) })
            }
        }; n++
        card("ai-apps") {
            val c = ix
            val apps = d.aiActivity.apps.sortedByDescending { it.calls }.take(6)
            ChartCard("Apps that used AI", subtitle = "Calls each app made to AI services, and details sealed for it") {
                HorizontalBarChart(apps.mapIndexed { i, a -> Slice(a.label, a.calls.toFloat(), if (i == 0) c.ink else c.dim, a.packageName ?: a.label) },
                    detail = { s ->
                        val a = apps.firstOrNull { (it.packageName ?: it.label) == s.key }
                        if (a == null) "" else a.services.joinToString(", ").ifEmpty { "AI services" } + if (a.sealed > 0) ", ${a.sealed} sealed" else ", nothing sealed"
                    })
            }
        }; n++
    }
    card("ai-area") {
        val c = ix
        val days = d.aiShield.daily.sortedBy { it.day }.takeLast(range.value.days)
        val types = days.flatMap { it.sealedByType.keys }.distinct().sortedByDescending { t -> days.sumOf { it.sealedByType[t] ?: 0 } }
        val main = types.take(3)
        val cols = listOf(c.orange, c.ink, c.dim)
        val series = main.mapIndexed { i, t -> Series(t, cols[i], days.map { (it.sealedByType[t] ?: 0).toFloat() }) } +
            (if (types.size > 3) listOf(Series("Other", c.dim2, days.map { day -> types.drop(3).sumOf { day.sealedByType[it] ?: 0 }.toFloat() })) else emptyList())
        ChartCard("Sealed by type", subtitle = "Each day, stacked. Drag to compare") {
            StackedAreaChart(series.reversed(), days.map { it.day.short() }, directLabels = true)
        }
    }; n++
    card("ai-donut") {
        val c = ix
        val days = d.aiShield.daily.sortedBy { it.day }.takeLast(range.value.days)
        val tot = days.flatMap { it.sealedByType.entries }.groupBy { it.key }.mapValues { (_, v) -> v.sumOf { it.value } }.entries.sortedByDescending { it.value }
        val cols = c.series
        val slices = tot.take(4).mapIndexed { i, e -> Slice(e.key, e.value.toFloat(), cols[i]) } +
            (if (tot.size > 4) listOf(Slice("Other", tot.drop(4).sumOf { it.value }.toFloat(), cols[4])) else emptyList())
        ChartCard("What was sealed", subtitle = "Last ${range.value.label}. Tap a slice") {
            DonutChart(slices, centerTitle = "sealed", centerValue = compact(slices.sumOf { it.value.toDouble() }.toFloat()))
            ValueRows(slices, valueFmt = ::compact)
        }
    }; n++
    card("ai-providers") {
        val c = ix
        val p = d.aiShield.providers.sortedByDescending { it.requests }
        ChartCard("Per AI tool", subtitle = "Prompts sent, and how many needed sealing") {
            GroupedBarChart(p.map { it.name }, listOf(Series("Prompts", c.ink, p.map { it.requests.toFloat() }), Series("Sealed", c.orange, p.map { it.sealed.toFloat() })))
            Legend(listOf(Slice("Prompts", 0f, c.ink), Slice("Sealed", 0f, c.orange)))
        }
    }; n++
    return n
}

