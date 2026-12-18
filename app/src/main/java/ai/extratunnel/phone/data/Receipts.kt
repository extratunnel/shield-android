// SPDX-License-Identifier: AGPL-3.0-only
// SPDX-FileCopyrightText: 2026 ExtraTunnel (Someet Shende, Shivansh Dwivedi)
package ai.extratunnel.phone.data

import android.content.Context
import android.os.Build
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.security.KeyPairGenerator
import java.security.KeyStore
import java.security.MessageDigest
import java.security.PrivateKey
import java.security.PublicKey
import java.security.Signature
import java.security.spec.ECGenParameterSpec

/** The canonical bytes and the SHA-256 chain. Pure, so the unit tests can check it without Android. */
object ReceiptChain {
    fun canonical(r: Receipt, prevHash: String): String = listOf(
        "et-receipt-v1", r.ts.toString(), r.shield, r.kind, r.severity.toString(), r.title, r.detail,
        r.subject ?: "", r.app ?: "", if (r.demo) "demo" else "real", prevHash,
    ).joinToString("\u001f")

    fun hash(r: Receipt, prevHash: String): String = sha256Hex(canonical(r, prevHash).toByteArray(Charsets.UTF_8))

    fun sha256Hex(b: ByteArray): String = MessageDigest.getInstance("SHA-256").digest(b).joinToString("") { "%02x".format(it) }

    /** Checks the hash links of a whole chain (oldest first). Returns the index of the first bad row, or -1. */
    fun firstBreak(rows: List<Receipt>): Int {
        var prev = ""
        rows.forEachIndexed { i, r ->
            if (r.prevHash != prev || hash(r, prev) != r.hash) return i
            prev = r.hash
        }
        return -1
    }
}

/**
 * The signing key. Ed25519 lives in the Android Keystore from Android 13 (API 33); before that, or where the
 * Keystore refuses it, the key is ECDSA P-256, and every receipt says which one signed it.
 */
class ReceiptSigner(context: Context) {
    private val prefs = context.getSharedPreferences("receipts", Context.MODE_PRIVATE)
    private val ks = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }

    val algorithm: String get() = prefs.getString("alg", null) ?: ensure()

    /** "Ed25519 · Android Keystore", or the P-256 fallback with its reason. */
    val label: String
        get() = when (algorithm) {
            ED -> "Ed25519 · Android Keystore"
            else -> if (Build.VERSION.SDK_INT < 33) "ECDSA P-256 · Android Keystore (Ed25519 needs Android 13)"
                else "ECDSA P-256 · Android Keystore (this phone's Keystore has no Ed25519)"
        }

    @Synchronized
    private fun ensure(): String {
        prefs.getString("alg", null)?.let { if (ks.containsAlias(ALIAS)) return it }
        if (Build.VERSION.SDK_INT >= 33 && tryMake(ED)) return save(ED)
        if (tryMake(P256)) return save(P256)
        return save(NONE)
    }

    private fun save(a: String): String { prefs.edit().putString("alg", a).apply(); return a }

    private fun tryMake(alg: String): Boolean = try {
        runCatching { ks.deleteEntry(ALIAS) }
        val spec = KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_SIGN or KeyProperties.PURPOSE_VERIFY)
            .apply {
                if (alg == ED) {
                    setAlgorithmParameterSpec(ECGenParameterSpec("ed25519"))
                    setDigests(KeyProperties.DIGEST_NONE)
                } else {
                    setAlgorithmParameterSpec(ECGenParameterSpec("secp256r1"))
                    setDigests(KeyProperties.DIGEST_SHA256)
                }
            }.build()
        val g = KeyPairGenerator.getInstance(KeyProperties.KEY_ALGORITHM_EC, "AndroidKeyStore")
        g.initialize(spec)
        g.generateKeyPair()
        // Prove it signs before trusting it.
        sign(alg, "probe".toByteArray()) != null
    } catch (e: Throwable) {
        runCatching { ks.deleteEntry(ALIAS) }
        false
    }

    private fun javaAlg(alg: String) = if (alg == ED) "Ed25519" else "SHA256withECDSA"

    private fun sign(alg: String, data: ByteArray): String? = runCatching {
        val key = ks.getKey(ALIAS, null) as PrivateKey
        val s = Signature.getInstance(javaAlg(alg))
        s.initSign(key)
        s.update(data)
        Base64.encodeToString(s.sign(), Base64.NO_WRAP)
    }.getOrNull()

    fun sign(data: ByteArray): String = sign(algorithm, data) ?: ""

    fun publicKey(): PublicKey? = runCatching { ks.getCertificate(ALIAS)?.publicKey }.getOrNull()

    fun publicKeyB64(): String = publicKey()?.encoded?.let { Base64.encodeToString(it, Base64.NO_WRAP) } ?: ""

    fun verify(r: Receipt): Boolean = runCatching {
        val s = Signature.getInstance(javaAlg(r.alg))
        s.initVerify(publicKey())
        s.update(r.hash.toByteArray(Charsets.US_ASCII))
        s.verify(Base64.decode(r.sig, Base64.NO_WRAP))
    }.getOrDefault(false)

    companion object {
        const val ALIAS = "extratunnel-receipts"
        const val ED = "ed25519"
        const val P256 = "ecdsa-p256"
        const val NONE = "none"
    }
}

/** Writes receipts one at a time, so the chain never forks. */
class ReceiptWriter(private val dao: ReceiptDao, private val signer: ReceiptSigner) {
    private val lock = Mutex()

    suspend fun write(r: Receipt): Receipt = lock.withLock {
        val prev = dao.last(r.demo)?.hash ?: ""
        val hash = ReceiptChain.hash(r, prev)
        val signed = r.copy(prevHash = prev, hash = hash, sig = signer.sign(hash.toByteArray(Charsets.US_ASCII)), alg = signer.algorithm)
        signed.copy(id = dao.insert(signed))
    }

    data class Verification(val rows: Int, val chainOk: Boolean, val firstBreak: Int, val sigsOk: Int, val sigsBad: Int)

    suspend fun verifyAll(): Verification = lock.withLock {
        val rows = dao.all().filter { !it.demo }
        val brk = ReceiptChain.firstBreak(rows)
        var ok = 0
        var bad = 0
        for (r in rows) if (signer.verify(r)) ok++ else bad++
        Verification(rows.size, brk < 0, brk, ok, bad)
    }
}
