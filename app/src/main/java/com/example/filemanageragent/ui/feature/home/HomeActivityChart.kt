package com.example.filemanageragent.ui.feature.home

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.filemanageragent.ui.theme.FileManagerColors

@Composable
internal fun HomeActivityChart(values: List<Float>) {
    val lineColor = FileManagerColors.Blue
    val gridColor = FileManagerColors.ChartGrid
    val chartValues = values.takeIf { it.size >= 2 } ?: List(7) { 0f }
    Column {
        Canvas(modifier = Modifier.fillMaxWidth().height(42.dp)) {
            repeat(3) { index ->
                val y = size.height * index / 2f
                drawLine(gridColor, Offset(0f, y), Offset(size.width, y), strokeWidth = 1.dp.toPx())
            }
            val chartBottom = size.height - 3.dp.toPx()
            val points = chartValues.mapIndexed { index, value ->
                Offset(
                    x = size.width * index / chartValues.lastIndex.coerceAtLeast(1),
                    y = chartBottom * (1f - value.coerceIn(0f, 1f)),
                )
            }
            val line = Path().apply {
                moveTo(points.first().x, points.first().y)
                points.zipWithNext().forEach { (from, to) ->
                    val middleX = (from.x + to.x) / 2f
                    cubicTo(middleX, from.y, middleX, to.y, to.x, to.y)
                }
            }
            drawPath(line, lineColor, style = Stroke(width = 1.8.dp.toPx(), cap = StrokeCap.Round))
            drawCircle(lineColor, 3.dp.toPx(), points.last())
        }
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            listOf("7 天前", "3 天前", "昨天", "今天").forEach { label ->
                Text(
                    text = label,
                    color = FileManagerColors.TextMuted,
                    fontSize = 10.sp,
                    lineHeight = 14.sp,
                )
            }
        }
    }
}
