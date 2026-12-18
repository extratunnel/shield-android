// SPDX-License-Identifier: AGPL-3.0-only
// SPDX-FileCopyrightText: 2026 ExtraTunnel (Someet Shende, Shivansh Dwivedi)
package ai.extratunnel.phone.browser

import ai.extratunnel.phone.core.Engine
import ai.extratunnel.phone.defaults.DefaultsTheme
import ai.extratunnel.phone.scam.Blocklist
import ai.extratunnel.phone.scam.ScamRules
import ai.extratunnel.phone.scam.Upi
import ai.extratunnel.phone.shield.Shield
import ai.extratunnel.phone.shield.ShieldId
import android.annotation.SuppressLint
import android.app.DownloadManager
import android.app.SearchManager
import android.content.ActivityNotFoundException
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.Bitmap
import android.net.Uri
import android.net.http.SslError
import android.os.Build
import android.os.Bundle
import android.os.Environment
import android.util.Log
import android.webkit.CookieManager
import android.webkit.SslErrorHandler
import android.webkit.URLUtil
import android.webkit.ValueCallback
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.view.drawToBitmap
import androidx.webkit.ProfileStore
import androidx.webkit.WebViewCompat
import androidx.webkit.WebViewFeature
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.ByteArrayInputStream

/**
 * ExtraTunnel Browser, on Android System WebView. Every page is checked before it loads (blocklists, look-alike
 * and punycode names, newly seen domains), http is upgraded to https, third-party trackers and ads are dropped
 * on the way in, third-party cookies are off, APK downloads are checked, and upi:// links get the payee check.
 */
class BrowserActivity : ComponentActivity() {
    val session = BrowserSession()
    private val prefs by lazy { getSharedPreferences("browser", MODE_PRIVATE) }
    private val pendingApks = mutableMapOf<Long, String>()
    private var fileCallback: ValueCallback<Array<Uri>>? = null
    private var trackersSinceFlush = 0

    private val pickFiles = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { r ->
        fileCallback?.onReceiveValue(WebChromeClient.FileChooserParams.parseResult(r.resultCode, r.data))
        fileCallback = null
    }

