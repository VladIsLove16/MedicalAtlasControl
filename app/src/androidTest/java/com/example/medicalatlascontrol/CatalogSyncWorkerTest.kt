package com.example.medicalatlascontrol

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.work.ListenableWorker
import androidx.work.testing.TestWorkerBuilder
import androidx.work.workDataOf
import com.example.medicalatlascontrol.data.CatalogSyncWorker
import com.example.medicalatlascontrol.data.CatalogTarget
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import java.util.concurrent.Executors

@RunWith(AndroidJUnit4::class)
class CatalogSyncWorkerTest {
    @Test fun missingStationDoesNotPretendToRefresh() {
        val ctx = InstrumentationRegistry.getInstrumentation().targetContext
        val executor = Executors.newSingleThreadExecutor()
        try {
            val worker = TestWorkerBuilder<CatalogSyncWorker>(ctx, executor,
                inputData = workDataOf("scope" to "lan:test")).build()
            assertEquals(ListenableWorker.Result.failure(workDataOf("reason" to "station_required")),
                worker.doWork())
        } finally { executor.shutdownNow() }
    }

    @Test fun targetRoundTripsWithoutCredentials() {
        val target = CatalogTarget("192.168.1.10", 8080,
            "46ac1b2e-8d66-4073-8efb-b7cf9692cc62", "Room")
        assertEquals(target, CatalogTarget.from(target.data()))
        assertEquals(setOf("host", "port", "roomId", "roomName"), target.data().keyValueMap.keys)
    }

    @Test fun invalidStationRejected() {
        assertNull(CatalogTarget.from(workDataOf("host" to "192.168.1.10",
            "port" to 0, "roomId" to "invalid", "roomName" to "Room")))
    }
}
