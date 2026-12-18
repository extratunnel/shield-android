// SPDX-License-Identifier: AGPL-3.0-only
// SPDX-FileCopyrightText: 2026 ExtraTunnel (Someet Shende, Shivansh Dwivedi)
package ai.extratunnel.phone.shield

import android.app.ActivityManager
import android.app.KeyguardManager
import android.app.admin.DevicePolicyManager
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.os.BatteryManager
import android.os.Build
import android.os.Environment
import android.os.StatFs
import android.provider.Settings
import java.io.File
import java.time.LocalDate
import java.time.temporal.ChronoUnit

data class DeviceReport(
    val checks: List<CheckResult>,
    val model: String,
    val android: String,
    val patch: LocalDate?,
    val patchDays: Long?,
    val storageTotal: Long,
    val storageFree: Long,
    val ramTotal: Long,
    val ramAvail: Long,
    val lowRam: Boolean,
    val batteryPct: Int,
    val charging: Boolean,
    val batteryTempC: Float?,
    val batteryHealth: String,
    val batteryCycles: Int?,
    val installers: List<String>,
    val emulator: Boolean,
)

/** The device-health checks. Every one reads a real setting or property; anything Android hides is "unknown". */
object DeviceProbe {
    fun sysprop(name: String): String? = runCatching {
        val c = Class.forName("android.os.SystemProperties")
        (c.getMethod("get", String::class.java).invoke(null, name) as String).ifBlank { null }
    }.getOrNull()

    fun isEmulator(): Boolean = Build.FINGERPRINT.contains("generic") || Build.HARDWARE.contains("ranchu") ||
        Build.HARDWARE.contains("goldfish") || Build.PRODUCT.contains("sdk")

    fun parsePatch(s: String?): LocalDate? = runCatching { LocalDate.parse(s) }.getOrNull()

