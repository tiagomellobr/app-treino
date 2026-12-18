package br.com.tdm.treino.data

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

private const val TRAINING_JOIN = """
    SELECT t.id AS id, t.trainingTypeId AS trainingTypeId, t.date AS date,
           t.durationMinutes AS durationMinutes, t.distanceMeters AS distanceMeters,
           t.tss AS tss, t.notes AS notes, t.planned AS planned,
           tt.name AS typeName, tt.color AS typeColor, tt.intensityFactor AS typeIntensityFactor
    FROM training t JOIN training_type tt ON tt.id = t.trainingTypeId
"""

@Dao
interface TrainingTypeDao {
    @Query("SELECT * FROM training_type ORDER BY name")
    fun observeAll(): Flow<List<TrainingType>>

    @Query("SELECT * FROM training_type ORDER BY name")
    suspend fun all(): List<TrainingType>

    @Query("SELECT * FROM training_type WHERE id = :id")
    suspend fun byId(id: Long): TrainingType?

    @Query("SELECT COUNT(*) FROM training_type")
    suspend fun count(): Int

    @Insert
    suspend fun insert(type: TrainingType): Long

    @Update
    suspend fun update(type: TrainingType)

    @Delete
    suspend fun delete(type: TrainingType)

    @Query("SELECT COUNT(*) FROM training WHERE trainingTypeId = :id")
    suspend fun trainingCount(id: Long): Int

    @Query("DELETE FROM training_type")
    suspend fun deleteAll()
}

@Dao
interface TrainingDao {
    @Query("$TRAINING_JOIN ORDER BY t.date DESC, t.id DESC")
    fun observeAll(): Flow<List<TrainingWithType>>

    @Query("$TRAINING_JOIN ORDER BY t.date DESC, t.id DESC")
    suspend fun all(): List<TrainingWithType>

    @Query("$TRAINING_JOIN WHERE t.id = :id")
    suspend fun byId(id: Long): TrainingWithType?

    @Query("SELECT * FROM training")
    suspend fun allRaw(): List<Training>

    @Insert
    suspend fun insert(training: Training): Long

    @Update
    suspend fun update(training: Training)

    @Query("DELETE FROM training WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("UPDATE training SET planned = 0, updatedAt = :now WHERE id = :id")
    suspend fun markDone(id: Long, now: Long = System.currentTimeMillis())

    @Query("DELETE FROM training")
    suspend fun deleteAll()
}

@Dao
interface EventDao {
    @Query("SELECT * FROM training_event ORDER BY date DESC")
    fun observeAll(): Flow<List<Event>>

    @Query("SELECT * FROM training_event ORDER BY date")
    suspend fun all(): List<Event>

    @Query("SELECT * FROM training_event WHERE id = :id")
    suspend fun byId(id: Long): Event?

    @Insert
    suspend fun insert(event: Event): Long

    @Update
    suspend fun update(event: Event)

    @Query("DELETE FROM training_event WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("DELETE FROM training_event")
    suspend fun deleteAll()
}
