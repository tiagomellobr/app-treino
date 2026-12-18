package br.com.tdm.treino.domain

import br.com.tdm.treino.data.TrainingWithType
import java.time.LocalDate
import kotlin.math.exp
import kotlin.math.round

data class PmcDay(
    val date: LocalDate,
    val tss: Double,
    val ctl: Double,
    val atl: Double,
    val tsb: Double,
)

/**
 * Performance Management Chart based on the fitness-fatigue (supercompensation) model.
 *
 * CTL (Chronic Training Load / Fitness)  - 42-day exponential weighted avg
 * ATL (Acute Training Load  / Fatigue)   - 7-day  exponential weighted avg
 * TSB (Training Stress Balance / Form)   = CTL(yesterday) - ATL(yesterday)
 */
object PmcService {
    const val CTL_DAYS = 42
    const val ATL_DAYS = 7

    private val CTL_FACTOR = exp(-1.0 / CTL_DAYS)
    private val ATL_FACTOR = exp(-1.0 / ATL_DAYS)

    /**
     * Calculate PMC for a display range. Pass the full history so CTL/ATL converge
     * before the display window starts; one entry per calendar day in [start, end].
     */
    fun calculate(
        allTrainings: List<TrainingWithType>,
        displayStart: LocalDate,
        displayEnd: LocalDate,
    ): List<PmcDay> {
        if (allTrainings.isEmpty()) return emptyRange(displayStart, displayEnd)

        val tssByDate = HashMap<LocalDate, Double>()
        var earliest: LocalDate? = null
        for (t in allTrainings) {
            tssByDate[t.date] = (tssByDate[t.date] ?: 0.0) + t.tss
            if (earliest == null || t.date < earliest) earliest = t.date
        }

        var ctl = 0.0
        var atl = 0.0
        var current = minOf(earliest!!, displayStart)
        val result = ArrayList<PmcDay>()

        while (current <= displayEnd) {
            val tss = tssByDate[current] ?: 0.0
            val tsb = ctl - atl

            ctl = ctl * CTL_FACTOR + tss * (1 - CTL_FACTOR)
            atl = atl * ATL_FACTOR + tss * (1 - ATL_FACTOR)

            if (current >= displayStart) {
                result += PmcDay(current, r1(tss), r1(ctl), r1(atl), r1(tsb))
            }
            current = current.plusDays(1)
        }

        return result
    }

    /** Latest CTL/ATL/TSB values (today's snapshot). */
    fun currentStats(allTrainings: List<TrainingWithType>): PmcDay {
        val today = LocalDate.now()
        if (allTrainings.isEmpty()) return PmcDay(today, 0.0, 0.0, 0.0, 0.0)
        return calculate(allTrainings, today, today).firstOrNull()
            ?: PmcDay(today, 0.0, 0.0, 0.0, 0.0)
    }

    private fun emptyRange(start: LocalDate, end: LocalDate): List<PmcDay> {
        val result = ArrayList<PmcDay>()
        var current = start
        while (current <= end) {
            result += PmcDay(current, 0.0, 0.0, 0.0, 0.0)
            current = current.plusDays(1)
        }
        return result
    }

    private fun r1(v: Double) = round(v * 10.0) / 10.0
}
