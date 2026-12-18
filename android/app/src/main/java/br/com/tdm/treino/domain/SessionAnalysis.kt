package br.com.tdm.treino.domain

import br.com.tdm.treino.data.Event
import br.com.tdm.treino.data.TrainingWithType
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import kotlin.math.abs
import kotlin.math.roundToInt

data class Label(val label: String, val text: String, val tone: Tone, val extra: String? = null)

data class Pace(val secPerKm: Double, val pace: String, val unit: String, val kmh: Double) {
    val display: String get() = pace + unit
}

data class SessionPmc(
    val preCtl: Double,
    val preAtl: Double,
    val preTsb: Double,
    val postCtl: Double,
    val postAtl: Double,
    val nextTsb: Double,
    val dayTss: Double,
)

data class RecentSession(val training: TrainingWithType, val pace: String?, val current: Boolean)

data class SameType(
    val count: Int,
    val avgTss: Double,
    val avgDuration: Double,
    val avgDistance: Double?,
    val avgPace: Double?,
    val records: List<String>,
    val recent: List<RecentSession>,
)

data class SessionWeek(
    val start: LocalDate,
    val tss: Double,
    val sessions: Int,
    val minutes: Int,
    val share: Double,
)

data class SessionEventImpact(
    val name: String,
    val date: LocalDate,
    val color: String,
    val daysTo: Int,
    val ctl: Double,
    val tsb: Double,
    val raceTsb: Double,
)

data class SessionAnalysis(
    val planned: Boolean,
    val intensity: Label,
    val load: Label,
    val relative: Label,
    val relativeRatio: Double?,
    val pace: Pace?,
    val pmc: SessionPmc,
    val insights: List<Item>,
    val same: SameType,
    val week: SessionWeek,
    val event: SessionEventImpact?,
    val window: List<PmcDay>,
    val prev: TrainingWithType?,
    val next: TrainingWithType?,
)

/**
 * Descriptive analysis of a single session: intensity, load relative to fitness,
 * form going in and coming out, how it compares with past sessions of the same type,
 * and its effect on the next event.
 */
object TrainingSessionAnalysisService {
    private const val WINDOW_BEFORE = 21L
    private const val WINDOW_AFTER = 14L

    fun analyze(
        training: TrainingWithType,
        allTrainings: List<TrainingWithType>,
        events: List<Event>,
        today: LocalDate,
    ): SessionAnalysis {
        val date = training.date
        val tss = training.tss
        val ifactor = training.typeIntensityFactor

        // Load the athlete actually carries: done sessions plus planned ones not yet overdue.
        // The analysed session is always included, even if it is an overdue plan.
        val series = allTrainings.filter { it.id == training.id || !it.planned || it.date >= today }
        val without = series.filter { it.id != training.id }

        val window = PmcService.calculate(
            series,
            date.minusDays(WINDOW_BEFORE),
            date.plusDays(WINDOW_AFTER),
        )
        val idx = WINDOW_BEFORE.toInt()
        val pre = window[idx - 1]
        val day = window[idx]
        val next = window[idx + 1]

        val preCtl = pre.ctl
        val preTsb = day.tsb // form entering the day
        val ratio = if (preCtl >= 10) tss / preCtl else null
        val prevDayTss = pre.tss
        val dayTss = day.tss

        val nextEvent = nextEvent(events, date)
        val prevEvent = previousEvent(events, date)
        val daysToEvent = nextEvent?.let { ChronoUnit.DAYS.between(date, it.date).toInt() }
        val daysFromEvent = prevEvent?.let { ChronoUnit.DAYS.between(it.date, date).toInt() }

        val same = sameType(training, allTrainings)

        return SessionAnalysis(
            planned = training.planned,
            intensity = intensityZone(ifactor),
            load = loadCategory(tss),
            relative = relativeLoad(ratio, preCtl),
            relativeRatio = ratio,
            pace = pace(training.distanceMeters, training.durationMinutes),
            pmc = SessionPmc(
                preCtl = preCtl,
                preAtl = pre.atl,
                preTsb = preTsb,
                postCtl = day.ctl,
                postAtl = day.atl,
                nextTsb = next.tsb,
                dayTss = dayTss,
            ),
            insights = insights(
                training, tss, ifactor, ratio, preTsb, prevDayTss, preCtl, dayTss,
                daysToEvent, daysFromEvent, nextEvent, prevEvent, same,
            ),
            same = same,
            week = week(series, training),
            event = nextEvent?.let { eventImpact(series, without, it, daysToEvent!!) },
            window = window,
            prev = neighbours(training, allTrainings).first,
            next = neighbours(training, allTrainings).second,
        )
    }

