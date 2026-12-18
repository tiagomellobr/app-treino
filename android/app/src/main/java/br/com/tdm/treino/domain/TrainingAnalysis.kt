package br.com.tdm.treino.domain

import br.com.tdm.treino.data.Event
import br.com.tdm.treino.data.TrainingWithType
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sqrt

data class Metric(val label: String, val value: String, val hint: String, val tone: Tone)

data class Zone(val tone: Tone, val label: String, val text: String)

data class Verdict(val tone: Tone, val title: String, val text: String)

data class TypeShare(
    val name: String,
    val color: String,
    val tss: Double,
    val minutes: Int,
    val sessions: Int,
    val pct: Double,
)

data class WeekBar(
    val start: LocalDate,
    val done: Double,
    val planned: Double,
    val minutes: Int,
    val current: Boolean,
    val hasEvent: Boolean,
    val donePct: Double,
    val plannedPct: Double,
)

data class EventAnalysis(
    val name: String,
    val date: LocalDate,
    val color: String,
    val daysTo: Int,
    val phase: String,
    val phaseText: String,
    val raceCtl: Double,
    val raceAtl: Double,
    val raceTsb: Double,
    val todayTsb: Double,
    val plannedTss: Double,
    val items: List<Item>,
)

data class Analysis(
    val hasData: Boolean,
    val verdict: Verdict? = null,
    val zone: Zone? = null,
    val metrics: List<Metric> = emptyList(),
    val status: List<Item> = emptyList(),
    val plan: List<Item> = emptyList(),
    val types: List<TypeShare> = emptyList(),
    val event: EventAnalysis? = null,
    val weeks: List<WeekBar> = emptyList(),
)

/**
 * Rule-based report of the athlete's current training state on top of the PMC model:
 * form zone, ramp rate, acute:chronic ratio, monotony, consistency, and a projection
 * of the planned sessions up to the next event.
 */
object TrainingAnalysisService {
    /** Race-day TSB window considered ideal for arriving fresh but still fit. */
    private const val RACE_TSB_MIN = 5.0
    private const val RACE_TSB_MAX = 25.0

    /** Healthy CTL gain per week. */
    private const val RAMP_MIN = 3.0
    private const val RAMP_MAX = 6.0

    fun analyze(
        done: List<TrainingWithType>,
        upcoming: List<TrainingWithType>,
        overdueCount: Int,
        nextEvent: Event?,
        today: LocalDate,
    ): Analysis {
        if (done.isEmpty()) return Analysis(hasData = false)

        // 42 days of history ending today (last entry = today).
        val hist = PmcService.calculate(done, today.minusDays(41), today)
        val now = hist.last()
        val daily = hist.map { it.tss }
        val last7 = daily.takeLast(7)
        val last28 = daily.takeLast(28)

        val ctl = now.ctl
        val atl = now.atl
        val tsb = now.tsb

        val ramp = ctl - hist[hist.size - 8].ctl
        val tss7 = last7.sum()
        val tss28 = last28.sum()
        val monotony = monotony(last7)
        val daysActive = last28.count { it > 0 }
        val streak = streak(daily)
        val sinceLast = daysSinceLast(daily)

        val earliest = done.minOf { it.date }
        val historyDays = ChronoUnit.DAYS.between(earliest, today).toInt()

        // The acute:chronic ratio is noise with a short history or a near-zero base.
        val acwr = if (historyDays >= 28 && tss28 / 4 >= 50) tss7 / (tss28 / 4) else null

        val upcoming7 = upcoming.filter { it.date < today.plusDays(7) }
        val planned7 = upcoming7.sumOf { it.tss }

        val event = nextEvent?.let { analyzeEvent(done, upcoming, it, today, ctl, tsb) }
        val zone = tsbZone(tsb)

        return Analysis(
            hasData = true,
            verdict = verdict(tsb, acwr, streak, sinceLast, event),
            zone = zone,
            metrics = listOf(
                rampMetric(ramp),
                acwrMetric(acwr, tss7),
                monotonyMetric(monotony),
                consistencyMetric(daysActive, sinceLast),
            ),
            status = statusItems(ctl, atl, tsb, zone, tss7, tss28, historyDays, overdueCount),
            plan = planItems(upcoming, planned7, tss7, ctl, event),
            types = typeDistribution(done, today),
            event = event,
            weeks = weeks(done, upcoming, today, nextEvent),
        )
    }

