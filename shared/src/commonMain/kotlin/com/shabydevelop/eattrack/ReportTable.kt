package com.shabydevelop.eattrack

import androidx.compose.foundation.background
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.foundation.shape.CornerSize
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.LayoutDirection

val reportLabels = listOf("בריאה", "לא בריאה", "ויתור")
val reportColors get() = listOf(UiColors.healthy, UiColors.unhealthy, UiColors.avoided)
@Composable
fun TableLine(weights: List<Float>, modifier: Modifier = Modifier, cell: @Composable (Int) -> Unit) {
    Row(modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        weights.forEachIndexed { index, weight ->
            Box(Modifier.weight(weight).padding(start = if (index == 0) UiSpacing.normal else UiSpacing.cell, end = UiSpacing.cell), contentAlignment = if (index == 0) Alignment.CenterStart else Alignment.Center) { cell(index) }
        }
    }
}

@Composable
fun TableFrame(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    OutlinedCard(modifier.fillMaxWidth(), shape = MaterialTheme.shapes.medium, content = content)
}

@Composable
fun Modifier.tableHeaderBackground(): Modifier =
    background(MaterialTheme.colorScheme.surfaceVariant)

// Match the Material outlined card shape and border while retaining lazy rows.
@Composable
fun Modifier.tableSegment(top: Boolean = false, bottom: Boolean = false): Modifier {
    val cardShape = MaterialTheme.shapes.medium
    val zero = CornerSize(0.dp)
    val shape = cardShape.copy(
        topStart = if (top) cardShape.topStart else zero,
        topEnd = if (top) cardShape.topEnd else zero,
        bottomStart = if (bottom) cardShape.bottomStart else zero,
        bottomEnd = if (bottom) cardShape.bottomEnd else zero
    )
    val color = MaterialTheme.colorScheme.outlineVariant
    return clip(shape).drawWithContent {
        drawContent()
        val w = 1.dp.toPx()
        val extra = w * 2
        val outline = shape.createOutline(
            Size(size.width - w, size.height - w + (if (top) 0f else extra) + (if (bottom) 0f else extra)),
            layoutDirection, this
        )
        clipRect {
            translate(w / 2, w / 2 - if (top) 0f else extra) {
                drawOutline(outline, color, style = Stroke(w))
            }
        }
    }
}

@Composable
fun TableHeading(labels: List<String>, weights: List<Float>) {
    TableLine(weights, Modifier.tableHeaderBackground().padding(vertical = UiSpacing.normal).semantics { heading() }) { i ->
        TableHeaderText(labels[i], textAlign = if (i == 0) TextAlign.Start else TextAlign.Center)
    }
}

@Composable
fun MetricValue(value: String, color: Color, modifier: Modifier = Modifier) {
    Text(value, modifier = modifier, color = color, style = UiTypography.tableCell, textAlign = TextAlign.Center)
}

private val periodWeights = listOf(1.15f, 0.8f, 1.35f, 0.8f, 1.35f, 0.7f)
private val datedWeights = listOf(1.85f, 0.8f, 1.35f, 0.8f, 1.35f, 0.8f)

@Composable
private fun Modifier.periodGroupLines(weights: List<Float>): Modifier {
    val color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)
    return drawWithContent {
        drawContent()
        for (boundary in listOf(1, 3, 5)) {
            val fraction = weights.take(boundary).sum() / weights.sum()
            val x = size.width * (if (layoutDirection == LayoutDirection.Rtl) 1f - fraction else fraction)
            drawLine(color, Offset(x, 0f), Offset(x, size.height), strokeWidth = 1.dp.toPx())
        }
    }
}

@Composable
fun PeriodTableHeading(firstLabel: String, modifier: Modifier = Modifier) {
    val dated = firstLabel == "תאריך"
    val weights = if (dated) datedWeights else periodWeights
        Column(modifier.fillMaxWidth().tableHeaderBackground().then(if (dated) Modifier.periodGroupLines(weights) else Modifier).clearAndSetSemantics {
            heading()
            contentDescription = "$firstLabel, ארוחות: בריא ולא בריא, נשנושים: בריא ולא בריא, ויתור"
        }) {
            TableLine(listOf(weights[0], weights[1] + weights[2], weights[3] + weights[4], weights[5]), Modifier.padding(top = UiSpacing.normal, bottom = UiSpacing.small)) { i ->
                TableHeaderText(listOf(firstLabel, "ארוחות", "נשנושים", "ויתור")[i], textAlign = if (i == 0) TextAlign.Start else TextAlign.Center)
            }
            TableLine(weights, Modifier.padding(bottom = UiSpacing.normal)) { i ->
                if (i in 1..4) TableHeaderText(if (i % 2 == 1) "בריא" else "לא\u00A0בריא", textAlign = TextAlign.Center)
            }
        }

}

