// SPDX-License-Identifier: AGPL-3.0-only
// SPDX-FileCopyrightText: 2026 ExtraTunnel (Someet Shende, Shivansh Dwivedi)
package ai.extratunnel.phone.sms

import ai.extratunnel.phone.browser.BrowserActivity
import ai.extratunnel.phone.core.Engine
import ai.extratunnel.phone.defaults.Contacts
import ai.extratunnel.phone.defaults.DefaultRoles
import ai.extratunnel.phone.defaults.DefaultsTheme
import ai.extratunnel.phone.shield.Shield
import android.Manifest
import android.app.role.RoleManager
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

sealed class SmsRoute {
    data object List : SmsRoute()
    data class Thread(val threadId: Long, val address: String, val draft: String = "") : SmsRoute()
    data object New : SmsRoute()
}

/** ExtraTunnel Messages: the default SMS app, with every text checked before you see it. */
class SmsActivity : ComponentActivity() {
    var route by mutableStateOf<SmsRoute>(SmsRoute.List)
    var isDefault by mutableStateOf(false)
    var contactsOk by mutableStateOf(false)

    private val roleAsk = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        refresh()
        if (!isDefault) DefaultRoles.openSettings(this)
    }
    private val contactsAsk = registerForActivityResult(ActivityResultContracts.RequestPermission()) { refresh(); Contacts.clear(); SmsRepo.forget(); SmsEvents.bump() }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Engine.init(this)
        Shield.init(this)
        enableEdgeToEdge(SystemBarStyle.auto(android.graphics.Color.TRANSPARENT, android.graphics.Color.TRANSPARENT))
        handle(intent)
        setContent { DefaultsTheme { SmsApp(this) } }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handle(intent)
    }

    override fun onResume() {
        super.onResume()
        refresh()
        SmsEvents.bump()
    }

    private fun refresh() {
        isDefault = DefaultRoles.isDefault(this, RoleManager.ROLE_SMS)
        contactsOk = checkSelfPermission(Manifest.permission.READ_CONTACTS) == PackageManager.PERMISSION_GRANTED
    }

    private fun handle(intent: Intent?) {
        intent ?: return
        val tid = intent.getLongExtra(SmsNotifier.EXTRA_THREAD, -1)
        val addr = intent.getStringExtra(SmsNotifier.EXTRA_ADDRESS)
        if (tid > 0 && addr != null) { route = SmsRoute.Thread(tid, addr); return }
        val data = intent.data
        if ((intent.action == Intent.ACTION_SENDTO || intent.action == Intent.ACTION_VIEW) && data != null && data.scheme?.lowercase() in SCHEMES) {
            val to = Uri.decode(data.schemeSpecificPart.substringBefore('?')).split(',', ';').firstOrNull { it.isNotBlank() }?.trim()
            val body = intent.getStringExtra("sms_body") ?: intent.getStringExtra(Intent.EXTRA_TEXT)
                ?: data.schemeSpecificPart.substringAfter("body=", "").substringBefore('&').let(Uri::decode)
            route = if (to.isNullOrBlank()) SmsRoute.New else SmsRoute.Thread(SmsRepo.threadFor(this, to), to, body ?: "")
        }
    }

    fun askDefault() {
        DefaultRoles.requestIntent(this, RoleManager.ROLE_SMS)?.let { roleAsk.launch(it) } ?: DefaultRoles.openSettings(this)
    }

    fun askContacts() = contactsAsk.launch(Manifest.permission.READ_CONTACTS)

    /** Links from texts open in ExtraTunnel Browser, which checks them again before the page loads. */
    fun openLink(url: String) {
        val u = if (url.contains("://")) url else "https://$url"
        startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(u), this, BrowserActivity::class.java))
    }

    fun call(number: String) {
        runCatching { startActivity(Intent(Intent.ACTION_DIAL, Uri.fromParts("tel", number, null))) }
    }

    companion object {
        val SCHEMES = setOf("sms", "smsto", "mms", "mmsto")
    }
}