    // -- Event projection ------------------------------------------------

    private fun analyzeEvent(
        done: List<TrainingWithType>,
        upcoming: List<TrainingWithType>,
        event: Event,
        today: LocalDate,
        ctl: Double,
        tsb: Double,
    ): EventAnalysis {
        val date = event.date
        val daysTo = ChronoUnit.DAYS.between(today, date).toInt().coerceAtLeast(0)

        val beforeEvent = upcoming.filter { it.date < date }
        val plannedTss = beforeEvent.sumOf { it.tss }
        val lastPlanned = beforeEvent.maxOfOrNull { it.date }

        val proj = PmcService.calculate(done + beforeEvent, today, date)
        val raceDay = proj.last()
        val noPlan = PmcService.calculate(done, date, date)[0]

        // Worst form and steepest weekly ramp along the planned build.
        val minTsb = proj.minOf { it.tsb }
        var maxRamp: Double? = null
        for (i in 7 until proj.size) {
            val r = proj[i].ctl - proj[i - 7].ctl
            maxRamp = if (maxRamp == null) r else maxOf(maxRamp, r)
        }

        val phase = when {
            daysTo == 0 -> "Dia da prova" to
                "Hoje é dia de executar. Aquecimento curto, ritmo planejado, hidratação e confiança."
            daysTo <= 3 -> "Reta final" to
                "Só ativação: sessões curtas com alguns tiros leves. Nada de buscar fitness agora."
            daysTo <= 14 -> "Polimento (taper)" to
                "Reduza o volume 40–60% mantendo um pouco de intensidade, para a fadiga baixar sem perder fitness."
            daysTo <= 42 -> "Construção" to
                "Fase de treinos específicos para a prova: é aqui que o fitness (CTL) deve subir."
            else -> "Base" to "Tempo para construir volume aeróbico de forma progressiva e consistente."
        }

        val items = ArrayList<Item>()
        val raceTsb = raceDay.tsb
        val ctlDelta = raceDay.ctl - ctl

        if (daysTo > 0) {
            when {
                raceTsb < -10 -> items += Item(
                    Tone.DANGER,
                    "Com o plano atual você chega à prova com TSB ${Fmt.signed(raceTsb)} — cansado. " +
                        "Reduza a carga nos últimos 7–10 dias antes do evento.",
                )
                raceTsb < RACE_TSB_MIN -> items += Item(
                    Tone.WARN,
                    "TSB projetado no dia da prova: ${Fmt.signed(raceTsb)}. " +
                        "Ainda um pouco abaixo do ideal (+5 a +25); alivie mais a última semana.",
                )
                raceTsb <= RACE_TSB_MAX -> items += Item(
                    Tone.GOOD,
                    "TSB projetado no dia da prova: ${Fmt.signed(raceTsb)} — dentro da faixa ideal (+5 a +25). " +
                        "Você deve chegar descansado e em forma.",
                )
                else -> items += Item(
                    Tone.WARN,
                    "TSB projetado no dia da prova: ${Fmt.signed(raceTsb)} — descanso em excesso. " +
                        "O fitness vai cair; mantenha alguns estímulos até perto do evento.",
                )
            }

            if (daysTo > 14) {
                when {
                    ctlDelta < 0 -> items += Item(
                        Tone.WARN,
                        "O CTL cai de ${Fmt.num(ctl)} para ${Fmt.num(raceDay.ctl)} até a prova: " +
                            "o planejado é insuficiente para ganhar fitness.",
                    )
                    ctlDelta < daysTo / 7.0 * 2 -> items += Item(
                        Tone.INFO,
                        "CTL sobe pouco até a prova (${Fmt.num(ctl)} → ${Fmt.num(raceDay.ctl)}). " +
                            "Se a prova é prioridade, há espaço para mais carga.",
                    )
                    else -> items += Item(
                        Tone.GOOD,
                        "CTL projetado sobe de ${Fmt.num(ctl)} para ${Fmt.num(raceDay.ctl)} até a prova — boa progressão.",
                    )
                }
            } else if (ctl > 0 && ctlDelta / ctl < -0.15) {
                items += Item(
                    Tone.WARN,
                    "Polimento agressivo: o CTL cai ${(-ctlDelta / ctl * 100).roundToInt()}% até a prova. " +
                        "Perda acima de ~10–15% costuma custar desempenho.",
                )
            }

            if (maxRamp != null && maxRamp > 8) {
                items += Item(
                    Tone.DANGER,
                    "Em algum momento do plano o CTL sobe ${Fmt.num(maxRamp)}/semana — " +
                        "acima de 8 aumenta muito o risco de lesão e overtraining.",
                )
            }
            if (minTsb < -30) {
                items += Item(
                    Tone.DANGER,
                    "O TSB projetado chega a ${Fmt.signed(minTsb)} antes da prova: bloco pesado demais. " +
                        "Insira dias de recuperação.",
                )
            }

            if (beforeEvent.isEmpty()) {
                items += Item(
                    Tone.WARN,
                    "Nenhum treino planejado até a prova. Só com descanso você chegaria com " +
                        "CTL ${Fmt.num(noPlan.ctl)} e TSB ${Fmt.signed(noPlan.tsb)}.",
                )
            } else if (lastPlanned != null) {
                val gap = ChronoUnit.DAYS.between(lastPlanned, date).toInt()
                if (gap > 10 && daysTo > 10) {
                    items += Item(
                        Tone.INFO,
                        "O plano termina em ${Fmt.shortDate(lastPlanned)}, $gap dias antes da prova. " +
                            "Planeje o restante para uma projeção mais fiel.",
                    )
                }
            }
        }

        return EventAnalysis(
            name = event.name,
            date = date,
            color = event.color,
            daysTo = daysTo,
            phase = phase.first,
            phaseText = phase.second,
            raceCtl = raceDay.ctl,
            raceAtl = raceDay.atl,
            raceTsb = raceTsb,
            todayTsb = tsb,
            plannedTss = plannedTss,
            items = items,
        )
    }

