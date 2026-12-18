// SPDX-License-Identifier: AGPL-3.0-only
// SPDX-FileCopyrightText: 2026 ExtraTunnel (Someet Shende, Shivansh Dwivedi)
package ai.extratunnel.phone

import ai.extratunnel.phone.core.Engine
import ai.extratunnel.phone.ui.Actions
import ai.extratunnel.phone.ui.App
import ai.extratunnel.phone.ui.ExtraTunnelTheme
import ai.extratunnel.phone.ui.isDark
import ai.extratunnel.phone.ui.screens.ShieldApp
import ai.extratunnel.phone.shield.Shield
import ai.extratunnel.phone.work.IntelWorker
import ai.extratunnel.phone.vpn.TunnelService
import android.Manifest
import android.app.Application
import android.content.Intent
import android.content.pm.PackageManager
import android.net.VpnService
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.core.content.ContextCompat
import androidx.core.view.WindowCompat

class ExtraTunnelApp : Application() {
    override fun onCreate() {
        super.onCreate()
        Engine.init(this)
        Shield.init(this)
        IntelWorker.schedule(this)
    }
}

class MainActivity : ComponentActivity(), Actions {
    private val link = mutableStateOf<String?>(null)
    private val openShield = mutableStateOf<String?>(null)
    private val askNotifications = mutableStateOf(false)

    private val vpnConsent = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        if (result.resultCode == RESULT_OK) Engine.turnOn()
        else Engine.reportProblem(
            "Android needs your OK to start ExtraTunnel's VPN. It carries no traffic itself: it only points your browsers' AI calls at your computer.",
        )
    }

    private val notificationPermission = registerForActivityResult(ActivityResultContracts.RequestPermission()) { _ ->
        startVpn()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Engine.init(this)
        Shield.init(this)
        enableEdgeToEdge(SystemBarStyle.auto(android.graphics.Color.TRANSPARENT, android.graphics.Color.TRANSPARENT))
        takeLink(intent)
        setContent {
            val s by Engine.state.collectAsState()
            val dark = isDark(s.theme)
            SideEffect {
                val c = WindowCompat.getInsetsController(window, window.decorView)
                c.isAppearanceLightStatusBars = !dark
                c.isAppearanceLightNavigationBars = !dark
            }
            ExtraTunnelTheme(s.theme) {
                ShieldApp(actions = this, openShield = openShield.value, consumeOpen = { openShield.value = null }) {
                    // The AI shield: the original pairing app, as one shield's page.
                    App(
                        s = s,
                        incomingLink = link.value,
                        consumeLink = { link.value = null },
                        askNotifications = askNotifications.value,
                        onNotificationsAnswer = { yes ->
                            askNotifications.value = false
                            Engine.store.asked = Engine.store.asked + "notifications"
                            if (yes) notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS) else startVpn()
                        },
                        actions = this,
                    )
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        takeLink(intent)
    }

    private fun takeLink(intent: Intent?) {
        intent?.getStringExtra("shield")?.let { openShield.value = it }
        val data = intent?.data ?: return
        if (data.scheme.equals("extratunnel", ignoreCase = true)) { link.value = data.toString(); openShield.value = "ai" }
    }

    override fun onStart() {
        super.onStart()
        Engine.setVisible(true)
        // The switch was left on but the tunnel is not running (the phone restarted, or the app was updated):
        // bring it back, as long as Android's VPN consent still stands.
        if (Engine.store.wantOn && Engine.store.pairing != null && !TunnelService.isRunning() && VpnService.prepare(this) == null) {
            Engine.turnOn()
        }
    }

    override fun onResume() {
        super.onResume()
        Shield.refreshPerms()
        val st = Shield.state.value
        if (Shield.prefs.signedIn && System.currentTimeMillis() - st.lastScan > 10 * 60_000) Shield.scanAll("open")
        if (Shield.prefs.dnsOn && !TunnelService.isRunning() && VpnService.prepare(this) == null) TunnelService.start(this)
    }

    override fun onStop() {
        Engine.setVisible(false)
        super.onStop()
    }

    override fun turnOn() {
        val needsAsk = Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED &&
            "notifications" !in Engine.store.asked
        if (needsAsk) askNotifications.value = true else startVpn()
    }

    private fun startVpn() {
        val consent = VpnService.prepare(this)
        if (consent == null) Engine.turnOn() else vpnConsent.launch(consent)
    }

    override fun turnOff() = Engine.turnOff()
}
