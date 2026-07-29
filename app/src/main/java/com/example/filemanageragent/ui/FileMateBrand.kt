package com.example.filemanageragent.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

internal val FileMateBlue = Color(0xFF2563FF)
internal val FileMateCyan = Color(0xFF00D4C8)

/** FileMate 的透明底品牌标识，适用于应用内浅色背景。 */
@Composable
internal fun FileMateMark(
    modifier: Modifier = Modifier,
    contentDescription: String? = null,
    lightPrimary: Boolean = false,
) {
    val accessibleModifier = contentDescription?.let { label ->
        modifier.semantics { this.contentDescription = label }
    } ?: modifier

    Canvas(modifier = accessibleModifier) {
        val side = size.minDimension
        // 标识右侧和下方的视觉重量更大，需要做光学居中，而不是只按路径边界居中。
        val origin = Offset(
            x = (size.width - side) / 2f - side * .055f,
            y = (size.height - side) / 2f - side * .025f,
        )
        fun point(x: Float, y: Float) = Offset(origin.x + side * x, origin.y + side * y)

        val primaryPath = Path().apply {
            moveTo(point(.72f, .18f).x, point(.72f, .18f).y)
            lineTo(point(.27f, .50f).x, point(.27f, .50f).y)
            lineTo(point(.27f, .68f).x, point(.27f, .68f).y)
            lineTo(point(.50f, .83f).x, point(.50f, .83f).y)
            lineTo(point(.70f, .68f).x, point(.70f, .68f).y)
        }
        val secondaryPath = Path().apply {
            moveTo(point(.49f, .57f).x, point(.49f, .57f).y)
            lineTo(point(.70f, .41f).x, point(.70f, .41f).y)
            cubicTo(
                point(.78f, .35f).x,
                point(.78f, .35f).y,
                point(.87f, .40f).x,
                point(.87f, .40f).y,
                point(.87f, .50f).x,
                point(.87f, .50f).y,
            )
            lineTo(point(.87f, .68f).x, point(.87f, .68f).y)
            lineTo(point(.69f, .84f).x, point(.69f, .84f).y)
        }
        val stroke = Stroke(
            width = side * .105f,
            cap = StrokeCap.Round,
            join = StrokeJoin.Round,
        )
        val primaryColors = if (lightPrimary) {
            listOf(Color.White, Color.White)
        } else {
            listOf(FileMateBlue, Color(0xFF0757ED))
        }

        drawPath(
            path = primaryPath,
            brush = Brush.linearGradient(primaryColors, origin, origin + Offset(side, side)),
            style = stroke,
        )
        drawPath(
            path = secondaryPath,
            brush = Brush.linearGradient(
                colors = listOf(FileMateCyan, Color(0xFF00BEBB)),
                start = origin,
                end = origin + Offset(side, side),
            ),
            style = stroke,
        )
    }
}

/** FileMate 的蓝底 App 图标，用于首页、启动页和个人中心。 */
@Composable
internal fun FileMateAppIcon(
    modifier: Modifier = Modifier,
    cornerRadius: Dp = 16.dp,
    contentDescription: String? = null,
) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(cornerRadius))
            .background(
                Brush.linearGradient(
                    colors = listOf(FileMateBlue, Color(0xFF0757ED)),
                ),
            ),
        contentAlignment = Alignment.Center,
    ) {
        FileMateMark(
            modifier = Modifier.fillMaxSize(.78f),
            contentDescription = contentDescription,
            lightPrimary = true,
        )
    }
}
