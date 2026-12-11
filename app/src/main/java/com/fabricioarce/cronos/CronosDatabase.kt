package com.fabricioarce.cronos

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.Upsert
import androidx.room.migration.Migration
import androidx.room.withTransaction
import androidx.sqlite.db.SupportSQLiteDatabase
import java.util.UUID
import kotlinx.coroutines.flow.map

@Dao
interface CronosDao {
    @Query("SELECT * FROM categories ORDER BY name COLLATE NOCASE") suspend fun categories(): List<Category>
    @Query("SELECT * FROM activities ORDER BY name COLLATE NOCASE") suspend fun activities(): List<Activity>
    @Query("SELECT * FROM sessions ORDER BY startTime DESC") suspend fun sessions(): List<Session>
    @Query("SELECT * FROM sessions WHERE endTime IS NULL ORDER BY startTime DESC, id DESC") suspend fun running(): List<Session>
    @Query("SELECT * FROM sessions WHERE id = :id") suspend fun session(id: String): Session?
    @Query("SELECT * FROM session_pauses ORDER BY startTime") suspend fun pauses(): List<SessionPause>
    @Query("SELECT * FROM session_pauses WHERE sessionId = :id ORDER BY startTime") suspend fun pauses(id: String): List<SessionPause>
    @Query("SELECT * FROM preferences WHERE id = 0") suspend fun preferences(): Preferences?
    @Query("SELECT * FROM counters ORDER BY `order`, createdAt, id") suspend fun counters(): List<Counter>
    @Query("SELECT * FROM counters WHERE id = :id") suspend fun counter(id: String): Counter?
    @Query("SELECT MAX(`order`) FROM counters") suspend fun lastCounterOrder(): Long?
    @Query("SELECT * FROM counter_notes ORDER BY createdAt DESC, id") suspend fun counterNotes(): List<CounterNote>

    @Upsert suspend fun save(value: Category)
    @Upsert suspend fun save(value: Activity)
    @Upsert suspend fun save(value: Session)
    @Upsert suspend fun save(value: SessionPause)
    @Upsert suspend fun save(value: Preferences)
    @Upsert suspend fun save(value: Counter)
    @Upsert suspend fun save(value: CounterNote)

    @Query("DELETE FROM categories WHERE id = :id") suspend fun deleteCategory(id: String)
    @Query("DELETE FROM activities WHERE id = :id") suspend fun deleteActivity(id: String)
    @Query("DELETE FROM sessions WHERE id = :id") suspend fun deleteSession(id: String)
    @Query("DELETE FROM session_pauses WHERE id = :id") suspend fun deletePause(id: String)
    @Query("DELETE FROM sessions") suspend fun clearSessions()
    @Query("DELETE FROM activities") suspend fun clearActivities()
    @Query("DELETE FROM categories") suspend fun clearCategories()
    @Query("DELETE FROM counters WHERE id = :id") suspend fun deleteCounter(id: String)
    @Query("DELETE FROM counter_notes WHERE id = :id") suspend fun deleteCounterNote(id: String)
    @Query("DELETE FROM counters") suspend fun clearCounters()
}

private val migration1To2 = object : Migration(1, 2) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("""
            CREATE TABLE IF NOT EXISTS session_pauses (
                id TEXT NOT NULL PRIMARY KEY, sessionId TEXT NOT NULL, startTime INTEGER NOT NULL, endTime INTEGER,
                FOREIGN KEY(sessionId) REFERENCES sessions(id) ON UPDATE NO ACTION ON DELETE CASCADE
            )
        """.trimIndent())
        db.execSQL("CREATE INDEX IF NOT EXISTS index_session_pauses_sessionId ON session_pauses(sessionId)")
    }
}

private val migration2To3 = object : Migration(2, 3) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("""
            CREATE TABLE IF NOT EXISTS counters (
                id TEXT NOT NULL PRIMARY KEY, name TEXT NOT NULL, value INTEGER NOT NULL, color INTEGER NOT NULL,
                createdAt INTEGER NOT NULL, `order` INTEGER NOT NULL
            )
        """.trimIndent())
        db.execSQL("""
            CREATE TABLE IF NOT EXISTS counter_notes (
                id TEXT NOT NULL PRIMARY KEY, counterId TEXT NOT NULL, text TEXT NOT NULL, createdAt INTEGER NOT NULL,
                FOREIGN KEY(counterId) REFERENCES counters(id) ON UPDATE NO ACTION ON DELETE CASCADE
            )
        """.trimIndent())
        db.execSQL("CREATE INDEX IF NOT EXISTS index_counter_notes_counterId ON counter_notes(counterId)")
    }
}

@Database(
    entities = [Category::class, Activity::class, Session::class, SessionPause::class, Preferences::class,
        Counter::class, CounterNote::class],
    version = 3,
)
abstract class CronosDatabase : RoomDatabase() {
    abstract fun dao(): CronosDao

    companion object {
        @Volatile private var instance: CronosDatabase? = null

        fun get(context: Context): CronosDatabase = instance ?: synchronized(this) {
            instance ?: Room.databaseBuilder(context.applicationContext, CronosDatabase::class.java, "cronos.db")
                .addMigrations(migration1To2, migration2To3)
                .build().also { instance = it }
        }
    }
}

