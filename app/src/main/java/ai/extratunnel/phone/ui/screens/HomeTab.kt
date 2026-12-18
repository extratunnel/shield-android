// SPDX-License-Identifier: AGPL-3.0-only
// SPDX-FileCopyrightText: 2026 ExtraTunnel (Someet Shende, Shivansh Dwivedi)
package ai.extratunnel.phone.ui.screens

import ai.extratunnel.phone.data.Receipt
import ai.extratunnel.phone.shield.CheckState
import ai.extratunnel.phone.shield.Checks
import ai.extratunnel.phone.shield.Score
import ai.extratunnel.phone.shield.Shield
import ai.extratunnel.phone.shield.ShieldId
import ai.extratunnel.phone.shield.ShieldState
import ai.extratunnel.phone.ui.Et
import ai.extratunnel.phone.ui.EtEase
import ai.extratunnel.phone.ui.icons.EtIcons
import ai.extratunnel.phone.ui.kit.BigButton
import ai.extratunnel.phone.ui.kit.Blip
import ai.extratunnel.phone.ui.kit.Card
import ai.extratunnel.phone.ui.kit.DemoBadge
import ai.extratunnel.phone.ui.kit.EmptyState
import ai.extratunnel.phone.ui.kit.EtIcon
import ai.extratunnel.phone.ui.kit.Hairline
import ai.extratunnel.phone.ui.kit.IconTile
import ai.extratunnel.phone.ui.kit.LiveDot
import ai.extratunnel.phone.ui.kit.Radar
import ai.extratunnel.phone.ui.kit.ScoreRing
import ai.extratunnel.phone.ui.kit.SectionTitle
import ai.extratunnel.phone.ui.kit.Skeleton
import ai.extratunnel.phone.ui.kit.TileState
import ai.extratunnel.phone.ui.kit.ago
import ai.extratunnel.phone.ui.kit.countUp
import ai.extratunnel.phone.ui.kit.icon
import ai.extratunnel.phone.ui.kit.kindIcon
import ai.extratunnel.phone.ui.kit.pressable
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import java.time.LocalDate
import java.time.ZoneId
import kotlin.math.ln

/** The shields Home shows in its grid; the Shields tab has all of them. */
private val homeShields = listOf(ShieldId.CALLS, ShieldId.MESSAGES, ShieldId.LINKS, ShieldId.APPS, ShieldId.WIFI, ShieldId.DNS)