@Composable
fun PeriodTableRow(row: PeriodRow, showRanges: Boolean, firstLabel: String = "תקופה", modifier: Modifier = Modifier, isToday: Boolean = false) {
    val dated = firstLabel == "תאריך"
    val weights = if (dated) datedWeights else periodWeights
    val labels = listOf(firstLabel, "ארוחות בריאות", "ארוחות לא בריאות", "נשנושים בריאים", "נשנושים לא בריאים", "ויתור")
    val colors = listOf(UiColors.healthy, UiColors.unhealthy, UiColors.healthy, UiColors.unhealthy, UiColors.avoided)
    Column(modifier.fillMaxWidth()) {
            val food = row.food
            val values = listOf(food.meals.healthyCount, food.meals.unhealthyCount, food.snacks.healthyCount, food.snacks.unhealthyCount, row.counts[2])
            HorizontalDivider()
            TableLine(weights, Modifier.then(if (isToday) Modifier.background(MaterialTheme.colorScheme.primary.copy(alpha = 0.08f)) else Modifier).then(if (dated) Modifier.periodGroupLines(weights) else Modifier).padding(vertical = if (dated) UiSpacing.small else UiSpacing.normal).clearAndSetSemantics {
                contentDescription = (if (isToday) "היום, " else "") + row.label + (if (showRanges) ", " + row.range else "") + ", " +
                    values.mapIndexed { index, value -> "${labels[index + 1]}: $value" }.joinToString(", ")
            }) { i ->
                if (i == 0) Column {
                    Text(row.label, style = UiTypography.tableCell)
                    if (showRanges) Text(row.range, style = UiTypography.supporting)

                } else MetricValue(values[i - 1].toString(), if (dated && values[i - 1] == 0L) MaterialTheme.colorScheme.onSurfaceVariant else colors[i - 1])
            }

    }
}

@Composable
fun PeriodTable(rows: List<PeriodRow>, showRanges: Boolean, firstLabel: String = "תקופה") {
    TableFrame {
        PeriodTableHeading(firstLabel)
        rows.forEach { PeriodTableRow(it, showRanges, firstLabel) }
    }
}

private data class DailySummaryRow(val label: String, val value: String, val color: Color, val unhealthy: String? = null)

@Composable
fun DailySummary(report: EatingReport) {
    val food = report.foodToday
    val neutral = MaterialTheme.colorScheme.onSurface
    val rows = buildList {
        add(DailySummaryRow("ארוחות", food.meals.healthyCount.toString(), neutral, food.meals.unhealthyCount.toString()))
        add(DailySummaryRow("נשנושים", food.snacks.healthyCount.toString(), neutral, food.snacks.unhealthyCount.toString()))

        add(DailySummaryRow("ויתור על פיתוי", report.avoidedToday.toString(), UiColors.avoided))
        add(DailySummaryRow("שתיית מים", "${report.water.today.milliliters} מ״ל", UiColors.water))
        add(DailySummaryRow("פעילות אירובית", "${report.activity.today.minutes} דק׳", UiColors.aerobic))
    }
    val weights = listOf(2f, 1f, 1f)
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(UiSpacing.small)) {
        SectionHeader("סיכום יומי")
        TableFrame {
            TableHeading(listOf("סוג דיווח", "בריא", "לא בריא"), weights)
            rows.forEach { row ->
                HorizontalDivider()
                TableLine(if (row.unhealthy == null) listOf(2f, 2f) else weights, Modifier.padding(vertical = UiSpacing.small).clearAndSetSemantics {
                    contentDescription = if (row.unhealthy == null) "${row.label}: ${row.value}" else "${row.label}, בריא: ${row.value}, לא בריא: ${row.unhealthy}"
                }) { i ->
                    when (i) {
                        0 -> Text(row.label, color = row.color, style = UiTypography.tableCell)
                        1 -> MetricValue(row.value, if (row.unhealthy == null) row.color else UiColors.healthy)
                        2 -> MetricValue(row.unhealthy.orEmpty(), UiColors.unhealthy)
                    }
                }
            }
        }
    }
}
