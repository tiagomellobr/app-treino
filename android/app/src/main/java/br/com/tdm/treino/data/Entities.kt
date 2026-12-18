package br.com.tdm.treino.data

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import java.time.LocalDate
import kotlin.math.round

@Entity(tableName = "training_type")
data class TrainingType(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String = "",
    val description: String? = null,
    val color: String = "#3B82F6",
    /** Intensity Factor used in TSS = (min x IF^2) / 60 x 100. Range 0.50..1.50. */
    val intensityFactor: Double = 1.0,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis(),
)

@Entity(
    tableName = "training",
    foreignKeys = [
        ForeignKey(
            entity = TrainingType::class,
            parentColumns = ["id"],
            childColumns = ["trainingTypeId"],
            onDelete = ForeignKey.CASCADE,
        )
    ],
    indices = [Index("trainingTypeId"), Index("date")],
)
data class Training(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val trainingTypeId: Long = 0,
    val date: LocalDate = LocalDate.now(),
    val durationMinutes: Int = 0,
    val distanceMeters: Int = 0,
    /** TSS = (durationMinutes x IF^2) / 60 x 100, recalculated on every save. */
    val tss: Double = 0.0,
    val notes: String? = null,
    /** Planned sessions only feed the projected PMC lines until marked as done. */
    val planned: Boolean = false,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis(),
) {
    companion object {
        fun calculateTss(durationMinutes: Int, intensityFactor: Double): Double {
            if (durationMinutes <= 0) return 0.0
            return round(durationMinutes * intensityFactor * intensityFactor / 60.0 * 100.0 * 100.0) / 100.0
        }
    }
}

@Entity(tableName = "training_event", indices = [Index("date")])
data class Event(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String = "",
    val date: LocalDate = LocalDate.now(),
    val description: String? = null,
    val color: String = "#F59E0B",
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis(),
)

/** A training joined with its type, the shape every screen consumes. */
data class TrainingWithType(
    @ColumnInfo(name = "id") val id: Long,
    @ColumnInfo(name = "trainingTypeId") val trainingTypeId: Long,
    @ColumnInfo(name = "date") val date: LocalDate,
    @ColumnInfo(name = "durationMinutes") val durationMinutes: Int,
    @ColumnInfo(name = "distanceMeters") val distanceMeters: Int,
    @ColumnInfo(name = "tss") val tss: Double,
    @ColumnInfo(name = "notes") val notes: String?,
    @ColumnInfo(name = "planned") val planned: Boolean,
    @ColumnInfo(name = "typeName") val typeName: String,
    @ColumnInfo(name = "typeColor") val typeColor: String,
    @ColumnInfo(name = "typeIntensityFactor") val typeIntensityFactor: Double,
)
