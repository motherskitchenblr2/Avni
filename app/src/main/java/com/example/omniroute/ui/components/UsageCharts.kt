package com.example.omniroute.ui.components

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.material3.Text
import androidx.compose.runtime.*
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
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.omniroute.data.model.ProviderTrafficShare
import com.example.omniroute.data.model.TokenSavingsBarGroup
import com.example.omniroute.ui.theme.*
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.min
import kotlin.math.sin

/**
 * Gradient-filled area sparkline inspired by the reference overview mini-charts.
 */
@Composable
fun AreaSparklineChart(
    points: List<Float>,
    lineColor: Color,
    fillTopColor: Color,
    modifier: Modifier = Modifier,
    accessibilityLabel: String = "Trend sparkline chart"
) {
    var played by remember(points) { mutableStateOf(false) }
    LaunchedEffect(points) { played = true }
    val animProgress by animateFloatAsState(
        targetValue = if (played) 1f else 0f,
        animationSpec = tween(durationMillis = 650, easing = FastOutSlowInEasing),
        label = "sparkline_anim"
    )
    val textMeasurer = rememberTextMeasurer()

    Canvas(
        modifier = modifier.semantics { contentDescription = accessibilityLabel }
    ) {
        if (points.size < 2) return@Canvas

        val leftAxisWidth = 24.dp.toPx()
        val topPad = 6.dp.toPx()
        val bottomPad = 6.dp.toPx()
        val chartW = (size.width - leftAxisWidth - 4.dp.toPx()).coerceAtLeast(1f)
        val chartH = (size.height - topPad - bottomPad).coerceAtLeast(1f)

        // Subtle Y-axis tick labels (100, 50, 25)
        val ticks = listOf("100" to 0f, "50" to 0.5f, "25" to 0.85f)
        val tickStyle = TextStyle(
            color = OmniTextMuted,
            fontSize = 8.sp,
            fontFamily = FontFamily.Monospace
        )
        ticks.forEach { (label, frac) ->
            val y = topPad + chartH * frac
            val measured = textMeasurer.measure(label, tickStyle)
            drawText(
                textLayoutResult = measured,
                topLeft = Offset(0f, (y - measured.size.height / 2f).coerceIn(0f, size.height - measured.size.height))
            )
            drawLine(
                color = OmniBorder.copy(alpha = 0.35f),
                start = Offset(leftAxisWidth, y),
                end = Offset(size.width, y),
                strokeWidth = 0.75.dp.toPx()
            )
        }

        val maxVal = 100f
        val minVal = 0f
        val stepX = chartW / (points.size - 1)

        val coords = points.mapIndexed { idx, value ->
            val normalized = ((value - minVal) / (maxVal - minVal)).coerceIn(0f, 1f) * animProgress
            val x = leftAxisWidth + idx * stepX
            val y = topPad + chartH * (1f - normalized)
            Offset(x, y)
        }

        val linePath = Path().apply {
            moveTo(coords.first().x, coords.first().y)
            for (i in 1 until coords.size) {
                val prev = coords[i - 1]
                val curr = coords[i]
                val midX = (prev.x + curr.x) / 2f
                cubicTo(midX, prev.y, midX, curr.y, curr.x, curr.y)
            }
        }

        val fillPath = Path().apply {
            addPath(linePath)
            lineTo(coords.last().x, topPad + chartH)
            lineTo(coords.first().x, topPad + chartH)
            close()
        }

        drawPath(
            path = fillPath,
            brush = Brush.verticalGradient(
                colors = listOf(fillTopColor.copy(alpha = 0.52f), fillTopColor.copy(alpha = 0.03f)),
                startY = topPad,
                endY = topPad + chartH
            )
        )

        drawPath(
            path = linePath,
            color = lineColor,
            style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
        )

        // Glowing endpoint dot
        val lastPt = coords.last()
        drawCircle(
            color = lineColor.copy(alpha = 0.32f),
            radius = 5.dp.toPx(),
            center = lastPt
        )
        drawCircle(
            color = lineColor,
            radius = 2.5.dp.toPx(),
            center = lastPt
        )
    }
}

/**
 * Grouped vertical gradient bar chart inspired by the reference "Bidding Chart".
 * Displays 3 vertical bars per period: RTK Saved %, Cache Hit %, Free-Tier Routed %.
 */
