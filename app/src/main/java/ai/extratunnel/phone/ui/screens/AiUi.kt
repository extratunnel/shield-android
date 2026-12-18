// SPDX-License-Identifier: AGPL-3.0-only
// SPDX-FileCopyrightText: 2026 ExtraTunnel (Someet Shende, Shivansh Dwivedi)
package ai.extratunnel.phone.ui.screens

import ai.extratunnel.phone.ai.AiLogos
import ai.extratunnel.phone.ai.AiService
import ai.extratunnel.phone.ai.AiServices
import ai.extratunnel.phone.seal.SealResult
import ai.extratunnel.phone.ui.Et
import ai.extratunnel.phone.ui.icons.EtIcons
import ai.extratunnel.phone.ui.kit.EtIcon
import ai.extratunnel.phone.ui.kit.IconTile
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.drawable.Drawable
import android.net.Uri
import android.os.Build
import android.os.PersistableBundle
import android.util.LruCache
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.graphics.drawable.toBitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * An AI service's tile: the site's ink icon tile with the service's own logo (one colour, from Simple Icons) or,
 * when it has none, its wordmark letters. [needsYou] turns it orange.
 */
@Composable
fun ServiceTile(serviceId: String, size: Dp = 40.dp, needsYou: Boolean = false) {
    val c = Et.c
    val svc = AiServices[serviceId]
    val logo = AiLogos.of(serviceId)
    val fill = if (needsYou) c.accent else c.tile
    val glyph = if (needsYou) androidx.compose.ui.graphics.Color.White else c.onTile
    Box(Modifier.size(size).clip(RoundedCornerShape(size * .25f)).background(fill), contentAlignment = Alignment.Center) {
        if (logo != null) Icon(logo, svc?.name, tint = glyph, modifier = Modifier.size(size * .5f))
        else Text(svc?.mark ?: "AI", color = glyph, style = MaterialTheme.typography.labelLarge.copy(
            fontWeight = FontWeight.SemiBold, fontSize = (size.value * (if ((svc?.mark?.length ?: 2) > 2) .26f else .34f)).sp, letterSpacing = (-0.3).sp), maxLines = 1)
    }
}

private val iconCache = LruCache<String, ImageBitmap>(64)

/** An installed app's real icon, or null when Android can't give one. */
@Suppress("DEPRECATION")
suspend fun appIcon(ctx: Context, pkg: String): ImageBitmap? {
    iconCache.get(pkg)?.let { return it }
    return withContext(Dispatchers.IO) {
        runCatching {
            val d: Drawable = ctx.packageManager.getApplicationIcon(pkg)
            d.toBitmap(96, 96).asImageBitmap().also { iconCache.put(pkg, it) }
        }.getOrNull()
    }
}

/** The app's own icon, rounded like the tiles, with a fallback tile for an unknown app. [badge] adds a small dot. */
@Composable
fun AppIcon(pkg: String?, size: Dp = 40.dp, fallback: ImageVector = EtIcons.Apps) {
    val ctx = LocalContext.current
    val bmp by produceState<ImageBitmap?>(null, pkg) { value = pkg?.let { appIcon(ctx, it) } }
    val b = bmp
    if (b != null) Image(b, null, Modifier.size(size).clip(RoundedCornerShape(size * .25f)))
    else IconTile(fallback, size = size)
}

/** An app icon with the AI service's tile tucked under its corner: who talked to whom, at a glance. */
@Composable
fun AppAndService(pkg: String?, serviceId: String, size: Dp = 42.dp) {
    val c = Et.c
    Box(Modifier.size(size + 6.dp)) {
        AppIcon(pkg, size)
        Box(Modifier.align(Alignment.BottomEnd).offset(4.dp, 4.dp).clip(RoundedCornerShape(size * .2f)).background(c.surface).padding(2.dp)) {
            ServiceTile(serviceId, size * .5f)
        }
    }
}

/** The original text with each private detail on the soft orange fill, so the person sees what will be sealed. */
fun highlightOriginal(r: SealResult, fill: androidx.compose.ui.graphics.Color, ink: androidx.compose.ui.graphics.Color): AnnotatedString = buildAnnotatedString {
    var i = 0
    r.items.forEach { s ->
        append(r.input.substring(i, s.finding.start))
        withStyle(SpanStyle(background = fill, color = ink, fontWeight = FontWeight.Medium)) { append(s.original) }
        i = s.finding.end
    }
    append(r.input.substring(i))
}

/** The sealed text with each stand-in in ink on surface-2. */
fun highlightSealed(r: SealResult, fill: androidx.compose.ui.graphics.Color, ink: androidx.compose.ui.graphics.Color): AnnotatedString = buildAnnotatedString {
    var i = 0
    r.items.forEach { s ->
        append(r.text.substring(i, s.outStart))
        withStyle(SpanStyle(background = fill, color = ink, fontWeight = FontWeight.SemiBold)) { append(r.text.substring(s.outStart, s.outEnd)) }
        i = s.outEnd
    }
    append(r.text.substring(i))
}

/** Copies [text], marked sensitive so Android 13+ hides it in the clipboard preview. */
fun copyText(ctx: Context, label: String, text: String, sensitive: Boolean = false) {
    val cm = ctx.getSystemService(ClipboardManager::class.java)
    val clip = ClipData.newPlainText(label, text)
    if (sensitive && Build.VERSION.SDK_INT >= 33) clip.description.extras = PersistableBundle().apply { putBoolean("android.content.extra.IS_SENSITIVE", true) }
    cm.setPrimaryClip(clip)
}

/** Sends [text] to the service's Android app when it's installed, else opens its website (text copied first). */
fun openIn(ctx: Context, svc: AiService, text: String): String {
    val pm = ctx.packageManager
    val pkg = svc.apps.firstOrNull { p -> runCatching { pm.getLaunchIntentForPackage(p) != null }.getOrDefault(false) }
    if (pkg != null) {
        val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text).setPackage(pkg).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        if (runCatching { ctx.startActivity(send) }.isSuccess) return "Opened ${svc.name} with the sealed text"
        copyText(ctx, "Sealed text", text)
        pm.getLaunchIntentForPackage(pkg)?.let { runCatching { ctx.startActivity(it.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) } }
        return "Copied. Paste it into ${svc.name}"
    }
    copyText(ctx, "Sealed text", text)
    svc.web?.let { runCatching { ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(it)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) } }
    return "Copied. Paste it into ${svc.name}"
}

/** A small outlined pill with an icon, for Copy / Paste / Open in. */
@Composable
fun SmallPill(text: String, icon: ImageVector?, modifier: Modifier = Modifier, leading: (@Composable () -> Unit)? = null, onClick: () -> Unit) {
    val c = Et.c
    Row(modifier.heightIn(min = 40.dp).clip(RoundedCornerShape(99.dp)).border(1.dp, c.line2, RoundedCornerShape(99.dp))
        .clickable(onClick = onClick).padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        if (leading != null) { leading(); Spacer(Modifier.width(7.dp)) }
        else if (icon != null) { EtIcon(icon, size = 16.dp); Spacer(Modifier.width(6.dp)) }
        Text(text, style = MaterialTheme.typography.labelLarge, maxLines = 1)
    }
}

/** The services the seal pad offers to open. */
val openTargets: List<String> = listOf("openai", "anthropic", "gemini", "copilot", "perplexity")

/** A tiny round green dot (ok / on). */
@Composable
fun OkDot(size: Dp = 7.dp) = Box(Modifier.size(size).clip(CircleShape).background(Et.c.ok))
