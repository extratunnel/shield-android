// SPDX-License-Identifier: AGPL-3.0-only
// SPDX-FileCopyrightText: 2026 ExtraTunnel (Someet Shende, Shivansh Dwivedi)
package ai.extratunnel.insights.ui

import ai.extratunnel.insights.charts.Slice
import ai.extratunnel.insights.model.InsightsData
import ai.extratunnel.insights.theme.InsightsTheme
import ai.extratunnel.insights.theme.InsightsType
import ai.extratunnel.insights.theme.ix
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** The glyph for each menu card. */
fun InsightsSection.icon(): ImageVector = when (this) {
    InsightsSection.OVERVIEW -> InsightsIcons.chart
    InsightsSection.PREDICTIVE -> InsightsIcons.spark
    InsightsSection.CALLS -> InsightsIcons.phone
    InsightsSection.APPS -> InsightsIcons.apps
    InsightsSection.NETWORK -> InsightsIcons.wifi
    InsightsSection.DEVICE -> InsightsIcons.cpu
    InsightsSection.IDENTITY -> InsightsIcons.fingerprint
    InsightsSection.AI -> InsightsIcons.shieldAi
}

/**
 * The first step of Insights: one card per section with its headline number and a tiny trend, plus Laws.
 * Tapping a card calls [onOpenSection] (show [InsightsSectionScreen]) or [onOpenLaws] (show [ComplianceScreen]).
 */
@Composable
fun InsightsHome(
    data: InsightsData,
    onOpenSection: (InsightsSection) -> Unit,
    onOpenLaws: () -> Unit,
    modifier: Modifier = Modifier,
    dark: Boolean = isSystemInDarkTheme(),
    contentPadding: PaddingValues = PaddingValues(0.dp),
) {
    InsightsTheme(dark) {
        val c = ix
        val items = remember(data) { InsightsMenu.items(data) }
        val overview = items.first { it.section == InsightsSection.OVERVIEW }
        val rest = items.filter { it.section != InsightsSection.OVERVIEW }
        LazyColumn(modifier.fillMaxSize().background(c.bg), contentPadding = contentPadding) {
            item(key = "head") {
                Column(Modifier.padding(start = 20.dp, end = 20.dp, top = 18.dp, bottom = 8.dp)) {
                    Text("Insights", style = InsightsType.big.copy(fontWeight = FontWeight.Medium), color = c.ink)
                    Text(listOfNotNull(data.device.model, data.device.osVersion, Derive.today(data).short()).joinToString(" · "),
                        style = InsightsType.label, color = c.muted)
                }
            }
            item(key = "overview") {
                MenuCard(overview, InsightsSection.OVERVIEW.icon(), big = true, modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)) {
                    onOpenSection(InsightsSection.OVERVIEW)
                }
            }
            rest.chunked(2).forEachIndexed { i, pair ->
                item(key = "row$i") {
                    Row(Modifier.padding(horizontal = 16.dp, vertical = 6.dp).height(IntrinsicSize.Max), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        pair.forEach { m ->
                            MenuCard(m, m.section?.icon() ?: InsightsIcons.law, modifier = Modifier.weight(1f).fillMaxHeight()) {
                                val s = m.section
                                if (s == null) onOpenLaws() else onOpenSection(s)
                            }
                        }
                        if (pair.size == 1) Spacer(Modifier.weight(1f))
                    }
                }
            }
            item(key = "foot") { Spacer(Modifier.height(24.dp)) }
        }
    }
}

@Composable
private fun MenuCard(m: InsightsMenuItem, icon: ImageVector, modifier: Modifier = Modifier, big: Boolean = false, onClick: () -> Unit) {
    val c = ix
    Column(
        modifier.insightsCard().clickable(role = Role.Button, onClickLabel = "Open ${m.title}") { onClick() }
            .padding(horizontal = 14.dp, vertical = 14.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconTile(icon, size = if (big) 36.dp else 32.dp, needsYou = m.needsYou)
            Text(m.title, style = InsightsType.card, color = c.ink, maxLines = 1, overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(start = 10.dp).weight(1f))
            Icon(InsightsIcons.chevron, contentDescription = null, tint = c.muted, modifier = Modifier.size(18.dp))
        }
        Spacer(Modifier.height(12.dp))
        if (big) {
            Row(verticalAlignment = Alignment.Bottom) {
                Column(Modifier.weight(1f)) {
                    Text(m.headline, style = InsightsType.hero.copy(fontSize = InsightsType.big.fontSize * 1.4f, lineHeight = InsightsType.big.lineHeight * 1.4f),
                        color = c.ink, maxLines = 1)
                    Text(m.caption, style = InsightsType.tiny, color = c.muted)
                }
                MiniSpark(m.spark, if (m.needsYou) c.orange else c.ink, Modifier.weight(1f).padding(start = 12.dp), 44.dp)
            }
        } else {
            Text(m.headline, style = InsightsType.big, color = c.ink, maxLines = 1)
            Text(m.caption, style = InsightsType.tiny, color = c.muted, maxLines = 2, overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(top = 2.dp))
            Spacer(Modifier.weight(1f))
            if (m.split.isNotEmpty()) {
                Box(Modifier.fillMaxWidth().height(28.dp).padding(top = 10.dp), contentAlignment = Alignment.Center) {
                    SplitBar(listOf(Slice("Met", m.split[0].toFloat(), c.ink), Slice("Some met", m.split.getOrElse(1) { 0 }.toFloat(), c.dim),
                        Slice("Gaps", m.split.getOrElse(2) { 0 }.toFloat(), c.orange)), height = 8.dp)
                }
            } else MiniSpark(m.spark, if (m.needsYou) c.orange else c.ink, Modifier.fillMaxWidth().padding(top = 10.dp), 28.dp)
        }
    }
}

/** A still trend line: no touch, so the whole card stays one tap target. */
@Composable
private fun MiniSpark(values: List<Float>, color: Color, modifier: Modifier, height: Dp) {
    val c = ix
    Box(modifier.height(height)) {
        if (values.size < 2) {
            Box(Modifier.align(Alignment.Center).fillMaxWidth().height(1.dp).clip(RoundedCornerShape(1.dp)).background(c.line))
            return@Box
        }
        Canvas(Modifier.fillMaxSize()) {
            val mn = values.min()
            val mx = values.max()
            val span = (mx - mn).takeIf { it > 0f } ?: 1f
            val pad = 2.dp.toPx()
            val pts = values.mapIndexed { i, v ->
                Offset(pad + (size.width - 2 * pad) * i / (values.size - 1), pad + (size.height - 2 * pad) * (1f - (v - mn) / span))
            }
            val p = Path().apply { pts.forEachIndexed { i, o -> if (i == 0) moveTo(o.x, o.y) else lineTo(o.x, o.y) } }
            drawPath(p, color, style = Stroke(1.6.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
            drawCircle(color, 2.6.dp.toPx(), pts.last())
        }
    }
}
