// SPDX-License-Identifier: AGPL-3.0-only
// SPDX-FileCopyrightText: 2026 ExtraTunnel (Someet Shende, Shivansh Dwivedi)
package ai.extratunnel.phone.core

import android.content.Context
import android.content.SharedPreferences
import android.os.Build
import android.provider.Settings

/** What pairing left on this phone. The token is the only secret; it lives in the app's private storage. */
data class Pairing(
    val base: String,
    val deviceId: String,
    val token: String,
    val gatewayName: String,
    val gatewayKind: String,
    val caPem: String,
    val caSha256: String,
    val pacUrl: String,
    val proxyHost: String,
    val proxyPort: Int,
)

enum class ThemeChoice { SYSTEM, DARK, LIGHT }

/** How the tunnel hands the proxy to the system: a PAC file (only AI hosts) or every web request (direct). */
enum class ProxyMode { PAC, DIRECT }

class Store(context: Context) {
    private val prefs: SharedPreferences = context.getSharedPreferences("extratunnel", Context.MODE_PRIVATE)
    private val resolver = context.contentResolver

    var pairing: Pairing?
        get() {
            val token = prefs.getString("token", null) ?: return null
            return Pairing(
                base = prefs.getString("base", "") ?: "",
                deviceId = prefs.getString("device_id", "") ?: "",
                token = token,
                gatewayName = prefs.getString("gateway_name", "") ?: "",
                gatewayKind = prefs.getString("gateway_kind", "computer") ?: "computer",
                caPem = prefs.getString("ca_pem", "") ?: "",
                caSha256 = prefs.getString("ca_sha256", "") ?: "",
                pacUrl = prefs.getString("pac_url", "") ?: "",
                proxyHost = prefs.getString("proxy_host", "") ?: "",
                proxyPort = prefs.getInt("proxy_port", 0),
            )
        }
        set(p) {
            val e = prefs.edit()
            if (p == null) {
                for (k in listOf("base", "device_id", "token", "gateway_name", "gateway_kind", "ca_pem", "ca_sha256",
                    "pac_url", "proxy_host", "proxy_port", "want_on", "cert_skipped", "cert_saved")) e.remove(k)
            } else {
                e.putString("base", p.base).putString("device_id", p.deviceId).putString("token", p.token)
                    .putString("gateway_name", p.gatewayName).putString("gateway_kind", p.gatewayKind)
                    .putString("ca_pem", p.caPem).putString("ca_sha256", p.caSha256).putString("pac_url", p.pacUrl)
                    .putString("proxy_host", p.proxyHost).putInt("proxy_port", p.proxyPort)
            }
            e.apply()
        }

    /** The user's switch: on means "keep the tunnel up", and it survives a restart of the app. */
    var wantOn: Boolean
        get() = prefs.getBoolean("want_on", false)
        set(v) = prefs.edit().putBoolean("want_on", v).apply()

    var certSkipped: Boolean
        get() = prefs.getBoolean("cert_skipped", false)
        set(v) = prefs.edit().putBoolean("cert_skipped", v).apply()

    var certSaved: Boolean
        get() = prefs.getBoolean("cert_saved", false)
        set(v) = prefs.edit().putBoolean("cert_saved", v).apply()

    /** Seen once a sealed request completed its handshake; remembered so a later poll that misses it does not flicker. */
    var certSeenTrusted: Boolean
        get() = prefs.getBoolean("cert_seen_trusted", false)
        set(v) = prefs.edit().putBoolean("cert_seen_trusted", v).apply()

    var phoneName: String
        get() = prefs.getString("phone_name", null) ?: defaultPhoneName()
        set(v) = prefs.edit().putString("phone_name", v.trim().ifEmpty { defaultPhoneName() }).apply()

    /** Package names of the browsers that go through the tunnel. Null until the user changes the default. */
    var browsers: Set<String>?
        get() = prefs.getStringSet("browsers", null)?.toSet()
        set(v) = prefs.edit().apply { if (v == null) remove("browsers") else putStringSet("browsers", v) }.apply()

    var theme: ThemeChoice
        get() = runCatching { ThemeChoice.valueOf(prefs.getString("theme", "LIGHT")!!) }.getOrDefault(ThemeChoice.LIGHT)
        set(v) = prefs.edit().putString("theme", v.name).apply()

    var proxyMode: ProxyMode
        get() = runCatching { ProxyMode.valueOf(prefs.getString("proxy_mode", DEFAULT_PROXY_MODE.name)!!) }.getOrDefault(DEFAULT_PROXY_MODE)
        set(v) = prefs.edit().putString("proxy_mode", v.name).apply()

    var asked: Set<String>
        get() = prefs.getStringSet("asked", emptySet())!!.toSet()
        set(v) = prefs.edit().putStringSet("asked", v).apply()

    /** "<computer name> removed this phone.", shown once on the first screen. */
    var removedBy: String?
        get() = prefs.getString("removed_by", null)
        set(v) = prefs.edit().apply { if (v == null) remove("removed_by") else putString("removed_by", v) }.apply()

    fun defaultPhoneName(): String {
        val named = runCatching { Settings.Global.getString(resolver, Settings.Global.DEVICE_NAME) }.getOrNull()
        return named?.takeIf { it.isNotBlank() } ?: Build.MODEL
    }

    companion object {
        val DEFAULT_PROXY_MODE = ProxyMode.PAC

        fun model(): String = "${Build.MODEL} · Android ${Build.VERSION.RELEASE}"
    }
}
