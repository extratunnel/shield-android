// SPDX-License-Identifier: AGPL-3.0-only
// SPDX-FileCopyrightText: 2026 ExtraTunnel (Someet Shende, Shivansh Dwivedi)
package ai.extratunnel.phone.ui.screens

import ai.extratunnel.phone.cloud.Auth
import ai.extratunnel.phone.guard.Phones
import ai.extratunnel.phone.shield.Shield
import ai.extratunnel.phone.ui.Et
import ai.extratunnel.phone.ui.EtEase
import ai.extratunnel.phone.ui.icons.EtIcons
import ai.extratunnel.phone.ui.kit.BigButton
import ai.extratunnel.phone.ui.kit.EtIcon
import ai.extratunnel.phone.ui.kit.IconTile
import ai.extratunnel.phone.ui.kit.Pill
import ai.extratunnel.phone.ui.kit.pressable
import android.app.Activity
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.autofill.ContentType
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentType
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.google.android.gms.auth.api.phone.SmsRetriever
import com.google.android.gms.common.api.CommonStatusCodes
import com.google.android.gms.common.api.Status
import io.michaelrocks.libphonenumber.android.PhoneNumberUtil
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.util.Locale

// ---- splash ----------------------------------------------------------------------------------------------------

/** The brand mark assembling itself: brackets open, the orange square drops in, the name fades up. */
@Composable
fun Splash(onDone: () -> Unit) {
    val c = Et.c
    val open = remember { Animatable(0f) }
    val sq = remember { Animatable(0f) }
    val word = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        launch { open.animateTo(1f, tween(650, easing = FastOutSlowInEasing)) }
        delay(380)
        launch { sq.animateTo(1f, spring(Spring.DampingRatioMediumBouncy, Spring.StiffnessLow)) }
        delay(300)
        word.animateTo(1f, tween(500))
        delay(450)
        onDone()
    }
    Box(Modifier.fillMaxSize().background(c.bg), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Canvas(Modifier.size(112.dp)) {
                val u = size.width / 32f
                val dx = (1f - open.value) * 4 * u
                val p = Path().apply {
                    moveTo(12 * u + dx, 7.5f * u); lineTo(6 * u + dx, 7.5f * u); lineTo(6 * u + dx, 24.5f * u); lineTo(12 * u + dx, 24.5f * u)
                    moveTo(20 * u - dx, 7.5f * u); lineTo(26 * u - dx, 7.5f * u); lineTo(26 * u - dx, 24.5f * u); lineTo(20 * u - dx, 24.5f * u)
                }
                drawPath(p, c.ink.copy(alpha = open.value), style = Stroke(width = 3 * u, join = StrokeJoin.Miter, cap = StrokeCap.Butt))
                val s = 6 * u * sq.value
                drawRect(c.accent, topLeft = Offset(16 * u - s / 2, 16 * u - s / 2), size = Size(s, s))
            }
            Spacer(Modifier.height(18.dp))
            Text("ExtraTunnel", style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.SemiBold),
                modifier = Modifier.alpha(word.value))
            Spacer(Modifier.height(4.dp))
            Text("Security checks run on your phone", color = c.muted, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.alpha(word.value))
        }
    }
}

// ---- welcome -------------------------------------------------------------------------------------------------

/**
 * The first screen: start without an account (the main button) or sign in with a phone number (optional). Every
 * shield works without an account; an account only lets a laptop or a family console see this phone's score.
 */
@Composable
fun WelcomeStep(onStart: () -> Unit, onSignIn: () -> Unit) {
    val c = Et.c
    Column(Modifier.fillMaxSize().background(c.bg).statusBarsPadding().navigationBarsPadding()) {
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 24.dp)) {
            Spacer(Modifier.height(56.dp))
            IconTile(EtIcons.Shield, size = 52.dp)
            Spacer(Modifier.height(26.dp))
            Text("Welcome", color = c.raw, style = MaterialTheme.typography.labelLarge)
            Spacer(Modifier.height(8.dp))
            Text("Protect\nthis phone", style = MaterialTheme.typography.displayMedium.copy(fontSize = 40.sp, lineHeight = 44.sp))
            Spacer(Modifier.height(12.dp))
            Text("No account needed. Sign-in is optional: an account lets a laptop see this phone's score. Everything else works without one.",
                color = c.muted, style = MaterialTheme.typography.bodyLarge.copy(fontSize = 17.sp, lineHeight = 25.sp))
            Spacer(Modifier.height(24.dp))
            Text("Security checks run on this phone. A few things use the internet, and Settings lists each one.",
                color = c.dim, style = MaterialTheme.typography.bodySmall)
        }
        Column(Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 14.dp)) {
            BigButton("Start without an account", Modifier.fillMaxWidth()) { onStart() }
            Spacer(Modifier.height(4.dp))
            ai.extratunnel.phone.ui.QuietButton("Sign in with my number (optional)", Modifier.fillMaxWidth(), color = Et.c.ink) { onSignIn() }
            if (Shield.demoAllowed) DemoSwitchRow()
        }
    }
}

