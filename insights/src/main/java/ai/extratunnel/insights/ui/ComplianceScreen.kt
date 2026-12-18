// SPDX-License-Identifier: AGPL-3.0-only
// SPDX-FileCopyrightText: 2026 ExtraTunnel (Someet Shende, Shivansh Dwivedi)
package ai.extratunnel.insights.ui

import ai.extratunnel.insights.charts.BrandEase
import ai.extratunnel.insights.charts.Slice
import ai.extratunnel.insights.compliance.ControlResult
import ai.extratunnel.insights.compliance.Law
import ai.extratunnel.insights.compliance.LawControls
import ai.extratunnel.insights.compliance.LawReadiness
import ai.extratunnel.insights.compliance.LawStatus
import ai.extratunnel.insights.compliance.Readiness
import ai.extratunnel.insights.map.PinLayout
import ai.extratunnel.insights.map.WorldData
import ai.extratunnel.insights.map.dotOffsets
import ai.extratunnel.insights.map.rememberWorldData
import ai.extratunnel.insights.model.CheckCatalog
import ai.extratunnel.insights.model.CheckState
import ai.extratunnel.insights.theme.InsightsColors
import ai.extratunnel.insights.theme.InsightsTheme
import ai.extratunnel.insights.theme.InsightsType
import ai.extratunnel.insights.theme.ix
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PointMode
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.roundToInt

/** Countries whose dots light up orange: the jurisdictions with a law preset. */
private val EU = setOf("AT", "BE", "BG", "HR", "CY", "CZ", "DK", "EE", "FI", "FR", "DE", "GR", "HU", "IE", "IT", "LV", "LT", "LU", "MT", "NL", "PL", "PT", "RO", "SK", "SI", "ES", "SE")
private val COVERED = EU + setOf("GB", "US", "CA", "BR", "AE", "IN", "CN", "SG", "JP", "AU")

internal fun LawStatus.mark() = when (this) { LawStatus.READY -> Mark.TICK; LawStatus.PARTIAL -> Mark.PARTIAL; LawStatus.NOT_READY -> Mark.CROSS; LawStatus.UNKNOWN -> Mark.UNKNOWN }
internal fun LawStatus.color(c: InsightsColors) = when (this) { LawStatus.READY -> c.ink; LawStatus.PARTIAL -> c.amber; LawStatus.NOT_READY -> c.orange; LawStatus.UNKNOWN -> c.dim }
/** Readiness words, not compliance: "met" means every device control mapped to the law passes on this phone. */
internal fun LawStatus.label() = when (this) { LawStatus.READY -> "Device controls met"; LawStatus.PARTIAL -> "Some met"; LawStatus.NOT_READY -> "Gaps"; LawStatus.UNKNOWN -> "Not checked yet" }
internal fun CheckState.mark() = when (this) { CheckState.PASS -> Mark.TICK; CheckState.FAIL -> Mark.CROSS; CheckState.UNKNOWN -> Mark.UNKNOWN; CheckState.NOT_APPLICABLE -> Mark.PARTIAL }

private enum class LawFilter(val label: String) { ALL("All"), READY("Met"), WORK("Gaps") }

