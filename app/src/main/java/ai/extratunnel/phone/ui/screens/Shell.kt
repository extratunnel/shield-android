// SPDX-License-Identifier: AGPL-3.0-only
// SPDX-FileCopyrightText: 2026 ExtraTunnel (Someet Shende, Shivansh Dwivedi)
package ai.extratunnel.phone.ui.screens

import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.statusBars

import ai.extratunnel.phone.BuildConfig

import ai.extratunnel.insights.model.Destination
import ai.extratunnel.insights.ui.ComplianceScreen
import ai.extratunnel.insights.ui.InsightsHome
import ai.extratunnel.insights.ui.InsightsSection
import ai.extratunnel.insights.ui.InsightsSectionScreen
import ai.extratunnel.insights.model.InsightsData
import ai.extratunnel.phone.core.Engine
import ai.extratunnel.phone.shield.Shield
import ai.extratunnel.phone.shield.ShieldId
import ai.extratunnel.phone.shield.ShieldState
import ai.extratunnel.phone.ui.Actions
import ai.extratunnel.phone.ui.Et
import ai.extratunnel.phone.ui.isDark
import ai.extratunnel.phone.ui.kit.BrandRow
import ai.extratunnel.phone.ui.kit.DemoRibbon
import ai.extratunnel.phone.ui.kit.Skeleton
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionLayout
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import ai.extratunnel.phone.ui.icons.EtIcons
import ai.extratunnel.phone.ui.kit.LocalUndo
import ai.extratunnel.phone.ui.kit.UndoController
import ai.extratunnel.phone.ui.kit.UndoHost
import ai.extratunnel.phone.ui.EtEase
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

// Compliance lives on the Insights menu as "Laws" (route insights/laws), so AI can have its own tab.
private val tabs = listOf("home" to "Home", "shields" to "Shields", "ai" to "AI", "network" to "Network", "insights" to "Insights")
private fun tabIcon(t: String): ImageVector = when (t) {
    "home" -> EtIcons.Home; "shields" -> EtIcons.Shield; "ai" -> EtIcons.Shieldai; "network" -> EtIcons.Wifi
    else -> EtIcons.Chart
}

/**
 * The whole security app: sign-in, the "protect this phone" checklist, the five tabs and every page under them.
 * [legacyAi] draws the original AI-shield app (pairing, certificate, the big switch) when its page is open.
 */