// ---- shared step layout ----------------------------------------------------------------------------------------

/**
 * Every sign-in step: a back arrow and a thin progress line, a small icon tile, an orange eyebrow, a big headline at
 * weight 500, one muted line, the step's fields, and one orange pill at the bottom. Lots of paper around it, like the site.
 */
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
fun StepScaffold(
    step: Int,
    total: Int,
    icon: ImageVector,
    eyebrow: String,
    title: String,
    subtitle: String,
    onBack: (() -> Unit)?,
    error: String?,
    banner: String? = null,
    bottom: @Composable ColumnScope.() -> Unit,
    content: @Composable ColumnScope.() -> Unit,
) {
    val c = Et.c
    Column(Modifier.fillMaxSize().background(c.bg).statusBarsPadding().navigationBarsPadding().imePadding()) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(48.dp).clip(CircleShape).then(if (onBack != null) Modifier.clickable(onClick = onBack) else Modifier), contentAlignment = Alignment.Center) {
                if (onBack != null) EtIcon(EtIcons.Back, contentDescription = "Back")
            }
            Spacer(Modifier.weight(1f))
            ai.extratunnel.phone.ui.Mark(26.dp)
            Spacer(Modifier.weight(1f))
            Text("${step + 1}/$total", color = c.muted, style = MaterialTheme.typography.labelMedium, modifier = Modifier.width(48.dp), textAlign = TextAlign.Center)
        }
        // A thin progress line, ink on a hairline track.
        val prog = remember { Animatable(step / total.toFloat()) }
        LaunchedEffect(step) { prog.animateTo((step + 1) / total.toFloat(), tween(500, easing = EtEase)) }
        Box(Modifier.fillMaxWidth().padding(horizontal = 24.dp).height(3.dp).clip(CircleShape).background(c.surface2)) {
            Box(Modifier.fillMaxWidth(prog.value).height(3.dp).clip(CircleShape).background(c.ink))
        }
        if (banner != null) {
            Row(Modifier.fillMaxWidth().padding(start = 24.dp, end = 24.dp, top = 14.dp).clip(RoundedCornerShape(14.dp)).background(c.surface2).padding(horizontal = 14.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(7.dp).clip(CircleShape).background(c.accent)); Spacer(Modifier.width(10.dp))
                Text(banner, color = c.ink, style = MaterialTheme.typography.labelLarge)
            }
        }
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 24.dp)) {
            // With the keyboard up the tile steps aside so the field and its hint stay in view.
            androidx.compose.animation.AnimatedVisibility(!WindowInsets.isImeVisible) {
                Column {
                    Spacer(Modifier.height(40.dp))
                    IconTile(icon, size = 52.dp)
                    Spacer(Modifier.height(26.dp))
                }
            }
            if (WindowInsets.isImeVisible) Spacer(Modifier.height(28.dp))
            Text(eyebrow, color = c.raw, style = MaterialTheme.typography.labelLarge)
            Spacer(Modifier.height(8.dp))
            Text(title, style = MaterialTheme.typography.displayMedium.copy(fontSize = 40.sp, lineHeight = 44.sp))
            Spacer(Modifier.height(12.dp))
            Text(subtitle, color = c.muted, style = MaterialTheme.typography.bodyLarge.copy(fontSize = 17.sp, lineHeight = 25.sp))
            Spacer(Modifier.height(32.dp))
            content()
            AnimatedVisibility(error != null, enter = fadeIn() + slideInVertically { -it / 3 }) {
                Row(Modifier.padding(top = 14.dp), verticalAlignment = Alignment.Top) {
                    EtIcon(EtIcons.Alert, tint = c.raw, size = 18.dp); Spacer(Modifier.width(8.dp))
                    Text(error ?: "", color = c.raw, style = MaterialTheme.typography.bodyMedium)
                }
            }
            Spacer(Modifier.height(16.dp))
        }
        Column(Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 14.dp), content = bottom)
    }
}

