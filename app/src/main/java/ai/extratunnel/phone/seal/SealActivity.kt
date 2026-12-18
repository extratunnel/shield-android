// SPDX-License-Identifier: AGPL-3.0-only
// SPDX-FileCopyrightText: 2026 ExtraTunnel (Someet Shende, Shivansh Dwivedi)
package ai.extratunnel.phone.seal

import ai.extratunnel.phone.core.Engine
import ai.extratunnel.phone.shield.Shield
import ai.extratunnel.phone.ui.Et
import ai.extratunnel.phone.ui.ExtraTunnelTheme
import ai.extratunnel.phone.ui.icons.EtIcons
import ai.extratunnel.phone.ui.icons.MoreIcons
import ai.extratunnel.phone.ui.kit.ButtonKind
import ai.extratunnel.phone.ui.kit.EtButton
import ai.extratunnel.phone.ui.kit.IconTile
import ai.extratunnel.phone.ui.kit.TileState
import ai.extratunnel.phone.ui.screens.copyText
import ai.extratunnel.phone.ui.screens.highlightOriginal
import ai.extratunnel.phone.ui.screens.highlightSealed
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp

/**
 * Sealing from any app, with no computer:
 *  - "Seal with ExtraTunnel" in the text-selection menu (ACTION_PROCESS_TEXT). In a text box the selection is
 *    replaced by the sealed text straight away; in read-only text a sheet shows it with Copy and Share.
 *  - "Restore with ExtraTunnel" (the RestoreText alias) puts the real details back into an answer, in a sheet.
 *  - "Seal & share" (the SealShare alias): text or a plain-text file shared in is sealed, then handed to the
 *    share sheet so it can go to an AI app.
 * Everything happens on the phone; the stand-in table stays in the encrypted vault ([SealStore]).
 */
class SealActivity : ComponentActivity() {
    private enum class Mode { SEAL, RESTORE, SHARE }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Engine.init(this)
        Shield.init(this)
        val i = intent
        val alias = i.component?.className ?: ""
        val mode = when {
            i.action == Intent.ACTION_PROCESS_TEXT && alias.endsWith("RestoreText") -> Mode.RESTORE
            i.action == Intent.ACTION_PROCESS_TEXT -> Mode.SEAL
            i.action == Intent.ACTION_SEND -> Mode.SHARE
            else -> { finish(); return }
        }
        val readOnly = i.getBooleanExtra(Intent.EXTRA_PROCESS_TEXT_READONLY, false)
        val caller = callingPackage ?: referrer?.takeIf { it.scheme == "android-app" }?.host
        val pkg = caller?.takeIf { it != packageName }
        val text = when (mode) {
            Mode.SHARE -> i.getCharSequenceExtra(Intent.EXTRA_TEXT)?.toString() ?: readShared(i)
            else -> i.getCharSequenceExtra(Intent.EXTRA_PROCESS_TEXT)?.toString()
        }
        if (text.isNullOrBlank()) {
            toast(if (mode == Mode.SHARE) "Nothing to seal: only text and plain-text files" else "Nothing selected")
            finish(); return
        }

        // A text box: swap the selection for the sealed text and get out of the way.
        if (mode == Mode.SEAL && !readOnly) {
            val r = SealStore.seal(this, text, "selected text", pkg)
            if (r.count == 0) { toast("Nothing private found"); setResult(RESULT_CANCELED) }
            else {
                toast("Sealed ${r.count} detail${if (r.count == 1) "" else "s"}")
                setResult(RESULT_OK, Intent().putExtra(Intent.EXTRA_PROCESS_TEXT, r.text))
            }
            finish(); return
        }

