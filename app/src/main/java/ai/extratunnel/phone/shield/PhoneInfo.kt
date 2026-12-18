// SPDX-License-Identifier: AGPL-3.0-only
// SPDX-FileCopyrightText: 2026 ExtraTunnel (Someet Shende, Shivansh Dwivedi)
package ai.extratunnel.phone.shield

import ai.extratunnel.phone.BuildConfig
import android.Manifest
import android.annotation.SuppressLint
import android.app.ActivityManager
import android.bluetooth.BluetoothManager
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.hardware.display.DisplayManager
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.BatteryManager
import android.os.Build
import android.os.Environment
import android.os.StatFs
import android.os.SystemClock
import android.provider.Settings
import android.telephony.SubscriptionManager
import android.telephony.TelephonyManager
import android.view.Display
import java.io.File
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.util.Locale
import kotlin.math.roundToInt
import kotlin.math.sqrt

/** What a row can offer besides Copy. */
enum class InfoAction { GRANT_PHONE, GRANT_LOCATION, DIAL_IMEI, ABOUT_PHONE }

/**
 * One fact about the phone. [value] null means Android didn't give it to us; [hidden] means Android keeps it from
 * every regular app (IMEI, serial), and [note] says so in plain words.
 */
data class InfoRow(
    val label: String,
    val value: String?,
    val note: String? = null,
    val hidden: Boolean = false,
    val actions: List<InfoAction> = emptyList(),
)

data class InfoGroup(val key: String, val title: String, val rows: List<InfoRow>)

/** Pure formatting, for the unit tests. */
object PhoneFormat {
    fun bytes(b: Long): String = when {
        b <= 0 -> "0 B"
        b >= 1L shl 40 -> "%.1f TB".format(Locale.US, b / (1L shl 40).toDouble())
        b >= 1L shl 30 -> "%.1f GB".format(Locale.US, b / (1L shl 30).toDouble())
        b >= 1L shl 20 -> "%.0f MB".format(Locale.US, b / (1L shl 20).toDouble())
        b >= 1L shl 10 -> "%.0f KB".format(Locale.US, b / (1L shl 10).toDouble())
        else -> "$b B"
    }

    fun uptime(ms: Long): String {
        val m = ms / 60_000
        val d = m / 1440; val h = (m % 1440) / 60; val mm = m % 60
        return when {
            d > 0 -> "${d}d ${h}h ${mm}m"
            h > 0 -> "${h}h ${mm}m"
            else -> "${mm}m"
        }
    }

    fun hz(f: Float): String = "${f.roundToInt()} Hz"

    fun tempC(tenths: Int): String = "%.1f °C".format(Locale.US, tenths / 10f)

    fun ghz(khz: Long): String = if (khz >= 1_000_000) "%.2f GHz".format(Locale.US, khz / 1_000_000.0) else "${khz / 1000} MHz"

    fun densityBucket(dpi: Int): String = when {
        dpi <= 140 -> "ldpi"; dpi <= 180 -> "mdpi"; dpi <= 260 -> "hdpi"; dpi <= 360 -> "xhdpi"; dpi <= 500 -> "xxhdpi"; else -> "xxxhdpi"
    }

    /** The diagonal in inches from pixels and the screen's real dots per inch. */
    fun inches(wPx: Int, hPx: Int, xdpi: Float, ydpi: Float): String {
        if (xdpi <= 0f || ydpi <= 0f) return "–"
        val w = wPx / xdpi; val h = hPx / ydpi
        return "%.1f in".format(Locale.US, sqrt(w * w + h * h))
    }

    fun patch(date: LocalDate?, today: LocalDate): String? = date?.let {
        val days = ChronoUnit.DAYS.between(it, today)
        it.format(DateTimeFormatter.ofPattern("d MMM yyyy", Locale.US)) + " · " + when {
            days <= 0 -> "this month"; days == 1L -> "1 day old"; else -> "$days days old"
        }
    }

    fun android(release: String, api: Int): String = "Android $release (API $api)"