@Composable
fun GroupedGradientBarChart(
    groups: List<TokenSavingsBarGroup>,
    selectedGroupIndex: Int,
    onSelectGroup: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    var played by remember(groups) { mutableStateOf(false) }
    LaunchedEffect(groups) { played = true }
    val animProgress by animateFloatAsState(
        targetValue = if (played) 1f else 0f,
        animationSpec = tween(durationMillis = 700, easing = FastOutSlowInEasing),
        label = "bar_chart_anim"
    )
    val textMeasurer = rememberTextMeasurer()

    Canvas(
        modifier = modifier
            .semantics { contentDescription = "Token savings and compression grouped bar chart" }
            .pointerInput(groups) {
                detectTapGestures { offset ->
                    if (groups.isEmpty()) return@detectTapGestures
                    val leftAxisWidth = 34.dp.toPx()
                    val usableW = (size.width - leftAxisWidth).coerceAtLeast(1f)
                    val relX = (offset.x - leftAxisWidth).coerceAtLeast(0f)
                    val idx = ((relX / usableW) * groups.size).toInt().coerceIn(0, groups.lastIndex)
                    onSelectGroup(idx)
                }
            }
    ) {
        if (groups.isEmpty()) return@Canvas

        val leftAxisWidth = 34.dp.toPx()
        val topPad = 20.dp.toPx()
        val bottomAxisHeight = 24.dp.toPx()
        val chartW = (size.width - leftAxisWidth - 8.dp.toPx()).coerceAtLeast(1f)
        val chartH = (size.height - topPad - bottomAxisHeight).coerceAtLeast(1f)

        val axisLabelStyle = TextStyle(
            color = OmniTextMuted,
            fontSize = 9.sp,
            fontFamily = FontFamily.Monospace
        )
        val valueLabelStyle = TextStyle(
            color = OmniTextSecondary,
            fontSize = 8.5.sp,
            fontWeight = FontWeight.SemiBold,
            fontFamily = FontFamily.Monospace
        )
        val xLabelStyle = TextStyle(
            color = OmniTextSecondary,
            fontSize = 10.sp,
            fontWeight = FontWeight.Medium
        )
        val selectedXLabelStyle = TextStyle(
            color = OmniCyan,
            fontSize = 10.sp,
            fontWeight = FontWeight.Bold
        )

        // Y-axis gridlines: 20%, 40%, 60%, 80%, 100%
        val gridValues = listOf(100, 80, 60, 40, 20)
        val dashEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 6f), 0f)
        gridValues.forEach { pct ->
            val y = topPad + chartH * (1f - pct / 100f)
            val measured = textMeasurer.measure("$pct%", axisLabelStyle)
            drawText(
                textLayoutResult = measured,
                topLeft = Offset(0f, y - measured.size.height / 2f)
            )
            drawLine(
                color = OmniBorder.copy(alpha = 0.45f),
                start = Offset(leftAxisWidth, y),
                end = Offset(size.width - 4.dp.toPx(), y),
                strokeWidth = 0.8.dp.toPx(),
                pathEffect = dashEffect
            )
        }

        // Baseline & Y-axis border
        val baseY = topPad + chartH
        drawLine(
            color = OmniBorder,
            start = Offset(leftAxisWidth, topPad),
            end = Offset(leftAxisWidth, baseY),
            strokeWidth = 1.dp.toPx()
        )
        drawLine(
            color = OmniBorder,
            start = Offset(leftAxisWidth, baseY),
            end = Offset(size.width - 4.dp.toPx(), baseY),
            strokeWidth = 1.dp.toPx()
        )

        val groupWidth = chartW / groups.size
        val barWidth = (groupWidth * 0.19f).coerceIn(10.dp.toPx(), 20.dp.toPx())
        val barGap = (groupWidth * 0.08f).coerceIn(4.dp.toPx(), 10.dp.toPx())
        val totalBarsWidth = barWidth * 3 + barGap * 2

        val barGradients = listOf(
            listOf(OmniMagenta, OmniPurple.copy(alpha = 0.65f)),
            listOf(OmniOrange, OmniYellow.copy(alpha = 0.55f)),
            listOf(OmniCyan, OmniSkyBlue.copy(alpha = 0.55f))
        )

        groups.forEachIndexed { groupIdx, group ->
            val groupStartX = leftAxisWidth + groupIdx * groupWidth
            val isSelected = groupIdx == selectedGroupIndex

            if (isSelected) {
                drawRoundRect(
                    color = OmniSurfaceVariant.copy(alpha = 0.5f),
                    topLeft = Offset(groupStartX + 4.dp.toPx(), topPad - 8.dp.toPx()),
                    size = Size(groupWidth - 8.dp.toPx(), chartH + 8.dp.toPx()),
                    cornerRadius = CornerRadius(10.dp.toPx(), 10.dp.toPx())
                )
            }

            val barsStartX = groupStartX + (groupWidth - totalBarsWidth) / 2f
            val values = listOf(group.rtkSavedPercent, group.cacheHitPercent, group.freeRoutedPercent)

            values.forEachIndexed { barIdx, pct ->
                val animatedPct = (pct.coerceIn(0f, 100f) / 100f) * animProgress
                val barHeight = (chartH * animatedPct).coerceAtLeast(4.dp.toPx())
                val x = barsStartX + barIdx * (barWidth + barGap)
                val y = baseY - barHeight

                drawRoundRect(
                    brush = Brush.verticalGradient(
                        colors = barGradients[barIdx],
                        startY = y,
                        endY = baseY
                    ),
                    topLeft = Offset(x, y),
                    size = Size(barWidth, barHeight),
                    cornerRadius = CornerRadius(5.dp.toPx(), 5.dp.toPx())
                )

                // Top percentage label above bar
                val pctText = "${pct.toInt()}%"
                val measuredPct = textMeasurer.measure(pctText, valueLabelStyle)
                val labelX = (x + barWidth / 2f - measuredPct.size.width / 2f)
                    .coerceIn(leftAxisWidth, size.width - measuredPct.size.width)
                val labelY = (y - measuredPct.size.height - 3.dp.toPx()).coerceAtLeast(0f)
                drawText(
                    textLayoutResult = measuredPct,
                    topLeft = Offset(labelX, labelY)
                )
            }

            // X-axis group label
            val measuredX = textMeasurer.measure(
                group.label,
                if (isSelected) selectedXLabelStyle else xLabelStyle
            )
            drawText(
                textLayoutResult = measuredX,
                topLeft = Offset(
                    groupStartX + (groupWidth - measuredX.size.width) / 2f,
                    baseY + 6.dp.toPx()
                )
            )
        }
    }
}

