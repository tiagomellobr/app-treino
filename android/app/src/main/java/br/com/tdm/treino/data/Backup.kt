package br.com.tdm.treino.data

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.time.LocalDate

/**
 * JSON interchange format, shared with the Symfony web app
 * (`php bin/console app:export-json`).
 */
@Serializable
data class BackupFile(
    val version: Int = 1,
    val exportedAt: String = "",
    val trainingTypes: List<BackupType> = emptyList(),
    val trainings: List<BackupTraining> = emptyList(),
    val events: List<BackupEvent> = emptyList(),
)

@Serializable
data class BackupType(
    val id: Long,
    val name: String,
    val description: String? = null,
    val color: String = "#3B82F6",
    val intensityFactor: Double = 1.0,
)

@Serializable
data class BackupTraining(
    val id: Long = 0,
    val trainingTypeId: Long,
    val date: String,
    val durationMinutes: Int,
    val distanceMeters: Int = 0,
    val notes: String? = null,
    val planned: Boolean = false,
)

@Serializable
data class BackupEvent(
    val id: Long = 0,
    val name: String,
    val date: String,
    val description: String? = null,
    val color: String = "#F59E0B",
)

data class BackupData(
    val trainingTypes: List<TrainingType>,
    val trainings: List<Training>,
    val events: List<Event>,
)

object Backup {
    private val json = Json {
        ignoreUnknownKeys = true
        prettyPrint = true
        encodeDefaults = true
    }

    fun export(types: List<TrainingType>, trainings: List<Training>, events: List<Event>): String {
        val file = BackupFile(
            version = 1,
            exportedAt = LocalDate.now().toString(),
            trainingTypes = types.map {
                BackupType(it.id, it.name, it.description, it.color, it.intensityFactor)
            },
            trainings = trainings.map {
                BackupTraining(
                    it.id, it.trainingTypeId, it.date.toString(), it.durationMinutes,
                    it.distanceMeters, it.notes, it.planned,
                )
            },
            events = events.map { BackupEvent(it.id, it.name, it.date.toString(), it.description, it.color) },
        )
        return json.encodeToString(BackupFile.serializer(), file)
    }

    /** Throws IllegalArgumentException when the payload is not a valid backup. */
    fun parse(text: String): BackupData {
        val file = try {
            json.decodeFromString(BackupFile.serializer(), text)
        } catch (e: Exception) {
            throw IllegalArgumentException("Arquivo JSON inválido: ${e.message}")
        }
        if (file.trainingTypes.isEmpty() && file.trainings.isEmpty() && file.events.isEmpty()) {
            throw IllegalArgumentException("O arquivo não contém dados para importar.")
        }

        val types = file.trainingTypes.map {
            TrainingType(
                id = it.id,
                name = it.name,
                description = it.description,
                color = it.color,
                intensityFactor = it.intensityFactor.coerceIn(0.5, 1.5),
            )
        }
        val ifById = types.associate { it.id to it.intensityFactor }

        val trainings = file.trainings.map {
            Training(
                id = it.id,
                trainingTypeId = it.trainingTypeId,
                date = LocalDate.parse(it.date),
                durationMinutes = it.durationMinutes,
                distanceMeters = it.distanceMeters,
                tss = Training.calculateTss(it.durationMinutes, ifById[it.trainingTypeId] ?: 1.0),
                notes = it.notes,
                planned = it.planned,
            )
        }
        val events = file.events.map {
            Event(
                id = it.id,
                name = it.name,
                date = LocalDate.parse(it.date),
                description = it.description,
                color = it.color,
            )
        }

        return BackupData(types, trainings, events)
    }
}
