// SPDX-License-Identifier: AGPL-3.0-only
// SPDX-FileCopyrightText: 2026 ExtraTunnel (Someet Shende, Shivansh Dwivedi)
package ai.extratunnel.phone.vpn

import ai.extratunnel.phone.MainActivity
import ai.extratunnel.phone.R
import ai.extratunnel.phone.core.Engine
import ai.extratunnel.phone.core.Look
import ai.extratunnel.phone.shield.Shield
import android.app.PendingIntent
import android.content.Intent
import android.graphics.drawable.Icon
import android.net.VpnService
import android.os.Build
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/** The Quick Settings tile: one tap turns ExtraTunnel on or off, and it shows the state like the big switch. */
class TunnelTile : TileService() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private var job: Job? = null

    override fun onCreate() {
        super.onCreate()
        Engine.init(this)
        Shield.init(this)
    }

    override fun onStartListening() {
        super.onStartListening()
        job?.cancel()
        job = scope.launch { Shield.state.collect { render() } }
    }

    override fun onStopListening() {
        job?.cancel()
        job = null
        super.onStopListening()
    }

    override fun onClick() {
        super.onClick()
        Shield.init(this)
        val on = Shield.prefs.dnsOn
        when {
            on -> Shield.setDns(false)
            VpnService.prepare(this) != null -> openApp() // Android's VPN consent has to be shown by the app
            else -> try {
                Shield.setDns(true)
            } catch (e: Exception) {
                // Android may refuse to start a service from the tile; the app can always do it.
                Shield.set { dnsOn = false }
                openApp()
            }
        }
        render()
    }

    /** The tile is the DNS shield's switch, and shows the AI shield's state as the subtitle when paired. */
    private fun render() {
        val tile = qsTile ?: return
        val s = Engine.state.value
        val dns = Shield.prefs.dnsOn
        tile.icon = Icon.createWithResource(this, R.drawable.ic_stat_tunnel)
        tile.label = "DNS shield"
        tile.state = if (dns) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE
        tile.subtitle = when {
            dns -> "${Shield.state.value.dnsBlockedToday} blocked today"
            s.pairing != null && s.wantOn -> "AI shield · " + s.headline
            else -> "Off"
        }
        tile.contentDescription = "ExtraTunnel DNS shield, ${tile.subtitle}"
        tile.updateTile()
    }

    private fun openApp() {
        val intent = Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        if (Build.VERSION.SDK_INT >= 34) {
            startActivityAndCollapse(PendingIntent.getActivity(this, 0, intent, PendingIntent.FLAG_IMMUTABLE))
        } else {
            @Suppress("DEPRECATION", "StartActivityAndCollapseDeprecated")
            startActivityAndCollapse(intent)
        }
    }

    override fun onDestroy() {
        job?.cancel()
        super.onDestroy()
    }
}
