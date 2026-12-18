// SPDX-License-Identifier: AGPL-3.0-only
// SPDX-FileCopyrightText: 2026 ExtraTunnel (Someet Shende, Shivansh Dwivedi)
package ai.extratunnel.phone.work

import ai.extratunnel.phone.cloud.CloudError
import ai.extratunnel.phone.scam.Blocklist
import ai.extratunnel.phone.shield.Shield
import ai.extratunnel.phone.shield.ShieldId
import android.content.Context
import android.util.Log
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import java.util.concurrent.TimeUnit

/**
 * Downloads ExtraTunnel's domain blocklist (GET api.extratunnel.ai/v1/intel/domains) every 12 hours on any network,
 * with or without an account, and re-checks the phone daily. The request carries no account token and nothing
 * about the phone apart from what any download shows the server (its IP address and the app version). The phone
 * matches lookups against the list itself; lookups are not sent to ExtraTunnel. Settings > "Connections this app
 * makes" says the same in plain words.
 */
class IntelWorker(ctx: Context, params: WorkerParameters) : CoroutineWorker(ctx, params) {
    override suspend fun doWork(): Result {
        Shield.init(applicationContext)
        val p = Shield.prefs
        return try {
            val list = Shield.cloud.domains(p.intelVersion)
            p.intelRefreshedAt = System.currentTimeMillis()
            if (list != null) {
                val file = Blocklist.intelFile(applicationContext)
                val before = p.intelCount
                file.writeText(list.domains.joinToString("\n"))
                Blocklist.intelTrackersFile(applicationContext).writeText(list.trackers.joinToString("\n"))
                Blocklist.load(applicationContext, force = true)
                p.intelVersion = list.version
                p.intelCount = list.domains.size
                Shield.record(ShieldId.DNS, "scanned", 0, "Blocklist updated",
                    "${list.domains.size} threat and ${list.trackers.size} tracker domains from ExtraTunnel" + if (before > 0) " (was $before)" else "")
            }
            Result.success()
        } catch (e: CloudError) {
            Log.i("ExtraTunnel", "intel refresh: ${e.status} ${e.code}")
            if (e.notLive) Result.success() else Result.retry()
        } catch (e: Exception) {
            Log.i("ExtraTunnel", "intel refresh failed: ${e.javaClass.simpleName}")
            Result.retry()
        }
    }

    companion object {
        fun schedule(context: Context) {
            val c = Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build()
            val wm = WorkManager.getInstance(context)
            wm.enqueueUniquePeriodicWork("intel", ExistingPeriodicWorkPolicy.KEEP,
                PeriodicWorkRequestBuilder<IntelWorker>(12, TimeUnit.HOURS).setConstraints(c).build())
            wm.enqueueUniquePeriodicWork("daily-scan", ExistingPeriodicWorkPolicy.KEEP,
                PeriodicWorkRequestBuilder<ScanWorker>(24, TimeUnit.HOURS).build())
        }

        fun now(context: Context) {
            WorkManager.getInstance(context).enqueueUniqueWork("intel-now", ExistingWorkPolicy.REPLACE,
                OneTimeWorkRequestBuilder<IntelWorker>().build())
        }
    }
}

class ScanWorker(ctx: Context, params: WorkerParameters) : CoroutineWorker(ctx, params) {
    override suspend fun doWork(): Result {
        Shield.init(applicationContext)
        Shield.scanAll("daily")
        return Result.success()
    }
}