    // -- Classification ----------------------------------------------------

    fun intensityZone(ifactor: Double): Label = when {
        ifactor < 0.75 -> Label(
            "Recuperação", "Esforço muito leve, promove circulação e recuperação ativa.", Tone.INFO,
        )
        ifactor < 0.85 -> Label(
            "Endurance (Z2)",
            "Base aeróbica: melhora eficiência e resistência com baixo custo de recuperação.", Tone.GOOD,
        )
        ifactor < 0.95 -> Label(
            "Tempo",
            "Ritmo sustentado moderado-forte. Bom para resistência muscular, cansa mais que Z2.", Tone.NEUTRAL,
        )
        ifactor < 1.05 -> Label(
            "Limiar",
            "Perto do limiar: estímulo forte para elevar o ritmo sustentável. Exige recuperação.", Tone.WARN,
        )
        else -> Label(
            "VO2máx / Anaeróbico",
            "Alta intensidade: desenvolve potência e capacidade máxima. Alto custo de recuperação.", Tone.DANGER,
        )
    }

    private fun loadCategory(tss: Double): Label = when {
        tss < 150 -> Label("Baixa", "Recuperação geralmente completa até o dia seguinte.", Tone.GOOD, "< 24h")
        tss < 300 -> Label(
            "Moderada", "Alguma fadiga no dia seguinte; recuperado em cerca de 2 dias.", Tone.NEUTRAL, "24–48h",
        )
        tss < 450 -> Label("Alta", "Fadiga residual por 2 dias ou mais.", Tone.WARN, "48–72h")
        else -> Label("Muito alta", "Fadiga por vários dias; planeje recuperação.", Tone.DANGER, "> 72h")
    }

    private fun relativeLoad(ratio: Double?, ctl: Double): Label {
        if (ratio == null) {
            return Label(
                "—", "Fitness (CTL) ainda baixo para comparar a sessão com sua carga habitual.", Tone.NEUTRAL,
            )
        }
        val (label, textTone) = when {
            ratio >= 2.0 -> "Sessão grande" to
                ("Mais que o dobro da sua carga diária média — estímulo bem acima do habitual." to Tone.WARN)
            ratio >= 1.0 -> "Sessão-chave" to
                ("Acima da sua carga diária média: é o tipo de sessão que faz o fitness subir." to Tone.GOOD)
            ratio >= 0.5 -> "Moderada" to
                ("Próxima da sua carga diária média; ajuda a manter o fitness." to Tone.NEUTRAL)
            else -> "Leve" to
                ("Bem abaixo da sua carga média — sessão de recuperação ou complemento." to Tone.INFO)
        }
        return Label(
            label,
            "${textTone.first} (${Fmt.num(ratio, 2)}× o CTL de ${Fmt.num(ctl)})",
            textTone.second,
        )
    }

    fun pace(meters: Int, minutes: Int): Pace? {
        if (meters <= 0 || minutes <= 0) return null
        val secPerKm = minutes * 60.0 / (meters / 1000.0)
        val kmh = meters / 1000.0 / (minutes / 60.0)
        // Slow enough to be swimming: per-100m pace reads naturally there.
        val (unit, scale) = paceUnit(kmh)
        return Pace(secPerKm, formatPace(secPerKm * scale), unit, kmh)
    }

    // -- Insights ----------------------------------------------------------

