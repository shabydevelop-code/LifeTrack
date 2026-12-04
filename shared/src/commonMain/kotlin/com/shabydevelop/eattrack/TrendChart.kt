package com.shabydevelop.eattrack

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.runtime.*
import kotlin.math.abs
import androidx.compose.foundation.layout.*
import androidx.compose.material3.Text
import androidx.compose.material3.HorizontalDivider
import androidx.compose.ui.Alignment
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.log10
import kotlin.math.pow
import androidx.compose.material3.MaterialTheme

@Composable
internal fun TrendChart(series: TrendSeries) {
    val color = when (series.metric) {
        "פעילות אירובית" -> UiColors.aerobic
        "שתיית מים" -> UiColors.water
        "דיווחי ויתור" -> UiColors.avoided
        "משקל" -> UiColors.primary
        "ארוחות לא בריאות", "נשנושים לא בריאים" -> UiColors.unhealthy
        else -> UiColors.healthy
    }
    val partialIndex = if (series.weight) null else series.partialIndex
    val partialColor = if (MaterialTheme.colorScheme.background.red < .5f) Color(0xFFFFC46B) else Color(0xFF986000)
    val rawMin = if (series.bars) 0.0 else series.minimum
    val rawMax = (series.maximum ?: series.values.filterNotNull().maxOrNull() ?: 1.0).coerceAtLeast(rawMin + 1.0)
    val target = (rawMax - rawMin) / 4.0
    val magnitude = 10.0.pow(floor(log10(target)))
    val step = (listOf(1.0, 2.0, 2.5, 5.0, 10.0).first { it * magnitude >= target } * magnitude).let { if (!series.weight) it.coerceAtLeast(1.0).let { v -> ceil(v) } else it }
    val min = floor(rawMin / step) * step
    val max = ceil(rawMax / step) * step
    val tickCount = ((max - min) / step).roundToInt()
    val selectionOutline = MaterialTheme.colorScheme.onSurface
    val gridColor = MaterialTheme.colorScheme.onSurface.copy(alpha = .14f)
    val description = series.labels.zip(series.values).mapIndexed { i, (label,value) -> "$label: ${value?.let { trendNumber(it, series.weight) } ?: "אין נתון"} ${series.unit}${if (i == partialIndex) " (נתון חלקי)" else ""}" }.joinToString("; ")
    var selected by remember(series) { mutableStateOf<Int?>(null) }
    val showFeedback by rememberUpdatedState(LocalChartFeedback.current)
    fun fraction(i: Int): Double = if (series.bars) (i + .5) / series.values.size.coerceAtLeast(1) else series.positions?.let { (it[i]-it.first())/(it.last()-it.first()).coerceAtLeast(0.000001) } ?: (i.toDouble()/(series.values.size-1).coerceAtLeast(1))
    Column(verticalArrangement = Arrangement.spacedBy(UiSpacing.small)) {
        Text(series.unit, style = UiTypography.tableCell)
        if (partialIndex != null) Text("נתון חלקי", color = partialColor, style = UiTypography.tableCell)
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Canvas(Modifier.weight(1f).height(120.dp).pointerInput(series) {
            detectTapGestures { tap ->
                val inset = 11.dp.toPx()
                val w = (size.width - 2 * inset).coerceAtLeast(1f)
                val h = (size.height - 2 * inset).coerceAtLeast(1f)
                val hit = series.values.indices.filter { i ->
                    val v = series.values[i] ?: return@filter false
                    val x = inset + w * (1 - fraction(i).toFloat())
                    if (series.bars) {
                        val halfWidth = w / series.values.size.coerceAtLeast(1) * .325f
                        val height = (h * (v / max).toFloat()).coerceAtLeast(1.dp.toPx())
                        abs(tap.x - x) <= halfWidth && tap.y >= inset + h - height && tap.y <= inset + h
                    } else {
                        val y = inset + h * (1 - (v-min)/(max-min)).toFloat()
                        (tap - Offset(x,y)).getDistance() <= 12.dp.toPx()
                    }
                }.minByOrNull { abs(tap.x - (inset + w * (1 - fraction(it).toFloat()))) }
                if (hit == null) return@detectTapGestures
                selected = hit
                selected?.let { i ->
                    val value = series.values[i] ?: return@let
                    showFeedback("${series.labels[i]}: ${trendNumber(value, series.weight)} ${series.unit}${if (i == partialIndex) " (נתון חלקי)" else ""}", if (i == partialIndex) partialColor else color)
                }
            }
        }.semantics { contentDescription = description }) {
            val inset = 11.dp.toPx()
            val w = (size.width - 2*inset).coerceAtLeast(1f)
            val h = (size.height - 2*inset).coerceAtLeast(1f)
            fun point(i: Int, v: Double): Offset {
                val fraction = fraction(i)
                return Offset(inset + w*(1-fraction.toFloat()), inset + h*(1-(v-min)/(max-min)).toFloat())
            }
            for (i in 0..tickCount) {
                val y = inset + h * i / tickCount
                drawLine(gridColor, Offset(inset, y), Offset(inset+w, y), strokeWidth=1.dp.toPx())
            }
            if (series.bars) {
                val slot = w / series.values.size.coerceAtLeast(1)
                val barWidth = slot * .65f
                series.values.forEachIndexed { i, value ->
                    val v = value ?: return@forEachIndexed
                    val barHeight = (h * (v / max).toFloat()).coerceAtLeast(1.dp.toPx())
                    drawRect((if (v == 0.0) Color.Gray else color).let { if (selected != null && selected != i) it.copy(alpha = .35f) else it },
                        topLeft = Offset(inset + w - (i + .5f)*slot - barWidth/2, inset+h-barHeight),
                        size = Size(barWidth, barHeight))
                    if (selected == i) drawRect(selectionOutline, topLeft = Offset(inset + w - (i + .5f)*slot - barWidth/2, inset+h-barHeight), size = Size(barWidth, barHeight), style = Stroke(2.5.dp.toPx()))
                }
                return@Canvas
            }
            val path = Path()
            val partialPath = Path()
            val pointCount = series.values.count { it != null }
            var previous: Offset? = null
            series.values.forEachIndexed { i, v ->
                if (v == null) {
                    previous = null
                } else {
                    val p = point(i,v)
                    val old = previous
                    if (old == null) path.moveTo(p.x,p.y)
                    else {
                        val segment = if (i == partialIndex) partialPath.apply { moveTo(old.x, old.y) } else path
                        if (pointCount == 2) segment.lineTo(p.x, p.y)
                        else {
                            val middle = (old.x+p.x)/2
                            segment.cubicTo(middle,old.y,middle,p.y,p.x,p.y)
                        }
                    }
                    previous = p
                }
            }
            drawPath(path, color, style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round))
            drawPath(partialPath, partialColor, style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round, pathEffect = PathEffect.dashPathEffect(floatArrayOf(5.dp.toPx(), 4.dp.toPx()))))
            series.values.forEachIndexed { i, v ->
                if (v != null) {
                    val pointColor = if (i == partialIndex) partialColor else color
                    val center = point(i, v)
                    if (selected == i) {
                        drawCircle(pointColor.copy(alpha = .20f), radius = 10.dp.toPx(), center = center)
                        drawCircle(pointColor, radius = 7.dp.toPx(), center = center)
                        drawCircle(selectionOutline, radius = 7.dp.toPx(), center = center, style = Stroke(2.dp.toPx()))
                    } else drawCircle(if (i == partialIndex) partialColor else if (v == 0.0 && !series.weight) Color.Gray else color, radius = if (pointCount == 1) 5.dp.toPx() else 3.dp.toPx(), center = center)
                }
            }
        }
        Column(Modifier.widthIn(min = 36.dp).height(120.dp).padding(vertical = 0.dp), verticalArrangement = Arrangement.SpaceBetween, horizontalAlignment = Alignment.End) {
            for (i in 0..tickCount) Text(trendNumber(max - i * step, series.weight), style = UiTypography.tableCell, maxLines = 1)
        }
        }
        }
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(series.endLabel ?: series.labels.lastOrNull().orEmpty(), style = UiTypography.tableCell, modifier = Modifier.weight(1f))
                Text(series.startLabel ?: series.labels.firstOrNull().orEmpty(), style = UiTypography.tableCell, modifier = Modifier.weight(1f), textAlign = androidx.compose.ui.text.style.TextAlign.End)
            }
        }

    }
}


