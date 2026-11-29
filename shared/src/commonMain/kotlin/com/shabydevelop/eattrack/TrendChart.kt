package com.shabydevelop.eattrack

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.material3.Text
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
        Text("משמאל לימין: מהישן לחדש. נקודות חסרות מציינות שאין נתון.", style = UiTypography.tableCell)
    }
}
