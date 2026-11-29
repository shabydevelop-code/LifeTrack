package com.shabydevelop.eattrack

import androidx.compose.foundation.Canvas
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
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt

@Composable
internal fun TrendChart(series: TrendSeries) {
    val color = when (series.metric) {
        "פעילות אירובית" -> UiColors.aerobic
        "שתיית מים" -> UiColors.water
        "דיווחי ויתור" -> UiColors.avoided
        "משקל" -> UiColors.primary
        "נשנושים לא בריאים" -> UiColors.unhealthy
        else -> UiColors.healthy
    }
    val min = series.minimum
    val max = (series.maximum ?: series.values.filterNotNull().maxOrNull() ?: 1.0).coerceAtLeast(min+1.0)
    val description = series.labels.zip(series.values).joinToString("; ") { (label,value) -> "$label: ${value?.let { trendNumber(it) } ?: "אין נתון"} ${series.unit}" }
    Column(verticalArrangement = Arrangement.spacedBy(UiSpacing.small)) {
        Text("${trendNumber(max)} ${series.unit}", style = UiTypography.tableCell)
        Canvas(Modifier.fillMaxWidth().height(100.dp).semantics { contentDescription = description }) {
            val inset = 5.dp.toPx()
            val w = (size.width - 2*inset).coerceAtLeast(1f)
            val h = (size.height - 2*inset).coerceAtLeast(1f)
            fun point(i: Int, v: Double): Offset {
                val fraction = series.positions?.let { (it[i]-it.first())/(it.last()-it.first()).coerceAtLeast(0.000001) } ?: (i.toDouble()/(series.values.size-1).coerceAtLeast(1))
                return Offset(inset + w*(1-fraction.toFloat()), inset + h*(1-(v-min)/(max-min)).toFloat())
            }
            drawLine(color.copy(alpha=.4f), Offset(inset,inset+h), Offset(inset+w,inset+h), strokeWidth=1.dp.toPx())
            if (series.bars) {
                val slot = w / series.values.size.coerceAtLeast(1)
                val barWidth = slot * .65f
                series.values.forEachIndexed { i, value ->
                    val v = value ?: 0.0
                    val barHeight = (h * (v / max).toFloat()).coerceAtLeast(1.dp.toPx())
                    drawRect(if (v == 0.0) Color.Gray else color,
                        topLeft = Offset(inset + w - (i + .5f)*slot - barWidth/2, inset+h-barHeight),
                        size = Size(barWidth, barHeight))
                }
                return@Canvas
            }
            val path = Path()
            var previous: Offset? = null
            series.values.forEachIndexed { i, v ->
                if (v == null) {
                    previous = null
                } else {
                    val p = point(i,v)
                    val old = previous
                    if (old == null) path.moveTo(p.x,p.y)
                    else {
                        val middle = (old.x+p.x)/2
                        path.cubicTo(middle,old.y,middle,p.y,p.x,p.y)
                    }
                    previous = p
                }
            }
            drawPath(path, color, style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round))
        }
        Text(trendNumber(min), style = UiTypography.tableCell)
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("סוף התקופה", style = UiTypography.tableCell, modifier = Modifier.weight(1f))
                Text("תחילת התקופה", style = UiTypography.tableCell, modifier = Modifier.weight(1f), textAlign = androidx.compose.ui.text.style.TextAlign.End)
            }
        }

    }
}


private fun trendNumber(value: Double): String {
    val tenths = (value * 10).roundToInt()
    return if (tenths % 10 == 0) (tenths / 10).toString() else (tenths / 10.0).toString()
}

@Composable
internal fun TrendDetails(series: TrendSeries) {
    val summary = series.summary
    if (summary == null) { TrendChart(series); return }
    if (series.weight) {
        val delta = summary.last - summary.first
        TrendChart(series)
        HorizontalDivider()
        TrendDetailRow("משקל התחלתי", "${trendNumber(summary.first)} ק״ג")
        TrendDetailRow("משקל אחרון", "${trendNumber(summary.last)} ק״ג")
        TrendDetailRow("שינוי במשקל", "${if (delta > 0) "+" else ""}${trendNumber(delta)} ק״ג")
        when (summary.direction) {
            TrendDirection.UP -> Text("מגמת עלייה במשקל", style = UiTypography.body)
            TrendDirection.DOWN -> Text("מגמת ירידה במשקל", style = UiTypography.body)
            else -> Unit
        }
        return
    }
    val direction = when (summary.direction) {
        TrendDirection.STABLE -> "יציבות"
        TrendDirection.UP -> "עלייה"
        TrendDirection.DOWN -> "ירידה"
        TrendDirection.VARIABLE -> "תנודתיות"
        TrendDirection.INSUFFICIENT -> "אין מספיק מדידות למגמה"
    }
    val delta = summary.last-summary.first
    val changeUnit = if (!series.weight && series.maximum == 100.0) "נקודות אחוז" else series.unit
    TrendDetailRow("מגמה", direction)

    TrendChart(series)
    HorizontalDivider()
    TrendDetailRow("תקופת ניתוח", if (series.weight) "${series.labels.first()} – ${series.labels.last()}" else if (summary.daily) "היום" else "${summary.days} ימים")
    TrendDetailRow("ערך התחלתי", "${trendNumber(summary.first)} ${series.unit}")
    TrendDetailRow("ערך סופי", "${trendNumber(summary.last)} ${series.unit}")
    if (series.weight) {
        TrendDetailRow("ימי שקילה", summary.observed.toString())
        if (summary.first > 0) TrendDetailRow("שינוי יחסי", "${trendNumber(delta/summary.first*100)}%")
        summary.elapsedDays?.takeIf { it >= 7 }?.let { TrendDetailRow("שינוי שבועי ממוצע", "${trendNumber(delta*7/it)} ק״ג") }
    } else if (!summary.daily) TrendDetailRow("ימי דיווח", "${summary.observed} מתוך ${summary.days}")
    TrendDetailRow("שינוי", "${if (delta > 0) "+" else ""}${trendNumber(delta)} $changeUnit")
}

@Composable
private fun TrendDetailRow(label: String, value: String) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(UiSpacing.normal), verticalAlignment = Alignment.CenterVertically) {
        Text(label, Modifier.weight(1f), style = UiTypography.tableCell)
        Text(value, Modifier.weight(1f), style = UiTypography.body, textAlign = androidx.compose.ui.text.style.TextAlign.End)
    }
}
