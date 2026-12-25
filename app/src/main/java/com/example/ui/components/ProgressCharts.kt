package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BarChart
import androidx.compose.material.icons.rounded.ShowChart
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import com.example.domain.TimeFormatter
import com.example.domain.TrendBucket
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.NeonCyan
import com.example.ui.theme.NeonGreen
import com.example.ui.theme.RecordGold
import kotlin.math.abs

data class ChartPoint(
    val label: String,
    val valueMillis: Long,
    val secondaryMillis: Long? = null,
    val isPb: Boolean = false,
)

@Composable
fun ProgressLineChart(
    points: List<ChartPoint>,
    title: String,
    emptyMessage: String,
    primaryLabel: String = "Trung bình",
    secondaryLabel: String? = "Tốt nhất",
    modifier: Modifier = Modifier,
) {
    var selectedIndex by remember(points) {
        mutableIntStateOf(if (points.isNotEmpty()) points.lastIndex else -1)
    }
    val outlineColor = MaterialTheme.colorScheme.outline
    val surfaceColor = MaterialTheme.colorScheme.surface
    val onSurfaceVar = MaterialTheme.colorScheme.onSurfaceVariant

    Surface(
        modifier = modifier.fillMaxWidth(),
        color = surfaceColor,
        shape = RoundedCornerShape(18.dp),
        border = BorderStroke(1.dp, outlineColor),
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                if (points.isNotEmpty() && selectedIndex in points.indices) {
                    val p = points[selectedIndex]
                    Surface(
                        color = NeonCyan.copy(alpha = 0.14f),
                        shape = RoundedCornerShape(8.dp),
                    ) {
                        Text(
                            text = "${p.label}: ${TimeFormatter.formatMillis(p.valueMillis)}s",
                            style = MaterialTheme.typography.labelSmall,
                            color = if (p.isPb) RecordGold else NeonCyan,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                        )
                    }
                }
            }

            Spacer(Modifier.height(12.dp))

            if (points.isEmpty()) {
                Box(
                    modifier = Modifier.fillMaxWidth().height(180.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Rounded.ShowChart, contentDescription = null, tint = onSurfaceVar, modifier = Modifier.size(36.dp))
                        Text(emptyMessage, style = MaterialTheme.typography.bodyMedium, color = onSurfaceVar)
                    }
                }
            } else {
                val allValues = buildList {
                    points.forEach {
                        add(it.valueMillis)
                        it.secondaryMillis?.let { s -> add(s) }
                    }
                }
                val minVal = allValues.minOrNull() ?: 0L
                val maxVal = allValues.maxOrNull() ?: (minVal + 1000L)
                val range = (maxVal - minVal).coerceAtLeast(500L)
                val paddedMin = (minVal - range * 0.12f).toLong().coerceAtLeast(0L)
                val paddedMax = (maxVal + range * 0.12f).toLong()
                val paddedRange = (paddedMax - paddedMin).coerceAtLeast(100L).toFloat()

                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(TimeFormatter.formatMillis(paddedMax) + "s", style = MaterialTheme.typography.labelSmall, color = onSurfaceVar)
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        LegendDot(label = primaryLabel, color = NeonCyan)
                        if (secondaryLabel != null && points.any { it.secondaryMillis != null }) {
                            LegendDot(label = secondaryLabel, color = NeonGreen)
                        }
                    }
                }

                Spacer(Modifier.height(6.dp))
                Box(modifier = Modifier.fillMaxWidth().height(180.dp)) {
                    Canvas(
                        modifier = Modifier
                            .fillMaxSize()
                            .pointerInput(points) {
                                detectTapGestures { offset ->
                                    if (points.size == 1) selectedIndex = 0
                                    else {
                                        val padX = 16f
                                        val usableW = (size.width - padX * 2).coerceAtLeast(1f)
                                        selectedIndex = points.indices.minByOrNull { idx ->
                                            abs(offset.x - (padX + usableW * idx / (points.size - 1)))
                                        } ?: 0
                                    }
                                }
                            },
                    ) {
                        val padX = 16.dp.toPx()
                        val padY = 12.dp.toPx()
                        val usableW = (size.width - padX * 2).coerceAtLeast(1f)
                        val usableH = (size.height - padY * 2).coerceAtLeast(1f)

                        val dash = PathEffect.dashPathEffect(floatArrayOf(8f, 8f), 0f)
                        repeat(4) { i ->
                            val y = padY + usableH * i / 3f
                            drawLine(outlineColor, Offset(padX, y), Offset(size.width - padX, y), 1.dp.toPx(), pathEffect = dash)
                        }

                        fun pointOffset(index: Int, valueMs: Long): Offset {
                            val x = if (points.size == 1) size.width / 2f
                            else padX + usableW * index / (points.size - 1).toFloat()
                            val ratio = (valueMs - paddedMin).toFloat() / paddedRange
                            val y = padY + usableH * (1f - ratio.coerceIn(0f, 1f))
                            return Offset(x, y)
                        }

                        val secondaryOffsets = points.mapIndexedNotNull { idx, p -> p.secondaryMillis?.let { pointOffset(idx, it) } }
                        if (secondaryOffsets.size >= 2) {
                            val secPath = Path().apply {
                                moveTo(secondaryOffsets.first().x, secondaryOffsets.first().y)
                                for (i in 1 until secondaryOffsets.size) lineTo(secondaryOffsets[i].x, secondaryOffsets[i].y)
                            }
                            drawPath(secPath, NeonGreen.copy(alpha = 0.78f), style = Stroke(2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
                        }

                        val primaryOffsets = points.mapIndexed { idx, p -> pointOffset(idx, p.valueMillis) }
                        if (primaryOffsets.size >= 2) {
                            val linePath = Path().apply {
                                moveTo(primaryOffsets.first().x, primaryOffsets.first().y)
                                for (i in 1 until primaryOffsets.size) lineTo(primaryOffsets[i].x, primaryOffsets[i].y)
                            }
                            val fillPath = Path().apply {
                                addPath(linePath)
                                lineTo(primaryOffsets.last().x, size.height - padY)
                                lineTo(primaryOffsets.first().x, size.height - padY)
                                close()
                            }
                            drawPath(fillPath, Brush.verticalGradient(listOf(NeonCyan.copy(alpha = 0.25f), Color.Transparent)))
                            drawPath(linePath, NeonCyan, style = Stroke(2.5.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
                        }

                        primaryOffsets.forEachIndexed { idx, pt ->
                            val isSelected = idx == selectedIndex
                            val isPb = points[idx].isPb
                            if (isSelected) {
                                drawLine(NeonCyan.copy(alpha = 0.3f), Offset(pt.x, padY), Offset(pt.x, size.height - padY), 1.dp.toPx())
                            }
                            drawCircle(
                                color = when {
                                    isPb -> RecordGold
                                    isSelected -> NeonCyan
                                    else -> surfaceColor
                                },
                                radius = if (isSelected) 6.dp.toPx() else 4.dp.toPx(),
                                center = pt,
                            )
                            drawCircle(
                                color = if (isPb) RecordGold else NeonCyan,
                                radius = if (isSelected) 6.dp.toPx() else 4.dp.toPx(),
                                center = pt,
                                style = Stroke(2.dp.toPx()),
                            )
                        }
                    }
                }
                Spacer(Modifier.height(4.dp))
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(TimeFormatter.formatMillis(paddedMin) + "s", style = MaterialTheme.typography.labelSmall, color = onSurfaceVar)
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Text(points.first().label, style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFamily), color = onSurfaceVar)
                        if (points.size > 1) {
                            Text(points.last().label, style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFamily), color = onSurfaceVar)
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun DailySolveCountBarChart(
    buckets: List<TrendBucket>,
    modifier: Modifier = Modifier,
) {
    val shown = remember(buckets) { buckets.takeLast(14) }
    val outlineColor = MaterialTheme.colorScheme.outline
    val onSurfaceVar = MaterialTheme.colorScheme.onSurfaceVariant

    Surface(
        modifier = modifier.fillMaxWidth(),
        color = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(18.dp),
        border = BorderStroke(1.dp, outlineColor),
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("Số lượt giải mỗi ngày", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
                if (shown.isNotEmpty()) {
                    val maxC = shown.maxOf { it.solveCount }
                    Text("Cao nhất: $maxC", style = MaterialTheme.typography.labelSmall, color = NeonGreen)
                }
            }
            Spacer(Modifier.height(12.dp))
            if (shown.isEmpty()) {
                Box(modifier = Modifier.fillMaxWidth().height(120.dp), contentAlignment = Alignment.Center) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Icon(Icons.Rounded.BarChart, contentDescription = null, tint = onSurfaceVar, modifier = Modifier.size(30.dp))
                        Text("Chưa có dữ liệu lượt giải", style = MaterialTheme.typography.bodySmall, color = onSurfaceVar)
                    }
                }
            } else {
                val maxCount = shown.maxOf { it.solveCount }.coerceAtLeast(1)
                Canvas(modifier = Modifier.fillMaxWidth().height(120.dp)) {
                    val slotW = size.width / shown.size.toFloat()
                    val barW = (slotW * 0.56f).coerceIn(6.dp.toPx(), 28.dp.toPx())
                    val maxH = size.height - 8.dp.toPx()

                    shown.forEachIndexed { idx, bucket ->
                        val ratio = bucket.solveCount.toFloat() / maxCount.toFloat()
                        val h = (maxH * ratio).coerceAtLeast(6.dp.toPx())
                        val x = idx * slotW + (slotW - barW) / 2f
                        val y = size.height - h
                        drawRoundRect(
                            brush = Brush.verticalGradient(listOf(NeonGreen, NeonCyan.copy(alpha = 0.65f))),
                            topLeft = Offset(x, y),
                            size = Size(barW, h),
                            cornerRadius = CornerRadius(4.dp.toPx(), 4.dp.toPx()),
                        )
                    }
                }
                Spacer(Modifier.height(6.dp))
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(shown.first().label, style = MaterialTheme.typography.labelSmall, color = onSurfaceVar)
                    if (shown.size > 1) {
                        Text(shown.last().label, style = MaterialTheme.typography.labelSmall, color = onSurfaceVar)
                    }
                }
            }
        }
    }
}

@Composable
private fun LegendDot(label: String, color: Color) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        Canvas(modifier = Modifier.size(8.dp)) { drawCircle(color = color) }
        Text(text = label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
