package com.example.medicalatlascontrol

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.work.ListenableWorker
import androidx.work.testing.TestWorkerBuilder
import androidx.work.workDataOf
import com.example.medicalatlascontrol.data.CatalogSyncWorker
import com.example.medicalatlascontrol.data.SyncSession
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import java.util.concurrent.Executors

@RunWith(AndroidJUnit4::class)
class CatalogSyncWorkerTest {
    @Test fun missingPairingDoesNotPretendToRefresh() {
        val ctx = InstrumentationRegistry.getInstrumentation().targetContext
        val executor = Executors.newSingleThreadExecutor()
        val previous = SyncSession.current
        SyncSession.clear()
        try {
            val worker = TestWorkerBuilder<CatalogSyncWorker>(ctx, executor,
                inputData = workDataOf("scope" to "lan:test")).build()
            assertEquals(ListenableWorker.Result.failure(workDataOf("reason" to "pairing_required")),
                worker.doWork())
        } finally {
            SyncSession.current = previous
            executor.shutdownNow()
        }
    }
}
