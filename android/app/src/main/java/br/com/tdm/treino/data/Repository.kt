package br.com.tdm.treino.data

import android.content.Context
import kotlinx.coroutines.flow.Flow

class Repository(context: Context) {
    private val db = AppDatabase.get(context)
    private val types = db.trainingTypeDao()
    private val trainings = db.trainingDao()
    private val events = db.eventDao()

    // -- Training types ----------------------------------------------------

    fun observeTypes(): Flow<List<TrainingType>> = types.observeAll()
    suspend fun allTypes(): List<TrainingType> = types.all()
    suspend fun type(id: Long): TrainingType? = types.byId(id)
    suspend fun trainingCountForType(id: Long): Int = types.trainingCount(id)

    suspend fun saveType(type: TrainingType): Long {
        return if (type.id == 0L) {
            types.insert(type)
        } else {
            types.update(type.copy(updatedAt = System.currentTimeMillis()))
            // IF may have changed: every training of this type needs its TSS recomputed.
            recalculateTss(type.id, type.intensityFactor)
            type.id
        }
    }

    suspend fun deleteType(type: TrainingType) = types.delete(type)

    private suspend fun recalculateTss(typeId: Long, intensityFactor: Double) {
        trainings.allRaw()
            .filter { it.trainingTypeId == typeId }
            .forEach {
                trainings.update(
                    it.copy(
                        tss = Training.calculateTss(it.durationMinutes, intensityFactor),
                        updatedAt = System.currentTimeMillis(),
                    )
                )
            }
    }

    // -- Trainings ---------------------------------------------------------

    fun observeTrainings(): Flow<List<TrainingWithType>> = trainings.observeAll()
    suspend fun allTrainings(): List<TrainingWithType> = trainings.all()
    suspend fun training(id: Long): TrainingWithType? = trainings.byId(id)

    /** Persists a session with TSS derived from its type's intensity factor. */
    suspend fun saveTraining(training: Training): Long {
        val intensityFactor = types.byId(training.trainingTypeId)?.intensityFactor ?: 1.0
        val withTss = training.copy(
            tss = Training.calculateTss(training.durationMinutes, intensityFactor),
            updatedAt = System.currentTimeMillis(),
        )
        return if (training.id == 0L) trainings.insert(withTss)
        else {
            trainings.update(withTss)
            training.id
        }
    }

    suspend fun deleteTraining(id: Long) = trainings.deleteById(id)
    suspend fun markDone(id: Long) = trainings.markDone(id)

    // -- Events ------------------------------------------------------------

    fun observeEvents(): Flow<List<Event>> = events.observeAll()
    suspend fun allEvents(): List<Event> = events.all()
    suspend fun event(id: Long): Event? = events.byId(id)

    suspend fun saveEvent(event: Event): Long =
        if (event.id == 0L) events.insert(event)
        else {
            events.update(event.copy(updatedAt = System.currentTimeMillis()))
            event.id
        }

    suspend fun deleteEvent(id: Long) = events.deleteById(id)

    // -- Backup ------------------------------------------------------------

    suspend fun exportJson(): String = Backup.export(types.all(), trainings.allRaw(), events.all())

    /** Replaces the whole database with the backup's contents. */
    suspend fun importJson(json: String): ImportResult {
        val data = Backup.parse(json)

        trainings.deleteAll()
        events.deleteAll()
        types.deleteAll()

        val typeIdMap = HashMap<Long, Long>()
        data.trainingTypes.forEach { t ->
            typeIdMap[t.id] = types.insert(t.copy(id = 0))
        }
        var skipped = 0
        data.trainings.forEach { t ->
            val typeId = typeIdMap[t.trainingTypeId]
            if (typeId == null) {
                skipped++
            } else {
                trainings.insert(t.copy(id = 0, trainingTypeId = typeId))
            }
        }
        data.events.forEach { events.insert(it.copy(id = 0)) }

        return ImportResult(
            types = data.trainingTypes.size,
            trainings = data.trainings.size - skipped,
            events = data.events.size,
            skipped = skipped,
        )
    }

    /** First run: a handful of types so the app is usable right away. */
    suspend fun seedIfEmpty() {
        if (types.count() > 0) return
        listOf(
            TrainingType(name = "Recuperação", color = "#38BDF8", intensityFactor = 0.65,
                description = "Sessão regenerativa, bem leve."),
            TrainingType(name = "Endurance (Z2)", color = "#22C55E", intensityFactor = 0.80,
                description = "Base aeróbica, ritmo conversável."),
            TrainingType(name = "Tempo", color = "#F59E0B", intensityFactor = 0.90,
                description = "Ritmo sustentado moderado-forte."),
            TrainingType(name = "Limiar", color = "#EF4444", intensityFactor = 1.00,
                description = "Perto do limiar anaeróbico."),
            TrainingType(name = "Intervalado (VO2)", color = "#8B5CF6", intensityFactor = 1.15,
                description = "Tiros curtos em alta intensidade."),
            TrainingType(name = "Força", color = "#64748B", intensityFactor = 0.85,
                description = "Treino de força/musculação."),
        ).forEach { types.insert(it) }
    }
}

data class ImportResult(val types: Int, val trainings: Int, val events: Int, val skipped: Int)