/**
 * Dual-tone circular ring gauge inspired by the 2x2 "Bidding Rate" gauges in the reference image.
 */
@Composable
fun ProviderEfficiencyDonut(
    percentage: Int,
    primaryColor: Color,
    secondaryColor: Color,
    size: Dp = 70.dp,
    strokeWidth: Dp = 8.dp,
    accessibilityLabel: String = "Efficiency gauge $percentage percent"
) {
    var played by remember(percentage) { mutableStateOf(false) }
    LaunchedEffect(percentage) { played = true }
    val animatedSweep by animateFloatAsState(
        targetValue = if (played) (percentage.coerceIn(0, 100) / 100f) * 360f else 0f,
        animationSpec = tween(durationMillis = 750, easing = FastOutSlowInEasing),
        label = "donut_sweep"
    )

    Box(
        modifier = Modifier
            .size(size)
            .semantics { contentDescription = accessibilityLabel },
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val strokePx = strokeWidth.toPx()
            val inset = strokePx / 2f
            val arcSize = Size(this.size.width - strokePx, this.size.height - strokePx)

            // Secondary contrast ring (entire background ring like reference red/blue ring)
            drawArc(
                color = secondaryColor.copy(alpha = 0.28f),
                startAngle = 0f,
                sweepAngle = 360f,
                useCenter = false,
                topLeft = Offset(inset, inset),
                size = arcSize,
                style = Stroke(width = strokePx)
            )

            // Active glowing segment
            drawArc(
                brush = Brush.sweepGradient(
                    colors = listOf(primaryColor, secondaryColor, primaryColor)
                ),
                startAngle = -90f,
                sweepAngle = animatedSweep,
                useCenter = false,
                topLeft = Offset(inset, inset),
                size = arcSize,
                style = Stroke(width = strokePx, cap = StrokeCap.Round)
            )
        }

        Text(
            text = "$percentage%",
            color = OmniTextPrimary,
            fontSize = 15.sp,
            fontWeight = FontWeight.Bold,
            fontFamily = FontFamily.Monospace
        )
    }
}

/**
 * Variable-radius Polar / Rose Pie Chart inspired by the bottom-center "Overall rate" chart.
 * Each provider wedge has a distinct radius proportional to its traffic share and is interactive.
 */