    /** "Wi-Fi", "Mobile data · 5G" and so on, from Android's network type constants. */
    fun radio(type: Int): String = when (type) {
        TelephonyManager.NETWORK_TYPE_NR -> "5G"
        TelephonyManager.NETWORK_TYPE_LTE -> "4G LTE"
        TelephonyManager.NETWORK_TYPE_IWLAN -> "Wi-Fi calling"
        TelephonyManager.NETWORK_TYPE_HSPAP, TelephonyManager.NETWORK_TYPE_HSPA, TelephonyManager.NETWORK_TYPE_HSDPA,
        TelephonyManager.NETWORK_TYPE_HSUPA, TelephonyManager.NETWORK_TYPE_UMTS, TelephonyManager.NETWORK_TYPE_TD_SCDMA -> "3G"
        TelephonyManager.NETWORK_TYPE_EDGE, TelephonyManager.NETWORK_TYPE_GPRS, TelephonyManager.NETWORK_TYPE_GSM -> "2G"
        TelephonyManager.NETWORK_TYPE_UNKNOWN -> "Unknown"
        else -> "Other ($type)"
    }

    /** Everything as plain text, for "Export as text". Hidden rows say they're hidden. */
    fun export(groups: List<InfoGroup>, title: String, at: String): String = buildString {
        append(title).append('\n').append(at).append('\n')
        groups.forEach { g ->
            append('\n').append(g.title).append('\n')
            g.rows.forEach { r ->
                append("  ").append(r.label).append(": ")
                append(r.value ?: r.note ?: "not available").append('\n')
            }
        }
    }
}

/**
 * Everything a regular app may read about this phone, grouped for the "This phone" screen. Since Android 10 the
 * IMEI, MEID and serial number are reserved for system apps (READ_PRIVILEGED_PHONE_STATE); this screen says so and
 * points at *#06# and Settings › About phone, which show them to the person. Nothing here leaves the phone unless
 * the person exports it.
 */
object PhoneInfo {
    private const val HIDDEN = "Android hides this from apps"

    fun has(ctx: Context, perm: String) = ctx.checkSelfPermission(perm) == PackageManager.PERMISSION_GRANTED

