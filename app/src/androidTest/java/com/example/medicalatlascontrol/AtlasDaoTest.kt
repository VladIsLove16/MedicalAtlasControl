package com.example.medicalatlascontrol

import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.example.medicalatlascontrol.data.*
import org.junit.*
import org.junit.Assert.*
import org.junit.runner.RunWith
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout

@RunWith(AndroidJUnit4::class)
class AtlasDaoTest {
    private lateinit var db: AtlasDatabase
    private lateinit var dao: AtlasDao
    @Before fun init() {
        db = Room.inMemoryDatabaseBuilder(InstrumentationRegistry.getInstrumentation().targetContext,
            AtlasDatabase::class.java).build()
        dao = db.dao()
    }
    @After fun close() { db.close() }

    @Test fun observesCommittedCatalogAndTimeForOneScope() = runBlocking {
        dao.replaceCatalog("test", "Room", listOf(row()), 1)
        val updates = withTimeout(10000) {
            dao.observeCatalog("test").filterNotNull().distinctUntilChanged().onEach {
                when (it.meta.updatedAt) {
                    1L -> {
                        dao.replaceCatalog("other", "Other", listOf(row("other")), 10)
                        dao.replaceCatalog("test", "Room", listOf(row(id = "two")), 2)
                    }
                    2L -> dao.replaceCatalog("test", "Room", emptyList(), 3)
                }
            }.take(3).toList()
        }
        assertEquals(listOf(1L, 2L, 3L), updates.map { it.meta.updatedAt })
        assertEquals(listOf(listOf("one"), listOf("two"), emptyList()),
            updates.map { snapshot -> snapshot.rows.map { it.id } })
    }
    private fun row(scope: String = "test", id: String = "one") =
        CatalogRow(scope, id, "Title", "Description", "♡", "Arrhythmia")

    @Test fun emptyCache() { assertTrue(dao.catalog("test").isEmpty()); assertNull(dao.meta("test")) }
    @Test fun cacheReplacesOldRows() {
        dao.replaceCatalog("test", "Room", listOf(row()), 1)
        dao.replaceCatalog("test", "Room", listOf(row(id = "two")), 2)
        assertEquals(listOf("two"), dao.catalog("test").map { it.id })
        assertEquals(2L, dao.meta("test")!!.updatedAt)
    }
    @Test fun emptyCatalogIsCached() {
        dao.replaceCatalog("test", "Room", emptyList(), 3)
        assertNotNull(dao.meta("test")); assertTrue(dao.catalog("test").isEmpty())
    }
    @Test fun scopesAreIndependent() {
        dao.replaceCatalog("a", "A", listOf(row("a")), 1)
        dao.replaceCatalog("b", "B", listOf(row("b")), 2)
        dao.replaceCatalog("a", "A", emptyList(), 3)
        assertEquals(1, dao.catalog("b").size)
    }
    @Test fun localMarksSurviveCatalogRefresh() {
        dao.putMark(MarkRow("test", "one", favorite = true, needsReview = true, photo = "sample"))
        dao.replaceCatalog("test", "Room", listOf(row()), 1)
        dao.replaceCatalog("test", "Room", emptyList(), 2)
        val mark = dao.mark("test", "one")!!
        assertTrue(mark.favorite); assertTrue(mark.needsReview); assertEquals("sample", mark.photo)
    }
    @Test fun noteReplacement() {
        dao.saveNote(NoteRow("test", "first"))
        dao.saveNote(NoteRow("test", "second"))
        assertEquals("second", dao.note("test")!!.text)
    }
    @Test fun journalSortedAndScoped() {
        dao.addLog(LogRow(scope = "test", event = "Start", scenario = "One", time = 10, ok = true, demo = true))
        dao.addLog(LogRow(scope = "test", event = "Stop", scenario = "One", time = 20, ok = false, demo = true))
        dao.addLog(LogRow(scope = "other", event = "Start", scenario = "Other", time = 30, ok = true, demo = false))
        assertEquals(listOf("Stop", "Start"), dao.logs("test").map { it.event })
        dao.clearLogs("test")
        assertTrue(dao.logs("test").isEmpty()); assertEquals(1, dao.logs("other").size)
    }
    @Test fun latestRemoteExcludesDemo() {
        dao.replaceCatalog("lan:a", "A", emptyList(), 2)
        dao.replaceCatalog("lan:b", "B", emptyList(), 3)
        dao.replaceCatalog("demo", "Demo", emptyList(), 4)
        assertEquals("lan:b", dao.latestRemote()!!.scope)
    }
    @Test fun persistentDatabaseReopens() {
        val ctx = InstrumentationRegistry.getInstrumentation().targetContext
        val name = "test-" + java.util.UUID.randomUUID() + ".db"
        try {
            val first = Room.databaseBuilder(ctx, AtlasDatabase::class.java, name).build()
            try { first.dao().putMark(MarkRow("test", "one", favorite = true, needsReview = true, photo = "file")) }
            finally { first.close() }
            val second = Room.databaseBuilder(ctx, AtlasDatabase::class.java, name).build()
            try {
                assertEquals("file", second.dao().mark("test", "one")!!.photo)
                assertTrue(second.dao().mark("test", "one")!!.needsReview)
            } finally { second.close() }
        } finally { ctx.deleteDatabase(name) }
    }
}
