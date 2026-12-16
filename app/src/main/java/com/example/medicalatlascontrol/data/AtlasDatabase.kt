package com.example.medicalatlascontrol.data

import android.content.Context
import androidx.room.*
import kotlinx.coroutines.flow.Flow
import com.example.medicalatlascontrol.CommandRecord
import com.example.medicalatlascontrol.domain.*

@Entity(tableName = "catalog", primaryKeys = ["scope", "id"])
data class CatalogRow(val scope: String, val id: String, val title: String,
                      val description: String, val icon: String, val events: String) {
    fun scenario() = Scenario(id, title, description, icon,
        events.split(',').filter { it.isNotEmpty() }.map { ScenarioEvent.valueOf(it) })
}
@Entity(tableName = "catalog_meta")
data class CatalogMeta(@PrimaryKey val scope: String, val name: String, val updatedAt: Long)
data class CachedCatalog(
    @Embedded val meta: CatalogMeta,
    @Relation(parentColumn = "scope", entityColumn = "scope") val rows: List<CatalogRow>
)
@Entity(tableName = "marks", primaryKeys = ["scope", "scenarioId"])
data class MarkRow(val scope: String, val scenarioId: String, val favorite: Boolean = false,
                   val needsReview: Boolean = false, val photo: String? = null)
@Entity(tableName = "command_log", indices = [Index(value = ["scope", "time"])])
data class LogRow(@PrimaryKey(autoGenerate = true) val id: Long = 0, val scope: String,
                  val event: String, val scenario: String, val time: Long, val ok: Boolean, val demo: Boolean) {
    fun record() = CommandRecord(ScenarioEvent.valueOf(event), scenario, time, ok, demo)
}
@Entity(tableName = "notes")
data class NoteRow(@PrimaryKey val scope: String, val text: String)

@Dao
abstract class AtlasDao {
    @Transaction
    @Query("SELECT * FROM catalog_meta WHERE scope = :scope")
    abstract fun observeCatalog(scope: String): Flow<CachedCatalog?>

    @Query("SELECT * FROM catalog WHERE scope = :scope ORDER BY title, id")
    abstract fun catalog(scope: String): List<CatalogRow>
    @Query("SELECT * FROM catalog_meta WHERE scope = :scope")
    abstract fun meta(scope: String): CatalogMeta?
    @Query("SELECT * FROM catalog_meta WHERE scope != 'demo' ORDER BY updatedAt DESC LIMIT 1")
    abstract fun latestRemote(): CatalogMeta?
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    abstract fun insertCatalog(rows: List<CatalogRow>)
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    abstract fun putMeta(meta: CatalogMeta)
    @Query("DELETE FROM catalog WHERE scope = :scope")
    abstract fun deleteCatalog(scope: String)
    @Transaction
    open fun replaceCatalog(scope: String, name: String, scenarios: List<CatalogRow>, time: Long) {
        deleteCatalog(scope)
        insertCatalog(scenarios)
        putMeta(CatalogMeta(scope, name, time))
    }

    @Query("SELECT * FROM marks WHERE scope = :scope")
    abstract fun marks(scope: String): List<MarkRow>
    @Query("SELECT * FROM marks WHERE scope = :scope AND scenarioId = :id")
    abstract fun mark(scope: String, id: String): MarkRow?
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    abstract fun putMark(row: MarkRow)

    @Query("SELECT * FROM command_log WHERE scope = :scope ORDER BY time DESC, id DESC LIMIT 1000")
    abstract fun logs(scope: String): List<LogRow>
    @Insert
    abstract fun addLog(row: LogRow)
    @Query("DELETE FROM command_log WHERE scope = :scope")
    abstract fun clearLogs(scope: String)
    @Query("SELECT * FROM notes WHERE scope = :scope")
    abstract fun note(scope: String): NoteRow?
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    abstract fun saveNote(row: NoteRow)
}

@Database(entities = [CatalogRow::class, CatalogMeta::class, MarkRow::class, LogRow::class,
    NoteRow::class], version = 1, exportSchema = false)
abstract class AtlasDatabase : RoomDatabase() {
    abstract fun dao(): AtlasDao
    companion object {
        @Volatile private var instance: AtlasDatabase? = null
        fun get(context: Context): AtlasDatabase = instance ?: synchronized(this) {
            instance ?: Room.databaseBuilder(context.applicationContext, AtlasDatabase::class.java,
                "medical-atlas.db").build().also { instance = it }
        }
    }
}

data class LocalSnapshot(val catalog: List<Scenario>, val meta: CatalogMeta?,
                         val marks: List<MarkRow>, val records: List<CommandRecord>, val note: String)
class AtlasStore(context: Context) {
    private val dao = AtlasDatabase.get(context).dao()
    fun observeCatalog(scope: String) = dao.observeCatalog(scope)
    fun saveCatalog(scope: String, name: String, scenarios: List<Scenario>) {
        dao.replaceCatalog(scope, name, scenarios.map { CatalogRow(scope, it.id, it.title,
            it.description, it.icon, it.events.joinToString(",") { e -> e.name }) }, System.currentTimeMillis())
    }
    fun snapshot(scope: String) = LocalSnapshot(dao.catalog(scope).map { it.scenario() }, dao.meta(scope),
        dao.marks(scope), dao.logs(scope).map { it.record() }, dao.note(scope)?.text.orEmpty())
    fun latestRemote() = dao.latestRemote()
    fun toggleFavorite(scope: String, id: String) {
        val old = dao.mark(scope, id) ?: MarkRow(scope, id)
        dao.putMark(old.copy(favorite = !old.favorite))
    }
    fun toggleReview(scope: String, id: String) {
        val old = dao.mark(scope, id) ?: MarkRow(scope, id)
        dao.putMark(old.copy(needsReview = !old.needsReview))
    }
    fun photo(scope: String, id: String, value: String?): String? {
        val old = dao.mark(scope, id) ?: MarkRow(scope, id)
        require(value == null || old.needsReview)
        dao.putMark(old.copy(photo = value))
        return old.photo
    }
    fun log(scope: String, r: CommandRecord) =
        dao.addLog(LogRow(scope = scope, event = r.event.name, scenario = r.scenario,
            time = r.time, ok = r.ok, demo = r.demo))
    fun note(scope: String, text: String) = dao.saveNote(NoteRow(scope, text))
    fun clear(scope: String) = dao.clearLogs(scope)
}
