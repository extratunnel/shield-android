// SPDX-License-Identifier: AGPL-3.0-only
// SPDX-FileCopyrightText: 2026 ExtraTunnel (Someet Shende, Shivansh Dwivedi)
package ai.extratunnel.phone.browser

import ai.extratunnel.phone.scam.UpiPayment
import android.graphics.Bitmap
import android.webkit.WebView
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

sealed class Interstitial {
    data class Blocked(val check: LinkCheck) : Interstitial()
    data class NotSecure(val httpUrl: String) : Interstitial()
    data class Failed(val url: String, val what: String) : Interstitial()
}

data class BlockedHost(val host: String, val category: String, val count: Int)

/** One tab. Its WebView is made on first use and destroyed when the tab closes. */
class Tab(val id: Long, val incognito: Boolean, val fromExternal: Boolean = false) {
    var webView: WebView? = null
    var url by mutableStateOf<String?>(null)
    var title by mutableStateOf(if (incognito) "Incognito tab" else "New tab")
    var progress by mutableIntStateOf(100)
    var icon by mutableStateOf<Bitmap?>(null)
    var thumb by mutableStateOf<Bitmap?>(null)
    var canBack by mutableStateOf(false)
    var canForward by mutableStateOf(false)
    var interstitial by mutableStateOf<Interstitial?>(null)
    /** A page that loaded but scored "be careful": the address bar shows it. */
    var warn by mutableStateOf<LinkCheck?>(null)
    val blocked = mutableStateMapOf<String, BlockedHost>()
    var blockedTotal by mutableIntStateOf(0)
    /** The http:// address a load was upgraded from, so a failed https load can offer it with a warning. */
    @Volatile var upgradedFrom: String? = null
    /** The page's host, read on WebView's network thread to tell first- from third-party requests. */
    @Volatile var pageHost: String = ""

    fun resetBlocked() { blocked.clear(); blockedTotal = 0 }

    fun addBlocked(host: String, category: String) {
        val old = blocked[host]
        blocked[host] = BlockedHost(host, category, (old?.count ?: 0) + 1)
        blockedTotal++
    }
}

sealed class Sheet {
    data object Trackers : Sheet()
    data class Upi(val raw: String, val payment: UpiPayment?) : Sheet()
    data class ApkWarn(val url: String, val userAgent: String?, val contentDisposition: String?, val mime: String?) : Sheet()
    data class ApkResult(val name: String, val verdict: ApkVerdict, val downloadId: Long) : Sheet()
}

/** The browser's state: tabs, which one is showing, and what is open over it. */
class BrowserSession {
    val tabs = mutableStateListOf<Tab>()
    var currentId by mutableStateOf(-1L)
    var grid by mutableStateOf(false)
    var sheet by mutableStateOf<Sheet?>(null)
    var engine by mutableStateOf(SearchEngine.DUCKDUCKGO)
    var httpsOnly by mutableStateOf(true)
    /** Hosts the person chose to open over HTTP, and blocked hosts they chose to open anyway, for this session. */
    val allowedHttp = mutableSetOf<String>()
    val proceedHosts = mutableSetOf<String>()
    private var nextId = 1L

    val current: Tab? get() = tabs.firstOrNull { it.id == currentId } ?: tabs.lastOrNull()

    fun newTab(incognito: Boolean, fromExternal: Boolean = false): Tab {
        val t = Tab(nextId++, incognito, fromExternal)
        tabs += t
        currentId = t.id
        return t
    }
}