    @SuppressLint("HardwareIds", "MissingPermission")
    fun collect(ctx: Context, st: ShieldState): List<InfoGroup> {
        val pm = ctx.packageManager
        val today = LocalDate.now()
        val out = ArrayList<InfoGroup>()

        // ---- the device ----
        val deviceName = Settings.Global.getString(ctx.contentResolver, Settings.Global.DEVICE_NAME)
        out += InfoGroup("device", "Device", listOfNotNull(
            InfoRow("Model", Build.MODEL),
            InfoRow("Manufacturer", Build.MANUFACTURER.replaceFirstChar { it.uppercase() }),
            InfoRow("Brand", Build.BRAND.replaceFirstChar { it.uppercase() }),
            InfoRow("Device name", deviceName, note = if (deviceName == null) "Not set" else null),
            InfoRow("Codename", "${Build.DEVICE} · ${Build.PRODUCT}"),
            InfoRow("Hardware", "${Build.HARDWARE} · board ${Build.BOARD}"),
            if (Build.VERSION.SDK_INT >= 31) InfoRow("Chip (SoC)", listOf(Build.SOC_MANUFACTURER, Build.SOC_MODEL).filter { it.isNotBlank() && it != Build.UNKNOWN }.joinToString(" ").ifBlank { null }) else null,
        ))

        // ---- software ----
        val gms = runCatching { pm.getPackageInfo("com.google.android.gms", 0).versionName }.getOrNull()
        val play = runCatching { pm.getPackageInfo("com.android.vending", 0).versionName }.getOrNull()
        out += InfoGroup("software", "Software", listOfNotNull(
            InfoRow("Android version", PhoneFormat.android(Build.VERSION.RELEASE, Build.VERSION.SDK_INT)),
            InfoRow("Security patch", PhoneFormat.patch(DeviceProbe.parsePatch(Build.VERSION.SECURITY_PATCH), today) ?: Build.VERSION.SECURITY_PATCH),
            InfoRow("Build number", Build.DISPLAY),
            InfoRow("Build fingerprint", Build.FINGERPRINT),
            InfoRow("Build type", "${Build.TYPE} · ${Build.TAGS}"),
            InfoRow("Bootloader", Build.BOOTLOADER.takeIf { it != Build.UNKNOWN }),
            InfoRow("Kernel", System.getProperty("os.version")),
            InfoRow("Baseband (radio)", Build.getRadioVersion()?.takeIf { it.isNotBlank() }, note = "Not reported"),
            InfoRow("Google Play services", gms, note = "Not installed"),
            InfoRow("Google Play Store", play, note = "Not installed"),
            InfoRow("ExtraTunnel", "${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})"),
        ))

        // ---- identifiers ----
        out += InfoGroup("ids", "Identifiers", listOf(
            InfoRow("IMEI", null, note = "$HIDDEN since Android 10. Dial *#06# or open About phone to see it.", hidden = true,
                actions = listOf(InfoAction.DIAL_IMEI, InfoAction.ABOUT_PHONE)),
            InfoRow("Serial number", null, note = "$HIDDEN since Android 10. About phone › Model shows it.", hidden = true, actions = listOf(InfoAction.ABOUT_PHONE)),
            InfoRow("Wi-Fi MAC address", null, note = "$HIDDEN. By default, each Wi-Fi network sees a random one.", hidden = true),
            InfoRow("Android ID (this app)", Settings.Secure.getString(ctx.contentResolver, Settings.Secure.ANDROID_ID),
                note = null),
        ))

        // ---- SIMs and numbers ----
        val tm = ctx.getSystemService(TelephonyManager::class.java)
        val phoneState = has(ctx, Manifest.permission.READ_PHONE_STATE)
        val numbers = has(ctx, Manifest.permission.READ_PHONE_NUMBERS)
        val sims = ArrayList<InfoRow>()
        sims += InfoRow("Mobile network", tm?.networkOperatorName?.ifBlank { null }, note = "No mobile network")
        sims += InfoRow("SIM operator", tm?.simOperatorName?.ifBlank { null }, note = "No SIM")
        if (phoneState) {
            val sm = ctx.getSystemService(SubscriptionManager::class.java)
            val subs = runCatching { sm?.activeSubscriptionInfoList }.getOrNull().orEmpty()
            if (subs.isEmpty()) sims += InfoRow("SIMs", null, note = "No active SIM")
            subs.forEach { s ->
                val slot = "SIM ${s.simSlotIndex + 1}"
                val num = if (!numbers) null else runCatching {
                    if (Build.VERSION.SDK_INT >= 33) sm.getPhoneNumber(s.subscriptionId) else @Suppress("DEPRECATION") s.number
                }.getOrNull()?.ifBlank { null }
                sims += InfoRow("$slot · phone number", num, note = if (!numbers) "Allow phone numbers to show it" else "The carrier didn't store it on the SIM",
                    actions = if (!numbers) listOf(InfoAction.GRANT_PHONE) else emptyList())
                val mccMnc = if (Build.VERSION.SDK_INT >= 29) listOfNotNull(s.mccString, s.mncString).joinToString("-") else ""
                sims += InfoRow("$slot · carrier", "${s.carrierName}${s.countryIso?.takeIf { it.isNotBlank() }?.let { " · ${it.uppercase()}" } ?: ""}${if (mccMnc.isNotBlank()) " · $mccMnc" else ""}")
                if (s.displayName?.toString() != s.carrierName?.toString()) sims += InfoRow("$slot · name", s.displayName?.toString())
                if (Build.VERSION.SDK_INT >= 28) sims += InfoRow("$slot · type", if (s.isEmbedded) "eSIM" else "Physical SIM")
            }
            val type = runCatching { tm?.dataNetworkType }.getOrNull()
            sims += InfoRow("Mobile data type", type?.let { PhoneFormat.radio(it) })
        } else {
            sims += InfoRow("Phone numbers and SIMs", null, note = "Allow to see each SIM's number and carrier. Read on this phone only.",
                actions = listOf(InfoAction.GRANT_PHONE))
        }
        out += InfoGroup("sim", "SIM and phone number", sims)

        // ---- network ----
        val cm = ctx.getSystemService(ConnectivityManager::class.java)
        val net = NetProbe.underlying(ctx)
        val caps = net?.let { cm.getNetworkCapabilities(it) }
        val lp = net?.let { cm.getLinkProperties(it) }
        val via = when {
            caps == null -> "Offline"
            caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> "Wi-Fi"
            caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> "Mobile data"
            caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) -> "Ethernet"
            else -> "Other"
        }
        val w = st.wifi
        val addrs = lp?.linkAddresses?.map { it.address.hostAddress?.substringBefore('%') ?: "" }?.filter { it.isNotBlank() }.orEmpty()
        val loc = has(ctx, Manifest.permission.ACCESS_FINE_LOCATION)
        val netRows = arrayListOf(
            InfoRow("Connected by", via),
            InfoRow("IP addresses", addrs.joinToString("\n").ifBlank { null }),
            InfoRow("DNS servers", lp?.dnsServers?.mapNotNull { it.hostAddress }?.joinToString("\n")?.ifBlank { null }),
            InfoRow("Private DNS", st.dns?.let { if (it.privateDnsActive) (it.privateDnsHost ?: "Automatic, encrypted") else "Off" }),
            InfoRow("VPN", when {
                st.dnsRunning -> "ExtraTunnel DNS shield (DNS only)"
                st.vpn?.anyVpn == true -> if (st.vpn.ours) "ExtraTunnel DNS shield (DNS only)" else "Another app's VPN"
                else -> "None"
            }),
        )
        if (via == "Wi-Fi") {
            netRows += InfoRow("Wi-Fi name", w?.ssid, note = if (!loc) "Android shows the name only with location allowed" else "Not reported",
                actions = if (!loc) listOf(InfoAction.GRANT_LOCATION) else emptyList())
            netRows += InfoRow("Router (BSSID)", w?.bssid?.takeIf { it != "02:00:00:00:00:00" }, note = if (!loc) "Needs location" else "Not reported")
            netRows += InfoRow("Wi-Fi security", w?.security)
            netRows += InfoRow("Link speed", w?.linkMbps?.let { "$it Mbps" })
            netRows += InfoRow("Band", w?.frequencyMhz?.let { if (it >= 5900) "6 GHz ($it MHz)" else if (it >= 4900) "5 GHz ($it MHz)" else "2.4 GHz ($it MHz)" })
            netRows += InfoRow("Signal", w?.signalDbm?.let { "$it dBm" })
            netRows += InfoRow("Gateway", w?.gateway)
        }
        out += InfoGroup("network", "Network", netRows)

