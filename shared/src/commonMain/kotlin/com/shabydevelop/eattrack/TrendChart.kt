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
        else -> UiColors.healthy
    }
    val max = (series.maximum ?: series.values.filterNotNull().maxOrNull() ?: 1.0).coerceAtLeast(1.0)
    val description = series.labels.zip(series.values).joinToString("; ") { (label,value) -> "$label: ${value?.roundToInt()?.toString() ?: "אין נתון"} ${series.unit}" }
    Column(verticalArrangement = Arrangement.spacedBy(UiSpacing.small)) {
        Text("${max.roundToInt()} ${series.unit}", style = UiTypography.tableCell)
        Canvas(Modifier.fillMaxWidth().height(100.dp).semantics { contentDescription = description }) {
            val inset = 5.dp.toPx()
            val w = (size.width - 2*inset).coerceAtLeast(1f)
            val h = (size.height - 2*inset).coerceAtLeast(1f)
            fun point(i: Int, v: Double) = Offset(inset + w * i / (series.values.size-1).coerceAtLeast(1), inset + h * (1-v/max).toFloat())
            drawLine(color.copy(alpha=.4f), Offset(inset,inset+h), Offset(inset+w,inset+h), strokeWidth=1.dp.toPx())
            series.values.forEachIndexed { i,v ->
                if (v != null) {
                    val p = point(i,v)
                    if (i>0) series.values[i-1]?.let { drawLine(color,point(i-1,it),p,strokeWidth=2.dp.toPx()) }
                    drawCircle(color, radius=3.dp.toPx(), center=p)
                }
            }
        }
        Text("0", style = UiTypography.tableCell)
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(series.labels.firstOrNull().orEmpty(), style = UiTypography.tableCell, modifier = Modifier.weight(1f))
                Text(series.labels.lastOrNull().orEmpty(), style = UiTypography.tableCell, modifier = Modifier.weight(1f), textAlign = androidx.compose.ui.text.style.TextAlign.End)
            }
        }
        if (series.values.any { it == null }) Text("מקטע חסר: אין נתון", style = UiTypography.tableCell)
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
    val direction = when (summary.direction) {
        TrendDirection.STABLE -> "יציבות"
        TrendDirection.UP -> "עלייה"
        TrendDirection.DOWN -> "ירידה"
        TrendDirection.VARIABLE -> "תנודתיות"
    }
    val delta = summary.last-summary.first
    val changeUnit = if (series.maximum == 100.0) "נקודות אחוז" else series.unit
    TrendDetailRow("מגמה", direction)
    TrendDetailRow("שינוי", "${if (delta > 0) "+" else ""}${trendNumber(delta)} $changeUnit")
    TrendChart(series)
    HorizontalDivider()
    TrendDetailRow("תקופת ניתוח", if (summary.daily) "היום" else "${summary.days} ימים שהסתיימו")
    TrendDetailRow("ערך התחלתי", "${trendNumber(summary.first)} ${series.unit}")
    TrendDetailRow("ערך סופי", "${trendNumber(summary.last)} ${series.unit}")
    TrendDetailRow("כיסוי נתונים", "${summary.observed} מתוך ${summary.segments} מקטעים")
    if (summary.direction == TrendDirection.UP || summary.direction == TrendDirection.DOWN) {
        TrendDetailRow("עקביות כיוון", "${(summary.agreement*100).roundToInt()}%")
    }
    TrendDetailRow("בסיס התצפית", if (summary.broaderCoverage) "כיסוי רחב יותר" else "ראשוני")
}

@Composable
private fun TrendDetailRow(label: String, value: String) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(UiSpacing.normal), verticalAlignment = Alignment.CenterVertically) {
        Text(label, Modifier.weight(1f), style = UiTypography.tableCell)
        Text(value, Modifier.weight(1f), style = UiTypography.body, textAlign = androidx.compose.ui.text.style.TextAlign.End)
    }
}