@Composable
fun VariableRadiusRosePieChart(
    shares: List<ProviderTrafficShare>,
    colors: List<Color>,
    selectedIndex: Int,
    onSelectSlice: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    var played by remember(shares) { mutableStateOf(false) }
    LaunchedEffect(shares) { played = true }
    val animScale by animateFloatAsState(
        targetValue = if (played) 1f else 0f,
        animationSpec = tween(durationMillis = 750, easing = FastOutSlowInEasing),
        label = "rose_pie_anim"
    )
    val textMeasurer = rememberTextMeasurer()

    val sweepAngles = remember(shares) {
        val total = shares.sumOf { it.sharePercent.toDouble() }.toFloat().coerceAtLeast(1f)
        shares.map { (it.sharePercent / total) * 360f }
    }

    Canvas(
        modifier = modifier
            .semantics { contentDescription = "Provider traffic distribution polar pie chart" }
            .pointerInput(shares, sweepAngles) {
                detectTapGestures { tapOffset ->
                    if (shares.isEmpty()) return@detectTapGestures
                    val cx = size.width / 2f
                    val cy = size.height / 2f
                    val dx = tapOffset.x - cx
                    val dy = tapOffset.y - cy
                    val dist = hypot(dx, dy)
                    val maxRadius = min(size.width, size.height) / 2f
                    if (dist > maxRadius) return@detectTapGestures

                    var angleDeg = (atan2(dy.toDouble(), dx.toDouble()) * 180.0 / PI).toFloat()
                    // Normalize relative to -90 deg start angle
                    angleDeg = (angleDeg + 90f + 360f) % 360f

                    var accum = 0f
                    sweepAngles.forEachIndexed { idx, sweep ->
                        if (angleDeg >= accum && angleDeg < accum + sweep) {
                            onSelectSlice(idx)
                            return@detectTapGestures
                        }
                        accum += sweep
                    }
                }
            }
    ) {
        if (shares.isEmpty()) return@Canvas

        val center = Offset(size.width / 2f, size.height / 2f)
        val maxRadius = (min(size.width, size.height) / 2f) - 8.dp.toPx()
        val maxShare = shares.maxOfOrNull { it.sharePercent }?.coerceAtLeast(1f) ?: 100f

        val labelStyle = TextStyle(
            color = OmniTextPrimary,
            fontSize = 10.sp,
            fontWeight = FontWeight.Bold,
            fontFamily = FontFamily.Monospace
        )

        var startAngle = -90f
        shares.forEachIndexed { idx, share ->
            val sweep = sweepAngles[idx]
            val color = colors[idx % colors.size]
            val isSelected = idx == selectedIndex

            // Variable radius proportional to share (ranges from 64% to 100% of maxRadius)
            val ratio = (share.sharePercent / maxShare).coerceIn(0.45f, 1f)
            val baseRadius = maxRadius * (0.62f + 0.34f * ratio) * animScale
            val radius = if (isSelected) (baseRadius + 5.dp.toPx()).coerceAtMost(maxRadius) else baseRadius

            val topLeft = Offset(center.x - radius, center.y - radius)
            val arcSize = Size(radius * 2f, radius * 2f)

            drawArc(
                brush = Brush.radialGradient(
                    colors = listOf(color.copy(alpha = 0.85f), color),
                    center = center,
                    radius = radius.coerceAtLeast(1f)
                ),
                startAngle = startAngle,
                sweepAngle = sweep,
                useCenter = true,
                topLeft = topLeft,
                size = arcSize
            )

            // Crisp dark divider border between wedges
            drawArc(
                color = if (isSelected) OmniTextPrimary else OmniBg,
                startAngle = startAngle,
                sweepAngle = sweep,
                useCenter = true,
                topLeft = topLeft,
                size = arcSize,
                style = Stroke(width = if (isSelected) 2.dp.toPx() else 1.5.dp.toPx())
            )

            // Percentage text positioned inside wedge
            if (animScale > 0.6f && sweep >= 24f) {
                val midAngleRad = Math.toRadians((startAngle + sweep / 2f).toDouble())
                val labelRadius = radius * 0.60f
                val lx = center.x + (labelRadius * cos(midAngleRad)).toFloat()
                val ly = center.y + (labelRadius * sin(midAngleRad)).toFloat()
                val pctText = "${share.sharePercent.toInt()}%"
                val measured = textMeasurer.measure(pctText, labelStyle)
                drawText(
                    textLayoutResult = measured,
                    topLeft = Offset(lx - measured.size.width / 2f, ly - measured.size.height / 2f)
                )
            }

            startAngle += sweep
        }

        // Subtle dark center hub pin for cyber polish
        drawCircle(
            color = OmniBg,
            radius = 8.dp.toPx(),
            center = center
        )
        drawCircle(
            color = OmniBorder,
            radius = 8.dp.toPx(),
            center = center,
            style = Stroke(width = 1.dp.toPx())
        )
    }
}