    // -- Today's recommendation -------------------------------------------

    private fun verdict(tsb: Double, acwr: Double?, streak: Int, sinceLast: Int, event: EventAnalysis?): Verdict {
        val daysTo = event?.daysTo

        return when {
            daysTo == 0 -> Verdict(
                Tone.GOOD, "Dia de prova!",
                "Confie no treino feito. Aquecimento leve e execute o plano de prova.",
            )
            daysTo != null && daysTo <= 2 -> Verdict(
                Tone.INFO, "Descanse ou faça só ativação",
                "Faltam $daysTo dia(s) para a prova: sessão curta e leve, com 3–4 acelerações, ou descanso total.",
            )
            tsb < -30 || (acwr != null && acwr > 1.5 && tsb < -10) -> Verdict(
                Tone.DANGER, "Descanse",
                "Fadiga muito acima do seu fitness. Faça 1–2 dias de descanso ou treino regenerativo bem leve antes de voltar a carregar.",
            )
            streak >= 6 -> Verdict(
                Tone.WARN, "Hora de um dia de descanso",
                "Você treinou $streak dias seguidos. Um dia off ajuda a absorver a carga e reduzir risco de lesão.",
            )
            daysTo != null && daysTo <= 14 && tsb < -10 -> Verdict(
                Tone.WARN, "Comece a aliviar",
                "A prova está próxima e a fadiga ainda está alta. Reduza o volume e mantenha só estímulos curtos de intensidade.",
            )
            tsb < -10 -> Verdict(
                Tone.GOOD, "Pode treinar — zona produtiva",
                "Fadiga controlada e fitness subindo. Siga o plano, mas intercale dias leves entre os fortes.",
            )
            sinceLast >= 5 || tsb > 25 -> Verdict(
                Tone.INFO, "Retome os treinos",
                "Você está muito descansado e o fitness começa a cair. Volte gradualmente com sessões moderadas.",
            )
            tsb >= 5 -> Verdict(
                Tone.GOOD, "Bom momento para um treino forte",
                "Você está descansado: aproveite para um treino-chave (intervalado, longão ou teste).",
            )
            else -> Verdict(Tone.NEUTRAL, "Treino normal", "Carga e recuperação equilibradas. Siga o planejado.")
        }
    }

