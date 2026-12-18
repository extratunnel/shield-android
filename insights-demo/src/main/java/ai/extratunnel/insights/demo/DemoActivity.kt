// SPDX-License-Identifier: AGPL-3.0-only
// SPDX-FileCopyrightText: 2026 ExtraTunnel (Someet Shende, Shivansh Dwivedi)
package ai.extratunnel.insights.demo

import ai.extratunnel.insights.model.Destination
import ai.extratunnel.insights.model.SampleData
import ai.extratunnel.insights.theme.InsightsTheme
import ai.extratunnel.insights.theme.InsightsType
import ai.extratunnel.insights.theme.ix
import ai.extratunnel.insights.ui.ComplianceScreen
import ai.extratunnel.insights.ui.InsightsHome
import ai.extratunnel.insights.ui.InsightsScreen
import ai.extratunnel.insights.ui.InsightsSectionScreen
import ai.extratunnel.insights.ui.InsightsSection
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

/**
 * Shows the Insights screens on generated data.
 * Extras (for scripted screenshots): screen=menu|insights|compliance (menu is the two-step home, insights the single page),
 * dark=true|false (default light), section=OVERVIEW|PREDICTIVE|.. (with menu: opens that section), law=gdpr.., seed=7
 */
class DemoActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val startDark = intent.getStringExtra("dark")?.toBooleanStrictOrNull() ?: false
        val startScreen = intent.getStringExtra("screen") ?: "menu"
        val asked = intent.getStringExtra("section")?.let { s -> InsightsSection.entries.firstOrNull { it.name.equals(s, true) } }
        val section = asked ?: InsightsSection.OVERVIEW
        val law = intent.getStringExtra("law")
        val seed = intent.getStringExtra("seed")?.toLongOrNull() ?: 7L
        val bar = if (startDark) SystemBarStyle.dark(0xFF0A0A0A.toInt()) else SystemBarStyle.light(0xFFF7F5F0.toInt(), 0xFF0F0F10.toInt())
        enableEdgeToEdge(statusBarStyle = bar, navigationBarStyle = bar)
        val data = SampleData.generate(seed)
        setContent {
            var dark by rememberSaveable { mutableStateOf(startDark) }
            var screen by rememberSaveable { mutableStateOf(startScreen) }
            // Two-step Insights: null shows the menu, a section name shows that section, "laws" shows the laws.
            var open by rememberSaveable { mutableStateOf(if (startScreen == "menu") asked?.name else null) }
            BackHandler(enabled = screen == "menu" && open != null) { open = null }
            val top = WindowInsets.statusBars.asPaddingValues()
            InsightsTheme(dark) {
                val c = ix
                Column(Modifier.fillMaxSize().background(c.bg)) {
                    Box(Modifier.weight(1f)) {
                        if (screen == "menu") {
                            val o = open
                            when {
                                o == null -> InsightsHome(data, onOpenSection = { open = it.name }, onOpenLaws = { open = "laws" }, dark = dark, contentPadding = top)
                                o == "laws" -> ComplianceScreen(data.checks, onFix = { toast("Fix: $it") }, dark = dark, contentPadding = top, initialLawId = law)
                                else -> InsightsSectionScreen(data, InsightsSection.valueOf(o), onOpen = { toast(describe(it)) }, onBack = { open = null },
                                    dark = dark, contentPadding = top)
                            }
                        } else if (screen == "compliance") {
                            ComplianceScreen(data.checks, onFix = { toast("Fix: $it") }, dark = dark, contentPadding = top, initialLawId = law)
                        } else {
                            InsightsScreen(data, onOpen = { toast(describe(it)) }, dark = dark, contentPadding = top, initialSection = section)
                        }
                    }
                    Row(Modifier.fillMaxWidth().background(c.surface).border(1.dp, c.line).navigationBarsPadding().padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically) {
                        listOf("menu" to "Insights", "insights" to "One page", "compliance" to "Laws").forEach { (k, label) ->
                            Text(label, style = InsightsType.card.copy(fontWeight = FontWeight.SemiBold), color = if (screen == k) c.ink else c.muted,
                                modifier = Modifier.weight(1f).clickable { screen = k; if (k == "menu") open = null }.padding(10.dp))
                        }
                        Text(if (dark) "Light" else "Dark", style = InsightsType.label, color = c.orange, modifier = Modifier.clickable { dark = !dark }.padding(10.dp))
                    }
                }
            }
        }
    }

    private fun describe(d: Destination) = when (d) {
        is Destination.Check -> "Open check ${d.checkId}"
        is Destination.App -> "Open app ${d.packageName}"
        is Destination.Domain -> "Open ${d.domain}"
        is Destination.LanHost -> "Open device ${d.ip}"
        is Destination.BreachDetail -> "Open breach ${d.name}"
        Destination.Compliance -> "Open privacy laws"
        Destination.Receipts -> "Open receipts"
    }

    private fun toast(s: String) = Toast.makeText(this, s, Toast.LENGTH_SHORT).show()
}
