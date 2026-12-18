package br.com.tdm.treino.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import br.com.tdm.treino.data.TrainingWithType
import br.com.tdm.treino.domain.Fmt
import br.com.tdm.treino.domain.SessionAnalysis
import br.com.tdm.treino.domain.Tone
import br.com.tdm.treino.ui.AppViewModel
import br.com.tdm.treino.ui.components.ChartBars
import br.com.tdm.treino.ui.components.ChartMarker
import br.com.tdm.treino.ui.components.ChartSeries
import br.com.tdm.treino.ui.components.Dot
import br.com.tdm.treino.ui.components.EmptyState
import br.com.tdm.treino.ui.components.PmcChart
import br.com.tdm.treino.ui.components.SectionTitle
import br.com.tdm.treino.ui.components.ToneChip
import br.com.tdm.treino.ui.components.ToneItems
import br.com.tdm.treino.ui.theme.Blue
import br.com.tdm.treino.ui.theme.Green
import br.com.tdm.treino.ui.theme.Red
import br.com.tdm.treino.ui.theme.ToneColors
import br.com.tdm.treino.ui.theme.parseHexColor

@Composable
fun TrainingDetailScreen(
    vm: AppViewModel,
    trainingId: Long,
    onOpenTraining: (Long) -> Unit,
) {
    var data by remember(trainingId) { mutableStateOf<Pair<TrainingWithType, SessionAnalysis>?>(null) }
    var missing by remember(trainingId) { mutableStateOf(false) }

    LaunchedEffect(trainingId) {
        val result = vm.sessionAnalysis(trainingId)
        if (result == null) missing = true else data = result
    }

    if (missing) {
        EmptyState("Treino não encontrado.")
        return
    }
    val (training, analysis) = data ?: return

    LazyColumn(
        contentPadding = PaddingValues(12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(14.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Dot(parseHexColor(training.typeColor), 12.dp)
                        Text(
                            "  ${training.typeName}",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                        )
                        if (training.planned) {
                            Box(Modifier.padding(start = 8.dp)) { ToneChip("Planejado", Tone.INFO) }
                        }
                    }
                    Text(Fmt.date(training.date), style = MaterialTheme.typography.labelLarge)
                    Row(
                        Modifier.padding(top = 10.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Fact("Duração", Fmt.duration(training.durationMinutes), Modifier.weight(1f))
                        Fact("TSS", Fmt.num(training.tss, 1), Modifier.weight(1f))
                        if (training.distanceMeters > 0) {
                            Fact("Distância", Fmt.distance(training.distanceMeters), Modifier.weight(1f))
                        }
                    }
                    analysis.pace?.let {
                        Text(
                            "Ritmo médio: ${it.display} · ${Fmt.num(it.kmh, 1)} km/h",
                            style = MaterialTheme.typography.labelMedium,
                            modifier = Modifier.padding(top = 8.dp),
                        )
                    }
                    training.notes?.takeIf { it.isNotBlank() }?.let {
                        Text(
                            it,
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.padding(top = 10.dp),
                        )
                    }
                }
            }
        }

        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                LabelCard("Intensidade", analysis.intensity.label, analysis.intensity.text, analysis.intensity.tone)
                LabelCard(
                    "Carga da sessão",
                    analysis.load.label + (analysis.load.extra?.let { " · $it" } ?: ""),
                    analysis.load.text,
                    analysis.load.tone,
                )
                LabelCard("Relativa ao seu fitness", analysis.relative.label, analysis.relative.text, analysis.relative.tone)
            }
        }

        item {
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(12.dp)) {
                    SectionTitle("Impacto no PMC")
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Fact("CTL antes → depois",
                            "${Fmt.num(analysis.pmc.preCtl)} → ${Fmt.num(analysis.pmc.postCtl)}",
                            Modifier.weight(1f))
                        Fact("ATL antes → depois",
                            "${Fmt.num(analysis.pmc.preAtl)} → ${Fmt.num(analysis.pmc.postAtl)}",
                            Modifier.weight(1f))
                    }
                    Row(
                        Modifier.padding(top = 8.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Fact("TSB no dia", Fmt.signed(analysis.pmc.preTsb), Modifier.weight(1f))
                        Fact("TSB no dia seguinte", Fmt.signed(analysis.pmc.nextTsb), Modifier.weight(1f))
                    }

                    val dayIndex = analysis.window.indexOfFirst { it.date == training.date }
                    PmcChart(
                        dates = analysis.window.map { it.date },
                        series = listOf(
                            ChartSeries("CTL", Blue, analysis.window.map { it.ctl }),
                            ChartSeries("ATL", Red, analysis.window.map { it.atl }),
                            ChartSeries("TSB", Green, analysis.window.map { it.tsb }, dashed = true),
                        ),
                        bars = ChartBars(
                            "TSS do dia",
                            analysis.window.map { it.tss },
                            analysis.window.map {
                                if (it.date == training.date) parseHexColor(training.typeColor)
                                else Color(0x59949BA8)
                            },
                        ),
                        markers = if (dayIndex >= 0) {
                            listOf(ChartMarker(dayIndex, MaterialTheme.colorScheme.onSurface, "Este treino"))
                        } else emptyList(),
                        modifier = Modifier.padding(top = 12.dp),
                    )
                }
            }
        }

        if (analysis.insights.isNotEmpty()) {
            item {
                Card(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(12.dp)) {
                        SectionTitle("Análise")
                        ToneItems(analysis.insights)
                    }
                }
            }
        }

        item {
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(12.dp)) {
                    SectionTitle("Semana de ${Fmt.shortDate(analysis.week.start)}")
                    Text(
                        "${analysis.week.sessions} sessões · ${Fmt.num(analysis.week.tss, 0)} TSS · " +
                            Fmt.duration(analysis.week.minutes),
                        style = MaterialTheme.typography.bodySmall,
                    )
                    Text(
                        "Esta sessão representa ${Fmt.num(analysis.week.share, 0)}% da carga da semana.",
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
            }
        }

        analysis.event?.let { e ->
            item {
                Card(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(12.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Dot(parseHexColor(e.color))
                            Text(
                                "  Efeito em ${e.name}",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold,
                            )
                        }
                        Text(
                            "${Fmt.date(e.date)} · ${e.daysTo} dia(s) depois desta sessão",
                            style = MaterialTheme.typography.labelMedium,
                        )
                        Row(
                            Modifier.padding(top = 8.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Fact("CTL na prova", Fmt.signed(e.ctl), Modifier.weight(1f))
                            Fact("TSB na prova", Fmt.signed(e.tsb), Modifier.weight(1f))
                            Fact("TSB previsto", Fmt.signed(e.raceTsb), Modifier.weight(1f))
                        }
                        Text(
                            "Valores de CTL/TSB são a diferença que esta sessão faz no dia da prova.",
                            style = MaterialTheme.typography.labelSmall,
                            modifier = Modifier.padding(top = 6.dp),
                        )
                    }
                }
            }
        }

        if (analysis.same.recent.isNotEmpty()) {
            item {
                Card(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(vertical = 12.dp)) {
                        SectionTitle("Outras sessões deste tipo", Modifier.padding(horizontal = 12.dp))
                        if (analysis.same.count >= 1) {
                            Text(
                                "Média: ${Fmt.num(analysis.same.avgTss, 0)} TSS · " +
                                    Fmt.duration(analysis.same.avgDuration.toInt()) +
                                    (analysis.same.avgDistance?.let { " · ${Fmt.distance(it.toInt())}" } ?: ""),
                                style = MaterialTheme.typography.labelMedium,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp),
                            )
                        }
                        analysis.same.recent.forEachIndexed { i, r ->
                            if (i > 0) HorizontalDivider()
                            Row(
                                Modifier
                                    .fillMaxWidth()
                                    .clickable { onOpenTraining(r.training.id) }
                                    .background(
                                        if (r.current) ToneColors.container(Tone.INFO) else Color.Transparent
                                    )
                                    .padding(horizontal = 12.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Column(Modifier.weight(1f)) {
                                    Text(Fmt.date(r.training.date), style = MaterialTheme.typography.bodySmall)
                                    Text(
                                        Fmt.duration(r.training.durationMinutes) +
                                            (r.pace?.let { " · $it" } ?: ""),
                                        style = MaterialTheme.typography.labelSmall,
                                    )
                                }
                                Text(
                                    "${Fmt.num(r.training.tss, 0)} TSS",
                                    style = MaterialTheme.typography.labelMedium,
                                )
                            }
                        }
                    }
                }
            }
        }

        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                analysis.prev?.let { p ->
                    OutlinedButton(
                        onClick = { onOpenTraining(p.id) },
                        modifier = Modifier.weight(1f),
                    ) { Text("← ${Fmt.shortDate(p.date)}") }
                }
                analysis.next?.let { n ->
                    OutlinedButton(
                        onClick = { onOpenTraining(n.id) },
                        modifier = Modifier.weight(1f),
                    ) { Text("${Fmt.shortDate(n.date)} →") }
                }
            }
        }

        item { Box(Modifier.height(40.dp)) }
    }
}

@Composable
private fun Fact(label: String, value: String, modifier: Modifier = Modifier) {
    Card(
        modifier,
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceVariant,
        ),
    ) {
        Column(Modifier.padding(10.dp)) {
            Text(label, style = MaterialTheme.typography.labelSmall)
            Text(value, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
private fun LabelCard(title: String, label: String, text: String, tone: Tone) {
    Card(
        Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = ToneColors.container(tone)),
    ) {
        Column(Modifier.padding(12.dp)) {
            Text(title, style = MaterialTheme.typography.labelSmall)
            Text(
                label,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = ToneColors.of(tone),
            )
            Text(text, style = MaterialTheme.typography.bodySmall)
        }
    }
}