/**
 * Device readiness for each privacy law's security expectations, on a dot-matrix world map and as a list.
 * Tap a pin or a row for the controls behind it; [onFix] gets the check id to fix.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ComplianceScreen(
    checks: Map<String, CheckState>,
    onFix: (String) -> Unit,
    modifier: Modifier = Modifier,
    dark: Boolean = isSystemInDarkTheme(),
    contentPadding: PaddingValues = PaddingValues(0.dp),
    initialLawId: String? = null,
) {
    InsightsTheme(dark) {
        val c = ix
        val results = remember(checks) { Readiness.all(checks) }
        var open by rememberSaveable { mutableStateOf(initialLawId) }
        var filter by rememberSaveable { mutableStateOf(LawFilter.ALL) }
        val ready = results.count { it.status == LawStatus.READY }
        val partial = results.count { it.status == LawStatus.PARTIAL }
        val notReady = results.size - ready - partial

        LazyColumn(modifier.fillMaxSize().background(c.bg).padding(top = contentPadding.calculateTopPadding()).clipToBounds(),
            contentPadding = PaddingValues(bottom = contentPadding.calculateBottomPadding())) {
            item(key = "head") {
                Column(Modifier.padding(start = 20.dp, end = 20.dp, top = 18.dp)) {
                    Text("Law readiness", style = InsightsType.big.copy(fontWeight = FontWeight.Medium), color = c.ink)
                    Text("Which device controls each law expects are in place on this phone. Readiness, not compliance or legal advice.", style = InsightsType.tiny, color = c.muted,
                        modifier = Modifier.padding(top = 3.dp))
                }
            }
            item(key = "summary") {
                Column(Modifier.padding(16.dp).fillMaxWidth().insightsCard().padding(16.dp)) {
                    Row(verticalAlignment = Alignment.Bottom) {
                        Text("$ready", style = InsightsType.hero.copy(fontSize = 44.sp, lineHeight = 44.sp), color = c.ink)
                        Text(" of ${results.size} laws: device controls met", style = InsightsType.title, color = c.muted, modifier = Modifier.padding(bottom = 4.dp))
                    }
                    SplitBar(listOf(Slice("Met", ready.toFloat(), c.ink), Slice("Some met", partial.toFloat(), c.amber), Slice("Gaps", notReady.toFloat(), c.orange)),
                        Modifier.padding(top = 12.dp), height = 10.dp)
                    Row(Modifier.padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                        CountKey(Mark.TICK, "$ready met"); CountKey(Mark.PARTIAL, "$partial some met"); CountKey(Mark.CROSS, "$notReady gaps")
                    }
                }
            }
            item(key = "map") {
                Box(Modifier.padding(horizontal = 16.dp)) { LawMap(results, onPin = { open = it.id }) }
            }
            item(key = "wins") { BiggestWins(checks, results, onFix) }
            item(key = "list-h") {
                Row(Modifier.padding(start = 16.dp, end = 16.dp, top = 24.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("Every law", style = InsightsType.title, color = c.ink, modifier = Modifier.weight(1f))
                    Chips(LawFilter.entries, filter, { filter = it }, { it.label })
                }
            }
            val shown = results.filter {
                when (filter) { LawFilter.ALL -> true; LawFilter.READY -> it.status == LawStatus.READY; LawFilter.WORK -> it.status != LawStatus.READY }
            }.sortedWith(compareBy<LawReadiness> { it.ratio }.thenBy { it.law.shortName })
            items(shown, key = { it.law.id }) { r -> LawRow(r) { open = r.law.id } }
            item(key = "credit") {
                Text("Map: Natural Earth. Flags: flag-icons (MIT).", style = InsightsType.tiny, color = c.muted, textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth().padding(top = 18.dp, bottom = 28.dp))
            }
        }

        val sel = open?.let { id -> results.firstOrNull { it.law.id == id } }
        if (sel != null) {
            val sheet = rememberModalBottomSheetState(skipPartiallyExpanded = true)
            ModalBottomSheet(onDismissRequest = { open = null }, sheetState = sheet, containerColor = c.surface, scrimColor = Color.Black.copy(alpha = 0.5f),
                dragHandle = { Box(Modifier.statusBarsPadding().padding(top = 10.dp, bottom = 6.dp).size(36.dp, 4.dp).clip(RoundedCornerShape(50)).background(c.line2)) }) {
                LawSheet(sel, onFix)
            }
        }
    }
}

@Composable
private fun CountKey(mark: Mark, text: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        StatusMark(mark, size = 16.dp)
        Text(text, style = InsightsType.label, color = ix.muted, modifier = Modifier.padding(start = 6.dp))
    }
}

/** Failing or unchecked checks, ranked by how many laws they hold back. */
@Composable
private fun BiggestWins(checks: Map<String, CheckState>, results: List<LawReadiness>, onFix: (String) -> Unit) {
    val c = ix
    val wins = remember(checks) {
        CheckCatalog.all.filter { (checks[it.id] ?: CheckState.UNKNOWN).let { s -> s == CheckState.FAIL || s == CheckState.UNKNOWN } }
            .map { info -> info to results.count { r -> r.controls.any { it.state != CheckState.PASS && info.id in it.control.checkIds } } }
            .filter { it.second > 0 }.sortedByDescending { it.second }.take(4)
    }
    if (wins.isEmpty()) return
    val max = wins.maxOf { it.second }.toFloat()
    Column(Modifier.padding(start = 16.dp, end = 16.dp, top = 14.dp).fillMaxWidth().insightsCard().padding(16.dp)) {
        Text("Biggest wins", style = InsightsType.card, color = c.ink)
        Text("Fix these to move the most laws", style = InsightsType.tiny, color = c.muted, modifier = Modifier.padding(top = 2.dp))
        Spacer(Modifier.height(10.dp))
        wins.forEach { (info, n) ->
            Row(Modifier.fillMaxWidth().padding(vertical = 7.dp), verticalAlignment = Alignment.CenterVertically) {
                IconTile(checkIcon(info.id), size = 34.dp, needsYou = checks[info.id] == CheckState.FAIL, soft = checks[info.id] != CheckState.FAIL)
                Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(info.title, style = InsightsType.label.copy(fontWeight = FontWeight.SemiBold), color = c.ink, modifier = Modifier.weight(1f),
                            maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(if (n == 1) "1 law" else "$n laws", style = InsightsType.tiny, color = c.muted)
                    }
                    Box(Modifier.padding(top = 6.dp).fillMaxWidth().height(6.dp).clip(RoundedCornerShape(50)).background(c.surface2)) {
                        Box(Modifier.fillMaxWidth(n / max).height(6.dp).clip(RoundedCornerShape(50)).background(c.orange))
                    }
                }
                FixButton { onFix(info.id) }
            }
        }
    }
}

