// SPDX-License-Identifier: AGPL-3.0-only
// SPDX-FileCopyrightText: 2026 ExtraTunnel (Someet Shende, Shivansh Dwivedi)
package ai.extratunnel.phone.dialer

import ai.extratunnel.phone.core.Engine
import ai.extratunnel.phone.defaults.Contacts
import ai.extratunnel.phone.defaults.DefaultRoles
import ai.extratunnel.phone.defaults.DefaultsTheme
import ai.extratunnel.phone.guard.CallRules
import ai.extratunnel.phone.guard.Phones
import ai.extratunnel.phone.shield.Shield
import android.Manifest
import android.app.role.RoleManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Bundle
import android.provider.CallLog
import android.telecom.TelecomManager
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

enum class DialTab(val label: String) { RECENTS("Recents"), CONTACTS("Contacts"), KEYPAD("Keypad") }

data class RecentCall(
    val id: Long,
    val number: String,
    val name: String?,
    val type: Int,
    val date: Long,
    val duration: Long,
    val count: Int,
    val verdict: CallVerdict,
) {
    val missed: Boolean get() = type == CallLog.Calls.MISSED_TYPE || type == CallLog.Calls.REJECTED_TYPE || type == CallLog.Calls.BLOCKED_TYPE
    val outgoing: Boolean get() = type == CallLog.Calls.OUTGOING_TYPE
}

/** ExtraTunnel Phone: keypad, recents with a verdict on each number, and contacts. */
class DialerActivity : ComponentActivity() {
    var tab by mutableStateOf(DialTab.RECENTS)
    var typed by mutableStateOf("")
    var isDefault by mutableStateOf(false)
    var perms by mutableIntStateOf(0)
    private var pendingCall: String? = null

    private val roleAsk = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        refresh()
        if (!isDefault) DefaultRoles.openSettings(this) else askPerms()
    }
    private val permAsk = registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        refresh(); Contacts.clear()
        pendingCall?.let { n -> pendingCall = null; if (has(Manifest.permission.CALL_PHONE)) place(n) }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Engine.init(this)
        Shield.init(this)
        enableEdgeToEdge(SystemBarStyle.auto(android.graphics.Color.TRANSPARENT, android.graphics.Color.TRANSPARENT))
        handle(intent)
        setContent { DefaultsTheme { DialerScreen(this) } }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handle(intent)
    }

    override fun onResume() {
        super.onResume()
        refresh()
        if (isDefault && !has(Manifest.permission.READ_CALL_LOG)) askPerms()
    }

    private fun handle(i: Intent?) {
        when (i?.action) {
            Intent.ACTION_DIAL, Intent.ACTION_VIEW -> {
                tab = DialTab.KEYPAD
                i.data?.takeIf { it.scheme == "tel" }?.schemeSpecificPart?.let { typed = Uri.decode(it) }
            }
        }
    }

    fun has(p: String) = checkSelfPermission(p) == PackageManager.PERMISSION_GRANTED

    fun refresh() {
        isDefault = DefaultRoles.isDefault(this, RoleManager.ROLE_DIALER)
        perms++
    }

    fun askDefault() {
        DefaultRoles.requestIntent(this, RoleManager.ROLE_DIALER)?.let { roleAsk.launch(it) } ?: DefaultRoles.openSettings(this)
    }

    fun askPerms() = permAsk.launch(arrayOf(Manifest.permission.READ_CALL_LOG, Manifest.permission.READ_CONTACTS, Manifest.permission.CALL_PHONE))

    /** Places the call through Android's telecom service, which hands it back to our in-call screen. */
    fun place(number: String) {
        val n = number.trim()
        if (n.isEmpty()) return
        if (!has(Manifest.permission.CALL_PHONE)) { pendingCall = n; askPerms(); return }
        val tm = getSystemService(TelecomManager::class.java)
        runCatching { tm.placeCall(Uri.fromParts("tel", n, null), Bundle()) }
            .onFailure { runCatching { startActivity(Intent(Intent.ACTION_CALL, Uri.fromParts("tel", n, null))) }.onFailure { Toast.makeText(this, "Can't place calls on this phone", Toast.LENGTH_SHORT).show() } }
    }

    fun text(number: String) {
        startActivity(Intent(Intent.ACTION_SENDTO, Uri.fromParts("smsto", number, null)))
    }

    companion object {
        /** The call log, newest first, with repeated calls from one number folded together. */
        fun recents(c: Context): List<RecentCall> {
            if (c.checkSelfPermission(Manifest.permission.READ_CALL_LOG) != PackageManager.PERMISSION_GRANTED) return emptyList()
            val out = ArrayList<RecentCall>()
            val blocked = Shield.prefs.blockedNumbers
            val cc = Phones.myCountryCode(c)
            runCatching {
                c.contentResolver.query(
                    CallLog.Calls.CONTENT_URI,
                    arrayOf(CallLog.Calls._ID, CallLog.Calls.NUMBER, CallLog.Calls.CACHED_NAME, CallLog.Calls.TYPE, CallLog.Calls.DATE, CallLog.Calls.DURATION),
                    null, null, CallLog.Calls.DATE + " DESC LIMIT 300",
                )?.use { cur ->
                    while (cur.moveToNext()) {
                        val number = cur.getString(1) ?: ""
                        val type = cur.getInt(3)
                        val last = out.lastOrNull()
                        if (last != null && last.number == number && last.type == type) { out[out.size - 1] = last.copy(count = last.count + 1); continue }
                        val name = cur.getString(2)?.ifBlank { null } ?: Contacts.name(c, number)
                        val e164 = Phones.e164(c, number)
                        val d = if (number.isBlank()) null else CallRules.decide(e164, blocked, false, false, e164?.let { IntelCache.get(c, it) }, cc)
                        out += RecentCall(cur.getLong(0), number, name, type, cur.getLong(4), cur.getLong(5), 1, CallVerdicts.map(d, name, false))
                    }
                }
            }
            return out
        }
    }
}