    private fun insights(
        training: TrainingWithType,
        tss: Double,
        ifactor: Double,
        ratio: Double?,
        preTsb: Double,
        prevDayTss: Double,
        preCtl: Double,
        dayTss: Double,
        daysToEvent: Int?,
        daysFromEvent: Int?,
        nextEvent: Event?,
        prevEvent: Event?,
        same: SameType,
    ): List<Item> {
        val items = ArrayList<Item>()
        val hard = ifactor >= 0.95 || (ratio != null && ratio >= 1.5)
        val easy = ifactor < 0.8 && (ratio == null || ratio < 1.0)
        val verb = if (training.planned) "está planejada" else "foi feita"

        // Form going in.
        when {
            preTsb < -25 && hard -> items += Item(
                Tone.DANGER,
                "Sessão forte que $verb com fadiga alta (TSB ${Fmt.signed(preTsb)}). " +
                    "A qualidade tende a cair e o risco de lesão aumenta — considere trocar por algo leve.",
            )
            preTsb < -25 && easy -> items += Item(
                Tone.GOOD,
                "Boa escolha: sessão leve num momento de fadiga alta (TSB ${Fmt.signed(preTsb)}) ajuda a recuperar.",
            )
            preTsb >= 5 && hard -> items += Item(
                Tone.GOOD,
                "Sessão forte com forma positiva (TSB ${Fmt.signed(preTsb)}) — momento ideal para um treino-chave.",
            )
            preTsb >= 5 && ratio != null && ratio < 0.5 && (daysToEvent == null || daysToEvent > 7) -> items += Item(
                Tone.INFO,
                "Você estava descansado (TSB ${Fmt.signed(preTsb)}): daria para aproveitar com uma sessão mais forte.",
            )
            preTsb >= -25 && preTsb < -10 -> items += Item(
                Tone.NEUTRAL,
                "${if (training.planned) "Planejada" else "Feita"} em zona produtiva (TSB ${Fmt.signed(preTsb)}): " +
                    "fadiga controlada, boa para gerar adaptação.",
            )
        }

        // Back-to-back hard days.
        if (preCtl >= 10 && prevDayTss >= preCtl * 1.5 && ratio != null && ratio >= 1.5) {
            items += Item(
                Tone.WARN,
                "Dois dias fortes seguidos (véspera: ${Fmt.num(prevDayTss, 0)} TSS). " +
                    "Intercalar com um dia leve melhora a absorção.",
            )
        }
        if (dayTss > tss + 0.5) {
            items += Item(
                Tone.NEUTRAL,
                "Houve outras sessões no mesmo dia: carga total do dia ${Fmt.num(dayTss, 0)} TSS.",
            )
        }

        // Event context.
        if (nextEvent != null && daysToEvent != null) {
            when {
                daysToEvent == 0 -> items += Item(
                    Tone.INFO, "Esta sessão é no dia do evento \"${nextEvent.name}\".",
                )
                daysToEvent <= 3 && (hard || tss >= 100) -> items += Item(
                    Tone.DANGER,
                    "Faltam $daysToEvent dia(s) para \"${nextEvent.name}\": sessão pesada demais para a reta final. " +
                        "Prefira só ativação curta.",
                )
                daysToEvent <= 3 -> items += Item(
                    Tone.GOOD,
                    "Sessão leve a $daysToEvent dia(s) de \"${nextEvent.name}\" — adequada para a reta final.",
                )
                daysToEvent <= 14 && ratio != null && ratio >= 1.5 && training.durationMinutes >= 90 -> items += Item(
                    Tone.WARN,
                    "Em pleno polimento ($daysToEvent dias para \"${nextEvent.name}\"), sessão longa. " +
                        "No taper corte volume e mantenha intensidade curta.",
                )
                daysToEvent <= 14 -> items += Item(
                    Tone.NEUTRAL, "Dentro do polimento: $daysToEvent dias para \"${nextEvent.name}\".",
                )
            }
        }
        if (prevEvent != null && daysFromEvent != null && daysFromEvent in 1..4) {
            items += if (hard) {
                Item(
                    Tone.WARN,
                    "Apenas $daysFromEvent dia(s) após \"${prevEvent.name}\": sessão intensa cedo demais. " +
                        "Os primeiros dias pós-prova pedem recuperação.",
                )
            } else {
                Item(
                    Tone.GOOD,
                    "Recuperação pós-prova ($daysFromEvent dia(s) após \"${prevEvent.name}\") — intensidade adequada.",
                )
            }
        }

        // Same-type comparison.
        if (same.count >= 2) {
            val avgTss = same.avgTss
            if (avgTss > 0) {
                val d = (tss - avgTss) / avgTss * 100
                if (abs(d) >= 25) {
                    items += Item(
                        if (d > 0) Tone.INFO else Tone.NEUTRAL,
                        "${if (d > 0) "+" else ""}${d.roundToInt()}% de carga em relação à sua média neste tipo " +
                            "(${Fmt.num(avgTss, 0)} TSS).",
                    )
                }
            }
            if (same.avgPace != null && training.distanceMeters > 0) {
                val p = pace(training.distanceMeters, training.durationMinutes)!!
                val (unit, scale) = paceUnit(p.kmh)
                val diff = (p.secPerKm - same.avgPace) * scale
                val avg = formatPace(same.avgPace * scale) + unit
                if (abs(diff) / (same.avgPace * scale) >= 0.02) {
                    items += if (diff < 0) {
                        Item(Tone.GOOD, "Ritmo ${formatPace(-diff)}$unit mais rápido que sua média neste tipo ($avg).")
                    } else {
                        Item(Tone.INFO, "Ritmo ${formatPace(diff)}$unit mais lento que sua média neste tipo ($avg).")
                    }
                }
            }
            same.records.forEach { items += Item(Tone.GOOD, it) }
        } else if (same.count == 0) {
            items += Item(
                Tone.INFO,
                if (training.planned) "Ainda não há sessões realizadas deste tipo para comparar."
                else "Primeira sessão realizada deste tipo — ainda sem base de comparação.",
            )
        }

        return items
    }