@Composable
fun Field(
    value: String,
    onChange: (String) -> Unit,
    placeholder: String,
    icon: ImageVector? = null,
    keyboard: KeyboardOptions = KeyboardOptions.Default,
    onDone: () -> Unit = {},
    modifier: Modifier = Modifier,
    focus: FocusRequester? = null,
    leading: @Composable (() -> Unit)? = null,
) {
    val c = Et.c
    Row(
        modifier.fillMaxWidth().height(58.dp).clip(RoundedCornerShape(16.dp)).background(c.surface).border(1.dp, c.line2, RoundedCornerShape(16.dp))
            .padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (leading != null) { leading(); Spacer(Modifier.width(10.dp)) }
        else if (icon != null) { EtIcon(icon, tint = c.muted, size = 20.dp); Spacer(Modifier.width(12.dp)) }
        Box(Modifier.weight(1f)) {
            if (value.isEmpty()) Text(placeholder, color = c.dim, style = MaterialTheme.typography.bodyLarge.copy(fontSize = 18.sp))
            BasicTextField(
                value, onChange, singleLine = true,
                textStyle = MaterialTheme.typography.bodyLarge.copy(fontSize = 18.sp, color = c.ink),
                cursorBrush = SolidColor(c.accent), keyboardOptions = keyboard, keyboardActions = KeyboardActions(onDone = { onDone() }, onGo = { onDone() }, onNext = { onDone() }),
                modifier = Modifier.fillMaxWidth().then(if (focus != null) Modifier.focusRequester(focus) else Modifier),
            )
        }
    }
}

// ---- phone -----------------------------------------------------------------------------------------------------

data class Country(val region: String, val code: Int, val name: String) {
    val flag: String get() = region.uppercase().map { Character.toChars(0x1F1E6 + (it - 'A')).concatToString() }.joinToString("")
}