class CronosRepository(private val db: CronosDatabase) {
    private val dao = db.dao()
    val documents = db.invalidationTracker.createFlow(
        "categories", "activities", "sessions", "session_pauses", "preferences", "counters", "counter_notes",
    ).map { snapshot() }

    suspend fun snapshot() = db.withTransaction {
        Backup(categories = dao.categories(), activities = dao.activities(), sessions = dao.sessions(),
            preferences = dao.preferences() ?: Preferences(), pauses = dao.pauses(),
            counters = dao.counters(), counterNotes = dao.counterNotes())
    }

    suspend fun saveCategory(value: Category) = dao.save(value)
    suspend fun saveActivity(value: Activity) = dao.save(value)
    suspend fun deleteCategory(id: String) = dao.deleteCategory(id)
    suspend fun deleteActivity(id: String) = dao.deleteActivity(id)
    suspend fun deleteSession(id: String) = dao.deleteSession(id)
    suspend fun deleteCounter(id: String) = dao.deleteCounter(id)
    suspend fun deleteCounterNote(id: String) = dao.deleteCounterNote(id)

    suspend fun saveCounter(id: String?, name: String, value: Int, color: Long, now: Long) = db.withTransaction {
        require(name.isNotBlank() && value >= 0)
        val existing = id?.let { requireNotNull(dao.counter(it)) }
        val counter = existing?.copy(name = name, value = value, color = color)
            ?: Counter(newId(), name, value, color, now, (dao.lastCounterOrder() ?: -1) + 1)
        dao.save(counter)
    }

    suspend fun adjustCounter(id: String, delta: Int) = db.withTransaction {
        val counter = dao.counter(id) ?: return@withTransaction
        val updated = counter.adjustedBy(delta)
        if (updated != counter) dao.save(updated)
    }

    suspend fun saveCounterNote(note: CounterNote) {
        require(note.text.isNotBlank() && note.text.length <= COUNTER_NOTE_LIMIT)
        dao.save(note)
    }

    suspend fun saveSession(value: Session) = db.withTransaction {
        val end = value.endTime
        require(end != null && end > value.startTime) { "El fin debe ser posterior al inicio." }
        require(dao.session(value.id)?.let { it.endTime != null } != false) {
            "Detén el cronómetro antes de editar la sesión."
        }
        dao.save(value)
        dao.pauses(value.id).forEach { pause ->
            val clipped = pause.clippedTo(value.startTime, end)
            if (clipped == null) dao.deletePause(pause.id)
            else if (clipped != pause) dao.save(clipped)
        }
    }

    private suspend fun finishPause(pause: SessionPause, end: Long) {
        if (end > pause.startTime) dao.save(pause.copy(endTime = end))
        else dao.deletePause(pause.id)
    }

    private suspend fun stop(session: Session, now: Long) {
        val pauses = dao.pauses(session.id)
        val end = maxOf(session.startTime + 1, now, pauses.maxOfOrNull { it.endTime ?: it.startTime } ?: session.startTime)
        pauses.firstOrNull { it.endTime == null }?.let { finishPause(it, end) }
        dao.save(session.copy(endTime = end))
    }

    suspend fun togglePause(sessionId: String, now: Long) = db.withTransaction {
        val session = dao.session(sessionId) ?: return@withTransaction
        if (session.endTime != null) return@withTransaction
        val pauses = dao.pauses(session.id)
        val open = pauses.firstOrNull { it.endTime == null }
        if (open == null) {
            val start = maxOf(now, session.startTime, pauses.maxOfOrNull { it.endTime ?: it.startTime } ?: session.startTime)
            dao.save(SessionPause(newId(), session.id, start))
        } else {
            finishPause(open, now)
        }
    }

    suspend fun toggleTimer(activityId: String, now: Long) = db.withTransaction {
        val running = dao.running()
        val target = running.firstOrNull { it.activityId == activityId }
        if (target == null) {
            if (dao.preferences()?.concurrent != true) running.forEach { stop(it, now) }
            dao.save(Session(newId(), activityId, now))
        } else {
            stop(target, now)
        }
    }

    suspend fun updatePreferences(now: Long, change: (Preferences) -> Preferences) = db.withTransaction {
        val preferences = change(dao.preferences() ?: Preferences())
        if (!preferences.concurrent) dao.running().drop(1).forEach { stop(it, now) }
        dao.save(preferences)
    }

    suspend fun seedDemo(backup: Backup) = db.withTransaction {
        if (snapshot().canSeedDemo) restore(backup)
    }

    suspend fun restore(backup: Backup) {
        BackupFiles.validate(backup)
        db.withTransaction {
            dao.clearSessions()
            dao.clearActivities()
            dao.clearCategories()
            dao.clearCounters()
            backup.categories.forEach { dao.save(it) }
            backup.activities.forEach { dao.save(it) }
            backup.sessions.forEach { dao.save(it) }
            backup.pauses.forEach { dao.save(it) }
            backup.counters.forEach { dao.save(it) }
            backup.counterNotes.forEach { dao.save(it) }
            dao.save(backup.preferences)
        }
    }
}

fun newId(): String = UUID.randomUUID().toString()