        // ---- hardware ----
        val am = ctx.getSystemService(ActivityManager::class.java)
        val mi = ActivityManager.MemoryInfo().also { am.getMemoryInfo(it) }
        val fs = StatFs(Environment.getDataDirectory().path)
        val maxKhz = runCatching {
            (0 until Runtime.getRuntime().availableProcessors()).maxOf { File("/sys/devices/system/cpu/cpu$it/cpufreq/cpuinfo_max_freq").readText().trim().toLong() }
        }.getOrNull()?.takeIf { it > 0 }
        val display = ctx.getSystemService(DisplayManager::class.java)?.getDisplay(Display.DEFAULT_DISPLAY)
        val dm = ctx.resources.displayMetrics
        val mode = display?.mode
        val wPx = mode?.physicalWidth ?: dm.widthPixels
        val hPx = mode?.physicalHeight ?: dm.heightPixels
        val maxHz = display?.supportedModes?.maxOfOrNull { it.refreshRate } ?: display?.refreshRate
        val bt = btName(ctx)
        out += InfoGroup("hardware", "Hardware", listOf(
            InfoRow("Processor", "${Runtime.getRuntime().availableProcessors()} cores${maxKhz?.let { " · up to ${PhoneFormat.ghz(it)}" } ?: ""}"),
            InfoRow("CPU architectures", Build.SUPPORTED_ABIS.joinToString(", ")),
            InfoRow("Memory (RAM)", "${PhoneFormat.bytes(mi.totalMem)} · ${PhoneFormat.bytes(mi.availMem)} free"),
            InfoRow("Storage", "${PhoneFormat.bytes(fs.totalBytes)} · ${PhoneFormat.bytes(fs.availableBytes)} free"),
            InfoRow("Screen", "$wPx × $hPx px · ${PhoneFormat.inches(wPx, hPx, dm.xdpi, dm.ydpi)}"),
            InfoRow("Density", "${dm.densityDpi} dpi · ${PhoneFormat.densityBucket(dm.densityDpi)}"),
            InfoRow("Refresh rate", maxHz?.let { "up to ${PhoneFormat.hz(it)}" + (display?.refreshRate?.let { r -> if (kotlin.math.abs(r - it) > 1f) " · now ${PhoneFormat.hz(r)}" else "" } ?: "") }),
            InfoRow("Bluetooth name", bt, note = if (bt == null) "$HIDDEN without the Nearby devices permission" else null, hidden = bt == null),
        ))