private fun trendNumber(value: Double, weight: Boolean = false): String {
    if (weight) {
        val thousandths = (value * 1000).roundToInt()
        return (thousandths / 1000.0).toString().removeSuffix(".0")
    }
    val tenths = (value * 10).roundToInt()
    return if (tenths % 10 == 0) (tenths / 10).toString() else (tenths / 10.0).toString()
}

@Composable
internal fun TrendDetails(series: TrendSeries) {
    val summary = series.summary
    if (summary == null || series.weight) { TrendChart(series); return }
    val direction = when (summary.direction) {
        TrendDirection.STABLE -> "יציבות"
        TrendDirection.UP -> "עלייה"
        TrendDirection.DOWN -> "ירידה"
        TrendDirection.VARIABLE -> "תנודתיות"
        TrendDirection.INSUFFICIENT -> "אין מספיק מדידות למגמה"
    }
    val delta = summary.last-summary.first
    val changeUnit = if (series.maximum == 100.0) "נקודות אחוז" else series.unit
    TrendDetailRow("מגמה", direction)

    TrendChart(series)
    HorizontalDivider()
    TrendDetailRow("תקופת ניתוח", if (summary.daily) "היום" else "${summary.days} ימים")
    TrendDetailRow("ערך התחלתי", "${trendNumber(summary.first)} ${series.unit}")
    TrendDetailRow("ערך סופי", "${trendNumber(summary.last)} ${series.unit}")
    if (!summary.daily) TrendDetailRow("ימי דיווח", "${summary.observed} מתוך ${summary.days}")
    TrendDetailRow("שינוי", "${if (delta > 0) "+" else ""}${trendNumber(delta)} $changeUnit")
}

@Composable
private fun TrendDetailRow(label: String, value: String) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(UiSpacing.normal), verticalAlignment = Alignment.CenterVertically) {
        Text(label, Modifier.weight(1f), style = UiTypography.tableCell)
        Text(value, Modifier.weight(1f), style = UiTypography.body, textAlign = androidx.compose.ui.text.style.TextAlign.End)
    }
}