@Composable
fun HomeTab(st: ShieldState, grants: Grants) {
    val c = Et.c
    val nav = LocalNav.current
    val ctx = LocalContext.current
    val feed = receiptsFlow(40)
    val counts = dayCounts(7)
    val todayKey = LocalDate.now().atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli() / 86_400_000
    val today = counts.filter { it.day >= todayKey }.groupBy { it.shield }.mapValues { e -> e.value.sumOf { it.n } }
    val loading = st.checks.size < 6
    val states = st.states
    val fail = states.values.count { it == CheckState.FAIL }
    val unknown = states.values.count { it == CheckState.UNKNOWN }

    Column(Modifier.fillMaxWidth().padding(horizontal = 18.dp)) {
        // ---- hero: the score, its label under the ring, and one state word ----
        Column(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            ScoreRing(st.score, st.verdict, 208.dp, loading = loading, label = "Health score")
            Spacer(Modifier.height(2.dp))
            // "Protected" only when every check has run and passed; checks not run yet say so.
            AnimatedContent(if (loading) "Checking…" else if (fail == 0 && unknown == 0) "Protected" else if (fail == 0) "Looks good so far"
                else if (fail == 1) "1 thing needs you" else "$fail things need you",
                transitionSpec = { fadeIn(tween(250)) togetherWith fadeOut(tween(150)) }, label = "state") { word ->
                Text(word, style = MaterialTheme.typography.headlineMedium, color = if (!loading && fail > 0) c.ink else c.ink, textAlign = TextAlign.Center)
            }
            if (!loading && fail == 0 && unknown > 0) Text("$unknown check${if (unknown == 1) "" else "s"} not run yet", color = c.muted,
                style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.Center)
            Spacer(Modifier.height(10.dp))
            ScanRow(st)
        }
        Spacer(Modifier.height(22.dp))

        // ---- the live radar ----
        RadarCard(feed, onOpen = { nav.go("receipts") })
        Spacer(Modifier.height(14.dp))

        // ---- fix next ----
        val next = Score.fixNext(states)
        AnimatedContent(next?.id, transitionSpec = { fadeIn(tween(250)) togetherWith fadeOut(tween(150)) }, label = "fix") { id ->
            val info = id?.let { Checks[it] }
            if (loading) {
                Skeleton(Modifier.fillMaxWidth().height(150.dp), 16.dp)
            } else if (info == null) {
                Card(Modifier.fillMaxWidth()) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconTile(EtIcons.Shield, size = 44.dp, dot = true)
                        Spacer(Modifier.width(14.dp))
                        Column {
                            Text("Nothing to fix", style = MaterialTheme.typography.titleMedium)
                            Text(if (unknown == 0) "Every check passes." else "Every check that ran passes. $unknown not run yet.", color = c.muted, style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
            } else {
                val r = st.checks[info.id]
                Card(Modifier.fillMaxWidth()) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconTile(EtIcons.Bolt, size = 44.dp, state = TileState.NEEDS_YOU)
                        Spacer(Modifier.width(14.dp))
                        Column(Modifier.weight(1f)) {
                            Text("Fix next · +${info.weight} points", color = c.raw, style = MaterialTheme.typography.labelMedium)
                            Spacer(Modifier.height(2.dp))
                            Text(info.title, style = MaterialTheme.typography.titleLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            if (r != null && r.detail.isNotBlank()) Text(r.detail, color = c.muted, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                    Spacer(Modifier.height(16.dp))
                    BigButton(info.fix, Modifier.fillMaxWidth()) { fixAction(info.id, ctx, nav, grants) }
                }
            }
        }
        Spacer(Modifier.height(18.dp))

        // ---- shield tiles ----
        SectionTitle("Shields", trailing = "All shields", onTrailing = { nav.go("tab/shields") })
        homeShields.chunked(2).forEach { pair ->
            Row(Modifier.fillMaxWidth().padding(bottom = 10.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                pair.forEach { id -> ShieldTile(id, st, today, Modifier.weight(1f)) }
            }
        }
        Spacer(Modifier.height(12.dp))

        // ---- recent activity ----
        SectionTitle("Recent activity", trailing = "Receipts", onTrailing = { nav.go("receipts") })
        Card(Modifier.fillMaxWidth().animateContentSize(), padding = PaddingValues(horizontal = 14.dp, vertical = 4.dp)) {
            if (feed.isEmpty()) EmptyState(listOf(EtIcons.Call, EtIcons.Shield, EtIcons.Sms), "Blocks, scans and fixes land here as they happen.")
            // A summary: repeat scans collapse to the newest one; Receipts keeps every entry.
            val shown = feed.distinctBy { it.title + "\u0000" + it.detail }.take(6)
            shown.forEachIndexed { i, r ->
                EventRow(r)
                if (i < shown.lastIndex) Hairline()
            }
        }
        Spacer(Modifier.height(28.dp))
    }
}

/** When the last scan ran, and an outlined pill to run one now. */
@Composable
private fun ScanRow(st: ShieldState) {
    val c = Et.c
    val now by produceState(System.currentTimeMillis()) { while (true) { delay(30_000); value = System.currentTimeMillis() } }
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(
            if (st.scanning) "Scanning now" else if (st.lastScan > 0) "Checked ${ago(st.lastScan, now).let { if (it == "now") "just now" else "$it ago" }}" else "Not checked yet",
            color = c.muted, style = MaterialTheme.typography.bodyMedium,
        )
        Spacer(Modifier.width(10.dp))
        Row(
            Modifier.heightIn(min = 40.dp).clip(RoundedCornerShape(99.dp)).border(1.dp, c.line2, RoundedCornerShape(99.dp))
                .pressable(enabled = !st.scanning) { Shield.scanAll() }.padding(horizontal = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            EtIcon(EtIcons.Refresh, size = 16.dp)
            Spacer(Modifier.width(6.dp))
            Text(if (st.scanning) "Scanning…" else "Scan", style = MaterialTheme.typography.labelLarge)
        }
    }
}

/** Where a receipt sits on the radar: its shield sets the bearing, its age the distance (newest nearest the centre). */
fun blipsOf(feed: List<Receipt>, now: Long = System.currentTimeMillis()): List<Blip> {
    val week = 7 * 24 * 3600_000.0
    return feed.filter { now - it.ts < week }.take(40).map { r ->
        val id = ShieldId.of(r.shield) ?: ShieldId.DEVICE
        val jitter = ((r.id * 37 + r.ts / 1000) % 24).toFloat() - 12f
        val ageH = ((now - r.ts).coerceAtLeast(0) / 3600_000.0)
        val dist = (.16 + .78 * (ln(1 + ageH) / ln(1 + 168.0))).toFloat()
        Blip(id.ordinal * 30f + 15f + jitter, dist, r.kind == "blocked" || r.kind == "flagged" || r.severity >= 2)
    }
}

@Composable
private fun RadarCard(feed: List<Receipt>, onOpen: () -> Unit) {
    val c = Et.c
    val now = System.currentTimeMillis()
    val day = feed.filter { now - it.ts < 24 * 3600_000L }
    val stopped = countUp(day.count { it.kind == "blocked" || it.kind == "flagged" })
    val checked = countUp(day.size)
    val blips = remember(feed) { blipsOf(feed) }
    Card(Modifier.fillMaxWidth(), padding = PaddingValues(18.dp), onClick = onOpen) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            LiveDot()
            Spacer(Modifier.width(6.dp))
            Text("Live", style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.weight(1f))
            Text("Last 7 days", color = c.muted, style = MaterialTheme.typography.labelMedium)
        }
        Spacer(Modifier.height(10.dp))
        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
            Radar(blips, Modifier.fillMaxWidth(.86f).aspectRatio(1f))
            // Bearings: the shield each slice belongs to, small and quiet at the rim.
            if (blips.isEmpty()) {
                Text("Quiet. Nothing to stop yet.", color = c.muted, style = MaterialTheme.typography.labelMedium,
                    modifier = Modifier.align(Alignment.BottomCenter).offset(y = 2.dp).clip(RoundedCornerShape(99.dp)).background(c.surface).padding(horizontal = 10.dp, vertical = 4.dp))
            }
        }
        Spacer(Modifier.height(14.dp))
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            RadarStat("$stopped", "stopped today", c.accent, Modifier.weight(1f))
            Box(Modifier.width(1.dp).height(36.dp).background(c.line))
            RadarStat("$checked", "events today", c.ink, Modifier.weight(1f).padding(start = 16.dp))
        }
    }
}

@Composable
private fun RadarStat(value: String, label: String, dot: Color, modifier: Modifier) {
    val c = Et.c
    Column(modifier) {
        Text(value, style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Medium))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(7.dp).clip(CircleShape).background(dot)); Spacer(Modifier.width(6.dp))
            Text(label, color = c.muted, style = MaterialTheme.typography.labelSmall)
        }
    }
}

