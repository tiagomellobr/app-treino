package br.com.tdm.treino.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import br.com.tdm.treino.domain.Fmt
import java.time.LocalDate
import kotlin.math.roundToInt

data class ChartSeries(
    val label: String,
    val color: Color,
    val values: List<Double?>,
    val dashed: Boolean = false,
    val fill: Boolean = false,
)

data class ChartBars(val label: String, val values: List<Double>, val colors: List<Color>)

data class ChartMarker(val index: Int, val color: Color, val label: String)

/**
 * Line chart for the PMC: several series on a shared left axis, optional TSS bars
 * on a right axis, and vertical markers for events. Tap or drag to inspect a day.
 */
@Composable
fun PmcChart(
    dates: List<LocalDate>,
    series: List<ChartSeries>,
    modifier: Modifier = Modifier,
    bars: ChartBars? = null,
    markers: List<ChartMarker> = emptyList(),
    height: androidx.compose.ui.unit.Dp = 240.dp,
) {
    if (dates.isEmpty()) return

    var selected by remember(dates.size) { mutableStateOf<Int?>(null) }
    val measurer = rememberTextMeasurer()
    val onSurface = MaterialTheme.colorScheme.onSurface
    val gridColor = onSurface.copy(alpha = 0.12f)
    val labelColor = onSurface.copy(alpha = 0.6f)
    val density = LocalDensity.current

    Column(modifier) {
        Box {
            Canvas(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(height)
                    .pointerInput(dates.size) {
                        detectTapGestures { offset ->
                            selected = indexAt(offset.x, size.width.toFloat(), dates.size)
                        }
                    }
                    .pointerInput(dates.size) {
                        detectDragGestures(
                            onDragEnd = { },
                            onDrag = { change, _ ->
                                selected = indexAt(change.position.x, size.width.toFloat(), dates.size)
                            },
                        )
                    },
            ) {
                val leftPad = 38.dp.toPx()
                val rightPad = if (bars != null) 30.dp.toPx() else 10.dp.toPx()
                val topPad = 8.dp.toPx()
                val bottomPad = 20.dp.toPx()
                val w = size.width - leftPad - rightPad
                val h = size.height - topPad - bottomPad
                if (w <= 0 || h <= 0) return@Canvas

                val allValues = series.flatMap { it.values }.filterNotNull()
                var minV = (allValues.minOrNull() ?: 0.0)
                var maxV = (allValues.maxOrNull() ?: 1.0)
                if (minV > 0) minV = 0.0
                if (maxV - minV < 1) maxV = minV + 1
                val pad = (maxV - minV) * 0.08
                minV -= pad
                maxV += pad

                fun x(i: Int) = leftPad + if (dates.size == 1) w / 2 else w * i / (dates.size - 1f)
                fun y(v: Double) = topPad + h - ((v - minV) / (maxV - minV) * h).toFloat()

                // Horizontal grid + left axis labels.
                val steps = 4
                val decimals = if (maxV - minV < 8) 1 else 0
                for (s in 0..steps) {
                    val v = minV + (maxV - minV) * s / steps
                    val yy = y(v)
                    drawLine(gridColor, Offset(leftPad, yy), Offset(leftPad + w, yy), 1f)
                    drawAxisLabel(measurer, Fmt.num(v, decimals), 2f, yy - 6.dp.toPx(), labelColor, 9.sp)
                }

                // Zero line, where TSB crosses.
                if (minV < 0 && maxV > 0) {
                    drawLine(onSurface.copy(alpha = 0.25f), Offset(leftPad, y(0.0)), Offset(leftPad + w, y(0.0)), 1.5f)
                }

                // TSS bars on the right axis.
                if (bars != null) {
                    val maxBar = (bars.values.maxOrNull() ?: 1.0).coerceAtLeast(1.0)
                    val barW = (w / dates.size * 0.6f).coerceAtLeast(1.5f)
                    bars.values.forEachIndexed { i, v ->
                        if (v <= 0) return@forEachIndexed
                        val bh = (v / maxBar * h * 0.45).toFloat()
                        drawRect(
                            color = bars.colors.getOrElse(i) { Color.Gray },
                            topLeft = Offset(x(i) - barW / 2, topPad + h - bh),
                            size = androidx.compose.ui.geometry.Size(barW, bh),
                        )
                    }
                    drawAxisLabel(
                        measurer, Fmt.num(maxBar, 0), leftPad + w + 2.dp.toPx(),
                        topPad + h * 0.55f - 6.dp.toPx(), labelColor, 9.sp,
                    )
                }

                // Event markers.
                markers.forEach { m ->
                    if (m.index !in dates.indices) return@forEach
                    val mx = x(m.index)
                    drawLine(
                        color = m.color,
                        start = Offset(mx, topPad),
                        end = Offset(mx, topPad + h),
                        strokeWidth = 2f,
                        pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 8f)),
                    )
                }

                // Series.
                // Fills sit below every line, and stop at zero so they do not stack up.
                val baseline = y(0.0).coerceIn(topPad, topPad + h)
                series.filter { it.fill }.forEach { s ->
                    val area = Path()
                    var open = false
                    var firstX = 0f
                    var lastX = 0f
                    s.values.forEachIndexed { i, v ->
                        if (v == null) return@forEachIndexed
                        val px = x(i)
                        val py = y(v)
                        if (!open) {
                            firstX = px
                            area.moveTo(px, baseline)
                            open = true
                        }
                        area.lineTo(px, py)
                        lastX = px
                    }
                    if (open) {
                        area.lineTo(lastX, baseline)
                        area.lineTo(firstX, baseline)
                        area.close()
                        drawPath(area, s.color.copy(alpha = 0.12f))
                    }
                }

                series.forEach { s ->
                    val stroke = Stroke(
                        width = 2.5.dp.toPx(),
                        pathEffect = if (s.dashed) PathEffect.dashPathEffect(floatArrayOf(10f, 8f)) else null,
                    )
                    val path = Path()
                    var started = false
                    s.values.forEachIndexed { i, v ->
                        if (v == null) {
                            started = false
                            return@forEachIndexed
                        }
                        val px = x(i)
                        val py = y(v)
                        if (!started) {
                            path.moveTo(px, py)
                            started = true
                        } else {
                            path.lineTo(px, py)
                        }
                    }
                    drawPath(path, s.color, style = stroke)
                }

                // X labels: first, middle, last.
                listOf(0, dates.size / 2, dates.size - 1).distinct().forEach { i ->
                    val text = Fmt.shortDate(dates[i])
                    val layout = measurer.measure(text, TextStyle(fontSize = 9.sp, color = labelColor))
                    val tx = (x(i) - layout.size.width / 2).coerceIn(0f, size.width - layout.size.width)
                    drawText(layout, topLeft = Offset(tx, topPad + h + 4.dp.toPx()))
                }

                // Selection crosshair.
                selected?.let { i ->
                    if (i in dates.indices) {
                        val sx = x(i)
                        drawLine(onSurface.copy(alpha = 0.45f), Offset(sx, topPad), Offset(sx, topPad + h), 1.5f)
                        series.forEach { s ->
                            s.values.getOrNull(i)?.let { v ->
                                drawCircle(s.color, 4.dp.toPx(), Offset(sx, y(v)))
                            }
                        }
                    }
                }
            }

            selected?.let { i ->
                if (i in dates.indices) {
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        tonalElevation = 2.dp,
                        modifier = Modifier.padding(start = 44.dp, top = 6.dp),
                    ) {
                        Column(Modifier.padding(horizontal = 10.dp, vertical = 6.dp)) {
                            Text(Fmt.date(dates[i]), style = MaterialTheme.typography.labelMedium)
                            series.forEach { s ->
                                s.values.getOrNull(i)?.let { v ->
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Box(
                                            Modifier
                                                .padding(end = 4.dp)
                                                .size(7.dp)
                                                .clip(CircleShape)
                                                .background(s.color)
                                        )
                                        Text(
                                            "${s.label}: ${Fmt.num(v)}",
                                            style = MaterialTheme.typography.labelSmall,
                                        )
                                    }
                                }
                            }
                            bars?.values?.getOrNull(i)?.takeIf { it > 0 }?.let {
                                Text("${bars.label}: ${Fmt.num(it, 0)}", style = MaterialTheme.typography.labelSmall)
                            }
                        }
                    }
                }
            }
        }

        FlowRow(
            Modifier
                .fillMaxWidth()
                .padding(top = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            series.forEach { s ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        Modifier
                            .padding(end = 4.dp)
                            .size(8.dp)
                            .clip(CircleShape)
                            .background(s.color)
                    )
                    Text(s.label, style = MaterialTheme.typography.labelSmall)
                }
            }
            markers.distinctBy { it.label }.forEach { m ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        Modifier
                            .padding(end = 4.dp)
                            .size(8.dp)
                            .clip(CircleShape)
                            .background(m.color)
                    )
                    Text(m.label, style = MaterialTheme.typography.labelSmall)
                }
            }
        }
    }
}

private fun indexAt(x: Float, width: Float, count: Int): Int {
    if (count <= 1 || width <= 0) return 0
    val leftPad = width * 0.09f
    val usable = width - leftPad - width * 0.03f
    val rel = ((x - leftPad) / usable).coerceIn(0f, 1f)
    return (rel * (count - 1)).roundToInt().coerceIn(0, count - 1)
}

private fun DrawScope.drawAxisLabel(
    measurer: TextMeasurer,
    text: String,
    x: Float,
    y: Float,
    color: Color,
    size: androidx.compose.ui.unit.TextUnit,
) {
    val layout = measurer.measure(text, TextStyle(fontSize = size, color = color))
    drawText(layout, topLeft = Offset(x, y))
}

/** Index of [date] inside [dates], or null when it is outside the window. */
fun indexOfDate(dates: List<LocalDate>, date: LocalDate): Int? {
    val i = dates.indexOf(date)
    return if (i >= 0) i else null
}
