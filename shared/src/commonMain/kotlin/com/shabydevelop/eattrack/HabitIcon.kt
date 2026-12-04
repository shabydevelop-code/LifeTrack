package com.shabydevelop.eattrack

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics

internal enum class HabitSymbol { FOOD, UNHEALTHY, AVOIDED, WATER, ACTIVITY, WEIGHT, PRIVACY, SNACK, HOME, HISTORY, SETTINGS, INFO, LOCK, INSIGHTS, BACKUP }

@Composable
internal fun HabitIcon(symbol: HabitSymbol, color: Color, iconSize: androidx.compose.ui.unit.Dp = UiSpacing.large) {
    Canvas(Modifier.size(iconSize)) {
        val u = size.width / 24f
        fun line(x1: Float, y1: Float, x2: Float, y2: Float) =
            drawLine(color, Offset(x1*u,y1*u), Offset(x2*u,y2*u), 1.8f*u, StrokeCap.Round)
        fun outline(points: List<Pair<Float, Float>>, close: Boolean = false) {
            val p = Path()
            points.forEachIndexed { i, (x,y) -> if (i == 0) p.moveTo(x*u,y*u) else p.lineTo(x*u,y*u) }
            if (close) p.close()
            drawPath(p,color,style=Stroke(1.8f*u,cap=StrokeCap.Round))
        }
        when(symbol) {
            HabitSymbol.BACKUP -> {
                outline(listOf(3f to 10f,3f to 21f,21f to 21f,21f to 10f))
                outline(listOf(8f to 8f,12f to 4f,16f to 8f))
                line(12f,4f,12f,15f)
                outline(listOf(8f to 13f,12f to 17f,16f to 13f))
            }
            HabitSymbol.INSIGHTS -> {
                fun sparkle(x: Float, y: Float, r: Float) {
                    outline(listOf(
                        x to (y-r), (x+r*0.3f) to (y-r*0.3f),
                        (x+r) to y, (x+r*0.3f) to (y+r*0.3f),
                        x to (y+r), (x-r*0.3f) to (y+r*0.3f),
                        (x-r) to y, (x-r*0.3f) to (y-r*0.3f)
                    ), true)
                }
                sparkle(9f, 14f, 7f)
                sparkle(18f, 5f, 3f)
                sparkle(20f, 16f, 2f)
            }
            HabitSymbol.HOME -> {
                outline(listOf(2f to 11f,12f to 3f,22f to 11f))
                outline(listOf(5f to 9f,5f to 21f,10f to 21f,10f to 15f,14f to 15f,14f to 21f,19f to 21f,19f to 9f))
            }
            HabitSymbol.HISTORY -> {
                drawCircle(color,9*u,Offset(12*u,12*u),style=Stroke(1.8f*u))
                outline(listOf(12f to 6f,12f to 12f,16f to 15f))
            }
            HabitSymbol.SETTINGS -> {
                val points = (0 until 32).map { i ->
                    val angle = i * kotlin.math.PI / 16
                    val r = if (i % 4 == 0 || i % 4 == 3) 8f else 10f
                    (12f + r * kotlin.math.cos(angle).toFloat()) to (12f + r * kotlin.math.sin(angle).toFloat())
                }
                outline(points,true)
                drawCircle(color,3.5f*u,Offset(12*u,12*u),style=Stroke(1.8f*u))
            }
            HabitSymbol.INFO -> {
                drawCircle(color,9*u,Offset(12*u,12*u),style=Stroke(1.8f*u))
                drawCircle(color,1.1f*u,Offset(12*u,7*u))
                line(12f,11f,12f,17f)
            }
            HabitSymbol.LOCK -> {
                outline(listOf(5f to 10f,19f to 10f,19f to 21f,5f to 21f),true)
                val shackle = Path().apply {
                    moveTo(8*u,10*u)
                    lineTo(8*u,7*u)
                    cubicTo(8*u,1*u,16*u,1*u,16*u,7*u)
                    lineTo(16*u,10*u)
                }
                drawPath(shackle,color,style=Stroke(1.8f*u,cap=StrokeCap.Round))
                line(12f,14f,12f,17f)
            }
            HabitSymbol.FOOD -> {
                for (x in listOf(4f,7f,10f)) line(x,3f,x,9f)
                outline(listOf(4f to 9f,7f to 12f,10f to 9f))
                line(7f,12f,7f,21f)
                outline(listOf(19f to 3f,15f to 7f,15f to 13f,19f to 13f,19f to 21f))
                line(19f,3f,19f,13f)
            }
            HabitSymbol.UNHEALTHY -> {
                outline(listOf(3f to 5f,21f to 5f,12f to 22f),true)
                for ((x,y) in listOf(9f to 9f,15f to 9f,12f to 14f)) drawCircle(color,1.4f*u,Offset(x*u,y*u))
            }
            HabitSymbol.SNACK -> {
                val bread = Path().apply {
                    moveTo(3*u, 10*u)
                    cubicTo(3*u, 2*u, 21*u, 2*u, 21*u, 10*u)
                    close()
                }
                drawPath(bread, color, style = Stroke(1.8f*u, cap = StrokeCap.Round))
                outline(listOf(3f to 14f, 6f to 12.5f, 9f to 14f, 12f to 12.5f, 15f to 14f, 18f to 12.5f, 21f to 14f))
                val base = Path().apply {
                    moveTo(3*u, 17*u)
                    lineTo(21*u, 17*u)
                    cubicTo(21*u, 22*u, 3*u, 22*u, 3*u, 17*u)
                    close()
                }
                drawPath(base, color, style = Stroke(1.8f*u, cap = StrokeCap.Round))
            }
            HabitSymbol.AVOIDED -> {
                drawCircle(color,9*u,Offset(12*u,12*u),style=Stroke(1.8f*u))
                outline(listOf(7f to 12f,10f to 15f,17f to 8f))
            }
            HabitSymbol.WATER -> {
                val p = Path().apply {
                    moveTo(12*u,2*u)
                    cubicTo(9*u,7*u,4*u,11*u,4*u,15*u)
                    cubicTo(4*u,24*u,20*u,24*u,20*u,15*u)
                    cubicTo(20*u,11*u,15*u,7*u,12*u,2*u)
                    close()
                }
                drawPath(p,color,style=Stroke(1.8f*u))
            }
            HabitSymbol.ACTIVITY -> outline(listOf(2f to 12f,6f to 12f,9f to 4f,14f to 20f,17f to 12f,22f to 12f))
            HabitSymbol.WEIGHT -> {
                outline(listOf(3f to 3f,21f to 3f,21f to 21f,3f to 21f),true)
                drawCircle(color,4*u,Offset(12*u,10*u),style=Stroke(1.8f*u))
                line(12f,10f,14f,7f)
            }
            HabitSymbol.PRIVACY -> {
                outline(listOf(12f to 2f,21f to 6f,20f to 15f,16f to 20f,12f to 22f,8f to 20f,4f to 15f,3f to 6f),true)
                outline(listOf(8f to 12f,11f to 15f,16f to 9f))
            }
        }
    }
}