/** The site icon that best fits a check. */
internal fun checkIcon(id: String): ImageVector = when (id) {
    "screen_lock", "encryption" -> InsightsIcons.lock
    "patch_recent" -> InsightsIcons.clock
    "no_root", "bootloader_locked" -> InsightsIcons.cpu
    "play_protect", "no_risky_apps", "unknown_sources_off" -> InsightsIcons.apps
    "usb_debug_off" -> InsightsIcons.usb
    "dev_options_off" -> InsightsIcons.gear
    "wifi_secure", "lan_no_unknown" -> InsightsIcons.wifi
    "private_dns", "dns_shield_on", "tls_not_intercepted" -> InsightsIcons.globe
    "firewall_on", "no_open_ports" -> InsightsIcons.server
    "call_screening_on" -> InsightsIcons.phone
    "notif_guard_on" -> InsightsIcons.chat
    "no_screen_share_running" -> InsightsIcons.eye
    "breach_clear" -> InsightsIcons.fingerprint
    "password_safe" -> InsightsIcons.key
    "ai_shield_on" -> InsightsIcons.shieldAi
    else -> InsightsIcons.shield
}

@Composable
private fun LawRow(r: LawReadiness, onClick: () -> Unit) {
    val c = ix
    Row(Modifier.padding(horizontal = 16.dp, vertical = 4.dp).fillMaxWidth().insightsCard().clickable(onClick = onClick).padding(12.dp),
        verticalAlignment = Alignment.CenterVertically) {
        Box {
            CircleFlag(r.law.flag, size = 38.dp)
            StatusMark(r.status.mark(), Modifier.align(Alignment.BottomEnd).offset(4.dp, 4.dp), size = 18.dp, ring = c.surface)
        }
        Column(Modifier.weight(1f).padding(start = 14.dp)) {
            Text(r.law.shortName, style = InsightsType.card, color = c.ink)
            Text(r.law.jurisdiction + " · " + r.status.label(), style = InsightsType.tiny, color = c.muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        ReadinessRing(r.ratio, 44.dp, stroke = 4.dp, showText = true)
    }
}

/** Readiness ring: thick surface-2 track, ink arc (orange under 60 %), the number centred. */
@Composable
internal fun ReadinessRing(ratio: Float, size: Dp, stroke: Dp, showText: Boolean, big: Boolean = false) {
    val c = ix
    val anim = remember(ratio) { Animatable(0f) }
    LaunchedEffect(ratio) { anim.animateTo(ratio, tween(1100, 80, BrandEase)) }
    val arc = if (ratio < 0.6f) c.orange else c.ink
    Box(Modifier.size(size), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val s = stroke.toPx()
            val r = this.size.minDimension / 2 - s / 2
            drawCircle(c.surface2, r, style = Stroke(s))
            if (anim.value > 0f) drawArc(arc, -90f, 360f * anim.value, false, Offset(this.size.width / 2 - r, this.size.height / 2 - r), Size(2 * r, 2 * r), style = Stroke(s, cap = StrokeCap.Round))
        }
        if (showText) {
            if (big) Row(verticalAlignment = Alignment.Bottom) {
                Text("${(anim.value * 100).roundToInt()}", style = InsightsType.hero.copy(fontSize = 40.sp, lineHeight = 40.sp), color = c.ink)
                Text("%", style = InsightsType.card, color = c.muted, modifier = Modifier.padding(bottom = 5.dp))
            } else Text("${(anim.value * 100).roundToInt()}%", style = InsightsType.tiny.copy(fontWeight = FontWeight.SemiBold), color = c.ink)
        }
    }
}

@Composable
private fun LawSheet(r: LawReadiness, onFix: (String) -> Unit) {
    val c = ix
    Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp).navigationBarsPadding().padding(bottom = 20.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            CircleFlag(r.law.flag, size = 44.dp)
            Column(Modifier.padding(start = 14.dp).weight(1f)) {
                Text(r.law.shortName, style = InsightsType.title, color = c.ink)
                Text(r.law.name, style = InsightsType.tiny, color = c.muted, maxLines = 2)
            }
        }
        Column(Modifier.padding(top = 18.dp).fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(c.surface2.copy(alpha = 0.6f)).padding(vertical = 18.dp),
            horizontalAlignment = Alignment.CenterHorizontally) {
            ReadinessRing(r.ratio, 132.dp, stroke = 12.dp, showText = true, big = true)
            Row(Modifier.padding(top = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                StatusMark(r.status.mark(), size = 18.dp)
                Text(r.status.label(), style = InsightsType.card, color = c.ink, modifier = Modifier.padding(start = 7.dp))
            }
            Text("${r.passed} of ${r.applicable} controls met on this device · ${r.law.jurisdiction}", style = InsightsType.tiny, color = c.muted,
                textAlign = TextAlign.Center, modifier = Modifier.padding(top = 4.dp, start = 16.dp, end = 16.dp))
        }
        Text("Controls", style = InsightsType.card, color = c.ink, modifier = Modifier.padding(top = 18.dp, bottom = 4.dp))
        r.controls.forEachIndexed { i, cr ->
            if (i > 0) Box(Modifier.fillMaxWidth().padding(start = 50.dp).height(1.dp).background(c.line))
            ControlRow(cr, onFix)
        }
        Text("Readiness of this device only. Not legal advice.", style = InsightsType.tiny, color = c.muted, modifier = Modifier.padding(top = 14.dp))
    }
}

