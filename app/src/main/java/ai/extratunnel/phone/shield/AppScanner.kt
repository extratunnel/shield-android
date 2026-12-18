// SPDX-License-Identifier: AGPL-3.0-only
// SPDX-FileCopyrightText: 2026 ExtraTunnel (Someet Shende, Shivansh Dwivedi)
package ai.extratunnel.phone.shield

import android.app.AppOpsManager
import android.app.admin.DevicePolicyManager
import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.os.Build
import android.provider.Settings

data class AppFinding(
    val pkg: String,
    val label: String,
    val risk: Int,
    val reasons: List<String>,
    val installer: String,
    val sideloaded: Boolean,
    val remoteControl: Boolean,
    val running: Boolean,
    val permissions: List<String>,
    val sizeBytes: Long,
    val lastUsed: Long?,
    val system: Boolean,
)

data class AppReport(val apps: List<AppFinding>, val scanned: Int, val checks: List<CheckResult>, val usageAccess: Boolean, val at: Long) {
    val risky: List<AppFinding> get() = apps.filter { it.risk >= 60 }
    val watch: List<AppFinding> get() = apps.filter { it.risk in 30..59 }
}

/**
 * Reads every installed app from PackageManager (QUERY_ALL_PACKAGES, declared for this security app) and scores
 * how much it can do behind your back: where it came from, accessibility, overlay, device admin, notification
 * access, SMS and install rights, and whether a screen-sharing app is running right now.
 */
object AppScanner {
    val trustedInstallers = setOf(
        "com.android.vending", "com.google.android.feedback", "com.google.android.packageinstaller.vending",
        "com.amazon.venezia", "com.sec.android.app.samsungapps", "com.huawei.appmarket", "com.xiaomi.market",
        "com.xiaomi.mipicks", "com.oppo.market", "com.heytap.market", "com.vivo.appstore", "com.google.android.apps.work.clouddpc",
    )

    /** Remote-control and screen-sharing apps: real tools, and the first thing "support" scammers ask you to install. */
    val remoteApps = mapOf(
        "com.anydesk.anydeskandroid" to "AnyDesk", "com.teamviewer.quicksupport.market" to "TeamViewer QuickSupport",
        "com.teamviewer.teamviewer.market.mobile" to "TeamViewer", "com.teamviewer.host.market" to "TeamViewer Host",
        "com.carriez.flutter_hbb" to "RustDesk", "com.sand.airdroid" to "AirDroid", "com.sand.airmirror" to "AirMirror",
        "com.sand.airdroidbiz" to "AirDroid Business", "com.zoho.assist" to "Zoho Assist", "com.zoho.assist.agent" to "Zoho Assist",
        "com.splashtop.remote.pad.v2" to "Splashtop", "com.splashtop.sos" to "Splashtop SOS", "com.rsupport.mobizen.sec" to "Mobizen",
        "com.realvnc.viewer.android" to "VNC Viewer", "com.logmein.rescuemobile" to "LogMeIn Rescue", "com.remotepc.viewer" to "RemotePC",
        "com.microsoft.rdc.androidx" to "Remote Desktop", "net.supremo.android" to "Supremo", "com.screenmeet.sdk" to "ScreenMeet",
    )

    private val smsPerms = setOf("android.permission.READ_SMS", "android.permission.RECEIVE_SMS", "android.permission.SEND_SMS")
    private val sensitive = mapOf(
        "android.permission.READ_CALL_LOG" to "Reads call log", "android.permission.RECORD_AUDIO" to "Microphone",
        "android.permission.CAMERA" to "Camera", "android.permission.ACCESS_FINE_LOCATION" to "Precise location",
        "android.permission.ACCESS_BACKGROUND_LOCATION" to "Background location", "android.permission.READ_CONTACTS" to "Reads contacts",
        "android.permission.MANAGE_EXTERNAL_STORAGE" to "All files access", "android.permission.BODY_SENSORS" to "Body sensors",
    )