fun countries(util: PhoneNumberUtil): List<Country> = util.supportedRegions.map {
    Country(it, util.getCountryCodeForRegion(it), Locale("", it).getDisplayCountry(Locale.getDefault()))
}.sortedBy { it.name }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PhoneStep(onBack: (() -> Unit)?, onSent: (e164: String, challenge: String, devCode: String?) -> Unit, onSkip: (() -> Unit)? = null) {
    val c = Et.c
    val ctx = LocalContext.current
    val util = remember { Phones.util(ctx) }
    val all = remember { countries(util) }
    var region by rememberSaveable { mutableStateOf(Phones.region(ctx)) }
    val country = all.firstOrNull { it.region == region } ?: all.first { it.region == "US" }
    var number by rememberSaveable { mutableStateOf("") }
    var picking by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()
    val focus = remember { FocusRequester() }
    val parsed = remember(number, region) { runCatching { util.parse(number, region) }.getOrNull() }
    // The server is the judge: send anything libphonenumber calls possible (test and new ranges included).
    val known = parsed != null && util.isValidNumber(parsed)
    val valid = parsed != null && (known || util.isPossibleNumber(parsed))
    LaunchedEffect(Unit) { delay(300); runCatching { focus.requestFocus() } }

    fun send() {
        if (!valid || busy) return
        val e164 = util.format(parsed, PhoneNumberUtil.PhoneNumberFormat.E164)
        busy = true; error = null
        scope.launch {
            try {
                val r = Auth.start(e164)
                onSent(e164, r.challengeId, r.devCode)
            } catch (e: Auth.Problem) {
                error = e.message + if (e.notLive) " You can use the app without an account instead." else ""
            } catch (e: Exception) {
                error = "Couldn't reach ExtraTunnel. Check your connection and try again, or use the app without an account."
            } finally { busy = false }
        }
    }

    StepScaffold(0, 4, EtIcons.Phone, "Sign in (optional)", "Your number", "We'll text you a 6-digit code. Sign-in by text isn't on in every country yet.", onBack, error,
        bottom = {
            BigButton("Send code", Modifier.fillMaxWidth(), enabled = valid, busy = busy) { send() }
            if (onSkip != null) ai.extratunnel.phone.ui.QuietButton("Use without an account", Modifier.fillMaxWidth(), color = Et.c.ink) { onSkip() }
        }) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Row(
                Modifier.height(58.dp).pressable { picking = true }.clip(RoundedCornerShape(16.dp)).background(c.surface)
                    .border(1.dp, c.line2, RoundedCornerShape(16.dp)).padding(start = 14.dp, end = 10.dp)
                    .semantics { contentDescription = "Country ${country.name}, +${country.code}. Change" },
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(country.flag, fontSize = 22.sp)
                Spacer(Modifier.width(8.dp))
                Text("+${country.code}", style = MaterialTheme.typography.bodyLarge.copy(fontSize = 18.sp))
                Spacer(Modifier.width(4.dp))
                EtIcon(EtIcons.Chevdown, tint = c.muted, size = 18.dp)
            }
            Spacer(Modifier.width(10.dp))
            Field(number, { v -> number = v.filter { it.isDigit() || it == ' ' || it == '-' }.take(18) }, "Phone number",
                keyboard = KeyboardOptions(keyboardType = KeyboardType.Phone, imeAction = ImeAction.Go), onDone = { send() },
                focus = focus, modifier = Modifier.weight(1f))
        }
        Spacer(Modifier.height(10.dp))
        Row(Modifier.height(30.dp), verticalAlignment = Alignment.CenterVertically) {
            if (number.isNotBlank()) Pill(when { known -> "Valid ${country.name} number"; valid -> "Looks complete"; else -> "Keep typing…" },
                if (known) c.ink else c.muted, c.surface2, dot = if (known) c.ok else null)
        }
    }

    if (picking) {
        val sheet = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        var q by remember { mutableStateOf("") }
        ModalBottomSheet(onDismissRequest = { picking = false }, sheetState = sheet, containerColor = c.bg, dragHandle = {
            Box(Modifier.padding(top = 10.dp, bottom = 6.dp).size(width = 36.dp, height = 4.dp).clip(CircleShape).background(c.line2))
        }) {
            Column(Modifier.padding(horizontal = 20.dp)) {
                Text("Country", style = MaterialTheme.typography.headlineSmall, modifier = Modifier.padding(top = 6.dp, bottom = 12.dp))
                Field(q, { q = it }, "Search countries or +code", EtIcons.Search)
                Spacer(Modifier.height(8.dp))
                val list = all.filter { q.isBlank() || it.name.contains(q, true) || "+${it.code}".contains(q) || it.region.equals(q, true) }
                // The phone's own country and its neighbours by dialling code first, then A to Z.
                val mine = all.firstOrNull { it.region == Phones.region(ctx) }
                LazyColumn(Modifier.fillMaxWidth().height(520.dp)) {
                    if (q.isBlank() && mine != null) {
                        item { Text("Suggested", color = c.muted, style = MaterialTheme.typography.labelMedium, modifier = Modifier.padding(start = 8.dp, top = 6.dp, bottom = 4.dp)) }
                        item(key = "mine") { CountryRow(mine, mine.region == region) { region = mine.region; picking = false } }
                        item { Text("All countries", color = c.muted, style = MaterialTheme.typography.labelMedium, modifier = Modifier.padding(start = 8.dp, top = 14.dp, bottom = 4.dp)) }
                    }
                    items(list, key = { it.region }) { ct -> CountryRow(ct, ct.region == region) { region = ct.region; picking = false } }
                    if (list.isEmpty()) item { Text("No country matches \"$q\".", color = c.muted, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(16.dp)) }
                }
            }
        }
    }
}

@Composable
private fun CountryRow(ct: Country, selected: Boolean, onClick: () -> Unit) {
    val c = Et.c
    Row(
        Modifier.fillMaxWidth().height(56.dp).clip(RoundedCornerShape(14.dp)).background(if (selected) c.surface else Color.Transparent)
            .clickable(onClick = onClick).padding(horizontal = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(36.dp).clip(RoundedCornerShape(10.dp)).background(c.surface2), contentAlignment = Alignment.Center) { Text(ct.flag, fontSize = 20.sp) }
        Spacer(Modifier.width(14.dp))
        Text(ct.name, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f), maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
        Text("+${ct.code}", color = c.muted, style = MaterialTheme.typography.bodyMedium)
        if (selected) { Spacer(Modifier.width(10.dp)); EtIcon(EtIcons.Check, tint = c.accent, size = 18.dp) }
    }
}