    // -- Metrics -----------------------------------------------------------

    private fun rampMetric(ramp: Double): Metric {
        val (tone, hint) = when {
            ramp < 0 -> Tone.INFO to "Fitness caindo"
            ramp < 3 -> Tone.NEUTRAL to "Manutenção"
            ramp <= 7 -> Tone.GOOD to "Progressão saudável (3–7)"
            ramp <= 10 -> Tone.WARN to "Agressivo — monitore"
            else -> Tone.DANGER to "Alto risco de lesão"
        }
        return Metric("Ramp rate (CTL/semana)", Fmt.signed(ramp), hint, tone)
    }

    private fun acwrMetric(acwr: Double?, tss7: Double): Metric {
        if (acwr == null) {
            return Metric(
                "Carga aguda : crônica", "—",
                "Histórico ou carga insuficiente para calcular", Tone.NEUTRAL,
            )
        }
        val (tone, hint) = when {
            acwr < 0.8 -> Tone.INFO to "Semana abaixo do habitual"
            acwr <= 1.3 -> Tone.GOOD to "Faixa segura (0,8–1,3)"
            acwr <= 1.5 -> Tone.WARN to "Pico de carga"
            else -> Tone.DANGER to "Salto de carga perigoso"
        }
        return Metric(
            "Carga aguda : crônica", Fmt.num(acwr, 2),
            "$hint · ${Fmt.num(tss7, 0)} TSS em 7d", tone,
        )
    }

    private fun monotonyMetric(monotony: Double?): Metric {
        if (monotony == null) {
            return Metric("Monotonia (7d)", "—", "Sem treinos nos últimos 7 dias", Tone.NEUTRAL)
        }
        val (tone, hint) = when {
            monotony < 1.5 -> Tone.GOOD to "Boa variação de carga"
            monotony < 2.0 -> Tone.WARN to "Pouca variação"
            else -> Tone.DANGER to "Monótono — alterne forte/leve"
        }
        return Metric("Monotonia (7d)", Fmt.num(monotony, 2), hint, tone)
    }

    private fun consistencyMetric(daysActive: Int, sinceLast: Int): Metric {
        val perWeek = daysActive / 4.0
        val (tone, hint) = when {
            perWeek >= 3 -> Tone.GOOD to "Consistente"
            perWeek >= 2 -> Tone.NEUTRAL to "Regular"
            else -> Tone.WARN to "Pouca frequência"
        }
        val extra = when (sinceLast) {
            0 -> "treinou hoje"
            1 -> "último treino ontem"
            else -> "último treino há $sinceLast dias"
        }
        return Metric(
            "Dias treinados (28d)", daysActive.toString(),
            "$hint · ${Fmt.num(perWeek, 1)}/sem · $extra", tone,
        )
    }

    // -- Descriptive sections ----------------------------------------------

