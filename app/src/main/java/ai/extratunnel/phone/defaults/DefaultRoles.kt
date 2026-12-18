// SPDX-License-Identifier: AGPL-3.0-only
// SPDX-FileCopyrightText: 2026 ExtraTunnel (Someet Shende, Shivansh Dwivedi)
package ai.extratunnel.phone.defaults

import ai.extratunnel.phone.browser.BrowserActivity
import ai.extratunnel.phone.dialer.DialerActivity
import ai.extratunnel.phone.sms.SmsActivity
import android.app.Activity
import android.app.role.RoleManager
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner

/** The three system roles ExtraTunnel can hold, so it protects browsing, texts and calls end to end. */
enum class DefaultApp(val role: String, val title: String, val line: String, val icon: ImageVector, val activity: Class<out Activity>) {
    BROWSER(RoleManager.ROLE_BROWSER, "Browser", "Blocks known phishing sites and trackers", Glyphs.Browser, BrowserActivity::class.java),
    SMS(RoleManager.ROLE_SMS, "Messages", "Scam texts go to Blocked", Glyphs.Sms, SmsActivity::class.java),
    DIALER(RoleManager.ROLE_DIALER, "Phone", "A verdict on each incoming call", Glyphs.Handset, DialerActivity::class.java),
}

object DefaultRoles {
    private fun rm(c: Context): RoleManager? = runCatching { c.getSystemService(RoleManager::class.java) }.getOrNull()

    fun isAvailable(context: Context, role: String): Boolean = rm(context)?.isRoleAvailable(role) == true

    fun isDefault(context: Context, role: String): Boolean = runCatching { rm(context)?.isRoleHeld(role) == true }.getOrDefault(false)

    fun isDefault(context: Context, app: DefaultApp): Boolean = isDefault(context, app.role)

    /** The system "Set as default" dialog, or null when this phone has no such role. */
    fun requestIntent(context: Context, role: String): Intent? =
        if (isAvailable(context, role)) runCatching { rm(context)!!.createRequestRoleIntent(role) }.getOrNull() else null

    /** Asks for [role]; the answer arrives in the activity's onActivityResult with [requestCode]. */
    fun request(activity: Activity, role: String, requestCode: Int = 4200) {
        val i = requestIntent(activity, role)
        if (i == null) { openSettings(activity); return }
        try { activity.startActivityForResult(i, requestCode) } catch (_: ActivityNotFoundException) { openSettings(activity) }
    }

    fun request(activity: Activity, app: DefaultApp) = request(activity, app.role, 4200 + app.ordinal)

    /** The home-screen icon (an activity-alias in the manifest) for each default app, off until the role is held. */
    private val launchers = mapOf(
        RoleManager.ROLE_BROWSER to "ai.extratunnel.phone.browser.BrowserLauncher",
        RoleManager.ROLE_SMS to "ai.extratunnel.phone.sms.SmsLauncher",
        RoleManager.ROLE_DIALER to "ai.extratunnel.phone.dialer.DialerLauncher",
    )

    /**
     * Shows ExtraTunnel Browser, Messages and Phone on the home screen only while ExtraTunnel holds that role, so
     * a new install shows one icon, not four. Cheap; called whenever permissions are refreshed.
     */
    fun syncLaunchers(context: Context) {
        val pm = context.packageManager
        for ((role, cls) in launchers) {
            val cn = android.content.ComponentName(context.packageName, cls)
            val want = if (isDefault(context, role)) android.content.pm.PackageManager.COMPONENT_ENABLED_STATE_ENABLED
                else android.content.pm.PackageManager.COMPONENT_ENABLED_STATE_DEFAULT
            runCatching {
                if (pm.getComponentEnabledSetting(cn) != want) pm.setComponentEnabledSetting(cn, want, android.content.pm.PackageManager.DONT_KILL_APP)
            }
        }
    }

    /** Android's own default-apps page: the fallback once someone has said "no" twice and the dialog stops showing. */
    fun openSettings(context: Context) {
        val i = Intent(Settings.ACTION_MANAGE_DEFAULT_APPS_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        runCatching { context.startActivity(i) }.onFailure { runCatching { context.startActivity(Intent(Settings.ACTION_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) } }
    }

    fun open(context: Context, app: DefaultApp) {
        context.startActivity(Intent(context, app.activity).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }
}

/**
 * Three rows: browser, messages, phone. Each shows its icon tile (with the green dot once ExtraTunnel is the
 * default), one line on what it protects, and a "Set as default" pill.
 */
@Composable
fun DefaultAppsCard(modifier: Modifier = Modifier) = WithDPalette {
    val context = LocalContext.current
    var tick by remember { mutableIntStateOf(0) }
    val owner = LocalLifecycleOwner.current
    DisposableEffect(owner) {
        val o = LifecycleEventObserver { _, e -> if (e == Lifecycle.Event.ON_RESUME) tick++ }
        owner.lifecycle.addObserver(o)
        onDispose { owner.lifecycle.removeObserver(o) }
    }
    var lastAsked by remember { mutableIntStateOf(-1) }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        tick++
        val app = DefaultApp.entries.getOrNull(lastAsked)
        // The dialog answers "cancelled" at once when someone has refused it before: send them to Settings instead.
        if (app != null && !DefaultRoles.isDefault(context, app) && it.resultCode != Activity.RESULT_OK) DefaultRoles.openSettings(context)
    }
    val c = D.c
    DCard(modifier, padding = PaddingValues(vertical = 8.dp)) {
        @Suppress("UNUSED_EXPRESSION") tick
        Column(Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
            Text("Protected default apps", style = MaterialTheme.typography.titleMedium, color = c.ink)
            Text("Browse, text and call through ExtraTunnel.", style = MaterialTheme.typography.bodySmall, color = c.muted)
        }
        for (app in DefaultApp.entries) {
            val available = DefaultRoles.isAvailable(context, app.role)
            val held = available && DefaultRoles.isDefault(context, app)
            Row(
                Modifier.fillMaxWidth().heightIn(min = 64.dp)
                    .clickable { if (held) DefaultRoles.open(context, app) else if (available) { lastAsked = app.ordinal; DefaultRoles.requestIntent(context, app.role)?.let(launcher::launch) } }
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconTile(app.icon, ok = held)
                Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f)) {
                    Text(app.title, style = MaterialTheme.typography.titleSmall, color = c.ink)
                    Text(if (available) app.line else "Not on this phone", style = MaterialTheme.typography.bodySmall, color = c.muted)
                }
                when {
                    held -> Row(verticalAlignment = Alignment.CenterVertically) {
                        GreenDot(size = 7.dp)
                        Spacer(Modifier.width(6.dp))
                        Text("Default", style = MaterialTheme.typography.labelMedium, color = c.ink)
                        Icon(Glyphs.Chevron, null, tint = c.muted, modifier = Modifier.padding(start = 4.dp).size(18.dp))
                    }
                    available -> PillButton("Set as default", compact = true, onClick = {
                        lastAsked = app.ordinal
                        DefaultRoles.requestIntent(context, app.role)?.let(launcher::launch) ?: DefaultRoles.openSettings(context)
                    })
                }
            }
        }
    }
}