@Composable
fun DemoSwitchRow() {
    val c = Et.c
    var on by remember { mutableStateOf(Shield.demo) }
    Row(Modifier.fillMaxWidth().padding(top = 12.dp).clip(RoundedCornerShape(16.dp)).border(1.dp, c.line, RoundedCornerShape(16.dp))
        .clickable { on = !on; Shield.setDemo(on) }.padding(start = 16.dp, end = 6.dp, top = 6.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text("Offline demo mode", color = c.ink, style = MaterialTheme.typography.labelLarge)
            Text("Demo build only. Sample data, marked Demo. Code 123456.", color = c.muted, style = MaterialTheme.typography.bodySmall)
        }
        ai.extratunnel.phone.ui.kit.EtSwitch(on, { on = it; Shield.setDemo(it) }, label = "Demo mode")
    }
}

// ---- code boxes ------------------------------------------------------------------------------------------------

/** Six boxes over one hidden field: typing, pasting and SMS autofill all land in the same place. */
@Composable
fun CodeBoxes(code: String, onChange: (String) -> Unit, focus: FocusRequester, error: Boolean) {
    val c = Et.c
    var tfv by remember { mutableStateOf(TextFieldValue(code)) }
    LaunchedEffect(code) { if (code != tfv.text) tfv = TextFieldValue(code, TextRange(code.length)) }
    Box {
        BasicTextField(
            tfv,
            { v -> val d = v.text.filter { it.isDigit() }.take(6); tfv = TextFieldValue(d, TextRange(d.length)); onChange(d) },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
            modifier = Modifier.focusRequester(focus).alpha(0.01f).size(1.dp).semantics { contentType = ContentType.SmsOtpCode },
        )
        Row(Modifier.fillMaxWidth().clickable { runCatching { focus.requestFocus() } }, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            repeat(6) { i ->
                val ch = code.getOrNull(i)
                val active = i == code.length
                val pop = remember { Animatable(1f) }
                LaunchedEffect(ch) { if (ch != null) { pop.snapTo(1.12f); pop.animateTo(1f, spring(Spring.DampingRatioMediumBouncy)) } }
                Box(
                    Modifier.weight(1f).height(64.dp).scale(pop.value).clip(RoundedCornerShape(14.dp)).background(c.surface)
                        .border(if (active || error) 1.5.dp else 1.dp, when { error -> c.accent; active -> c.ink; ch != null -> c.line2; else -> c.line }, RoundedCornerShape(14.dp)),
                    contentAlignment = Alignment.Center,
                ) {
                    if (ch != null) Text(ch.toString(), style = MaterialTheme.typography.headlineMedium)
                    else if (active) Box(Modifier.size(width = 2.dp, height = 24.dp).background(c.accent))
                }
            }
        }
    }
}

/** Listens for the sign-in SMS with the SMS User Consent API: Android asks "allow ExtraTunnel to read this one message?". */
@Composable
fun SmsConsent(onCode: (String) -> Unit) {
    val ctx = LocalContext.current
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { r ->
        if (r.resultCode == Activity.RESULT_OK) {
            val msg = r.data?.getStringExtra(SmsRetriever.EXTRA_SMS_MESSAGE) ?: return@rememberLauncherForActivityResult
            Regex("""\b(\d{6})\b""").find(msg)?.groupValues?.get(1)?.let(onCode)
        }
    }
    DisposableEffect(Unit) {
        runCatching { SmsRetriever.getClient(ctx).startSmsUserConsent(null) }
        val rx = object : BroadcastReceiver() {
            override fun onReceive(context: Context, intent: Intent) {
                if (intent.action != SmsRetriever.SMS_RETRIEVED_ACTION) return
                val extras = intent.extras ?: return
                @Suppress("DEPRECATION")
                val status = extras.get(SmsRetriever.EXTRA_STATUS) as? Status ?: return
                if (status.statusCode == CommonStatusCodes.SUCCESS) {
                    @Suppress("DEPRECATION")
                    val consent = extras.getParcelable<Intent>(SmsRetriever.EXTRA_CONSENT_INTENT) ?: return
                    runCatching { launcher.launch(consent) }
                }
            }
        }
        val filter = IntentFilter(SmsRetriever.SMS_RETRIEVED_ACTION)
        runCatching { ctx.registerReceiver(rx, filter, SmsRetriever.SEND_PERMISSION, null, Context.RECEIVER_EXPORTED) }
        onDispose { runCatching { ctx.unregisterReceiver(rx) } }
    }
}