@Composable
private fun ControlRow(cr: ControlResult, onFix: (String) -> Unit) {
    val c = ix
    val failing = cr.state == CheckState.FAIL
    Row(Modifier.fillMaxWidth().padding(vertical = 12.dp), verticalAlignment = Alignment.Top) {
        IconTile(cr.fixCheckId?.let { checkIcon(it) } ?: cr.control.checkIds.firstOrNull()?.let { checkIcon(it) } ?: InsightsIcons.shield,
            size = 36.dp, needsYou = failing, soft = !failing, ok = cr.state == CheckState.PASS)
        Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
            Text(cr.control.title, style = InsightsType.label.copy(fontWeight = FontWeight.SemiBold, fontSize = 14.sp), color = c.ink)
            Text(cr.why, style = InsightsType.tiny, color = if (cr.state == CheckState.PASS) c.muted else c.ink, modifier = Modifier.padding(top = 2.dp))
            Text(cr.control.citation, style = InsightsType.tiny, color = c.muted.copy(alpha = 0.8f), modifier = Modifier.padding(top = 3.dp))
            val fix = cr.fixCheckId
            if (cr.state != CheckState.PASS && fix != null) Box(Modifier.padding(top = 8.dp)) { FixButton(if (failing) "Fix" else "Check now") { onFix(fix) } }
        }
        StatusMark(cr.state.mark(), Modifier.padding(top = 8.dp), size = 20.dp)
    }
}

private val PIN_FLAG = 26.dp
private val PIN_LABEL_H = 18.dp

/**
 * Dot-matrix world (dots in grey, covered jurisdictions in orange) with a flag pin per law. Pins are laid out so
 * they never overlap at any zoom: they shift away from each other and a leader line joins each moved pin to its
 * anchor dot. Pinch or use the buttons to zoom; once zoomed, drag to pan. Tap a pin.
 */