@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
fun ShieldApp(actions: Actions, openShield: String?, consumeOpen: () -> Unit, legacyAi: @Composable () -> Unit) {
    val c = Et.c
    val p = Shield.prefs
    val st by Shield.state.collectAsState()
    val es by Engine.state.collectAsState()
    val start = when {
        !p.signedIn -> "splash"
        !p.protectSeen -> "protect"
        else -> "main"
    }
    val stack = remember { mutableStateListOf(if (start == "main") "splash-main" else start) }
    var tab by rememberSaveable { mutableStateOf("home") }
    var phone by rememberSaveable { mutableStateOf("") }
    var challenge by rememberSaveable { mutableStateOf("") }
    var devCode by rememberSaveable { mutableStateOf<String?>(null) }
    val haptic = LocalHapticFeedback.current

    fun go(route: String) {
        // Compliance moved from a tab to the Insights menu; old links still land there.
        val r = if (route == "tab/compliance") "insights/laws" else route
        if (r.startsWith("tab/")) { tab = r.removePrefix("tab/"); while (stack.size > 1 && stack.last() != "main") stack.removeAt(stack.lastIndex); return }
        if (BuildConfig.DEBUG) android.util.Log.d("ExtraTunnelNav", "go $r on $stack")
        stack.add(r)
    }
    fun back() { if (BuildConfig.DEBUG) android.util.Log.d("ExtraTunnelNav", "back from $stack", Throwable()); if (stack.size > 1) stack.removeAt(stack.lastIndex) }
    fun replaceAll(r: String) { stack.clear(); stack.add(r) }
    val nav = remember { Nav(::go, ::back) }

    LaunchedEffect(openShield) {
        if (openShield != null && p.signedIn) { if (stack.last() != "main") replaceAll("main"); go("shield/$openShield"); consumeOpen() }
    }
    BackHandler(enabled = stack.size > 1 || (stack.last() == "main" && tab != "home")) {
        if (stack.size > 1) back() else tab = "home"
    }

    val grants = rememberGrants()
    val route = stack.last()
    val undo = remember { UndoController() }
    Box(Modifier.fillMaxSize().background(c.bg)) {
    Column(Modifier.fillMaxSize()) {
        if (st.toggles?.demo == true) DemoRibbon()
        // Below the ribbon the status bar is already accounted for, so screens don't pad for it twice.
        SharedTransitionLayout(Modifier.weight(1f).then(
            if (st.toggles?.demo == true) Modifier.consumeWindowInsets(androidx.compose.foundation.layout.WindowInsets.statusBars) else Modifier)) {
            AnimatedContent(
                targetState = route,
                transitionSpec = {
                    val forward = stack.size >= 1 && targetState == stack.last() && initialState != targetState && targetState !in listOf("main")
                    if (initialState.startsWith("splash")) fadeIn(tween(500)) togetherWith fadeOut(tween(300))
                    else if (forward) (slideInHorizontally(tween(300, easing = EtEase)) { it / 5 } + fadeIn(tween(260))) togetherWith
                        (slideOutHorizontally(tween(300, easing = EtEase)) { -it / 10 } + fadeOut(tween(200)))
                    else (slideInHorizontally(tween(300, easing = EtEase)) { -it / 10 } + fadeIn(tween(260))) togetherWith
                        (slideOutHorizontally(tween(300, easing = EtEase)) { it / 5 } + fadeOut(tween(200)))
                },
                label = "route",
            ) { r ->
                CompositionLocalProvider(LocalNav provides nav, LocalShared provides this@SharedTransitionLayout, LocalAnim provides this@AnimatedContent, LocalUndo provides undo) {
                    Screen(r, st, tab, { tab = it; haptic.performHapticFeedback(HapticFeedbackType.SegmentTick) }, grants, actions, legacyAi,
                        onSplashDone = { replaceAll(if (r == "splash-main") "main" else "welcome") },
                        onCodeSent = { e, ch, dev -> phone = e; challenge = ch; devCode = dev; go("otp") },
                        phone = phone, challenge = challenge, devCode = devCode,
                        onPhoneVerified = { token, needs ->
                            p.token = token; p.phone = phone
                            if (needs || p.email == null) go("profile") else { finishSignIn(); replaceAll("protect") }
                        },
                        onProfileSaved = { n, e, dev -> p.name = n; p.email = e; devCode = dev; go("email") },
                        onEmailVerified = { p.emailVerified = true; finishSignIn(); replaceAll("protect") },
                        onProtectDone = { p.protectSeen = true; replaceAll("main"); Shield.scanAll("first") },
                        onSignOut = { p.clearAccount(); replaceAll("welcome") },
                        onSkipAccount = { finishSignIn(); replaceAll("protect") },
                        setChallenge = { challenge = it },
                    )
                }
            }
        }
    }
    // The undo snackbar floats above the tab bar on Main, at the bottom elsewhere.
    UndoHost(undo, Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(bottom = if (route == "main") 76.dp else 8.dp))
    }
}

private fun finishSignIn() {
    Shield.prefs.signedIn = true
    Shield.prefs.signedInDemo = Shield.demo
    Shield.record(ShieldId.FAMILY, "scanned", 0, if (Shield.prefs.localOnly && Shield.prefs.token == null) "Using without an account" else "Signed in",
        if (Shield.demo) "Offline demo mode" else if (Shield.prefs.localOnly && Shield.prefs.token == null) "Checks run on this phone" else "Phone number verified")
}

