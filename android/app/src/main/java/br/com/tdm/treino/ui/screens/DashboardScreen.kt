package br.com.tdm.treino.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import br.com.tdm.treino.domain.Fmt
import br.com.tdm.treino.ui.AppViewModel
import br.com.tdm.treino.ui.components.ChartMarker
import br.com.tdm.treino.ui.components.ChartSeries
import br.com.tdm.treino.ui.components.Dot
import br.com.tdm.treino.ui.components.EmptyState
import br.com.tdm.treino.ui.components.MetricCard
import br.com.tdm.treino.ui.components.PmcChart
import br.com.tdm.treino.ui.components.ProportionBar
import br.com.tdm.treino.ui.components.SectionTitle
import br.com.tdm.treino.ui.components.ToneChip
import br.com.tdm.treino.ui.components.ToneItems
import br.com.tdm.treino.ui.theme.Amber
import br.com.tdm.treino.ui.theme.Blue
import br.com.tdm.treino.ui.theme.Green
import br.com.tdm.treino.ui.theme.Red
import br.com.tdm.treino.ui.theme.Slate
import br.com.tdm.treino.ui.theme.ToneColors
import br.com.tdm.treino.ui.theme.Violet
import br.com.tdm.treino.ui.theme.parseHexColor
import java.time.LocalDate