    private val downloads = object : BroadcastReceiver() {
        override fun onReceive(c: Context, i: Intent) {
            val id = i.getLongExtra(DownloadManager.EXTRA_DOWNLOAD_ID, -1)
            val src = pendingApks.remove(id) ?: return
            checkApk(id, src)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Engine.init(this)
        Shield.init(this)
        enableEdgeToEdge(SystemBarStyle.auto(android.graphics.Color.TRANSPARENT, android.graphics.Color.TRANSPARENT))
        session.engine = SearchEngine.of(prefs.getString("engine", null))
        session.httpsOnly = prefs.getBoolean("https_only", true)
        if (Build.VERSION.SDK_INT >= 33) registerReceiver(downloads, IntentFilter(DownloadManager.ACTION_DOWNLOAD_COMPLETE), RECEIVER_EXPORTED)
        else @Suppress("UnspecifiedRegisterReceiverFlag") registerReceiver(downloads, IntentFilter(DownloadManager.ACTION_DOWNLOAD_COMPLETE))
        handle(intent)
        if (session.tabs.isEmpty()) session.newTab(incognito = intent?.getBooleanExtra(EXTRA_INCOGNITO, false) == true)
        setContent { DefaultsTheme { BrowserScreen(this) } }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handle(intent)
    }

    private fun handle(intent: Intent?) {
        intent ?: return
        when (intent.action) {
            Intent.ACTION_VIEW -> intent.dataString?.let { u ->
                val t = session.newTab(incognito = false, fromExternal = true)
                session.grid = false
                open(t, u)
            }
            Intent.ACTION_WEB_SEARCH, Intent.ACTION_SEARCH -> intent.getStringExtra(SearchManager.QUERY)?.let { q ->
                val t = session.newTab(incognito = false, fromExternal = true)
                go(t, q)
            }
        }
    }

    // ---- navigation ------------------------------------------------------------------------------------------

    fun go(tab: Tab, typed: String) {
        val url = UrlGuard.toUrl(typed, session.engine)
        if (url.isEmpty()) return
        open(tab, url)
    }

    fun open(tab: Tab, url0: String) {
        if (url0.startsWith("upi:", true)) { showUpi(url0); return }
        if (!Blocklist.loaded) {
            // Opened from a link on a cold start: load the lists first, so the very first page is checked too.
            tab.url = url0; tab.progress = 5
            Shield.scope.launch { Blocklist.load(applicationContext); withContext(Dispatchers.Main) { open(tab, url0) } }
            return
        }
        var url = url0
        tab.upgradedFrom = null
        if (session.httpsOnly) UrlGuard.httpsUpgrade(url, session.allowedHttp)?.let { tab.upgradedFrom = url; url = it }
        if (!allows(tab, url)) { if (tab.url == null) tab.url = url; return }
        tab.interstitial = null
        tab.url = url
        webViewFor(tab).loadUrl(url)
    }

    private fun check(url: String): LinkCheck {
        val seen = Shield.prefs.seenDomains
        return UrlGuard.check(url, blocked = { h -> Blocklist.matchIn(h, PAGE_LISTS) }, seenBefore = { it in seen })
    }

    /** The safe-link check. False when the page was stopped and the interstitial is up. */
    fun allows(tab: Tab, url: String): Boolean {
        val chk = check(url)
        Shield.prefs.bump("links_checked")
        if (chk.action == LinkAction.BLOCK && chk.host !in session.proceedHosts) {
            tab.interstitial = Interstitial.Blocked(chk)
            tab.progress = 100
            if (tab.webView?.url == null) tab.title = UrlGuard.displayHost(url)
            Shield.prefs.bump("browser_blocked")
            Shield.record(ShieldId.LINKS, "blocked", 3, "Browser blocked ${chk.kind}: ${chk.host}",
                chk.reasons.take(3).joinToString(" · "), subject = chk.host, app = "ExtraTunnel Browser")
            return false
        }
        tab.warn = if (chk.action == LinkAction.WARN) chk else null
        return true
    }

    fun proceedAnyway(tab: Tab, chk: LinkCheck) {
        session.proceedHosts += chk.host
        Shield.record(ShieldId.LINKS, "allowed", 2, "Opened anyway: ${chk.host}", "You chose to open a blocked ${chk.kind}", subject = chk.host, app = "ExtraTunnel Browser")
        tab.interstitial = null
        tab.warn = chk
        tab.url = chk.url
        webViewFor(tab).loadUrl(chk.url)
    }

    fun continueHttp(tab: Tab, httpUrl: String) {
        session.allowedHttp += UrlGuard.hostOf(httpUrl)
        tab.interstitial = null
        tab.upgradedFrom = null
        if (allows(tab, httpUrl)) { tab.url = httpUrl; webViewFor(tab).loadUrl(httpUrl) }
    }

    fun goBack(tab: Tab) {
        val wv = tab.webView
        when {
            tab.interstitial != null -> {
                tab.interstitial = null
                if (wv == null || wv.url == null) { tab.url = null; tab.title = if (tab.incognito) "Incognito tab" else "New tab" }
                else tab.url = wv.url
            }
            wv != null && wv.canGoBack() -> wv.goBack()
            tab.url != null && tab.fromExternal -> closeTab(tab).also { if (session.tabs.isEmpty()) finish() }
            tab.url != null -> { tab.url = null; tab.title = if (tab.incognito) "Incognito tab" else "New tab"; wv?.loadUrl("about:blank") }
            else -> moveTaskToBack(true)
        }
    }

    fun reload(tab: Tab) { tab.webView?.reload() }

    // ---- tabs ------------------------------------------------------------------------------------------------

    fun snapshot(tab: Tab?) {
        val wv = tab?.webView ?: return
        if (wv.width > 0 && wv.height > 0) runCatching {
            val full = wv.drawToBitmap()
            val w = 360
            tab.thumb = Bitmap.createScaledBitmap(full, w, (full.height * w / full.width).coerceAtLeast(1), true)
            if (full != tab.thumb) full.recycle()
        }
    }

    fun closeTab(tab: Tab) {
        val wasIncognito = tab.incognito
        session.tabs.remove(tab)
        tab.webView?.let { it.stopLoading(); it.destroy() }
        tab.webView = null
        if (session.currentId == tab.id) session.currentId = session.tabs.lastOrNull()?.id ?: -1
        if (wasIncognito && session.tabs.none { it.incognito }) wipeIncognito()
    }

    fun closeIncognito() {
        session.tabs.filter { it.incognito }.forEach { closeTab(it) }
        if (session.tabs.isEmpty()) session.newTab(false)
        Toast.makeText(this, "Incognito tabs closed and cleared", Toast.LENGTH_SHORT).show()
    }

    private val profiles: Boolean get() = WebViewFeature.isFeatureSupported(WebViewFeature.MULTI_PROFILE)

    /** Incognito data lives in its own WebView profile; deleting the profile deletes its cookies, storage and cache. */
    private fun wipeIncognito() {
        if (profiles) {
            window.decorView.postDelayed({ runCatching { ProfileStore.getInstance().deleteProfile(INCOGNITO) } }, 300)
        } else {
            // Older WebView: incognito tabs ran without cache or storage; drop session cookies too.
            CookieManager.getInstance().removeSessionCookies(null)
        }
    }

    @SuppressLint("SetJavaScriptEnabled")
    fun webViewFor(tab: Tab): WebView = tab.webView ?: WebView(this).also { wv ->
        if (tab.incognito && profiles) runCatching {
            ProfileStore.getInstance().getOrCreateProfile(INCOGNITO)
            WebViewCompat.setProfile(wv, INCOGNITO)
        }
        wv.settings.apply {
            javaScriptEnabled = true
            domStorageEnabled = !tab.incognito || profiles
            if (tab.incognito && !profiles) cacheMode = WebSettings.LOAD_NO_CACHE
            loadWithOverviewMode = true
            useWideViewPort = true
            builtInZoomControls = true
            displayZoomControls = false
            setSupportMultipleWindows(false)
            mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
            allowFileAccess = false
            allowContentAccess = false
            safeBrowsingEnabled = true
            mediaPlaybackRequiresUserGesture = true
            if (tab.incognito) saveFormData()
        }
        // Third-party cookies are how ad networks follow you from site to site: off.
        CookieManager.getInstance().setAcceptThirdPartyCookies(wv, false)
        wv.webViewClient = Client(tab)
        wv.webChromeClient = Chrome(tab)
        wv.setDownloadListener { url, ua, cd, mime, _ -> onDownload(tab, url, ua, cd, mime) }
        tab.webView = wv
    }

    @Suppress("DEPRECATION")
    private fun WebSettings.saveFormData() { saveFormData = false }

    private inner class Client(val tab: Tab) : WebViewClient() {
        override fun shouldOverrideUrlLoading(view: WebView, req: WebResourceRequest): Boolean {
            val u = req.url.toString()
            when (req.url.scheme?.lowercase()) {
                "http", "https" -> {
                    if (!req.isForMainFrame) return false
                    if (session.httpsOnly) UrlGuard.httpsUpgrade(u, session.allowedHttp)?.let { up ->
                        tab.upgradedFrom = u
                        if (allows(tab, up)) view.loadUrl(up)
                        return true
                    }
                    return !allows(tab, u)
                }
                "upi" -> { showUpi(u); return true }
                "intent" -> { openIntentUri(tab, u); return true }
                "about", "data", "blob", "javascript" -> return false
                else -> { openExternal(u); return true }
            }
        }

        override fun onPageStarted(view: WebView, url: String, favicon: Bitmap?) {
            tab.url = url
            // The main-frame request already reset the count (it arrives before any sub-request); reset here
            // only for loads that skipped it, such as a cross-site redirect or a page from the back cache.
            val h = UrlGuard.hostOf(url)
            if (h != tab.pageHost) { tab.pageHost = h; tab.resetBlocked() }
            tab.icon = favicon
            tab.progress = 5
        }

        override fun onPageFinished(view: WebView, url: String) {
            tab.progress = 100
            view.title?.takeIf { it.isNotBlank() && !it.startsWith("http") }?.let { tab.title = it }
            tab.canBack = view.canGoBack()
            tab.canForward = view.canGoForward()
            if (!url.startsWith("https://")) tab.upgradedFrom?.let { } else tab.upgradedFrom = null
            if (!tab.incognito) {
                val reg = ScamRules.registrable(UrlGuard.hostOf(url))
                if (reg.contains('.') && reg !in Shield.prefs.seenDomains) Shield.prefs.seenDomains = Shield.prefs.seenDomains + reg
            }
            flushTrackers()
        }

        override fun doUpdateVisitedHistory(view: WebView, url: String, isReload: Boolean) {
            if (!url.startsWith("about:")) tab.url = url
            tab.canBack = view.canGoBack()
            tab.canForward = view.canGoForward()
        }

        override fun onReceivedError(view: WebView, req: WebResourceRequest, error: WebResourceError) {
            if (!req.isForMainFrame) return
            val from = tab.upgradedFrom
            val desc = error.description?.toString().orEmpty()
            tab.interstitial = if (from != null && !desc.contains("CLEARTEXT")) Interstitial.NotSecure(from)
                else if (desc.contains("CLEARTEXT")) Interstitial.Failed(req.url.toString(),
                    "the page uses plain http, which ExtraTunnel Browser doesn't open outside your own network names (.local, .lan). Open it in another browser if you trust it")
                else Interstitial.Failed(req.url.toString(), desc.removePrefix("net::").replace('_', ' ').lowercase().ifBlank { "no connection" })
        }

        @SuppressLint("WebViewClientOnReceivedSslError")
        override fun onReceivedSslError(view: WebView, handler: SslErrorHandler, error: SslError) {
            handler.cancel()
            val from = tab.upgradedFrom
            tab.interstitial = if (from != null) Interstitial.NotSecure(from)
                else Interstitial.Failed(error.url, "the site's certificate isn't valid, so someone could be pretending to be it")
        }

        override fun shouldInterceptRequest(view: WebView, req: WebResourceRequest): WebResourceResponse? {
            val host = req.url.host ?: return null
            if (req.isForMainFrame) {
                // Runs before this page's sub-requests, on the same UI queue as their counts, so nothing is lost.
                tab.pageHost = host
                runOnUiThread { tab.resetBlocked() }
                return null
            }
            val cat = Blocklist.matchIn(host, SUB_LISTS) ?: return null
            if (cat == Blocklist.TRACKERS && !UrlGuard.isThirdParty(host, tab.pageHost)) return null
            Log.d("ExtraTunnel", "browser blocked $cat: $host")
            runOnUiThread { tab.addBlocked(host, cat); trackersSinceFlush++ }
            return WebResourceResponse("text/plain", "utf-8", 403, "Blocked by ExtraTunnel", emptyMap(), ByteArrayInputStream(ByteArray(0)))
        }
    }

    private fun flushTrackers() {
        if (trackersSinceFlush > 0) { Shield.prefs.bump("browser_trackers", trackersSinceFlush); trackersSinceFlush = 0 }
    }

    private inner class Chrome(val tab: Tab) : WebChromeClient() {
        override fun onProgressChanged(view: WebView, newProgress: Int) { tab.progress = newProgress }
        override fun onReceivedTitle(view: WebView, title: String?) { if (!title.isNullOrBlank()) tab.title = title }
        override fun onReceivedIcon(view: WebView, icon: Bitmap?) { tab.icon = icon }
        override fun onShowFileChooser(view: WebView, callback: ValueCallback<Array<Uri>>, params: FileChooserParams): Boolean {
            fileCallback?.onReceiveValue(null)
            fileCallback = callback
            return try { pickFiles.launch(params.createIntent()); true } catch (_: ActivityNotFoundException) { fileCallback = null; false }
        }
    }

    // ---- other schemes ---------------------------------------------------------------------------------------

    private fun openExternal(u: String) {
        try { startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(u)).addCategory(Intent.CATEGORY_BROWSABLE)) }
        catch (_: ActivityNotFoundException) { Toast.makeText(this, "No app can open this link", Toast.LENGTH_SHORT).show() }
    }

    private fun openIntentUri(tab: Tab, u: String) {
        val i = runCatching { Intent.parseUri(u, Intent.URI_INTENT_SCHEME) }.getOrNull() ?: return
        i.addCategory(Intent.CATEGORY_BROWSABLE)
        i.component = null
        i.selector = null
        try { startActivity(i) } catch (_: ActivityNotFoundException) {
            i.getStringExtra("browser_fallback_url")?.let { open(tab, it) }
        }
    }

    fun showUpi(raw: String) {
        val p = Upi.parse(raw)
        session.sheet = Sheet.Upi(raw, p)
        if (p != null && p.flags.isNotEmpty()) Shield.record(ShieldId.LINKS, "flagged", 2, "UPI request to ${p.payee ?: p.vpa}",
            p.flags.take(3).joinToString(" · "), subject = p.vpa, app = "ExtraTunnel Browser")
    }

    fun payUpi(raw: String) {
        session.sheet = null
        try { startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(raw))) }
        catch (_: ActivityNotFoundException) { Toast.makeText(this, "No UPI app on this phone", Toast.LENGTH_SHORT).show() }
    }

    // ---- downloads -------------------------------------------------------------------------------------------

    private fun onDownload(tab: Tab, url: String, ua: String?, cd: String?, mime: String?) {
        if (UrlGuard.isApk(url, mime, cd) && !UrlGuard.apkSourceTrusted(url)) {
            session.sheet = Sheet.ApkWarn(url, ua, cd, mime)
            return
        }
        download(url, ua, cd, mime, incognito = tab.incognito)
    }

    fun download(url: String, ua: String?, cd: String?, mime: String?, incognito: Boolean = false) {
        session.sheet = null
        val name = URLUtil.guessFileName(url, cd, mime)
        val req = runCatching { DownloadManager.Request(Uri.parse(url)) }.getOrNull() ?: return
        req.setMimeType(mime)
        if (!incognito) CookieManager.getInstance().getCookie(url)?.let { req.addRequestHeader("Cookie", it) }
        ua?.let { req.addRequestHeader("User-Agent", it) }
        req.setTitle(name)
        req.setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
        req.setDestinationInExternalPublicDir(Environment.DIRECTORY_DOWNLOADS, name)
        val id = getSystemService(DownloadManager::class.java).enqueue(req)
        if (UrlGuard.isApk(url, mime, cd)) pendingApks[id] = url
        Toast.makeText(this, "Downloading $name", Toast.LENGTH_SHORT).show()
    }

    private fun checkApk(id: Long, sourceUrl: String) {
        val dm = getSystemService(DownloadManager::class.java)
        val uri = dm.getUriForDownloadedFile(id) ?: return
        val name = URLUtil.guessFileName(sourceUrl, null, "application/vnd.android.package-archive")
        Shield.scope.launch {
            val file = ApkCheck.copyToCache(this@BrowserActivity, uri)
            val v = if (file != null) ApkCheck.scan(this@BrowserActivity, file, sourceUrl) else ApkVerdict(null, null, 70, listOf("Couldn't read the file"))
            file?.delete()
            if (v.risky) Shield.record(ShieldId.APPS, "flagged", 3, "Risky app download: ${v.label ?: name}", v.reasons.take(3).joinToString(" · "),
                subject = UrlGuard.hostOf(sourceUrl), app = "ExtraTunnel Browser")
            withContext(Dispatchers.Main) { session.sheet = Sheet.ApkResult(v.label ?: name, v, id) }
        }
    }

    fun deleteDownload(id: Long) {
        session.sheet = null
        getSystemService(DownloadManager::class.java).remove(id)
        Toast.makeText(this, "Deleted", Toast.LENGTH_SHORT).show()
    }

    fun openDownloads() {
        runCatching { startActivity(Intent(DownloadManager.ACTION_VIEW_DOWNLOADS)) }
    }

    fun share(url: String) {
        startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, url), null))
    }

    fun setEngine(e: SearchEngine) { session.engine = e; prefs.edit().putString("engine", e.name).apply() }

    fun setHttpsOnly(on: Boolean) { session.httpsOnly = on; prefs.edit().putBoolean("https_only", on).apply() }

    override fun onPause() {
        flushTrackers()
        super.onPause()
    }

    override fun onDestroy() {
        runCatching { unregisterReceiver(downloads) }
        if (isFinishing) {
            val hadIncognito = session.tabs.any { it.incognito }
            session.tabs.forEach { it.webView?.destroy(); it.webView = null }
            if (hadIncognito) wipeIncognito()
        }
        super.onDestroy()
    }

    companion object {
        const val INCOGNITO = "extratunnel-incognito"
        const val EXTRA_INCOGNITO = "incognito"
        val PAGE_LISTS = setOf(Blocklist.PHISHING, Blocklist.INTEL, Blocklist.TEST)
        val SUB_LISTS = setOf(Blocklist.PHISHING, Blocklist.INTEL, Blocklist.TEST, Blocklist.TRACKERS)
    }
}