    // -- Comparisons -------------------------------------------------------

    private fun sameType(training: TrainingWithType, all: List<TrainingWithType>): SameType {
        val others = all.filter {
            !it.planned && it.id != training.id && it.trainingTypeId == training.trainingTypeId
        }
        val count = others.size
        val withDist = others.filter { it.distanceMeters > 0 }

        val records = ArrayList<String>()
        if (!training.planned && count >= 2) {
            val maxDuration = others.maxOf { it.durationMinutes }
            if (training.durationMinutes > 0 && training.durationMinutes > maxDuration) {
                records += "🏅 Sessão mais longa já registrada neste tipo."
            }
            val maxDistance = others.maxOf { it.distanceMeters }
            if (training.distanceMeters > 0 && training.distanceMeters > maxDistance) {
                records += "🏅 Maior distância já registrada neste tipo."
            }
        }

        // Last sessions of this type, this one included, newest first.
        val recent = (others + if (training.planned) emptyList() else listOf(training))
            .sortedWith(compareByDescending<TrainingWithType> { it.date }.thenByDescending { it.id })
            .take(8)
            .map { RecentSession(it, pace(it.distanceMeters, it.durationMinutes)?.display, it.id == training.id) }

        return SameType(
            count = count,
            avgTss = if (count > 0) others.sumOf { it.tss } / count else 0.0,
            avgDuration = if (count > 0) others.sumOf { it.durationMinutes }.toDouble() / count else 0.0,
            avgDistance = if (withDist.isNotEmpty())
                withDist.sumOf { it.distanceMeters }.toDouble() / withDist.size else null,
            avgPace = if (withDist.isNotEmpty())
                withDist.sumOf { it.durationMinutes * 60.0 } /
                    (withDist.sumOf { it.distanceMeters }.toDouble() / 1000.0)
            else null,
            records = records,
            recent = recent,
        )
    }

    private fun week(series: List<TrainingWithType>, training: TrainingWithType): SessionWeek {
        val start = training.date.with(DayOfWeek.MONDAY)
        val end = start.plusDays(7)
        val inWeek = series.filter { it.date >= start && it.date < end }
        val total = inWeek.sumOf { it.tss }

        return SessionWeek(
            start = start,
            tss = total,
            sessions = inWeek.size,
            minutes = inWeek.sumOf { it.durationMinutes },
            share = if (total > 0) training.tss / total * 100 else 0.0,
        )
    }

    private fun eventImpact(
        series: List<TrainingWithType>,
        without: List<TrainingWithType>,
        event: Event,
        daysTo: Int,
    ): SessionEventImpact {
        val date = event.date
        val with = PmcService.calculate(series, date, date)[0]
        val wo = PmcService.calculate(without, date, date)[0]

        return SessionEventImpact(
            name = event.name,
            date = date,
            color = event.color,
            daysTo = daysTo,
            ctl = with.ctl - wo.ctl,
            tsb = with.tsb - wo.tsb,
            raceTsb = with.tsb,
        )
    }

    private fun neighbours(
        training: TrainingWithType,
        all: List<TrainingWithType>,
    ): Pair<TrainingWithType?, TrainingWithType?> {
        val sorted = all.sortedWith(compareBy<TrainingWithType> { it.date }.thenBy { it.id })
        val i = sorted.indexOfFirst { it.id == training.id }
        return Pair(
            if (i > 0) sorted[i - 1] else null,
            if (i >= 0 && i < sorted.size - 1) sorted[i + 1] else null,
        )
    }

    private fun nextEvent(events: List<Event>, date: LocalDate): Event? =
        events.filter { it.date >= date }.minByOrNull { it.date }

    private fun previousEvent(events: List<Event>, date: LocalDate): Event? =
        events.filter { it.date < date }.maxByOrNull { it.date }

    // -- Helpers -----------------------------------------------------------

    /** Unit label and factor applied to sec/km. */
    private fun paceUnit(kmh: Double): Pair<String, Double> =
        if (kmh < 4.5) "/100m" to 0.1 else "/km" to 1.0

    private fun formatPace(sec: Double): String {
        val s = sec.roundToInt()
        return String.format("%d:%02d", s / 60, s % 60)
    }
}