    private fun statusItems(
        ctl: Double,
        atl: Double,
        tsb: Double,
        zone: Zone,
        tss7: Double,
        tss28: Double,
        historyDays: Int,
        overdue: Int,
    ): List<Item> {
        val items = ArrayList<Item>()

        items += Item(zone.tone, "Forma (TSB ${Fmt.signed(tsb)}): ${zone.label} — ${zone.text}")

        val avgWeek = tss28 / 4
        if (avgWeek >= 50) {
            val diff = (tss7 - avgWeek) / avgWeek * 100
            val tone = if (abs(diff) <= 30) Tone.NEUTRAL else if (diff > 0) Tone.WARN else Tone.INFO
            items += Item(
                tone,
                "Últimos 7 dias: ${Fmt.num(tss7, 0)} TSS, ${if (diff >= 0) "+" else ""}${diff.roundToInt()}% " +
                    "em relação à média semanal das últimas 4 semanas (${Fmt.num(avgWeek, 0)}).",
            )
        }

        items += Item(
            Tone.NEUTRAL,
            "Para manter o fitness atual (CTL ${Fmt.num(ctl)}) são necessários ~${Fmt.num(ctl * 7, 0)} TSS por semana.",
        )

        if (atl > ctl * 1.5 && ctl >= 20) {
            items += Item(
                Tone.WARN,
                "Fadiga (ATL ${Fmt.num(atl)}) está ${((atl / ctl - 1) * 100).roundToInt()}% acima do fitness. " +
                    "Bom para estimular adaptação, mas não sustente por muitos dias.",
            )
        }

        if (historyDays < 42) {
            items += Item(
                Tone.INFO,
                "Histórico de apenas $historyDays dia(s): o CTL ainda está convergindo e tende a subestimar seu fitness real.",
            )
        }
        if (overdue > 0) {
            items += Item(
                Tone.WARN,
                "$overdue treino(s) planejado(s) com data passada não foram marcados como realizados — " +
                    "conclua ou exclua para a análise ficar correta.",
            )
        }

        return items
    }

    private fun planItems(
        upcoming: List<TrainingWithType>,
        planned7: Double,
        tss7: Double,
        ctl: Double,
        event: EventAnalysis?,
    ): List<Item> {
        if (upcoming.isEmpty()) {
            return listOf(
                Item(
                    Tone.INFO,
                    "Nenhum treino planejado. Planeje a próxima semana para ver a projeção no gráfico e nesta análise.",
                )
            )
        }

        val items = ArrayList<Item>()
        val (lo, hi) = weeklyTargetRange(ctl)
        val tapering = event != null && event.daysTo <= 14

        var text = "Próximos 7 dias: ${Fmt.num(planned7, 0)} TSS planejado (últimos 7 dias: ${Fmt.num(tss7, 0)})."
        val tone: Tone

        if (tapering) {
            val ratio = if (tss7 > 0) planned7 / tss7 else 0.0
            tone = if (ratio <= 0.8) Tone.GOOD else Tone.WARN
            text += if (ratio <= 0.8) " Redução adequada para o polimento."
            else " Para o polimento, a carga deveria estar caindo em relação à semana anterior."
        } else if (planned7 > hi * 1.25) {
            tone = Tone.DANGER
            text += " Muito puxado: acima de ${Fmt.num(hi * 1.25, 0)} TSS o fitness sobe rápido demais (>8/sem)."
        } else if (planned7 > hi) {
            tone = Tone.WARN
            text += " Um pouco acima da progressão recomendada — garanta dias leves e sono."
        } else if (planned7 >= lo) {
            tone = Tone.GOOD
            text += " Dentro da faixa de progressão saudável."
        } else if (planned7 >= ctl * 7 * 0.9) {
            tone = Tone.NEUTRAL
            text += " Suficiente para manter o fitness, mas sem ganho relevante."
        } else {
            tone = Tone.INFO
            text += " Abaixo da manutenção: semana de recuperação ou plano incompleto?"
        }
        items += Item(tone, text)

        if (!tapering) {
            items += Item(
                Tone.NEUTRAL,
                "Faixa sugerida para ganhar ${RAMP_MIN.toInt()}–${RAMP_MAX.toInt()} de CTL na semana: " +
                    "${Fmt.num(lo, 0)}–${Fmt.num(hi, 0)} TSS.",
            )
        }

        return items
    }

    private fun typeDistribution(done: List<TrainingWithType>, today: LocalDate): List<TypeShare> {
        val from = today.minusDays(27)
        val byType = LinkedHashMap<Long, TypeShare>()
        for (t in done) {
            if (t.date < from || t.date > today) continue
            val cur = byType[t.trainingTypeId]
                ?: TypeShare(t.typeName, t.typeColor, 0.0, 0, 0, 0.0)
            byType[t.trainingTypeId] = cur.copy(
                tss = cur.tss + t.tss,
                minutes = cur.minutes + t.durationMinutes,
                sessions = cur.sessions + 1,
            )
        }

        val total = byType.values.sumOf { it.tss }.takeIf { it > 0 } ?: 1.0
        return byType.values
            .map { it.copy(pct = it.tss / total * 100) }
            .sortedByDescending { it.tss }
    }

