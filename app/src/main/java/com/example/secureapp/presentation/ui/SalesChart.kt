package com.example.secureapp.presentation.ui

import android.graphics.Paint
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.secureapp.domain.model.DayTotal
import com.example.secureapp.utils.DateUtils
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.log10
import kotlin.math.pow

private val LineAccent = LegacyColors.Terracotta
private val GridGray = LegacyColors.Sand
private val AxisLabel = 0xFF6E625C.toInt()
private val AxisLabelSoft = 0xFF94877F.toInt()

/**
 * 7-day sales area/line chart drawn on a Canvas (no chart library needed).
 * Axis labels use the native Canvas text API (DrawScope.drawText is 1.7+).
 */
@Composable
fun SalesChart(days: List<DayTotal>, modifier: Modifier = Modifier) {
    if (days.isEmpty() || days.all { it.total <= 0.0 }) {
        Box(modifier = modifier.fillMaxWidth().height(180.dp), contentAlignment = Alignment.Center) {
            Text(
                text = "No sales recorded in the last 7 days",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.outline
            )
        }
        return
    }

    Canvas(modifier = modifier.fillMaxWidth().height(200.dp)) {
        val maxV = niceCeil(days.maxOf { it.total })

        val yPaint = Paint().apply {
            color = AxisLabelSoft
            textSize = 11.sp.toPx()
            isAntiAlias = true
        }
        val xPaint = Paint().apply {
            color = AxisLabel
            textSize = 11.sp.toPx()
            isAntiAlias = true
        }

        val yLabelW = (0..4).maxOf {
            yPaint.measureText(compactAmount(maxV * it / 4.0))
        } + 8.dp.toPx()
        val xLabelH = xPaint.textSize + 12.dp.toPx()
        val chartW = size.width - yLabelW - 8.dp.toPx()
        val chartH = size.height - xLabelH
        if (chartW <= 0f || chartH <= 0f) return@Canvas

        // Horizontal gridlines + right-aligned y-axis labels (0 … maxV)
        for (i in 0..4) {
            val frac = i / 4f
            val y = chartH * frac
            drawLine(
                color = GridGray,
                start = Offset(yLabelW, y),
                end = Offset(yLabelW + chartW, y),
                strokeWidth = 1.dp.toPx()
            )
            val v = maxV * (1 - frac)
            val label = compactAmount(v)
            val tw = yPaint.measureText(label)
            val tx = (yLabelW - 8.dp.toPx() - tw).coerceAtLeast(0f)
            val ty = y + yPaint.textSize * 0.35f
            drawIntoCanvas { c -> c.nativeCanvas.drawText(label, tx, ty, yPaint) }
        }

        // Point positions
        val stepX = if (days.size > 1) chartW / (days.size - 1) else chartW
        val pts = days.mapIndexed { idx, d ->
            Offset(
                x = yLabelW + idx * stepX,
                y = chartH - (d.total / maxV).toFloat() * chartH
            )
        }

        // Filled area under the line
        val area = Path().apply {
            moveTo(pts.first().x, chartH)
            pts.forEach { lineTo(it.x, it.y) }
            lineTo(pts.last().x, chartH)
            close()
        }
        drawPath(
            path = area,
            brush = Brush.verticalGradient(
                listOf(
                    LegacyColors.Terracotta.copy(alpha = 0.34f),
                    LegacyColors.Terracotta.copy(alpha = 0f)
                )
            )
        )

        // Trend line
        for (i in 0 until pts.size - 1) {
            drawLine(
                color = LineAccent,
                start = pts[i],
                end = pts[i + 1],
                strokeWidth = 3.dp.toPx(),
                cap = StrokeCap.Round
            )
        }

        // Data dots
        pts.forEach { p ->
            drawCircle(color = Color.White, radius = 6.dp.toPx(), center = p)
            drawCircle(color = LineAccent, radius = 4.5.dp.toPx(), center = p)
        }

        // X-axis labels (03 Dec …)
        var labelEnd = 0f
        val lastWidth = xPaint.measureText(DateUtils.dayLabel(days.last().iso))
        val lastStart = (pts.last().x - lastWidth / 2f).coerceAtMost(size.width - lastWidth)
        days.forEachIndexed { i, d ->
            val label = DateUtils.dayLabel(d.iso)
            val tw = xPaint.measureText(label)
            val tx = (pts[i].x - tw / 2f).coerceIn(0f, (size.width - tw).coerceAtLeast(0f))
            if (tx < labelEnd || (i != days.lastIndex && tx + tw + 6.dp.toPx() > lastStart)) {
                return@forEachIndexed
            }
            labelEnd = tx + tw + 6.dp.toPx()
            val ty = chartH + 6.dp.toPx() + xPaint.textSize * 0.8f
            drawIntoCanvas { c -> c.nativeCanvas.drawText(label, tx, ty, xPaint) }
        }
    }
}

/** Round a max value up to a friendly axis ceiling (e.g. 58240 → 100000). */
private fun niceCeil(v: Double): Double {
    if (v <= 0.0) return 1000.0
    val pow = 10.0.pow(floor(log10(v)))
    val n = v / pow
    val m = when {
        n <= 1.0 -> 1.0
        n <= 2.0 -> 2.0
        n <= 2.5 -> 2.5
        n <= 5.0 -> 5.0
        else -> 10.0
    }
    return m * pow
}

/** Compact Indian-friendly amount: 25K / 1.5L / 2Cr. */
private fun compactAmount(v: Double): String = when {
    v >= 10_000_000 -> trimNum(v / 10_000_000) + "Cr"
    v >= 100_000 -> trimNum(v / 100_000) + "L"
    v >= 1_000 -> trimNum(v / 1_000) + "K"
    else -> v.toInt().toString()
}

private fun trimNum(d: Double): String =
    if (abs(d - floor(d)) < 0.05) d.toInt().toString() else "%.1f".format(d)
