package com.example.medicalatlascontrol.data

import android.content.Context
import android.util.Log
import androidx.work.*
import com.example.medicalatlascontrol.network.AtlasApi
import com.example.medicalatlascontrol.network.AtlasHttpError
import com.example.medicalatlascontrol.network.RoomEndpoint
import java.io.IOException
import java.util.UUID
import java.util.concurrent.TimeUnit

/** Only non-secret station metadata is persisted in WorkManager input. */
data class CatalogTarget(val host: String, val port: Int, val roomId: String, val roomName: String) {
    val scope: String get() = "lan:" + host + ":" + port
    fun data(): Data = workDataOf("host" to host, "port" to port, "roomId" to roomId, "roomName" to roomName)
    companion object {
        fun from(data: Data): CatalogTarget? {
            val host = data.getString("host") ?: return null
            val port = data.getInt("port", -1)
            val id = data.getString("roomId") ?: return null
            val name = data.getString("roomName") ?: return null
            if (port !in 1..65535 || name.isBlank()) return null
            if (!runCatching { UUID.fromString(id).toString().equals(id, true) }.getOrDefault(false)) return null
            return CatalogTarget(host, port, id, name)
        }
    }
}

class CatalogSyncWorker(context: Context, params: WorkerParameters) : Worker(context, params) {
    override fun doWork(): Result {
        val target = CatalogTarget.from(inputData)
            ?: return Result.failure(workDataOf("reason" to "station_required"))
        return try {
            val client = AtlasApi(RoomEndpoint(target.roomName, target.host, target.port))
            // GET scenarios only: no status, no command, no PIN.
            val scenarios = client.catalog(target.roomId)
            if (isStopped) return Result.failure(workDataOf("reason" to "stopped"))
            AtlasStore(applicationContext).saveCatalog(target.scope, target.roomName, scenarios)
            Log.i("AtlasSync", "Catalog refresh completed")
            Result.success(workDataOf("updated" to true))
        } catch (e: AtlasHttpError) {
            Log.w("AtlasSync", "HTTP " + e.code)
            if (e.code >= 500 || e.code == 429) Result.retry()
            else Result.failure(workDataOf("reason" to "http_" + e.code))
        } catch (e: IOException) {
            Log.w("AtlasSync", "Network error; retry scheduled")
            Result.retry()
        } catch (_: Exception) {
            Log.w("AtlasSync", "Incompatible or restarted station; select again")
            Result.failure(workDataOf("reason" to "incompatible_station"))
        }
    }
    companion object {
        const val PERIODIC = "atlas-catalog-periodic"
        const val NOW = "atlas-catalog-now"
        private fun constraints() = Constraints.Builder()
            .setRequiredNetworkType(NetworkType.CONNECTED).build()
        fun schedule(context: Context, target: CatalogTarget) {
            val request = PeriodicWorkRequestBuilder<CatalogSyncWorker>(15, TimeUnit.MINUTES)
                .setInputData(target.data()).setConstraints(constraints())
                .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 30, TimeUnit.SECONDS).build()
            WorkManager.getInstance(context).enqueueUniquePeriodicWork(PERIODIC,
                ExistingPeriodicWorkPolicy.UPDATE, request)
        }
        fun now(context: Context, target: CatalogTarget): UUID {
            val request = OneTimeWorkRequestBuilder<CatalogSyncWorker>()
                .setInputData(target.data()).setConstraints(constraints())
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