    fun run(context: Context): DeviceReport {
        val cr = context.contentResolver
        val out = mutableListOf<CheckResult>()
        val km = context.getSystemService(KeyguardManager::class.java)
        out += CheckResult(Checks.SCREEN_LOCK, if (km.isDeviceSecure) CheckState.PASS else CheckState.FAIL,
            if (km.isDeviceSecure) "PIN, pattern or password set" else "No screen lock")

        val dpm = context.getSystemService(DevicePolicyManager::class.java)
        val enc = dpm.storageEncryptionStatus
        val encOk = enc == DevicePolicyManager.ENCRYPTION_STATUS_ACTIVE || enc == DevicePolicyManager.ENCRYPTION_STATUS_ACTIVE_PER_USER
        out += CheckResult(Checks.ENCRYPTION, if (encOk) CheckState.PASS else if (enc == DevicePolicyManager.ENCRYPTION_STATUS_UNSUPPORTED) CheckState.FAIL else CheckState.FAIL,
            if (encOk) (if (enc == DevicePolicyManager.ENCRYPTION_STATUS_ACTIVE_PER_USER) "File-based encryption" else "Encrypted") else "Not encrypted")

        val patch = parsePatch(Build.VERSION.SECURITY_PATCH)
        val days = patch?.let { ChronoUnit.DAYS.between(it, LocalDate.now()) }
        out += CheckResult(Checks.PATCH_RECENT, when { days == null -> CheckState.UNKNOWN; days <= 90 -> CheckState.PASS; else -> CheckState.FAIL },
            if (patch == null) "Patch level not reported" else "Patch ${patch} · $days days old")

        val rootHits = rootSigns(context)
        out += CheckResult(Checks.NO_ROOT, if (rootHits.isEmpty()) CheckState.PASS else CheckState.FAIL,
            if (rootHits.isEmpty()) "No su binary, root app or test keys" else rootHits.joinToString(", "))

        val vbs = sysprop("ro.boot.verifiedbootstate")
        val flash = sysprop("ro.boot.flash.locked")
        val vbmeta = sysprop("ro.boot.vbmeta.device_state")
        val boot = when {
            vbs == "green" || flash == "1" || vbmeta == "locked" -> CheckState.PASS
            vbs == "orange" || flash == "0" || vbmeta == "unlocked" -> CheckState.FAIL
            vbs == "yellow" -> CheckState.FAIL
            else -> CheckState.UNKNOWN
        }
        out += CheckResult(Checks.BOOTLOADER_LOCKED, boot, "Verified boot: ${vbs ?: "not reported"}")

        val playInstalled = runCatching { context.packageManager.getPackageInfo("com.android.vending", 0); true }.getOrDefault(false)
        val consent = Settings.Global.getInt(cr, "package_verifier_user_consent", 0)
        val verifier = Settings.Global.getInt(cr, "package_verifier_enable", 1)
        out += when {
            !playInstalled -> CheckResult(Checks.PLAY_PROTECT, CheckState.NOT_APPLICABLE, "No Google Play on this phone")
            verifier == 0 || consent < 0 -> CheckResult(Checks.PLAY_PROTECT, CheckState.FAIL, "Play Protect scanning is off")
            consent > 0 -> CheckResult(Checks.PLAY_PROTECT, CheckState.PASS, "Play Protect scanning is on")
            else -> CheckResult(Checks.PLAY_PROTECT, CheckState.UNKNOWN, "Android doesn't share Play Protect's state")
        }

        val adb = Settings.Global.getInt(cr, Settings.Global.ADB_ENABLED, 0) == 1
        out += CheckResult(Checks.USB_DEBUG_OFF, if (adb) CheckState.FAIL else CheckState.PASS, if (adb) "USB debugging is on" else "USB debugging is off")
        val dev = Settings.Global.getInt(cr, Settings.Global.DEVELOPMENT_SETTINGS_ENABLED, 0) == 1
        out += CheckResult(Checks.DEV_OPTIONS_OFF, if (dev) CheckState.FAIL else CheckState.PASS, if (dev) "Developer options are on" else "Developer options are off")

        val installers = appsThatCanInstall(context)
        out += CheckResult(Checks.UNKNOWN_SOURCES_OFF, if (installers.isEmpty()) CheckState.PASS else CheckState.FAIL,
            if (installers.isEmpty()) "No app may install other apps" else "${installers.size} app${if (installers.size == 1) "" else "s"} may install apps")

        val st = StatFs(Environment.getDataDirectory().path)
        val am = context.getSystemService(ActivityManager::class.java)
        val mi = ActivityManager.MemoryInfo().also { am.getMemoryInfo(it) }
        val battery = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        val level = battery?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
        val scale = battery?.getIntExtra(BatteryManager.EXTRA_SCALE, 100) ?: 100
        val status = battery?.getIntExtra(BatteryManager.EXTRA_STATUS, -1) ?: -1
        val temp = battery?.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, Int.MIN_VALUE)?.takeIf { it != Int.MIN_VALUE }?.div(10f)
        val health = when (battery?.getIntExtra(BatteryManager.EXTRA_HEALTH, 0)) {
            BatteryManager.BATTERY_HEALTH_GOOD -> "Good"; BatteryManager.BATTERY_HEALTH_OVERHEAT -> "Overheating"
            BatteryManager.BATTERY_HEALTH_DEAD -> "Worn out"; BatteryManager.BATTERY_HEALTH_COLD -> "Cold"
            BatteryManager.BATTERY_HEALTH_OVER_VOLTAGE -> "Over voltage"; else -> "Not reported"
        }
        val cycles = if (Build.VERSION.SDK_INT >= 34) battery?.getIntExtra(BatteryManager.EXTRA_CYCLE_COUNT, -1)?.takeIf { it >= 0 } else null
        return DeviceReport(
            checks = out, model = "${Build.MANUFACTURER.replaceFirstChar { it.uppercase() }} ${Build.MODEL}",
            android = "Android ${Build.VERSION.RELEASE}", patch = patch, patchDays = days,
            storageTotal = st.totalBytes, storageFree = st.availableBytes, ramTotal = mi.totalMem, ramAvail = mi.availMem,
            lowRam = mi.lowMemory, batteryPct = if (level >= 0) level * 100 / scale else -1,
            charging = status == BatteryManager.BATTERY_STATUS_CHARGING || status == BatteryManager.BATTERY_STATUS_FULL,
            batteryTempC = temp, batteryHealth = health, batteryCycles = cycles, installers = installers, emulator = isEmulator(),
        )
    }

    private fun rootSigns(context: Context): List<String> {
        val hits = mutableListOf<String>()
        val paths = listOf("/system/bin/su", "/system/xbin/su", "/sbin/su", "/su/bin/su", "/data/local/xbin/su", "/data/local/bin/su",
            "/system/sd/xbin/su", "/system/bin/failsafe/su", "/data/local/su", "/system/app/Superuser.apk", "/data/adb/magisk")
        if (paths.any { runCatching { File(it).exists() }.getOrDefault(false) }) hits += "su binary found"
        if (Build.TAGS?.contains("test-keys") == true) hits += "Test-keys build"
        val rootApps = listOf("com.topjohnwu.magisk", "eu.chainfire.supersu", "com.koushikdutta.superuser", "com.noshufou.android.su",
            "me.weishu.kernelsu", "com.kingroot.kinguser")
        val pm = context.packageManager
        if (rootApps.any { runCatching { pm.getPackageInfo(it, 0); true }.getOrDefault(false) }) hits += "Root app installed"
        if (sysprop("ro.debuggable") == "1" && sysprop("ro.secure") == "0") hits += "Insecure system build"
        return hits
    }

    /** Apps other than the stores that hold "install unknown apps". */
    fun appsThatCanInstall(context: Context): List<String> {
        val pm = context.packageManager
        val ops = context.getSystemService(android.app.AppOpsManager::class.java)
        val stores = AppScanner.trustedInstallers + context.packageName
        return runCatching {
            pm.getInstalledPackages(PackageManager.GET_PERMISSIONS).filter { pi ->
                val ai = pi.applicationInfo ?: return@filter false
                if (ai.flags and ApplicationInfo.FLAG_SYSTEM != 0) return@filter false
                if (pi.packageName in stores) return@filter false
                if (pi.requestedPermissions?.contains("android.permission.REQUEST_INSTALL_PACKAGES") != true) return@filter false
                runCatching {
                    ops.unsafeCheckOpNoThrow("android:request_install_packages", ai.uid, pi.packageName) ==
                        android.app.AppOpsManager.MODE_ALLOWED
                }.getOrDefault(false)
            }.map { pi -> pm.getApplicationLabel(pi.applicationInfo!!).toString() }
        }.getOrDefault(emptyList())
    }
}
