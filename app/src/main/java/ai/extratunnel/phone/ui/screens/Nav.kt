// SPDX-License-Identifier: AGPL-3.0-only
// SPDX-FileCopyrightText: 2026 ExtraTunnel (Someet Shende, Shivansh Dwivedi)
package ai.extratunnel.phone.ui.screens

import ai.extratunnel.phone.data.DayCount
import ai.extratunnel.phone.data.Receipt
import ai.extratunnel.phone.shield.CheckState
import ai.extratunnel.phone.shield.Checks
import ai.extratunnel.phone.shield.Shield
import ai.extratunnel.phone.shield.ShieldId
import ai.extratunnel.phone.shield.ShieldState
import android.content.Context
import android.provider.Settings
import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import java.time.LocalDate
import java.time.ZoneId

/** Where a tap goes. The shell keeps a back stack of these. */
class Nav(val go: (String) -> Unit, val back: () -> Unit)

val LocalNav = compositionLocalOf { Nav({}, {}) }

@OptIn(ExperimentalSharedTransitionApi::class)
val LocalShared = compositionLocalOf<SharedTransitionScope?> { null }
val LocalAnim = compositionLocalOf<AnimatedVisibilityScope?> { null }

/** The shield icon flies from its Home tile to the shield's hero (a shared element). */
@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
fun Modifier.sharedIcon(key: String): Modifier {
    val s = LocalShared.current ?: return this
    val a = LocalAnim.current ?: return this
    return with(s) { this@sharedIcon.sharedElement(rememberSharedContentState("icon-$key"), a) }
}

@Composable
fun receiptsFlow(limit: Int = 50, shield: ShieldId? = null): List<Receipt> {
    val flow = remember(shield, limit) { if (shield == null) Shield.db.receipts().latest(limit) else Shield.db.receipts().byShield(shield.key, limit) }
    val list by flow.collectAsState(initial = emptyList())
    return if (Shield.demo) list else list.filter { !it.demo }
}

/** Receipts per day for the last [days] days, by shield and kind. */
@Composable
fun dayCounts(days: Int = 7): List<DayCount> {
    val since = remember(days) { LocalDate.now().minusDays(days.toLong() - 1).atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli() }
    val flow = remember(since) { Shield.db.receipts().dayCounts(since) }
    val list by flow.collectAsState(initial = emptyList())
    return list
}

/** What the "fix" button of a check does: a screen of this app, or the right page of Android's Settings. */
fun fixAction(id: String, ctx: Context, nav: Nav, grants: Grants) {
    when (id) {
        Checks.SCREEN_LOCK, Checks.ENCRYPTION, Checks.PLAY_PROTECT -> openSettings(ctx, Settings.ACTION_SECURITY_SETTINGS)
        Checks.PATCH_RECENT -> openSettings(ctx, "android.settings.SYSTEM_UPDATE_SETTINGS")
        Checks.USB_DEBUG_OFF, Checks.DEV_OPTIONS_OFF -> openSettings(ctx, Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS)
        Checks.UNKNOWN_SOURCES_OFF -> openSettings(ctx, Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES)
        Checks.PRIVATE_DNS -> openSettings(ctx, Settings.ACTION_WIRELESS_SETTINGS)
        Checks.DNS_SHIELD_ON -> grants.vpn()
        Checks.CALL_SCREENING_ON -> if (!Shield.state.value.perms.callRole) grants.callRole() else nav.go("shield/calls")
        Checks.NOTIF_GUARD_ON -> if (!Shield.state.value.perms.notifAccess) grants.notifAccess() else nav.go("shield/messages")
        Checks.FIREWALL_ON -> nav.go("shield/dns")
        Checks.NO_RISKY_APPS, Checks.NO_SCREEN_SHARE_RUNNING -> nav.go("shield/apps")
        Checks.BREACH_CLEAR, Checks.PASSWORD_SAFE -> nav.go("shield/identity")
        Checks.AI_SHIELD_ON -> nav.go("tab/ai")
        Checks.WIFI_SECURE, Checks.LAN_NO_UNKNOWN, Checks.NO_OPEN_PORTS, Checks.TLS_NOT_INTERCEPTED -> nav.go("shield/wifi")
        else -> nav.go("shield/device")
    }
}

/** The number on a shield's tile, and the words under it. */
fun tileStat(id: ShieldId, s: ShieldState, today: Map<String, Int>): Pair<String, String> {
    val p = Shield.prefs
    return when (id) {
        ShieldId.CALLS -> "${p.count("calls_screened")}" to "screened today"
        ShieldId.MESSAGES -> "${p.count("msg_scanned")}" to "texts checked"
        ShieldId.NOTIFS -> "${p.count("notif_scanned")}" to "alerts checked"
        ShieldId.LINKS -> "${p.count("links_checked") + p.count("qr_scanned")}" to "links checked"
        ShieldId.APPS -> (s.apps?.risky?.size?.toString() ?: "–") to "risky of ${s.apps?.apps?.size ?: "–"}"
        ShieldId.DEVICE -> {
            val ids = ShieldId.DEVICE.checks
            "${ids.count { s.state(it) == CheckState.PASS }}/${ids.size}" to "checks pass"
        }
        ShieldId.WIFI -> (s.wifi?.security ?: if (s.wifi?.onWifi == false) "Off" else "–") to (s.wifi?.ssid?.let { "on $it" } ?: if (s.wifi?.onWifi == true) "this network" else "not on Wi-Fi")
        ShieldId.DNS -> "%,d".format(s.dnsThreatsToday) to if (s.dnsRunning) "threats blocked today" else "shield off"
        ShieldId.IDENTITY -> "${p.passwordsChecked}" to "passwords checked"
        ShieldId.AI -> "${p.count("ai_sealed")}" to "sealed today"
        ShieldId.SECURE -> "Soon" to "coming"
        ShieldId.FAMILY -> "1" to "device"
    }
}