@Composable
private fun Screen(
    r: String, st: ShieldState, tab: String, setTab: (String) -> Unit, grants: Grants, actions: Actions, legacyAi: @Composable () -> Unit,
    onSplashDone: () -> Unit, onCodeSent: (String, String, String?) -> Unit, phone: String, challenge: String, devCode: String?,
    onPhoneVerified: (String, Boolean) -> Unit, onProfileSaved: (String, String, String?) -> Unit, onEmailVerified: () -> Unit,
    onProtectDone: () -> Unit, onSignOut: () -> Unit, setChallenge: (String) -> Unit, onSkipAccount: () -> Unit,
) {
    val nav = LocalNav.current
    when {
        r.startsWith("splash") -> Splash(onSplashDone)
        r == "welcome" -> WelcomeStep(onStart = { Shield.prefs.localOnly = true; onSkipAccount() }, onSignIn = { nav.go("phone") })
        r == "phone" -> PhoneStep(onBack = nav.back, onSent = onCodeSent, onSkip = {
            // Every shield works without an account. From Settings (already set up) this just goes back.
            if (Shield.prefs.signedIn) nav.back() else { Shield.prefs.localOnly = true; onSkipAccount() }
        })
        r == "otp" -> CodeStep(1, SmsIcon, "Enter the code", "Sent to ${ai.extratunnel.phone.guard.Phones.pretty(LocalContext.current, phone)}.", devCode, listenSms = true, onBack = nav.back,
            onResend = { ai.extratunnel.phone.cloud.Auth.start(phone).also { setChallenge(it.challengeId) }.devCode },
            onSubmit = { code -> val v = ai.extratunnel.phone.cloud.Auth.verify(challenge, code); onPhoneVerified(v.token, v.needsProfile) })
        r == "profile" -> ProfileStep(onBack = nav.back, onSaved = onProfileSaved)
        r == "email" -> CodeStep(3, EmailIcon, "Check your email", "Code sent to ${Shield.prefs.email}.", devCode, listenSms = false, onBack = nav.back,
            onResend = { ai.extratunnel.phone.cloud.Auth.resendEmail(); devCode },
            onSubmit = { code -> if (ai.extratunnel.phone.cloud.Auth.verifyEmail(code)) onEmailVerified() else throw ai.extratunnel.phone.cloud.Auth.Problem("That code is wrong.") })
        r == "protect" -> ProtectScreen(onDone = onProtectDone)
        r == "main" -> Main(st, tab, setTab, grants)
        r.startsWith("shield/") -> when (ShieldId.of(r.removePrefix("shield/"))) {
            ShieldId.CALLS -> CallsShield(st, grants)
            ShieldId.MESSAGES -> MessagesShield(st, grants, notifs = false)
            ShieldId.NOTIFS -> MessagesShield(st, grants, notifs = true)
            ShieldId.LINKS -> LinksShield(st)
            ShieldId.APPS -> AppsShield(st, grants)
            ShieldId.DEVICE -> DeviceShield(st)
            ShieldId.WIFI -> WifiShield(st, grants)
            ShieldId.DNS -> DnsShield(st, grants)
            ShieldId.IDENTITY -> IdentityShield(st)
            ShieldId.AI -> AiShield(st, actions)
            ShieldId.SECURE -> SecureShield(st)
            ShieldId.FAMILY -> FamilyShield(st)
            null -> Main(st, tab, setTab, grants)
        }
        r == "receipts" -> ReceiptsScreen()
        r == "settings" -> SettingsScreen(onSignOut)
        r == "qr" -> QrScreen(fromImage = false)
        r == "qr/image" -> QrScreen(fromImage = true)
        r == "ai" -> Box(Modifier.fillMaxSize()) { legacyAi() }
        r == "thisphone" -> ThisPhoneScreen(st)
        r == "insights/laws" -> LawsView(st)
        r.startsWith("insights/") -> InsightsSectionView(st, r.removePrefix("insights/"))
        else -> Main(st, tab, setTab, grants)
    }
}

@Composable
private fun Main(st: ShieldState, tab: String, setTab: (String) -> Unit, grants: Grants) {
    val c = Et.c
    val nav = LocalNav.current
    val es by Engine.state.collectAsState()
    val dark = isDark(es.theme)
    Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().statusBarsPadding().padding(start = 20.dp, end = 14.dp, top = 6.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            BrandRow()
            Spacer(Modifier.weight(1f))
            Avatar(Shield.prefs.name, 40) { nav.go("settings") }
        }
        Box(Modifier.weight(1f)) {
            AnimatedContent(tab, transitionSpec = { (fadeIn(tween(240, easing = EtEase)) + scaleIn(tween(240, easing = EtEase), initialScale = .985f)) togetherWith fadeOut(tween(140)) }, label = "tab") { t ->
                when (t) {
                    "insights" -> InsightsTabView(st, dark)
                    else -> Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
                        when (t) {
                            "shields" -> ShieldsTab(st)
                            "ai" -> AiTab(st, grants)
                            "network" -> NetworkTab(st, grants)
                            else -> HomeTab(st, grants)
                        }
                    }
                }
            }
        }
        BottomBar(tab, setTab)
    }
}

private fun checkRoute(id: String): String = "shield/" + (ai.extratunnel.phone.shield.Checks[id]?.shield?.key ?: "device")

