package com.fabricioarce.cronos

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import kotlinx.serialization.Serializable

@Serializable
@Entity(tableName = "categories")
data class Category(@PrimaryKey val id: String, val name: String, val color: Long)

@Serializable
@Entity(
    tableName = "activities",
    foreignKeys = [ForeignKey(
        entity = Category::class, parentColumns = ["id"], childColumns = ["categoryId"],
        onDelete = ForeignKey.SET_NULL,
    )],
    indices = [Index("categoryId")],
)
data class Activity(
    @PrimaryKey val id: String,
    val name: String,
    val color: Long,
    val icon: String,
    val categoryId: String? = null,
    val dailyMinutes: Int? = null,
    val weeklyMinutes: Int? = null,
)

@Serializable
@Entity(
    tableName = "sessions",
    foreignKeys = [ForeignKey(
        entity = Activity::class, parentColumns = ["id"], childColumns = ["activityId"],
        onDelete = ForeignKey.CASCADE,
    )],
    indices = [Index("activityId")],
)
data class Session(
    @PrimaryKey val id: String,
    val activityId: String,
    val startTime: Long,
    val endTime: Long? = null,
    val note: String = "",
)

@Serializable
@Entity(
    tableName = "session_pauses",
    foreignKeys = [ForeignKey(
        entity = Session::class, parentColumns = ["id"], childColumns = ["sessionId"],
        onDelete = ForeignKey.CASCADE,
    )],
    indices = [Index("sessionId")],
)
data class SessionPause(
    @PrimaryKey val id: String,
    val sessionId: String,
    val startTime: Long,
    val endTime: Long? = null,
)

@Serializable
@Entity(tableName = "counters")
data class Counter(
    @PrimaryKey val id: String,
    val name: String,
    val value: Int,
    val color: Long,
    val createdAt: Long,
    val order: Long,
)

@Serializable
@Entity(
    tableName = "counter_notes",
    foreignKeys = [ForeignKey(
        entity = Counter::class, parentColumns = ["id"], childColumns = ["counterId"],
        onDelete = ForeignKey.CASCADE,
    )],
    indices = [Index("counterId")],
)
data class CounterNote(
    @PrimaryKey val id: String,
    val counterId: String,
    val text: String,
    val createdAt: Long,
)

internal const val COUNTER_NOTE_LIMIT = 200

internal fun Counter.adjustedBy(delta: Int) =
    copy(value = (value.toLong() + delta).coerceIn(0L, Int.MAX_VALUE.toLong()).toInt())

enum class AppTheme { SYSTEM, LIGHT, DARK }

@Serializable
@Entity(tableName = "preferences")
data class Preferences(
    @PrimaryKey val id: Int = 0,
    val weekStart: Int = 1,
    val concurrent: Boolean = false,
    val theme: AppTheme = AppTheme.SYSTEM,
    val notification: Boolean = false,
)

internal const val BACKUP_VERSION = 2

@Serializable
data class Backup(
    val version: Int = BACKUP_VERSION,
    val categories: List<Category> = emptyList(),
    val activities: List<Activity> = emptyList(),
    val sessions: List<Session> = emptyList(),
    val preferences: Preferences = Preferences(),
    val pauses: List<SessionPause> = emptyList(),
    val counters: List<Counter> = emptyList(),
    val counterNotes: List<CounterNote> = emptyList(),
) {
    val pausesBySession by lazy { pauses.groupBy { it.sessionId } }
    val canSeedDemo get() = activities.isEmpty() && categories.isEmpty() && counters.isEmpty()
}