        // ---- battery ----
        val b = ctx.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        val bm = ctx.getSystemService(BatteryManager::class.java)
        val level = b?.let { val l = it.getIntExtra(BatteryManager.EXTRA_LEVEL, -1); val s = it.getIntExtra(BatteryManager.EXTRA_SCALE, 100); if (l >= 0) l * 100 / s else null }
        val status = when (b?.getIntExtra(BatteryManager.EXTRA_STATUS, -1)) {
            BatteryManager.BATTERY_STATUS_CHARGING -> "Charging"; BatteryManager.BATTERY_STATUS_FULL -> "Full"
            BatteryManager.BATTERY_STATUS_DISCHARGING, BatteryManager.BATTERY_STATUS_NOT_CHARGING -> "On battery"; else -> null
        }
        val plug = when (b?.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0)) {
            BatteryManager.BATTERY_PLUGGED_AC -> "charger"; BatteryManager.BATTERY_PLUGGED_USB -> "USB"
            BatteryManager.BATTERY_PLUGGED_WIRELESS -> "wireless"; else -> null
        }
        val health = when (b?.getIntExtra(BatteryManager.EXTRA_HEALTH, 0)) {
            BatteryManager.BATTERY_HEALTH_GOOD -> "Good"; BatteryManager.BATTERY_HEALTH_OVERHEAT -> "Overheating"
            BatteryManager.BATTERY_HEALTH_DEAD -> "Worn out"; BatteryManager.BATTERY_HEALTH_COLD -> "Cold"
            BatteryManager.BATTERY_HEALTH_OVER_VOLTAGE -> "Over voltage"; else -> null
        }
        val temp = b?.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, Int.MIN_VALUE)?.takeIf { it != Int.MIN_VALUE }
        val volt = b?.getIntExtra(BatteryManager.EXTRA_VOLTAGE, -1)?.takeIf { it > 0 }
        val cycles = if (Build.VERSION.SDK_INT >= 34) b?.getIntExtra(BatteryManager.EXTRA_CYCLE_COUNT, -1)?.takeIf { it >= 0 } else null
        val chargeUah = runCatching { bm.getIntProperty(BatteryManager.BATTERY_PROPERTY_CHARGE_COUNTER) }.getOrNull()?.takeIf { it > 0 }
        out += InfoGroup("battery", "Battery", listOf(
            InfoRow("Level", level?.let { "$it%" }),
            InfoRow("State", listOfNotNull(status, plug?.let { "on $it" }).joinToString(" ").ifBlank { null }),
            InfoRow("Health", health, note = "Not reported"),
            InfoRow("Temperature", temp?.let { PhoneFormat.tempC(it) }),
            InfoRow("Voltage", volt?.let { "%.2f V".format(Locale.US, it / 1000f) }),
            InfoRow("Charge left", chargeUah?.let { "${it / 1000} mAh" }),
            InfoRow("Technology", b?.getStringExtra(BatteryManager.EXTRA_TECHNOLOGY)?.ifBlank { null }),
            InfoRow("Charge cycles", cycles?.toString(), note = if (Build.VERSION.SDK_INT < 34) "Android 14 and later report this" else "Not reported"),
        ))

        // ---- security (the same reads as the Device shield's checks) ----
        fun chk(id: String) = st.checks[id]?.detail?.ifBlank { null }
        out += InfoGroup("security", "Security", listOf(
            InfoRow("Encryption", chk(Checks.ENCRYPTION)),
            InfoRow("Screen lock", chk(Checks.SCREEN_LOCK)),
            InfoRow("Root", chk(Checks.NO_ROOT)),
            InfoRow("Bootloader", chk(Checks.BOOTLOADER_LOCKED)),
            InfoRow("Play Protect", chk(Checks.PLAY_PROTECT)),
            InfoRow("USB debugging", chk(Checks.USB_DEBUG_OFF)),
            InfoRow("Developer options", chk(Checks.DEV_OPTIONS_OFF)),
        ))

        // ---- time ----
        out += InfoGroup("time", "Time and region", listOf(
            InfoRow("Up for", PhoneFormat.uptime(SystemClock.elapsedRealtime())),
            InfoRow("Time zone", ZoneId.systemDefault().id),
            InfoRow("Language", Locale.getDefault().toLanguageTag()),
        ))
        return out
    }

    @SuppressLint("MissingPermission")
    private fun btName(ctx: Context): String? {
        // The bluetooth_name setting is closed to apps targeting Android 13+, so only the adapter is asked.
        if (Build.VERSION.SDK_INT >= 31 && !has(ctx, Manifest.permission.BLUETOOTH_CONNECT)) return null
        return runCatching { ctx.getSystemService(BluetoothManager::class.java)?.adapter?.name }.getOrNull()?.ifBlank { null }
    }

    fun headline(): Pair<String, String> =
        "${Build.MANUFACTURER.replaceFirstChar { it.uppercase() }} ${Build.MODEL}" to PhoneFormat.android(Build.VERSION.RELEASE, Build.VERSION.SDK_INT)
}
