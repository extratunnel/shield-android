// SPDX-License-Identifier: AGPL-3.0-only
// SPDX-FileCopyrightText: 2026 ExtraTunnel (Someet Shende, Shivansh Dwivedi)
package ai.extratunnel.phone.cloud

import ai.extratunnel.phone.shield.Demo
import ai.extratunnel.phone.shield.Shield
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.io.IOException

/** The sign-in steps, with plain-sentence errors. In demo mode (debug builds only) nothing goes to the network. */
object Auth {
    class Problem(message: String, val notLive: Boolean = false) : Exception(message)

    private fun explain(e: Throwable): Problem = when (e) {
        is CloudError -> when {
            e.code == "sms_unavailable" -> Problem(e.message ?: "Sign-in by SMS isn't switched on yet.", notLive = true)
            e.notLive -> Problem("This isn't live on ExtraTunnel's server yet.", notLive = true)
            e.code == "wrong_code" -> Problem(e.message ?: "That code is wrong. Check it and try again.")
            e.code == "bad_code" || e.code == "invalid_code" -> Problem("The code is 6 digits.")
            e.code == "expired" || e.code == "code_expired" -> Problem("That code expired. Send a new one.")
            e.code == "email_in_use" -> Problem(e.message ?: "That email belongs to another account.")
            e.code == "invalid_token" -> Problem("You were signed out. Sign in again.")
            e.code == "rate_limited" || e.code == "too_soon" || e.code == "too_many_attempts" || e.code == "phone_locked" || e.status == 429 ->
                Problem(e.message ?: "Too many tries. Wait a minute, then try again.")
            e.code == "bad_phone" || e.code == "invalid_phone" -> Problem("That number doesn't look right.")
            e.code == "bad_email" || e.code == "invalid_email" -> Problem("That email doesn't look right.")
            else -> Problem(e.message ?: "Something went wrong.")
        }
        is IOException -> Problem("Can't reach ExtraTunnel. Check your connection.")
        else -> Problem("Something went wrong (${e.javaClass.simpleName}).")
    }

    private suspend fun <T> call(block: () -> T): T = withContext(Dispatchers.IO) {
        try { block() } catch (e: Throwable) { throw explain(e) }
    }

    suspend fun start(e164: String): PhoneStart {
        if (Shield.demo) { delay(500); return PhoneStart("demo", "test", Demo.CODE) }
        return call { Shield.cloud.phoneStart(e164) }
    }

    suspend fun verify(challengeId: String, code: String): PhoneVerify {
        if (Shield.demo) {
            delay(400)
            if (code != Demo.CODE) throw Problem("That code is wrong. In demo mode it's ${Demo.CODE}.")
            return PhoneVerify("demo-token", true)
        }
        return call { Shield.cloud.phoneVerify(challengeId, code) }
    }

    suspend fun profile(name: String, email: String): String? {
        if (Shield.demo) { delay(400); return Demo.CODE }
        return call { Shield.cloud.profile(name, email) }
    }

    suspend fun verifyEmail(code: String): Boolean {
        if (Shield.demo) {
            delay(400)
            if (code != Demo.CODE) throw Problem("That code is wrong. In demo mode it's ${Demo.CODE}.")
            return true
        }
        return call { Shield.cloud.emailVerify(code) }
    }

    suspend fun resendEmail() {
        if (Shield.demo) { delay(300); return }
        call { Shield.cloud.emailResend() }
    }

    /** Ends this token on the server (best effort; signing out on the phone happens anyway). */
    suspend fun logout() {
        if (Shield.demo || Shield.prefs.token == null) return
        runCatching { withContext(Dispatchers.IO) { Shield.cloud.logout() } }
    }

    suspend fun deleteAccount() {
        if (Shield.demo) { delay(400); return }
        call { Shield.cloud.deleteMe() }
    }

    suspend fun breaches(): List<BreachHit> {
        if (Shield.demo) {
            delay(900)
            return listOf(
                BreachHit("ShopMart (demo)", "2026-05-21", listOf("Email", "Phone", "Address"), 11_800_000),
                BreachHit("TravelNest (demo)", "2026-11-29", listOf("Email", "Name", "Passport no."), 3_100_000),
            )
        }
        val r = call { Shield.cloud.breaches() }
        if (!r.available) throw Problem("The breach check isn't switched on in ExtraTunnel Cloud yet.", notLive = true)
        return r.hits
    }
}
