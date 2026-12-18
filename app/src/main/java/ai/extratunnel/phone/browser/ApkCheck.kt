// SPDX-License-Identifier: AGPL-3.0-only
// SPDX-FileCopyrightText: 2026 ExtraTunnel (Someet Shende, Shivansh Dwivedi)
package ai.extratunnel.phone.browser

import ai.extratunnel.phone.shield.AppScanner
import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import java.io.File

data class ApkVerdict(val pkg: String?, val label: String?, val score: Int, val reasons: List<String>) {
    val risky: Boolean get() = score >= 60
}

/**
 * A downloaded APK, scored with the same signals the app scanner uses on installed apps: remote-control apps
 * scammers ask for, accessibility, device admin, notification access, SMS, overlay and install rights.
 * [score] is pure so it is unit-tested; [scan] reads the file with PackageManager.
 */
object ApkCheck {
    fun score(pkg: String?, permissions: Collection<String>, servicePermissions: Collection<String>, receiverPermissions: Collection<String>, fromTrustedSite: Boolean): ApkVerdict {
        val reasons = mutableListOf<String>()
        var s = 0
        if (pkg == null) return ApkVerdict(null, null, 70, listOf("Not a valid app file"))
        if (!fromTrustedSite) { s += 30; reasons += "Not from an app store" }
        AppScanner.remoteApps[pkg]?.let { s += 40; reasons += "$it: remote control, the app \"support\" scammers ask for" }
        if ("android.permission.BIND_ACCESSIBILITY_SERVICE" in servicePermissions) { s += 35; reasons += "Wants to read and tap your screen" }
        if ("android.permission.BIND_DEVICE_ADMIN" in receiverPermissions) { s += 25; reasons += "Wants device admin: hard to remove" }
        if ("android.permission.BIND_NOTIFICATION_LISTENER_SERVICE" in servicePermissions) { s += 10; reasons += "Wants to read your notifications" }
        val p = permissions.toSet()
        if (p.any { it in setOf("android.permission.READ_SMS", "android.permission.RECEIVE_SMS") }) { s += 20; reasons += "Reads your texts (and OTPs)" }
        if ("android.permission.SYSTEM_ALERT_WINDOW" in p) { s += 15; reasons += "Can draw over other apps" }
        if ("android.permission.REQUEST_INSTALL_PACKAGES" in p) { s += 15; reasons += "Can install other apps" }
        if ("android.permission.READ_CALL_LOG" in p || "android.permission.PROCESS_OUTGOING_CALLS" in p) { s += 10; reasons += "Reads your calls" }
        if ("android.permission.QUERY_ALL_PACKAGES" in p && "android.permission.BIND_ACCESSIBILITY_SERVICE" in servicePermissions) { s += 5 }
        return ApkVerdict(pkg, null, s.coerceAtMost(100), reasons)
    }

    fun scan(context: Context, file: File, sourceUrl: String): ApkVerdict {
        val pm = context.packageManager
        @Suppress("DEPRECATION")
        val flags = PackageManager.GET_PERMISSIONS or PackageManager.GET_SERVICES or PackageManager.GET_RECEIVERS
        val pi = runCatching { pm.getPackageArchiveInfo(file.absolutePath, flags) }.getOrNull()
        val ai = pi?.applicationInfo?.apply { sourceDir = file.absolutePath; publicSourceDir = file.absolutePath }
        val label = ai?.let { runCatching { pm.getApplicationLabel(it).toString() }.getOrNull() }
        val v = score(
            pi?.packageName, pi?.requestedPermissions?.toList() ?: emptyList(),
            pi?.services?.mapNotNull { it.permission } ?: emptyList(),
            pi?.receivers?.mapNotNull { it.permission } ?: emptyList(),
            UrlGuard.apkSourceTrusted(sourceUrl),
        )
        return v.copy(label = label)
    }

    /** Copies a finished download (a content:// or file:// Uri) into the cache so PackageManager can read it. */
    fun copyToCache(context: Context, uri: Uri): File? = runCatching {
        val out = File(context.cacheDir, "apk-check.apk")
        context.contentResolver.openInputStream(uri)!!.use { i -> out.outputStream().use { o -> i.copyTo(o) } }
        out
    }.getOrNull()
}
