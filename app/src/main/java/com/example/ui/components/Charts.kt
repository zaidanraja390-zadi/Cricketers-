package com.example.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.model.PlayerMatchStatEntity
import com.example.ui.theme.MonoFontFamily

@Composable
fun PlayerPerformanceChart(
    stats: List<PlayerMatchStatEntity>,
    modifier: Modifier = Modifier
) {
    val chartData = stats.sortedBy { it.matchDateMillis }.takeLast(6)
    val primaryColor = MaterialTheme.colorScheme.primary
    val accentColor = MaterialTheme.colorScheme.secondary
    val gridColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.3f)

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 2.dp
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(
                text = "Recent Innings Run Form",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = if (chartData.isEmpty()) "No match innings recorded yet" else "Last ${chartData.size} outings (runs scored)",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(modifier = Modifier.height(14.dp))

            if (chartData.isEmpty()) {
                Text(
                    text = "Play or score a match to populate performance graphs.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                val maxRuns = (chartData.maxOfOrNull { it.runs } ?: 50).coerceAtLeast(30)
                val avgRuns = chartData.map { it.runs }.average().toFloat()

                Canvas(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(150.dp)
                ) {
                    val width = size.width
                    val height = size.height
                    val count = chartData.size.coerceAtLeast(1)
                    val slotWidth = width / count
                    val barWidth = (slotWidth * 0.44f).coerceAtMost(48.dp.toPx())

                    // Horizontal guide lines
                    for (step in 1..3) {
                        val y = height - (height * step / 4f)
                        drawLine(
                            color = gridColor,
                            start = Offset(0f, y),
                            end = Offset(width, y),
                            strokeWidth = 1.dp.toPx()
                        )
                    }

                    // Average dashed line
                    val avgY = height - ((avgRuns / maxRuns) * (height * 0.86f))
                    drawLine(
                        color = accentColor,
                        start = Offset(0f, avgY),
                        end = Offset(width, avgY),
                        strokeWidth = 1.8.dp.toPx(),
                        pathEffect = PathEffect.dashPathEffect(floatArrayOf(12f, 10f))
                    )

                    val linePath = Path()
                    chartData.forEachIndexed { idx, item ->
                        val ratio = (item.runs.toFloat() / maxRuns).coerceIn(0.04f, 1f)
                        val barH = ratio * (height * 0.86f)
                        val centerX = slotWidth * idx + slotWidth / 2f
                        val topY = height - barH

                        drawRoundRect(
                            color = primaryColor.copy(alpha = 0.85f),
                            topLeft = Offset(centerX - barWidth / 2f, topY),
                            size = Size(barWidth, barH),
                            cornerRadius = CornerRadius(8.dp.toPx(), 8.dp.toPx())
                        )

                        if (idx == 0) linePath.moveTo(centerX, topY)
                        else linePath.lineTo(centerX, topY)
                    }

                    if (chartData.size > 1) {
                        drawPath(
                            path = linePath,
                            color = accentColor,
                            style = Stroke(width = 2.5.dp.toPx(), cap = StrokeCap.Round)
                        )
                    }

                    chartData.forEachIndexed { idx, item ->
                        val ratio = (item.runs.toFloat() / maxRuns).coerceIn(0.04f, 1f)
                        val topY = height - ratio * (height * 0.86f)
                        val centerX = slotWidth * idx + slotWidth / 2f
                        drawCircle(
                            color = Color.White,
                            radius = 5.dp.toPx(),
                            center = Offset(centerX, topY)
                        )
                        drawCircle(
                            color = accentColor,
                            radius = 3.5.dp.toPx(),
                            center = Offset(centerX, topY)
                        )
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    chartData.forEach { stat ->
                        Column(horizontalAlignment = androidx.compose.ui.Alignment.CenterHorizontally) {
                            Text(
                                text = "${stat.runs}${if (!stat.isOut) "*" else ""}",
                                fontFamily = MonoFontFamily,
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary
                            )
                            Text(
                                text = stat.opponentName.take(6),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }
    }
}