/** A shield in the grid: its icon tile (orange when it needs you, a green dot when on), its name and a live count. */
@Composable
fun ShieldTile(id: ShieldId, st: ShieldState, today: Map<String, Int>, modifier: Modifier = Modifier) {
    val c = Et.c
    val nav = LocalNav.current
    val (v, cap) = tileStat(id, st, today)
    val checks = id.checks
    val failing = checks.any { st.state(it) == CheckState.FAIL }
    val on = checks.isNotEmpty() && checks.all { st.state(it) == CheckState.PASS }
    Card(modifier.heightIn(min = 148.dp), padding = PaddingValues(16.dp), onClick = { nav.go("shield/${id.key}") }) {
        Row(verticalAlignment = Alignment.Top) {
            IconTile(id.icon(), Modifier.sharedIcon(id.key), size = 40.dp,
                state = when { failing -> TileState.NEEDS_YOU; checks.isEmpty() && id in listOf(ShieldId.SECURE) -> TileState.OFF; else -> TileState.NORMAL }, dot = on)
            Spacer(Modifier.weight(1f))
            EtIcon(EtIcons.Chevron, tint = c.dim, size = 16.dp)
        }
        Spacer(Modifier.height(16.dp))
        Text(v, style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Medium, fontSize = 24.sp), maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(id.short, style = MaterialTheme.typography.titleSmall, maxLines = 1)
        Text(cap, color = c.muted, style = MaterialTheme.typography.labelSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/** One event: the shield's tile with a small badge for what happened, a line or two, and when. */
@Composable
fun EventRow(r: Receipt, onClick: (() -> Unit)? = null) {
    val c = Et.c
    val id = ShieldId.of(r.shield) ?: ShieldId.DEVICE
    val stop = r.kind == "blocked" || r.kind == "flagged"
    Row(Modifier.fillMaxWidth().heightIn(min = 60.dp).then(if (onClick != null) Modifier.pressable(onClick = onClick) else Modifier).padding(vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically) {
        Box {
            IconTile(id.icon(), size = 38.dp)
            Box(Modifier.align(Alignment.BottomEnd).offset(5.dp, 5.dp).size(19.dp).clip(CircleShape).background(c.surface).padding(2.dp).clip(CircleShape)
                .background(if (stop) c.accent else c.surface2), contentAlignment = Alignment.Center) {
                Icon(kindIcon(r.kind), null, tint = if (stop) Color.White else c.ink, modifier = Modifier.size(10.dp))
            }
        }
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(r.title, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (r.detail.isNotBlank()) Text(r.detail, color = c.muted, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Spacer(Modifier.width(8.dp))
        Column(horizontalAlignment = Alignment.End) {
            Text(ago(r.ts), color = c.muted, style = MaterialTheme.typography.labelSmall)
            if (r.demo) DemoBadge(Modifier.padding(top = 3.dp))
        }
    }
}