@Composable
fun LawMap(results: List<LawReadiness>, onPin: (Law) -> Unit, modifier: Modifier = Modifier, height: Dp = 330.dp) {
    val c = ix
    val world = rememberWorldData()
    val tm = rememberTextMeasurer()
    var scale by remember { mutableFloatStateOf(1f) }
    var pan by remember { mutableStateOf(Offset.Zero) }
    val intro = remember { Animatable(0f) }
    LaunchedEffect(world != null) { if (world != null) intro.animateTo(1f, tween(1300, 0, BrandEase)) }
    BoxWithConstraints(modifier.fillMaxWidth().height(height).insightsCard()) {
        if (world == null) return@BoxWithConstraints
        val density = LocalDensity.current
        val boxW = with(density) { maxWidth.toPx() }
        val boxH = with(density) { maxHeight.toPx() }
        val mapW = boxW * 1.22f
        val mapH = mapW / world.aspect
        val center = Offset(boxW / 2, boxH / 2)
        val origin = remember(boxW, boxH) { center - world.project(13f, 14f, mapW, mapH) }
        fun toScreen(q: Offset) = center + pan + (q + origin - center) * scale
        fun clampPan(p: Offset): Offset {
            val mx = (mapW * scale - boxW).coerceAtLeast(0f) / 2 + boxW * 0.1f
            val my = (mapH * scale - boxH).coerceAtLeast(0f) / 2 + boxH * 0.15f
            return Offset(p.x.coerceIn(-mx, mx), p.y.coerceIn(-my, my))
        }
        val labelStyle = InsightsType.tiny.copy(fontWeight = FontWeight.SemiBold)
        val names = remember(results) { results.map { r -> if (r.law.shortName.startsWith("SOC")) "SOC 2" else r.law.shortName.substringBefore(" /") } }
        val sizes = remember(names, density) {
            with(density) {
                names.map { n ->
                    val w = tm.measure(n, labelStyle).size.width + 10.dp.toPx()
                    Size(maxOf(w, PIN_FLAG.toPx() + 6.dp.toPx()), PIN_FLAG.toPx() + 4.dp.toPx() + PIN_LABEL_H.toPx())
                }
            }
        }
        val anchors = results.map { r -> toScreen(world.project(r.law.lon.toFloat(), r.law.lat.toFloat(), mapW, mapH)) }
        val placed = remember(anchors, sizes) {
            with(density) {
                // footprint centre sits below the flag centre by half the label
                val dy = (PIN_LABEL_H.toPx() + 4.dp.toPx()) / 2
                val hints = results.map { r -> Offset(r.law.pinDx.dp.toPx(), r.law.pinDy.dp.toPx()) * 0.55f + Offset(0f, dy) }
                val obstacles = listOf(
                    Rect(boxW - 48.dp.toPx(), 6.dp.toPx(), boxW - 6.dp.toPx(), 86.dp.toPx()),
                    Rect(6.dp.toPx(), boxH - 32.dp.toPx(), 190.dp.toPx(), boxH - 4.dp.toPx()),
                )
                PinLayout.layout(anchors, sizes, hints, Rect(4.dp.toPx(), 4.dp.toPx(), boxW - 4.dp.toPx(), boxH - 4.dp.toPx()), obstacles)
                    .map { it - Offset(0f, dy) }
            }
        }
        Spacer(
            Modifier.fillMaxSize().pointerInput(Unit) {
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false)
                    do {
                        val ev = awaitPointerEvent()
                        val pressed = ev.changes.count { it.pressed }
                        if (pressed >= 2 || scale > 1.02f) {
                            val zoom = ev.calculateZoom()
                            val pc = ev.calculatePan()
                            val f = ev.calculateCentroid(useCurrent = true)
                            val ns = (scale * zoom).coerceIn(1f, 6f)
                            val k = ns / scale
                            val focus = if (f.isSpecified()) f else center
                            pan = clampPan((focus - center) * (1 - k) + pan * k + pc)
                            scale = ns
                            if (zoom != 1f || pc != Offset.Zero) ev.changes.forEach { it.consume() }
                        }
                    } while (ev.changes.any { it.pressed })
                }
            }.drawWithCache {
                val covered = ArrayList<Offset>(3000); val rest = ArrayList<Offset>(8000)
                world.countries.forEach { ct -> (if (ct.iso in COVERED) covered else rest) += world.dotOffsets(ct, mapW, mapH) }
                WorldData.extraPoints["SG"]?.let { covered += world.project(it.first, it.second, mapW, mapH) }
                val dot = mapW / world.cols * 0.58f
                val restCol = if (c.isDark) c.dim2 else c.dim2.copy(alpha = 0.85f)
                onDrawBehind {
                    val p = intro.value
                    withTransform({
                        translate(center.x + pan.x, center.y + pan.y); scale(scale, scale, Offset.Zero); translate(origin.x - center.x, origin.y - center.y)
                    }) {
                        drawPoints(rest, PointMode.Points, restCol, dot / kotlin.math.sqrt(scale), StrokeCap.Round)
                        drawPoints(covered, PointMode.Points, c.orange.copy(alpha = 0.9f * p), dot / kotlin.math.sqrt(scale), StrokeCap.Round)
                    }
                    results.forEachIndexed { i, r ->
                        if (r.law.global) return@forEachIndexed
                        val a = anchors[i]
                        val pin = placed[i]
                        val dist = (pin - a).getDistance()
                        if (dist > PIN_FLAG.toPx() / 2 + 2.dp.toPx()) {
                            val dir = (a - pin) / dist
                            drawLine(c.ink.copy(alpha = 0.5f * p), a, pin + dir * (PIN_FLAG.toPx() / 2 + 2.dp.toPx()), 1.dp.toPx())
                        }
                        drawCircle(c.surface.copy(alpha = p), 3.6.dp.toPx(), a)
                        drawCircle(c.ink.copy(alpha = p), 2.4.dp.toPx(), a)
                    }
                }
            },
        )
        results.forEachIndexed { i, r ->
            Column(
                Modifier.offset {
                    val a = placed[i]
                    val dy = (1f - ((intro.value * 1.6f) - i * 0.04f).coerceIn(0f, 1f)) * 14.dp.toPx()
                    IntOffset((a.x - sizes[i].width / 2).roundToInt(), (a.y - PIN_FLAG.toPx() / 2 - 2.dp.toPx() - dy).roundToInt())
                }.width(with(density) { sizes[i].width.toDp() }).clickable(interactionSource = null, indication = null) { onPin(r.law) },
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Box {
                    Box(Modifier.shadow(3.dp, CircleShape).size(PIN_FLAG + 4.dp).clip(CircleShape).background(c.surface), contentAlignment = Alignment.Center) {
                        CircleFlag(r.law.flag, size = PIN_FLAG)
                    }
                    StatusMark(r.status.mark(), Modifier.align(Alignment.BottomEnd).offset(5.dp, 3.dp), size = 15.dp, ring = c.surface)
                }
                Text(names[i], style = labelStyle, color = c.ink, maxLines = 1,
                    modifier = Modifier.padding(top = 2.dp).clip(RoundedCornerShape(5.dp)).background(c.surface.copy(alpha = 0.88f)).padding(horizontal = 4.dp))
            }
        }
        Column(Modifier.align(Alignment.TopEnd).padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            ZoomButton("+") { val ns = (scale * 1.6f).coerceAtMost(6f); pan = clampPan(pan * (ns / scale)); scale = ns }
            ZoomButton("−") { val ns = (scale / 1.6f).coerceAtLeast(1f); pan = if (ns <= 1f) Offset.Zero else clampPan(pan * (ns / scale)); scale = ns }
        }
        Text("Pinch to zoom · tap a pin", style = InsightsType.tiny, color = c.muted, modifier = Modifier.align(Alignment.BottomStart).padding(12.dp))
    }
}

@Composable
private fun ZoomButton(text: String, onClick: () -> Unit) {
    val c = ix
    Box(Modifier.size(32.dp).clip(CircleShape).background(c.surface).border(1.dp, c.line2, CircleShape).clickable(onClick = onClick), contentAlignment = Alignment.Center) {
        Text(text, style = InsightsType.card, color = c.ink)
    }
}

private fun Offset.isSpecified() = this != Offset.Unspecified && x.isFinite() && y.isFinite()
