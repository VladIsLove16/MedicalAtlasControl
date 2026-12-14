package com.example.medicalatlascontrol.data

import android.content.Context
import android.util.Log
import androidx.work.*
import com.example.medicalatlascontrol.network.AtlasApi
import com.example.medicalatlascontrol.network.AtlasHttpError
import java.io.IOException
import java.util.concurrent.TimeUnit

/** Pairing credentials remain in process memory, per the shared protocol. */
object SyncSession {
    data class Session(val scope: String, val roomId: String, val api: AtlasApi)
    @Volatile var current: Session? = null
    @Synchronized fun clear() { current = null }
    @Synchronized fun saveIfCurrent(session: Session, save: () -> Unit): Boolean {
        if (current !== session) return false
        save()
        return true
    }
}
class CatalogSyncWorker(context: Context, params: WorkerParameters) : Worker(context, params) {
    override fun doWork(): Result {
        val session = SyncSession.current ?: run {
            Log.i("AtlasSync", "Skipped: pair again after process restart")
            return Result.failure(workDataOf("reason" to "pairing_required"))
        }
        if (inputData.getString("scope") != session.scope) return Result.failure(workDataOf("reason" to "scope_changed"))
        return try {
            val result = session.api.load(session.roomId)
            val saved = !isStopped && SyncSession.saveIfCurrent(session) {
                AtlasStore(applicationContext).saveCatalog(session.scope, result.status.roomName, result.scenarios)
            }
            if (saved) {
                Log.i("AtlasSync", "Catalog refresh completed")
                Result.success(workDataOf("updated" to true))
            } else Result.failure(workDataOf("reason" to "session_changed"))
        } catch (e: AtlasHttpError) {
            Log.w("AtlasSync", "HTTP " + e.code)
            if (e.code >= 500 || e.code == 429) Result.retry() else Result.failure(workDataOf("reason" to "http_" + e.code))
        } catch (e: IOException) {
            Log.w("AtlasSync", "Network error; retry scheduled")
            Result.retry()
        } catch (_: Exception) {
            Log.w("AtlasSync", "Incompatible station; pair again")
            Result.failure(workDataOf("reason" to "incompatible_station"))
        }
    }
    companion object {
        const val PERIODIC = "atlas-catalog-periodic"
        const val NOW = "atlas-catalog-now"
        private fun constraints() = Constraints.Builder()
            .setRequiredNetworkType(NetworkType.CONNECTED).build()
        fun schedule(context: Context, scope: String) {
            val request = PeriodicWorkRequestBuilder<CatalogSyncWorker>(15, TimeUnit.MINUTES)
                .setInputData(workDataOf("scope" to scope)).setConstraints(constraints())
                .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 30, TimeUnit.SECONDS).build()
            WorkManager.getInstance(context).enqueueUniquePeriodicWork(PERIODIC,
                ExistingPeriodicWorkPolicy.UPDATE, request)
        }
        fun now(context: Context, scope: String): java.util.UUID {
            val request = OneTimeWorkRequestBuilder<CatalogSyncWorker>()
                .setInputData(workDataOf("scope" to scope)).setConstraints(constraints())
                .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 30, TimeUnit.SECONDS).build()
            WorkManager.getInstance(context).enqueueUniqueWork(NOW, ExistingWorkPolicy.REPLACE, request)
            return request.id
        }
        fun cancel(context: Context) {
            WorkManager.getInstance(context).cancelUniqueWork(PERIODIC)
            WorkManager.getInstance(context).cancelUniqueWork(NOW)
        }
    }
}