@Composable
fun DashboardScreen(vm: AppViewModel, onOpenTraining: (Long) -> Unit) {
    val state by vm.dashboard.collectAsStateWithLifecycle()
    val today = LocalDate.now()
    val yesterday = today.minusDays(1)

    LazyColumn(
        Modifier.fillMaxWidth(),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                PmcStat("Fitness", "CTL", state.stats.ctl, Blue, Modifier.weight(1f))
                PmcStat("Fadiga", "ATL", state.stats.atl, Red, Modifier.weight(1f))
                PmcStat("Forma", "TSB", state.stats.tsb, Green, Modifier.weight(1f), signed = true)
            }
        }

        if (state.dates.isNotEmpty() && state.analysis.hasData) {
            item {
                Card(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(12.dp)) {
                        SectionTitle("Performance Management Chart")
                        Text(
                            "${Fmt.date(state.startDate)} – ${Fmt.date(state.endDate)}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f),
                        )

                        // Actual lines stop today; projected lines start yesterday so both connect.
                        fun actual(selector: (br.com.tdm.treino.domain.PmcDay) -> Double) =
                            state.actual.map { if (it.date <= today) selector(it) else null }

                        fun forecast(selector: (br.com.tdm.treino.domain.PmcDay) -> Double) =
                            state.projected.map { if (it.date >= yesterday) selector(it) else null }

                        val series = buildList {
                            add(ChartSeries("CTL — Fitness", Blue, actual { it.ctl }, fill = true))
                            add(ChartSeries("ATL — Fadiga", Red, actual { it.atl }, fill = true))
                            add(ChartSeries("TSB — Forma", Green, actual { it.tsb }, dashed = true))
                            if (state.hasPlanned) {
                                add(ChartSeries("CTL planejado", Violet, forecast { it.ctl }, dashed = true))
                                add(ChartSeries("ATL planejado", Amber, forecast { it.atl }, dashed = true))
                                add(ChartSeries("TSB planejado", Slate, forecast { it.tsb }, dashed = true))
                            }
                        }
                        val markers = state.events.mapNotNull { e ->
                            val i = state.dates.indexOf(e.date)
                            if (i >= 0) ChartMarker(i, parseHexColor(e.color), e.name) else null
                        }

                        PmcChart(
                            dates = state.dates,
                            series = series,
                            markers = markers,
                            modifier = Modifier.padding(top = 8.dp),
                        )
                    }
                }
            }
        }

        val analysis = state.analysis
        if (!analysis.hasData) {
            item {
                Card(Modifier.fillMaxWidth()) {
                    EmptyState("Registre treinos para ver a análise e o gráfico do PMC.")
                }
            }
        } else {
            analysis.verdict?.let { verdict ->
                item {
                    Card(
                        Modifier.fillMaxWidth(),
                        colors = CardDefaults.cardColors(
                            containerColor = ToneColors.container(verdict.tone),
                        ),
                    ) {
                        Column(Modifier.padding(14.dp)) {
                            Text(
                                verdict.title,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = ToneColors.of(verdict.tone),
                            )
                            Text(verdict.text, style = MaterialTheme.typography.bodySmall)
                            analysis.zone?.let { zone ->
                                Row(
                                    Modifier.padding(top = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    ToneChip("TSB ${Fmt.signed(analysis.event?.todayTsb ?: state.stats.tsb)} · ${zone.label}", zone.tone)
                                }
                            }
                        }
                    }
                }
            }

            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    analysis.metrics.chunked(2).forEach { pair ->
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            pair.forEach { MetricCard(it, Modifier.weight(1f)) }
                            if (pair.size == 1) Box(Modifier.weight(1f))
                        }
                    }
                }
            }

            analysis.event?.let { event ->
                item {
                    Card(Modifier.fillMaxWidth()) {
                        Column(Modifier.padding(12.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Dot(parseHexColor(event.color))
                                Text(
                                    "  ${event.name}",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.SemiBold,
                                )
                            }
                            Text(
                                "${Fmt.date(event.date)} · faltam ${event.daysTo} dia(s) · ${event.phase}",
                                style = MaterialTheme.typography.labelMedium,
                            )
                            Text(
                                event.phaseText,
                                style = MaterialTheme.typography.bodySmall,
                                modifier = Modifier.padding(top = 4.dp, bottom = 8.dp),
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                PmcStat("CTL na prova", "", event.raceCtl, Blue, Modifier.weight(1f))
                                PmcStat("ATL na prova", "", event.raceAtl, Red, Modifier.weight(1f))
                                PmcStat("TSB na prova", "", event.raceTsb, Green, Modifier.weight(1f), signed = true)
                            }
                            if (event.items.isNotEmpty()) {
                                ToneItems(event.items, Modifier.padding(top = 10.dp))
                            }
                        }
                    }
                }
            }

            if (analysis.status.isNotEmpty()) {
                item {
                    Card(Modifier.fillMaxWidth()) {
                        Column(Modifier.padding(12.dp)) {
                            SectionTitle("Situação atual")
                            ToneItems(analysis.status)
                        }
                    }
                }
            }

            if (analysis.plan.isNotEmpty()) {
                item {
                    Card(Modifier.fillMaxWidth()) {
                        Column(Modifier.padding(12.dp)) {
                            SectionTitle("Planejamento")
                            ToneItems(analysis.plan)
                        }
                    }
                }
            }

            if (analysis.weeks.isNotEmpty()) {
                item {
                    Card(Modifier.fillMaxWidth()) {
                        Column(Modifier.padding(12.dp)) {
                            SectionTitle("Carga por semana (TSS)")
                            analysis.weeks.forEach { week ->
                                Row(
                                    Modifier.padding(vertical = 3.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text(
                                        Fmt.shortDate(week.start),
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = if (week.current) FontWeight.Bold else FontWeight.Normal,
                                        modifier = Modifier.padding(end = 6.dp),
                                    )
                                    ProportionBar(
                                        segments = listOf(
                                            week.donePct.toFloat() to Blue,
                                            week.plannedPct.toFloat() to Violet.copy(alpha = 0.6f),
                                        ),
                                        modifier = Modifier.weight(1f),
                                        barHeight = 10.dp,
                                    )
                                    Text(
                                        " ${Fmt.num(week.done + week.planned, 0)}",
                                        style = MaterialTheme.typography.labelSmall,
                                        modifier = Modifier.padding(start = 6.dp),
                                    )
                                    if (week.hasEvent) Text(" 🏁", style = MaterialTheme.typography.labelSmall)
                                }
                            }
                            Text(
                                "Azul: realizado · Roxo: planejado",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f),
                                modifier = Modifier.padding(top = 6.dp),
                            )
                        }
                    }
                }
            }

            if (analysis.types.isNotEmpty()) {
                item {
                    Card(Modifier.fillMaxWidth()) {
                        Column(Modifier.padding(12.dp)) {
                            SectionTitle("Distribuição por tipo (28 dias)")
                            ProportionBar(
                                segments = analysis.types.map {
                                    it.pct.toFloat() to parseHexColor(it.color)
                                },
                                barHeight = 10.dp,
                            )
                            analysis.types.forEach { t ->
                                Row(
                                    Modifier
                                        .fillMaxWidth()
                                        .padding(top = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Dot(parseHexColor(t.color), 8.dp)
                                    Text(
                                        "  ${t.name}",
                                        style = MaterialTheme.typography.bodySmall,
                                        modifier = Modifier.weight(1f),
                                    )
                                    Text(
                                        "${Fmt.num(t.pct, 0)}% · ${t.sessions} sessões · ${Fmt.duration(t.minutes)}",
                                        style = MaterialTheme.typography.labelSmall,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        if (state.recent.isNotEmpty()) {
            item {
                Card(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(vertical = 12.dp)) {
                        SectionTitle("Treinos recentes", Modifier.padding(horizontal = 12.dp))
                        state.recent.forEachIndexed { i, t ->
                            if (i > 0) HorizontalDivider()
                            Row(
                                Modifier
                                    .fillMaxWidth()
                                    .clickable { onOpenTraining(t.id) }
                                    .padding(horizontal = 12.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Box(
                                    Modifier
                                        .size(width = 4.dp, height = 32.dp)
                                        .clip(RoundedCornerShape(2.dp))
                                        .background(parseHexColor(t.typeColor))
                                )
                                Column(Modifier.padding(start = 10.dp).weight(1f)) {
                                    Text(t.typeName, style = MaterialTheme.typography.bodyMedium)
                                    Text(
                                        "${Fmt.date(t.date)} · ${Fmt.duration(t.durationMinutes)}" +
                                            if (t.distanceMeters > 0) " · ${Fmt.distance(t.distanceMeters)}" else "",
                                        style = MaterialTheme.typography.labelSmall,
                                    )
                                }
                                Text(
                                    "${Fmt.num(t.tss, 0)} TSS",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.SemiBold,
                                )
                            }
                        }
                    }
                }
            }
        }

        item { Box(Modifier.height(60.dp)) }
    }
}

@Composable
private fun PmcStat(
    label: String,
    abbr: String,
    value: Double,
    color: androidx.compose.ui.graphics.Color,
    modifier: Modifier = Modifier,
    signed: Boolean = false,
) {
    Card(
        modifier,
        colors = CardDefaults.cardColors(containerColor = color.copy(alpha = 0.12f)),
    ) {
        Column(Modifier.padding(10.dp)) {
            Text(
                if (abbr.isEmpty()) label else "$label ($abbr)",
                style = MaterialTheme.typography.labelSmall,
            )
            Text(
                if (signed) Fmt.signed(value) else Fmt.num(value),
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                color = color,
            )
        }
    }
}