        enableEdgeToEdge(SystemBarStyle.auto(android.graphics.Color.TRANSPARENT, android.graphics.Color.TRANSPARENT))
        val seal = if (mode != Mode.RESTORE) SealStore.seal(this, text, if (mode == Mode.SHARE) "shared text" else "selected text", pkg) else null
        val restore = if (mode == Mode.RESTORE) SealStore.restore(this, text) else null
        setContent {
            val s by Engine.state.collectAsState()
            ExtraTunnelTheme(s.theme) {
                Sheet(onDismiss = { finish() }) {
                    when (mode) {
                        Mode.RESTORE -> RestoreBody(restore!!, editable = !readOnly)
                        else -> SealBody(seal!!, share = mode == Mode.SHARE)
                    }
                }
            }
        }
    }

    /** A plain-text file shared in (EXTRA_STREAM), up to 200 KB. */
    private fun readShared(i: Intent): String? {
        val uri: Uri = (if (Build.VERSION.SDK_INT >= 33) i.getParcelableExtra(Intent.EXTRA_STREAM, Uri::class.java)
            else @Suppress("DEPRECATION") i.getParcelableExtra(Intent.EXTRA_STREAM)) ?: return null
        return runCatching {
            contentResolver.openInputStream(uri)?.use { s ->
                val b = s.readNBytesCompat(200 * 1024)
                String(b, Charsets.UTF_8)
            }
        }.getOrNull()
    }

    private fun java.io.InputStream.readNBytesCompat(max: Int): ByteArray {
        val out = java.io.ByteArrayOutputStream()
        val buf = ByteArray(8192)
        while (out.size() < max) {
            val n = read(buf, 0, minOf(buf.size, max - out.size()))
            if (n <= 0) break
            out.write(buf, 0, n)
        }
        return out.toByteArray()
    }

    private fun toast(s: String) = Toast.makeText(applicationContext, s, Toast.LENGTH_SHORT).show()

    @Composable
    private fun SealBody(r: SealResult, share: Boolean) {
        val c = Et.c
        Header(MoreIcons.Seal, if (r.count == 0) "Nothing private found" else "Sealed ${r.count} detail${if (r.count == 1) "" else "s"}",
            if (r.count == 0) "This text has no details ExtraTunnel recognises." else r.summary().joinToString(" · ") { (k, n) -> if (n > 1) "$n $k" else k },
            needsYou = false)
        Spacer(Modifier.height(14.dp))
        if (r.count > 0) {
            Label("You picked")
            Text(highlightOriginal(r, c.rawBg, c.ink), style = MaterialTheme.typography.bodyMedium, maxLines = 6, overflow = TextOverflow.Ellipsis,
                modifier = Modifier.fillMaxWidth().padding(bottom = 12.dp))
            Label("What leaves the phone")
        }
        Text(highlightSealed(r, c.surface2, c.ink), style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.fillMaxWidth().heightIn(max = 260.dp).verticalScroll(rememberScrollState())
                .clip(RoundedCornerShape(12.dp)).border(1.dp, c.line, RoundedCornerShape(12.dp)).padding(12.dp))
        Spacer(Modifier.height(16.dp))
        if (share) {
            EtButton("Share sealed text", Modifier.fillMaxWidth(), ButtonKind.PRIMARY, icon = EtIcons.Send) {
                val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, r.text)
                startActivity(Intent.createChooser(send, "Send the sealed text").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                finish()
            }
            Spacer(Modifier.height(8.dp))
        }
        EtButton("Copy sealed text", Modifier.fillMaxWidth(), if (share) ButtonKind.SECONDARY else ButtonKind.DARK, icon = MoreIcons.Copy, height = 48.dp) {
            copyText(this@SealActivity, "Sealed text", r.text); toast("Copied"); finish()
        }
        Spacer(Modifier.height(10.dp))
        Text("Stand-ins stay matched to the real details in this phone's vault. Select the answer and tap Restore with ExtraTunnel to put them back.",
            color = c.dim, style = MaterialTheme.typography.bodySmall)
    }

    @Composable
    private fun RestoreBody(r: RestoreResult, editable: Boolean) {
        val c = Et.c
        Header(MoreIcons.Restore, if (r.restored > 0) "Put back ${r.restored} detail${if (r.restored == 1) "" else "s"}" else "Nothing to restore",
            if (r.restored > 0) "Only on this phone. Nothing was sent anywhere." else "This text has no stand-ins from this phone.", needsYou = false)
        Spacer(Modifier.height(14.dp))
        Text(r.text, style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.fillMaxWidth().heightIn(max = 320.dp).verticalScroll(rememberScrollState())
                .clip(RoundedCornerShape(12.dp)).border(1.dp, c.line, RoundedCornerShape(12.dp)).padding(12.dp))
        if (r.unknown.isNotEmpty()) {
            Spacer(Modifier.height(6.dp))
            Text("Not from this phone: ${r.unknown.take(4).joinToString()}", color = c.dim, style = MaterialTheme.typography.bodySmall)
        }
        Spacer(Modifier.height(16.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            EtButton("Copy", Modifier.weight(1f), ButtonKind.DARK, icon = MoreIcons.Copy, height = 48.dp) {
                copyText(this@SealActivity, "Restored answer", r.text, sensitive = true); toast("Copied"); finish()
            }
            if (editable && r.restored > 0) EtButton("Replace", Modifier.weight(1f), ButtonKind.SECONDARY, height = 48.dp) {
                setResult(RESULT_OK, Intent().putExtra(Intent.EXTRA_PROCESS_TEXT, r.text)); finish()
            }
        }
    }

    @Composable
    private fun Header(icon: androidx.compose.ui.graphics.vector.ImageVector, title: String, sub: String, needsYou: Boolean) {
        val c = Et.c
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconTile(icon, size = 44.dp, state = if (needsYou) TileState.NEEDS_YOU else TileState.NORMAL, dot = !needsYou)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleLarge)
                Text(sub, color = c.muted, style = MaterialTheme.typography.bodySmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
        }
    }

    @Composable
    private fun Label(s: String) = Text(s, color = Et.c.muted, style = MaterialTheme.typography.labelMedium, modifier = Modifier.padding(bottom = 6.dp))

    /** A bottom sheet over a dim scrim; tapping the scrim closes it. */
    @Composable
    private fun Sheet(onDismiss: () -> Unit, content: @Composable () -> Unit) {
        val c = Et.c
        var shown by remember { mutableStateOf(false) }
        LaunchedEffect(Unit) { shown = true }
        Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = .38f)).clickable(remember { MutableInteractionSource() }, null) { onDismiss() }) {
            AnimatedVisibility(shown, Modifier.align(Alignment.BottomCenter),
                enter = slideInVertically(tween(280)) { it / 3 } + fadeIn(tween(200))) {
                Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)).background(c.surface)
                    .clickable(remember { MutableInteractionSource() }, null) {}.navigationBarsPadding().padding(horizontal = 20.dp, vertical = 14.dp)) {
                    Box(Modifier.align(Alignment.CenterHorizontally).width(36.dp).height(4.dp).clip(RoundedCornerShape(99.dp)).background(c.line2))
                    Spacer(Modifier.height(16.dp))
                    content()
                    Spacer(Modifier.height(8.dp))
                }
            }
        }
    }
}