    fun hasUsageAccess(context: Context): Boolean {
        val ops = context.getSystemService(AppOpsManager::class.java)
        return ops.unsafeCheckOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, android.os.Process.myUid(), context.packageName) == AppOpsManager.MODE_ALLOWED
    }

    fun installerOf(pm: PackageManager, pkg: String): String? = runCatching {
        if (Build.VERSION.SDK_INT >= 30) pm.getInstallSourceInfo(pkg).installingPackageName
        else @Suppress("DEPRECATION") pm.getInstallerPackageName(pkg)
    }.getOrNull()

    fun scan(context: Context): AppReport {
        val pm = context.packageManager
        val cr = context.contentResolver
        val ops = context.getSystemService(AppOpsManager::class.java)
        val a11y = (Settings.Secure.getString(cr, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES) ?: "")
            .split(':').mapNotNull { it.substringBefore('/').ifBlank { null } }.toSet()
        val listeners = (Settings.Secure.getString(cr, "enabled_notification_listeners") ?: "")
            .split(':').mapNotNull { it.substringBefore('/').ifBlank { null } }.toSet()
        val admins = runCatching { context.getSystemService(DevicePolicyManager::class.java).activeAdmins?.map { it.packageName }?.toSet() }
            .getOrNull() ?: emptySet()
        val usage = hasUsageAccess(context)
        val (lastUsed, running) = if (usage) usageInfo(context) else (emptyMap<String, Long>() to emptySet())
        val defaultSms = runCatching { android.provider.Telephony.Sms.getDefaultSmsPackage(context) }.getOrNull()

        val pkgs: List<PackageInfo> = pm.getInstalledPackages(PackageManager.GET_PERMISSIONS)
        val findings = pkgs.mapNotNull { pi ->
            val ai = pi.applicationInfo ?: return@mapNotNull null
            val pkg = pi.packageName
            if (pkg == context.packageName) return@mapNotNull null
            val system = ai.flags and ApplicationInfo.FLAG_SYSTEM != 0
            val updatedSystem = ai.flags and ApplicationInfo.FLAG_UPDATED_SYSTEM_APP != 0
            val launchable = pm.getLaunchIntentForPackage(pkg) != null
            if (system && !updatedSystem && pkg !in a11y && pkg !in admins) return@mapNotNull null
            val installer = installerOf(pm, pkg)
            val sideloaded = !system && installer !in trustedInstallers
            val reasons = mutableListOf<String>()
            var risk = 0
            if (sideloaded) { risk += 30; reasons += "Not from an app store" }
            if (pkg in a11y) { risk += 35; reasons += "Can read and tap your screen (accessibility)" }
            if (pkg in admins) { risk += 25; reasons += "Device admin: hard to remove" }
            if (pkg in listeners) { risk += 10; reasons += "Reads your notifications" }
            val requested = pi.requestedPermissions?.toList() ?: emptyList()
            val granted = requested.filterIndexed { i, _ ->
                (pi.requestedPermissionsFlags?.getOrNull(i) ?: 0) and PackageInfo.REQUESTED_PERMISSION_GRANTED != 0
            }.toSet()
            if ("android.permission.SYSTEM_ALERT_WINDOW" in requested) {
                val allowed = runCatching { ops.unsafeCheckOpNoThrow(AppOpsManager.OPSTR_SYSTEM_ALERT_WINDOW, ai.uid, pkg) == AppOpsManager.MODE_ALLOWED }.getOrDefault(false)
                if (allowed) { risk += 15; reasons += "Can draw over other apps" }
            }
            if (granted.any { it in smsPerms } && pkg != defaultSms) { risk += 20; reasons += "Reads your SMS" }
            if ("android.permission.REQUEST_INSTALL_PACKAGES" in requested && pkg !in trustedInstallers) {
                val allowed = runCatching { ops.unsafeCheckOpNoThrow("android:request_install_packages", ai.uid, pkg) == AppOpsManager.MODE_ALLOWED }.getOrDefault(false)
                if (allowed) { risk += 15; reasons += "Can install other apps" }
            }
            val sens = sensitive.filterKeys { it in granted }.values
            risk += sens.size * 3
            val remote = pkg in remoteApps
            if (remote) { risk += 25; reasons += "Remote control / screen sharing app" }
            val isRunning = remote && (pkg in running || pkg in a11y)
            if (isRunning) { risk += 20; reasons += "Running now" }
            if (reasons.isEmpty() && !launchable && !system) { risk += 5; reasons += "No icon in the launcher" }
            // Preinstalled apps hold SMS and overlay rights by design; they count half unless they also hold
            // accessibility, device admin or remote control, which is how phone scams take over.
            if (system && pkg !in a11y && pkg !in admins && !remote) risk /= 2
            val label = runCatching { pm.getApplicationLabel(ai).toString() }.getOrDefault(pkg)
            val size = runCatching { java.io.File(ai.sourceDir).length() }.getOrDefault(0L)
            AppFinding(
                pkg, remoteApps[pkg] ?: label, risk.coerceAtMost(100), reasons + sens.take(3),
                installerLabel(installer, system), sideloaded, remote, isRunning,
                granted.filter { it.startsWith("android.permission.") }.map { it.removePrefix("android.permission.") },
                size, lastUsed[pkg], system,
            )
        }.sortedByDescending { it.risk }

        val risky = findings.filter { it.risk >= 60 }
        val sharing = findings.filter { it.running }
        val checks = listOf(
            CheckResult(Checks.NO_RISKY_APPS, if (risky.isEmpty()) CheckState.PASS else CheckState.FAIL,
                if (risky.isEmpty()) "${findings.size} apps checked, none high risk" else "${risky.size} high-risk app${if (risky.size == 1) "" else "s"}: ${risky.take(2).joinToString { it.label }}"),
            when {
                sharing.isNotEmpty() -> CheckResult(Checks.NO_SCREEN_SHARE_RUNNING, CheckState.FAIL, "${sharing.first().label} is running")
                !usage && findings.any { it.remoteControl } -> CheckResult(Checks.NO_SCREEN_SHARE_RUNNING, CheckState.UNKNOWN, "Needs usage access to see what's running")
                else -> CheckResult(Checks.NO_SCREEN_SHARE_RUNNING, CheckState.PASS,
                    if (findings.any { it.remoteControl }) "Remote apps installed, none running" else "No screen-sharing app running")
            },
        )
        return AppReport(findings, pkgs.size, checks, usage, System.currentTimeMillis())
    }

    private fun installerLabel(installer: String?, system: Boolean): String = when {
        system -> "Preinstalled"
        installer == "com.android.vending" -> "Play Store"
        installer in trustedInstallers -> "App store"
        installer == null -> "Sideloaded (adb or file)"
        installer.contains("packageinstaller") -> "Sideloaded (APK file)"
        else -> "Installed by $installer"
    }

    /** Last time each app was used, and the apps in the foreground or running a foreground service in the last 15 minutes. */
    private fun usageInfo(context: Context): Pair<Map<String, Long>, Set<String>> {
        val usm = context.getSystemService(UsageStatsManager::class.java)
        val now = System.currentTimeMillis()
        val last = runCatching {
            usm.queryAndAggregateUsageStats(now - 30L * 86_400_000, now).mapValues { it.value.lastTimeUsed }.filterValues { it > 0 }
        }.getOrDefault(emptyMap())
        val running = mutableSetOf<String>()
        runCatching {
            val events = usm.queryEvents(now - 15 * 60_000, now)
            val open = mutableMapOf<String, Int>()
            val e = UsageEvents.Event()
            while (events.hasNextEvent()) {
                events.getNextEvent(e)
                when (e.eventType) {
                    UsageEvents.Event.ACTIVITY_RESUMED, UsageEvents.Event.FOREGROUND_SERVICE_START -> open[e.packageName] = (open[e.packageName] ?: 0) + 1
                    UsageEvents.Event.ACTIVITY_PAUSED, UsageEvents.Event.ACTIVITY_STOPPED, UsageEvents.Event.FOREGROUND_SERVICE_STOP ->
                        open[e.packageName] = ((open[e.packageName] ?: 0) - 1).coerceAtLeast(0)
                }
            }
            running += open.filterValues { it > 0 }.keys
        }
        return last to running
    }

    fun appDetailsIntent(pkg: String) = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, android.net.Uri.parse("package:$pkg"))
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
}
