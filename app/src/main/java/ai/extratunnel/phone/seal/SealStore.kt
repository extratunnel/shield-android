// SPDX-License-Identifier: AGPL-3.0-only
// SPDX-FileCopyrightText: 2026 ExtraTunnel (Someet Shende, Shivansh Dwivedi)
package ai.extratunnel.phone.seal

import ai.extratunnel.phone.ai.AiServices
import ai.extratunnel.phone.shield.Shield
import ai.extratunnel.phone.shield.ShieldId
import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Log
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.io.File
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * The vault on the phone: the stand-in table, encrypted with AES-256-GCM under a key that lives in the Android
 * Keystore (it never leaves the secure hardware where the phone has it). Nothing here is sent anywhere.
 * Every seal also adds to the counters and writes one signed receipt (which says what kinds were sealed, never
 * the details themselves).
 */
object SealStore {
    private const val TAG = "ExtraTunnel"
    private const val ALIAS = "extratunnel-seal-vault"
    private const val FILE = "seal_vault.bin"
    private const val MAX_ENTRIES = 5000

    @Volatile private var vault: SealVault? = null
    private val _total = MutableStateFlow(0)
    /** Private details sealed on this phone, all time. */
    val total: StateFlow<Int> = _total.asStateFlow()

    private fun file(ctx: Context) = File(ctx.filesDir, FILE)

    private fun key(): SecretKey {
        val ks = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (ks.getKey(ALIAS, null) as? SecretKey)?.let { return it }
        val g = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        g.init(KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM).setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256).build())
        return g.generateKey()
    }

    @Synchronized
    fun vault(ctx: Context): SealVault {
        vault?.let { return it }
        _total.value = Shield.prefs.sealTotal
        val f = file(ctx)
        val v = if (!f.exists()) SealVault() else runCatching {
            val b = f.readBytes()
            val c = Cipher.getInstance("AES/GCM/NoPadding")
            c.init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(128, b, 0, 12))
            SealVault.fromJson(String(c.doFinal(b, 12, b.size - 12), Charsets.UTF_8))
        }.getOrElse { Log.w(TAG, "seal vault unreadable, starting a new one", it); SealVault() }
        vault = v
        return v
    }

    @Synchronized
    private fun save(ctx: Context) {
        val v = vault ?: return
        runCatching {
            v.trim(MAX_ENTRIES)
            val c = Cipher.getInstance("AES/GCM/NoPadding")
            c.init(Cipher.ENCRYPT_MODE, key())
            val body = c.doFinal(v.toJson().toByteArray(Charsets.UTF_8))
            val tmp = File(ctx.filesDir, "$FILE.tmp")
            tmp.writeBytes(c.iv + body)
            tmp.renameTo(file(ctx))
        }.onFailure { Log.w(TAG, "seal vault not saved", it) }
    }

    /**
     * Seals [text]. [source] is how it arrived ("selected text", "shared text", "seal pad"); [pkg] is the app it
     * came from or goes to, when Android says.
     */
    @Synchronized
    fun seal(ctx: Context, text: String, source: String, pkg: String?): SealResult {
        val v = vault(ctx)
        val r = Sealer.seal(text, v)
        if (r.count > 0) {
            save(ctx)
            note(ctx, r, source, pkg)
        }
        return r
    }

    @Synchronized
    fun restore(ctx: Context, text: String): RestoreResult {
        val r = Sealer.restore(text, vault(ctx))
        if (r.restored > 0) Shield.prefs.bump("ai_restored", r.restored)
        return r
    }

    @Synchronized
    fun clear(ctx: Context) {
        vault(ctx).clear()
        save(ctx)
        Shield.record(ShieldId.AI, "fixed", 0, "Cleared the seal vault", "Earlier stand-ins can't be restored any more")
    }

    fun vaultSize(ctx: Context): Int = vault(ctx).size

    private fun note(ctx: Context, r: SealResult, source: String, pkg: String?) {
        val p = Shield.prefs
        p.sealTotal = p.sealTotal + r.count
        p.sealUsed = true
        _total.value = p.sealTotal
        p.bump("ai_sealed", r.count)
        r.items.groupingBy { it.finding.label() }.eachCount().forEach { (k, n) -> p.bump("seal_kind:$k", n) }
        val label = pkg?.let { appLabel(ctx, it) }
        if (pkg != null && pkg != ctx.packageName) p.bump("seal_app:$pkg", r.count)
        val target = pkg?.let { AiServices.forPackage(it)?.name } ?: label
        val kinds = r.summary().joinToString(", ") { (k, n) -> if (n > 1) "$n× $k" else k }
        Shield.record(ShieldId.AI, "sealed", 1,
            "Sealed ${r.count} detail${if (r.count == 1) "" else "s"}${target?.let { " for $it" } ?: ""}",
            "$kinds · $source", subject = pkg, app = label)
        Shield.recompute()
    }

    @Suppress("DEPRECATION")
    fun appLabel(ctx: Context, pkg: String): String? = runCatching {
        val pm = ctx.packageManager
        pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0)).toString()
    }.getOrNull()
}