@Composable
fun CodeStep(
    step: Int,
    icon: ImageVector,
    title: String,
    subtitle: String,
    devCode: String?,
    listenSms: Boolean,
    onBack: () -> Unit,
    onResend: suspend () -> String?,
    onSubmit: suspend (String) -> Unit,
) {
    val c = Et.c
    var code by rememberSaveable { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var dev by remember { mutableStateOf(devCode) }
    var wait by remember { mutableIntStateOf(30) }
    val focus = remember { FocusRequester() }
    val scope = rememberCoroutineScope()
    LaunchedEffect(Unit) { delay(300); runCatching { focus.requestFocus() } }
    LaunchedEffect(wait) { if (wait > 0) { delay(1000); wait-- } }
    if (listenSms) SmsConsent { code = it }

    fun submit(v: String) {
        if (v.length != 6 || busy) return
        busy = true; error = null
        scope.launch {
            try { onSubmit(v) } catch (e: Auth.Problem) { error = e.message; code = "" } finally { busy = false }
        }
    }
    LaunchedEffect(code) { if (code.length == 6) submit(code) }

    StepScaffold(step, 4, icon, if (step == 1) "Check your phone" else "Last step", title, subtitle, onBack, error,
        banner = dev?.let { (if (Shield.demo) "Demo mode · " else "Test number · ") + "code $it" },
        bottom = {
            BigButton("Continue", Modifier.fillMaxWidth(), enabled = code.length == 6, busy = busy) { submit(code) }
            Spacer(Modifier.height(6.dp))
            Text(
                if (wait > 0) "Send a new code in 0:${"%02d".format(wait)}" else "Send a new code",
                color = if (wait > 0) c.muted else c.ink, style = MaterialTheme.typography.labelLarge,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(99.dp))
                    .clickable(enabled = wait == 0) { scope.launch { wait = 30; error = null; runCatching { dev = onResend() ?: dev }.onFailure { error = it.message } } }.padding(14.dp),
            )
        }) {
        CodeBoxes(code, { code = it; error = null }, focus, error != null)
    }
}

// ---- profile ---------------------------------------------------------------------------------------------------

@Composable
fun ProfileStep(onBack: () -> Unit, onSaved: (name: String, email: String, devCode: String?) -> Unit) {
    val c = Et.c
    var name by rememberSaveable { mutableStateOf(Shield.prefs.name ?: "") }
    var email by rememberSaveable { mutableStateOf(Shield.prefs.email ?: "") }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()
    val nameFocus = remember { FocusRequester() }
    val emailFocus = remember { FocusRequester() }
    LaunchedEffect(Unit) { delay(350); runCatching { nameFocus.requestFocus() } }
    val ok = name.trim().length >= 2 && Regex("^[^@\\s]+@[^@\\s]+\\.[^@\\s]{2,}$").matches(email.trim())
    fun save() {
        if (!ok || busy) return
        busy = true; error = null
        scope.launch {
            try { val dev = Auth.profile(name.trim(), email.trim()); onSaved(name.trim(), email.trim(), dev) }
            catch (e: Auth.Problem) { error = e.message } finally { busy = false }
        }
    }
    StepScaffold(2, 4, EtIcons.User, "About you", "Who's this for?", "Your name goes on reports you share. Your email is how we reach you about your account.", onBack, error,
        bottom = { BigButton("Continue", Modifier.fillMaxWidth(), enabled = ok, busy = busy) { save() } }) {
        Field(name, { name = it.take(60) }, "Full name", EtIcons.User,
            KeyboardOptions(capitalization = KeyboardCapitalization.Words, imeAction = ImeAction.Next),
            onDone = { runCatching { emailFocus.requestFocus() } }, focus = nameFocus)
        Spacer(Modifier.height(12.dp))
        Field(email, { email = it.trim().take(120) }, "Email", EtIcons.Mail,
            KeyboardOptions(keyboardType = KeyboardType.Email, imeAction = ImeAction.Go), onDone = { save() }, focus = emailFocus)
    }
}

val SmsIcon get() = EtIcons.Sms
val EmailIcon get() = EtIcons.Mail
