// SPDX-License-Identifier: AGPL-3.0-only
// SPDX-FileCopyrightText: 2026 ExtraTunnel (Someet Shende, Shivansh Dwivedi)
package ai.extratunnel.phone.ui.kit

import ai.extratunnel.phone.ui.Et
import ai.extratunnel.phone.ui.EtEase
import ai.extratunnel.phone.ui.icons.EtIcons
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay

/** One undoable change: what happened, in a few words, and how to put it back. */
class UndoMessage(val text: String, val undo: (() -> Unit)?, val id: Long = System.nanoTime())

/** Every block, unblock, removal or switch-off goes through here so it can be taken back from the snackbar. */
class UndoController {
    var current by mutableStateOf<UndoMessage?>(null)
        private set

    fun show(text: String, undo: (() -> Unit)? = null) { current = UndoMessage(text, undo) }
    fun dismiss() { current = null }
}

val LocalUndo = staticCompositionLocalOf { UndoController() }

/** The snackbar: an ink pill above the tab bar with the change on the left and an orange Undo on the right. */
@Composable
fun UndoHost(ctrl: UndoController, modifier: Modifier = Modifier) {
    val c = Et.c
    val haptic = LocalHapticFeedback.current
    val msg = ctrl.current
    var shown by remember { mutableStateOf<UndoMessage?>(null) }
    if (msg != null) shown = msg
    LaunchedEffect(msg?.id) { if (msg != null) { delay(if (msg.undo != null) 5000 else 2800); if (ctrl.current?.id == msg.id) ctrl.dismiss() } }
    AnimatedVisibility(
        msg != null, modifier,
        enter = slideInVertically(tween(260, easing = EtEase)) { it } + fadeIn(tween(200)),
        exit = slideOutVertically(tween(220)) { it } + fadeOut(tween(180)),
    ) {
        val m = shown ?: return@AnimatedVisibility
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 8.dp).shadow(10.dp, RoundedCornerShape(18.dp))
                .clip(RoundedCornerShape(18.dp)).background(c.ink).heightIn(min = 52.dp).padding(start = 18.dp, end = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            EtIcon(EtIcons.Check, tint = c.bg, size = 18.dp)
            Spacer(Modifier.width(10.dp))
            Text(m.text, color = c.bg, style = MaterialTheme.typography.bodyMedium, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
            if (m.undo != null) {
                Box(
                    Modifier.heightIn(min = 44.dp).clip(RoundedCornerShape(99.dp)).clickable {
                        haptic.performHapticFeedback(HapticFeedbackType.ContextClick); m.undo.invoke(); ctrl.dismiss()
                    }.padding(horizontal = 14.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        EtIcon(EtIcons.Undo, tint = c.accent, size = 16.dp)
                        Spacer(Modifier.width(6.dp))
                        Text("Undo", color = c.accent, style = MaterialTheme.typography.labelLarge)
                    }
                }
            } else Spacer(Modifier.width(12.dp))
        }
    }
}
