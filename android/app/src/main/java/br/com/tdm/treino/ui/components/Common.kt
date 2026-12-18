package br.com.tdm.treino.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import br.com.tdm.treino.domain.Item
import br.com.tdm.treino.domain.Metric
import br.com.tdm.treino.domain.Tone
import br.com.tdm.treino.ui.theme.ToneColors

@Composable
fun SectionTitle(text: String, modifier: Modifier = Modifier) {
    Text(
        text,
        style = MaterialTheme.typography.titleMedium,
        fontWeight = FontWeight.SemiBold,
        modifier = modifier.padding(bottom = 6.dp),
    )
}

@Composable
fun ToneItem(item: Item, modifier: Modifier = Modifier) {
    val color = ToneColors.of(item.tone)
    Row(
        modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .background(ToneColors.container(item.tone))
            .padding(10.dp),
    ) {
        Box(
            Modifier
                .padding(end = 8.dp, top = 5.dp)
                .size(8.dp)
                .clip(CircleShape)
                .background(color)
        )
        Text(item.text, style = MaterialTheme.typography.bodySmall)
    }
}

@Composable
fun ToneItems(items: List<Item>, modifier: Modifier = Modifier) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        items.forEach { ToneItem(it) }
    }
}

@Composable
fun MetricCard(metric: Metric, modifier: Modifier = Modifier) {
    val color = ToneColors.of(metric.tone)
    Card(
        modifier,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = androidx.compose.foundation.BorderStroke(1.dp, color.copy(alpha = 0.35f)),
    ) {
        Column(Modifier.padding(10.dp)) {
            Text(
                metric.label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f),
            )
            Text(
                metric.value,
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                color = color,
            )
            Text(metric.hint, style = MaterialTheme.typography.labelSmall)
        }
    }
}

@Composable
fun StatTile(label: String, value: String, color: Color, hint: String? = null, modifier: Modifier = Modifier) {
    Card(
        modifier,
        colors = CardDefaults.cardColors(containerColor = color.copy(alpha = 0.12f)),
    ) {
        Column(Modifier.padding(12.dp)) {
            Text(label, style = MaterialTheme.typography.labelSmall)
            Text(
                value,
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
                color = color,
            )
            hint?.let { Text(it, style = MaterialTheme.typography.labelSmall) }
        }
    }
}

@Composable
fun ColorPicker(selected: String, onSelect: (String) -> Unit, modifier: Modifier = Modifier) {
    val palette = listOf(
        "#3B82F6", "#2563EB", "#38BDF8", "#06B6D4", "#10B981", "#22C55E",
        "#84CC16", "#F59E0B", "#F97316", "#EF4444", "#EC4899", "#8B5CF6",
        "#6366F1", "#64748B", "#111827",
    )
    FlowRow(modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        palette.forEach { hex ->
            val isSelected = hex.equals(selected, ignoreCase = true)
            Box(
                Modifier
                    .padding(vertical = 4.dp)
                    .size(32.dp)
                    .clip(CircleShape)
                    .background(br.com.tdm.treino.ui.theme.parseHexColor(hex))
                    .border(
                        width = if (isSelected) 3.dp else 0.dp,
                        color = MaterialTheme.colorScheme.onSurface,
                        shape = CircleShape,
                    )
                    .clickable { onSelect(hex) }
            )
        }
    }
}

/** Horizontal proportion bar used by the type distribution and week blocks. */
@Composable
fun ProportionBar(
    segments: List<Pair<Float, Color>>,
    modifier: Modifier = Modifier,
    barHeight: androidx.compose.ui.unit.Dp = 8.dp,
) {
    Row(
        modifier
            .fillMaxWidth()
            .height(barHeight)
            .clip(RoundedCornerShape(50))
            .background(MaterialTheme.colorScheme.surfaceVariant),
    ) {
        segments.forEach { (weight, color) ->
            if (weight > 0f) {
                Box(
                    Modifier
                        .weight(weight)
                        .fillMaxWidth()
                        .background(color)
                        .height(barHeight)
                )
            }
        }
        val rest = 100f - segments.sumOf { it.first.toDouble() }.toFloat()
        if (rest > 0f) Box(Modifier.weight(rest))
    }
}

@Composable
fun EmptyState(text: String, modifier: Modifier = Modifier) {
    Box(
        modifier
            .fillMaxWidth()
            .padding(32.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f),
        )
    }
}

@Composable
fun Dot(color: Color, size: androidx.compose.ui.unit.Dp = 10.dp) {
    Box(
        Modifier
            .size(size)
            .clip(CircleShape)
            .background(color)
    )
}

@Composable
fun ToneChip(text: String, tone: Tone, modifier: Modifier = Modifier) {
    Box(
        modifier
            .clip(RoundedCornerShape(50))
            .background(ToneColors.container(tone))
            .padding(horizontal = 8.dp, vertical = 3.dp),
    ) {
        Text(
            text,
            style = MaterialTheme.typography.labelSmall,
            color = ToneColors.of(tone),
            fontWeight = FontWeight.Medium,
        )
    }
}

@Composable
fun Spacer8() = Box(Modifier.height(8.dp).width(8.dp))