    /** Weekly TSS: last 4 weeks done + upcoming weeks until the event (max 8). */
    private fun weeks(
        done: List<TrainingWithType>,
        upcoming: List<TrainingWithType>,
        today: LocalDate,
        event: Event?,
    ): List<WeekBar> {
        val monday = today.with(DayOfWeek.MONDAY)
        val start = monday.minusWeeks(4)
        var end = monday.plusWeeks(1)
        if (event != null) {
            end = maxOf(end, event.date.with(DayOfWeek.MONDAY).plusWeeks(1))
        }
        end = minOf(end, monday.plusWeeks(8))

        val weeks = LinkedHashMap<LocalDate, WeekBar>()
        var w = start
        while (w < end) {
            weeks[w] = WeekBar(
                start = w,
                done = 0.0,
                planned = 0.0,
                minutes = 0,
                current = w == monday,
                hasEvent = event != null && event.date >= w && event.date < w.plusWeeks(1),
                donePct = 0.0,
                plannedPct = 0.0,
            )
            w = w.plusWeeks(1)
        }

        for ((list, isPlanned) in listOf(done to false, upcoming to true)) {
            for (t in list) {
                val key = t.date.with(DayOfWeek.MONDAY)
                val bar = weeks[key] ?: continue
                weeks[key] = bar.copy(
                    done = if (isPlanned) bar.done else bar.done + t.tss,
                    planned = if (isPlanned) bar.planned + t.tss else bar.planned,
                    minutes = bar.minutes + t.durationMinutes,
                )
            }
        }

        val max = weeks.values.maxOfOrNull { it.done + it.planned }?.takeIf { it > 0 } ?: 1.0
        return weeks.values.map {
            it.copy(donePct = it.done / max * 100, plannedPct = it.planned / max * 100)
        }
    }

    // -- Helpers -----------------------------------------------------------

    fun tsbZone(tsb: Double): Zone = when {
        tsb > 25 -> Zone(Tone.INFO, "Transição", "muito descansado; sem estímulo o fitness começa a cair.")
        tsb >= 5 -> Zone(Tone.GOOD, "Fresco", "pronto para competir ou fazer um treino-chave.")
        tsb >= -10 -> Zone(Tone.NEUTRAL, "Neutro", "carga e recuperação em equilíbrio.")
        tsb >= -30 -> Zone(Tone.GOOD, "Zona produtiva", "fadiga suficiente para gerar adaptação.")
        else -> Zone(Tone.DANGER, "Sobrecarga", "risco alto de overtraining, doença ou lesão.")
    }

    /**
     * Weekly TSS needed to raise CTL by RAMP_MIN..RAMP_MAX in 7 days,
     * assuming the load is spread evenly across the week.
     */
    private fun weeklyTargetRange(ctl: Double): Pair<Double, Double> {
        val decay = exp(-7.0 / PmcService.CTL_DAYS)
        fun weekly(gain: Double) = (ctl + gain - ctl * decay) / (1 - decay) * 7
        return weekly(RAMP_MIN) to weekly(RAMP_MAX)
    }

    /** Foster monotony: mean daily load / standard deviation. */
    private fun monotony(days: List<Double>): Double? {
        val mean = days.sum() / days.size
        if (mean <= 0) return null
        val variance = days.sumOf { (it - mean).pow(2) } / days.size
        val sd = sqrt(variance)
        return if (sd > 0) mean / sd else 3.0
    }

    /** Consecutive training days ending today (or yesterday if today is still empty). */
    private fun streak(daily: List<Double>): Int {
        var i = daily.size - 1
        if (daily[i] <= 0) i--
        var n = 0
        while (i >= 0 && daily[i] > 0) {
            n++
            i--
        }
        return n
    }

    private fun daysSinceLast(daily: List<Double>): Int {
        for (d in daily.indices) {
            val i = daily.size - 1 - d
            if (daily[i] > 0) return d
        }
        return daily.size
    }
}