/** Insights data for this phone (or the sample phone in demo mode), built off the main thread. Null while loading. */
@Composable
private fun rememberInsights(st: ShieldState): InsightsData? {
    val data by produceState(InsightsBridge.cached, st.score, st.lastScan, st.lan?.size, st.toggles?.demo) {
        value = withContext(Dispatchers.IO) { runCatching { InsightsBridge.build(st) }.getOrNull() } ?: value
    }
    return data
}

@Composable
private fun InsightsLoading() {
    Column(Modifier.fillMaxSize().padding(18.dp)) { repeat(4) { Skeleton(Modifier.fillMaxWidth().height(140.dp).padding(bottom = 12.dp), 20.dp) } }
}

private fun insightsDest(nav: Nav, dest: Destination) = when (dest) {
    is Destination.Check -> nav.go(checkRoute(dest.checkId))
    is Destination.App -> nav.go("shield/apps")
    is Destination.Domain -> nav.go("shield/dns")
    is Destination.LanHost -> nav.go("shield/wifi")
    is Destination.BreachDetail -> nav.go("shield/identity")
    Destination.Compliance -> nav.go("insights/laws")
    Destination.Receipts -> nav.go("receipts")
}

/** Step one of Insights: the menu of section cards. */
@Composable
private fun InsightsTabView(st: ShieldState, dark: Boolean) {
    val nav = LocalNav.current
    val d = rememberInsights(st) ?: return InsightsLoading()
    InsightsHome(d, onOpenSection = { nav.go("insights/" + it.name) }, onOpenLaws = { nav.go("insights/laws") }, dark = dark,
        contentPadding = PaddingValues(bottom = 12.dp))
}

/** Step two: one section on its own screen. System back and the arrow both return to the menu. */
@Composable
private fun InsightsSectionView(st: ShieldState, key: String) {
    val nav = LocalNav.current
    val es by Engine.state.collectAsState()
    val section = InsightsSection.entries.firstOrNull { it.name == key } ?: InsightsSection.OVERVIEW
    Column(Modifier.fillMaxSize().background(Et.c.bg).statusBarsPadding()) {
        val d = rememberInsights(st) ?: return@Column InsightsLoading()
        InsightsSectionScreen(d, section, onOpen = { insightsDest(nav, it) }, onBack = nav.back, dark = isDark(es.theme),
            contentPadding = PaddingValues(bottom = 12.dp), modifier = Modifier.navigationBarsPadding())
    }
}

/** Laws: per-law readiness, reached from the Insights menu. */
@Composable
private fun LawsView(st: ShieldState) {
    val nav = LocalNav.current
    val es by Engine.state.collectAsState()
    Column(Modifier.fillMaxSize().background(Et.c.bg)) {
        ai.extratunnel.phone.ui.kit.TopBar("Law readiness", onBack = nav.back)
        ComplianceScreen(
            // Demo mode shows the same sample phone as Insights; otherwise this phone's own checks.
            if (st.toggles?.demo == true) remember { ai.extratunnel.insights.model.SampleData.generate().checks } else InsightsBridge.checks(st),
            onFix = { id -> nav.go(checkRoute(id)) }, dark = isDark(es.theme),
            contentPadding = PaddingValues(bottom = 12.dp), modifier = Modifier.weight(1f).navigationBarsPadding())
    }
}

/** Five tabs with the site's icons: the chosen one in orange with a small orange bar above it, the rest muted. */
@Composable
private fun BottomBar(tab: String, setTab: (String) -> Unit) {
    val c = Et.c
    Column(Modifier.fillMaxWidth().background(c.surface)) {
        Box(Modifier.fillMaxWidth().height(1.dp).background(c.line))
        Box(Modifier.fillMaxWidth().navigationBarsPadding().height(68.dp)) {
            Row(Modifier.fillMaxSize()) {
                tabs.forEach { (key, label) ->
                    val sel = key == tab
                    val tint by androidx.compose.animation.animateColorAsState(if (sel) c.accent else c.muted, tween(220), label = "tint")
                    Column(
                        Modifier.weight(1f).fillMaxSize().clickable(remember { MutableInteractionSource() }, null, role = androidx.compose.ui.semantics.Role.Tab) { setTab(key) },
                        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = androidx.compose.foundation.layout.Arrangement.Center,
                    ) {
                        Icon(tabIcon(key), null, tint = tint, modifier = Modifier.size(23.dp))
                        Spacer(Modifier.height(4.dp))
                        Text(label, color = if (sel) c.ink else c.muted, style = MaterialTheme.typography.labelSmall, maxLines = 1)
                    }
                }
            }
        }
    }
}
