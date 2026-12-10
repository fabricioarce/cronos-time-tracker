package com.fabricioarce.cronos

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.Upsert
import androidx.room.withTransaction
import java.util.UUID
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine

@Dao
interface CronosDao {
    @Query("SELECT * FROM categories ORDER BY name COLLATE NOCASE") fun observeCategories(): Flow<List<Category>>
    @Query("SELECT * FROM activities ORDER BY name COLLATE NOCASE") fun observeActivities(): Flow<List<Activity>>
    @Query("SELECT * FROM sessions ORDER BY startTime DESC") fun observeSessions(): Flow<List<Session>>
    @Query("SELECT * FROM preferences WHERE id = 0") fun observePreferences(): Flow<Preferences?>

    @Query("SELECT * FROM categories ORDER BY name COLLATE NOCASE") suspend fun categories(): List<Category>
    @Query("SELECT * FROM activities ORDER BY name COLLATE NOCASE") suspend fun activities(): List<Activity>
    @Query("SELECT * FROM sessions ORDER BY startTime DESC") suspend fun sessions(): List<Session>
    @Query("SELECT * FROM sessions WHERE endTime IS NULL ORDER BY startTime DESC, id DESC") suspend fun running(): List<Session>
    @Query("SELECT * FROM sessions WHERE id = :id") suspend fun session(id: String): Session?
    @Query("SELECT * FROM preferences WHERE id = 0") suspend fun preferences(): Preferences?

    @Upsert suspend fun save(value: Category)
    @Upsert suspend fun save(value: Activity)
    @Upsert suspend fun save(value: Session)
    @Upsert suspend fun save(value: Preferences)

    @Query("DELETE FROM categories WHERE id = :id") suspend fun deleteCategory(id: String)
    @Query("DELETE FROM activities WHERE id = :id") suspend fun deleteActivity(id: String)
    @Query("DELETE FROM sessions WHERE id = :id") suspend fun deleteSession(id: String)
    @Query("DELETE FROM sessions") suspend fun clearSessions()
    @Query("DELETE FROM activities") suspend fun clearActivities()
    @Query("DELETE FROM categories") suspend fun clearCategories()
}

@Database(entities = [Category::class, Activity::class, Session::class, Preferences::class], version = 1)
abstract class CronosDatabase : RoomDatabase() {
    abstract fun dao(): CronosDao

    companion object {
        @Volatile private var instance: CronosDatabase? = null

        fun get(context: Context): CronosDatabase = instance ?: synchronized(this) {
            instance ?: Room.databaseBuilder(context.applicationContext, CronosDatabase::class.java, "cronos.db")
                .build().also { instance = it }
        }
    }
}

class CronosRepository(private val db: CronosDatabase) {
    private val dao = db.dao()
    val documents = combine(
        dao.observeCategories(),
        dao.observeActivities(),
        dao.observeSessions(),
        dao.observePreferences(),
    ) { categories, activities, sessions, preferences ->
        Backup(categories = categories, activities = activities, sessions = sessions, preferences = preferences ?: Preferences())
    }

    suspend fun snapshot() = db.withTransaction {
        Backup(categories = dao.categories(), activities = dao.activities(), sessions = dao.sessions(),
            preferences = dao.preferences() ?: Preferences())
    }

    suspend fun saveCategory(value: Category) = dao.save(value)
    suspend fun saveActivity(value: Activity) = dao.save(value)
    suspend fun deleteCategory(id: String) = dao.deleteCategory(id)
    suspend fun deleteActivity(id: String) = dao.deleteActivity(id)
    suspend fun deleteSession(id: String) = dao.deleteSession(id)

    suspend fun saveSession(value: Session) = db.withTransaction {
        val end = value.endTime
        require(end != null && end > value.startTime) { "El fin debe ser posterior al inicio." }
        require(dao.session(value.id)?.let { it.endTime != null } != false) {
            "Detén el cronómetro antes de editar la sesión."
        }
        dao.save(value)
    }

    private suspend fun stop(session: Session, now: Long) {
        dao.save(session.copy(endTime = maxOf(session.startTime + 1, now)))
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

    suspend fun restore(backup: Backup) {
        BackupFiles.validate(backup)
        db.withTransaction {
            dao.clearSessions()
            dao.clearActivities()
            dao.clearCategories()
            backup.categories.forEach { dao.save(it) }
            backup.activities.forEach { dao.save(it) }
            backup.sessions.forEach { dao.save(it) }
            dao.save(backup.preferences)
        }
    }
}

fun newId(): String = UUID.randomUUID().toString()
