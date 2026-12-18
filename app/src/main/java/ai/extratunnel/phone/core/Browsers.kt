// SPDX-License-Identifier: AGPL-3.0-only
// SPDX-FileCopyrightText: 2026 ExtraTunnel (Someet Shende, Shivansh Dwivedi)
package ai.extratunnel.phone.core

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri

/**
 * Which apps go through the tunnel. Only browsers, by default the ones app/PHONES.md lists: Android apps do not
 * trust a certificate the user installed, so sending the ChatGPT, Claude or Gemini app through would only break it.
 */
object Browsers {
    data class App(val pkg: String, val label: String, val known: Boolean)

    val KNOWN = linkedMapOf(
        "com.android.chrome" to "Chrome",
        "com.chrome.beta" to "Chrome Beta",
        "com.chrome.dev" to "Chrome Dev",
        "com.microsoft.emmx" to "Edge",
        "com.brave.browser" to "Brave",
        "com.sec.android.app.sbrowser" to "Samsung Internet",
        "org.mozilla.firefox" to "Firefox",
        "org.mozilla.firefox_beta" to "Firefox Beta",
        "com.opera.browser" to "Opera",
        "com.opera.mini.native" to "Opera Mini",
        "com.duckduckgo.mobile.android" to "DuckDuckGo",
        "com.vivaldi.browser" to "Vivaldi",
    )

    /** AI apps people usually have; listed on Home as "not sealed, keep working". */
    val AI_APPS = linkedMapOf(
        "com.openai.chatgpt" to "ChatGPT",
        "com.anthropic.claude" to "Claude",
        "com.google.android.apps.bard" to "Gemini",
        "com.microsoft.copilot" to "Copilot",
        "ai.perplexity.app.android" to "Perplexity",
    )

    /** Every installed app that opens web links, the known browsers first. */
    fun installed(context: Context): List<App> {
        val pm = context.packageManager
        val found = LinkedHashMap<String, App>()
        for ((pkg, label) in KNOWN) if (isInstalled(pm, pkg)) found[pkg] = App(pkg, label, true)
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse("https://example.com/")).addCategory(Intent.CATEGORY_BROWSABLE)
        val handlers = runCatching { pm.queryIntentActivities(intent, PackageManager.MATCH_ALL) }.getOrDefault(emptyList())
        for (info in handlers) {
            val pkg = info.activityInfo?.packageName ?: continue
            if (pkg == context.packageName || pkg in found) continue
            found[pkg] = App(pkg, info.loadLabel(pm).toString(), false)
        }
        return found.values.toList()
    }

    /** The packages to hand to addAllowedApplication: the user's choice, or every known browser that is installed. */
    fun chosen(context: Context, store: Store): List<App> {
        val all = installed(context)
        val picked = store.browsers
        return if (picked == null) all.filter { it.known } else all.filter { it.pkg in picked }
    }

    fun installedAiApps(context: Context): List<String> =
        AI_APPS.filterKeys { isInstalled(context.packageManager, it) }.values.toList()

    private fun isInstalled(pm: PackageManager, pkg: String): Boolean = try {
        pm.getPackageInfo(pkg, 0); true
    } catch (e: PackageManager.NameNotFoundException) { false }
}
