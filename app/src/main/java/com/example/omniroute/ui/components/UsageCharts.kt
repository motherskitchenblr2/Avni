package com.example.omniroute.ui.components

import androidx.compose.animation.core.Animatable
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
import com.example.omniroute.data.model.ProviderPerformanceMetric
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

/**
 * Smoothly counts from 0 on initial mount and animates cleanly whenever targetValue changes.
 */
@Composable
fun rememberAnimatedCountFloat(
    targetValue: Float,
    durationMillis: Int = 850
): Float {
    val animatable = remember { Animatable(0f) }
    LaunchedEffect(targetValue) {
        animatable.animateTo(
            targetValue = targetValue,
            animationSpec = tween(durationMillis = durationMillis, easing = FastOutSlowInEasing)
        )
    }
    return animatable.value
}

@Composable
fun rememberAnimatedCountInt(
    targetValue: Int,
    durationMillis: Int = 850
): Int = rememberAnimatedCountFloat(targetValue.toFloat(), durationMillis).toInt()

@Composable
fun rememberAnimatedCountLong(
    targetValue: Long,
    durationMillis: Int = 850
): Long {
    val progress = remember { Animatable(0f) }
    var previousTarget by remember { mutableLongStateOf(0L) }
    var startValue by remember { mutableLongStateOf(0L) }

    LaunchedEffect(targetValue) {
        startValue = previousTarget
        progress.snapTo(0f)
        progress.animateTo(
            targetValue = 1f,
            animationSpec = tween(durationMillis = durationMillis, easing = FastOutSlowInEasing)
        )
        previousTarget = targetValue
    }

    return startValue + ((targetValue - startValue) * progress.value).toLong()
}

/**
 * Dual-metric horizontal comparison Canvas chart comparing Median Latency (ms)
 * and Streaming Throughput (tok/s) across all active LLM providers.
 */
@Composable
fun ProviderLatencyThroughputChart(
    metrics: List<ProviderPerformanceMetric>,
    selectedIndex: Int,
    onSelectProvider: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    var played by remember(metrics) { mutableStateOf(false) }
    LaunchedEffect(metrics) { played = true }
    val animProgress by animateFloatAsState(
        targetValue = if (played) 1f else 0f,
        animationSpec = tween(durationMillis = 750, easing = FastOutSlowInEasing),
        label = "perf_chart_anim"
    )
    val textMeasurer = rememberTextMeasurer()

    val maxLatency = remember(metrics) {
        (metrics.maxOfOrNull { it.latencyMs } ?: 300).coerceAtLeast(100).toFloat()
    }
    val maxThroughput = remember(metrics) {
        (metrics.maxOfOrNull { it.throughputTps } ?: 400).coerceAtLeast(100).toFloat()
    }

    Canvas(
        modifier = modifier
            .semantics {
                contentDescription = "Provider latency versus throughput comparison chart"
            }
            .pointerInput(metrics) {
                detectTapGestures { offset ->
                    if (metrics.isEmpty()) return@detectTapGestures
                    val rowHeight = size.height.toFloat() / metrics.size
                    val idx = (offset.y / rowHeight).toInt().coerceIn(0, metrics.lastIndex)
                    onSelectProvider(idx)
                }
            }
    ) {
        if (metrics.isEmpty()) return@Canvas

        val labelColW = 64.dp.toPx()
        val valueColW = 68.dp.toPx()
        val barStartX = labelColW + 8.dp.toPx()
        val barMaxW = (size.width - barStartX - valueColW - 8.dp.toPx()).coerceAtLeast(24f)
        val rowHeight = size.height / metrics.size
        val barHeight = 8.dp.toPx()
        val barGap = 5.dp.toPx()

        val nameStyle = TextStyle(
            color = OmniTextPrimary,
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold
        )
        val selectedNameStyle = TextStyle(
            color = OmniCyan,
            fontSize = 11.sp,
            fontWeight = FontWeight.ExtraBold
        )
        val codeStyle = TextStyle(
            color = OmniTextMuted,
            fontSize = 9.sp,
            fontFamily = FontFamily.Monospace
        )
        val latencyValStyle = TextStyle(
            color = OmniCyan,
            fontSize = 10.sp,
            fontWeight = FontWeight.Bold,
            fontFamily = FontFamily.Monospace
        )
        val tpsValStyle = TextStyle(
            color = OmniMagenta,
            fontSize = 10.sp,
            fontWeight = FontWeight.Bold,
            fontFamily = FontFamily.Monospace
        )

        // Subtle vertical reference gridlines at 25%, 50%, 75%, 100%
        val dash = PathEffect.dashPathEffect(floatArrayOf(5f, 5f), 0f)
        listOf(0.25f, 0.5f, 0.75f, 1f).forEach { frac ->
            val gx = barStartX + barMaxW * frac
            drawLine(
                color = OmniBorder.copy(alpha = 0.38f),
                start = Offset(gx, 0f),
                end = Offset(gx, size.height),
                strokeWidth = 0.8.dp.toPx(),
                pathEffect = dash
            )
        }

        metrics.forEachIndexed { idx, item ->
            val rowTop = idx * rowHeight
            val isSelected = idx == selectedIndex

            if (isSelected) {
                drawRoundRect(
                    color = OmniSurfaceVariant.copy(alpha = 0.6f),
                    topLeft = Offset(0f, rowTop + 2.dp.toPx()),
                    size = Size(size.width, rowHeight - 4.dp.toPx()),
                    cornerRadius = CornerRadius(10.dp.toPx(), 10.dp.toPx())
                )
            }

            // Provider short name + code on left
            val shortName = item.providerName.substringBefore(" ")
            val measuredName = textMeasurer.measure(shortName, if (isSelected) selectedNameStyle else nameStyle)
            val measuredCode = textMeasurer.measure(item.shortCode, codeStyle)
            val textBlockH = measuredName.size.height + measuredCode.size.height
            val textTop = rowTop + (rowHeight - textBlockH) / 2f
            drawText(
                textLayoutResult = measuredName,
                topLeft = Offset(6.dp.toPx(), textTop)
            )
            drawText(
                textLayoutResult = measuredCode,
                topLeft = Offset(6.dp.toPx(), textTop + measuredName.size.height)
            )

            // Dual horizontal tracks centered vertically in row
            val dualH = barHeight * 2 + barGap
            val topBarY = rowTop + (rowHeight - dualH) / 2f
            val bottomBarY = topBarY + barHeight + barGap

            // Track backgrounds
            drawRoundRect(
                color = OmniCardDeep,
                topLeft = Offset(barStartX, topBarY),
                size = Size(barMaxW, barHeight),
                cornerRadius = CornerRadius(4.dp.toPx(), 4.dp.toPx())
            )
            drawRoundRect(
                color = OmniCardDeep,
                topLeft = Offset(barStartX, bottomBarY),
                size = Size(barMaxW, barHeight),
                cornerRadius = CornerRadius(4.dp.toPx(), 4.dp.toPx())
            )

            // Latency bar (Cyan -> SkyBlue)
            val latencyRatio = (item.latencyMs / maxLatency).coerceIn(0.06f, 1f) * animProgress
            val latencyW = (barMaxW * latencyRatio).coerceAtLeast(6.dp.toPx())
            drawRoundRect(
                brush = Brush.horizontalGradient(
                    colors = listOf(OmniSkyBlue.copy(alpha = 0.75f), OmniCyan),
                    startX = barStartX,
                    endX = barStartX + latencyW
                ),
                topLeft = Offset(barStartX, topBarY),
                size = Size(latencyW, barHeight),
                cornerRadius = CornerRadius(4.dp.toPx(), 4.dp.toPx())
            )

            // Throughput bar (Purple -> Magenta)
            val tpsRatio = (item.throughputTps / maxThroughput).coerceIn(0.06f, 1f) * animProgress
            val tpsW = (barMaxW * tpsRatio).coerceAtLeast(6.dp.toPx())
            drawRoundRect(
                brush = Brush.horizontalGradient(
                    colors = listOf(OmniPurple.copy(alpha = 0.8f), OmniMagenta),
                    startX = barStartX,
                    endX = barStartX + tpsW
                ),
                topLeft = Offset(barStartX, bottomBarY),
                size = Size(tpsW, barHeight),
                cornerRadius = CornerRadius(4.dp.toPx(), 4.dp.toPx())
            )

            // Right-aligned metric readouts
            val valX = barStartX + barMaxW + 8.dp.toPx()
            val latLabel = textMeasurer.measure("${item.latencyMs}ms", latencyValStyle)
            val tpsLabel = textMeasurer.measure("${item.throughputTps} t/s", tpsValStyle)
            drawText(
                textLayoutResult = latLabel,
                topLeft = Offset(valX, topBarY + (barHeight - latLabel.size.height) / 2f)
            )
            drawText(
                textLayoutResult = tpsLabel,
                topLeft = Offset(valX, bottomBarY + (barHeight - tpsLabel.size.height) / 2f)
            )
        }
    }
}

/**
 * Compact real-time mini sparkline chart for per-provider historical latency trends.
 * Dynamically scales vertically to reveal subtle jitter as well as spikes.
 */
@Composable
fun ProviderMiniSparklineChart(
    samples: List<Int>,
    lineColor: Color,
    modifier: Modifier = Modifier,
    accessibilityLabel: String = "Provider historical latency trend sparkline"
) {
    Canvas(
        modifier = modifier.semantics { contentDescription = accessibilityLabel }
    ) {
        if (samples.size < 2) return@Canvas

        val padX = 5.dp.toPx()
        val padY = 5.dp.toPx()
        val chartW = (size.width - padX * 2f).coerceAtLeast(1f)
        val chartH = (size.height - padY * 2f).coerceAtLeast(1f)

        val minRaw = samples.minOrNull()?.toFloat() ?: 0f
        val maxRaw = samples.maxOrNull()?.toFloat() ?: 100f
        val span = (maxRaw - minRaw).coerceAtLeast(24f)
        val minVal = (minRaw - span * 0.16f).coerceAtLeast(0f)
        val maxVal = maxRaw + span * 0.16f
        val range = (maxVal - minVal).coerceAtLeast(1f)

        // Dashed average latency baseline
        val avgVal = samples.average().toFloat()
        val avgY = padY + chartH * (1f - ((avgVal - minVal) / range).coerceIn(0f, 1f))
        drawLine(
            color = OmniBorder.copy(alpha = 0.65f),
            start = Offset(padX, avgY),
            end = Offset(size.width - padX, avgY),
            strokeWidth = 0.9.dp.toPx(),
            pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 6f), 0f)
        )

        val stepX = chartW / (samples.size - 1)
        val coords = samples.mapIndexed { idx, value ->
            val norm = ((value.toFloat() - minVal) / range).coerceIn(0f, 1f)
            Offset(padX + idx * stepX, padY + chartH * (1f - norm))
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
            lineTo(coords.last().x, size.height - padY)
            lineTo(coords.first().x, size.height - padY)
            close()
        }

        drawPath(
            path = fillPath,
            brush = Brush.verticalGradient(
                colors = listOf(lineColor.copy(alpha = 0.34f), lineColor.copy(alpha = 0.02f)),
                startY = padY,
                endY = size.height - padY
            )
        )

        drawPath(
            path = linePath,
            color = lineColor,
            style = Stroke(width = 1.8.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
        )

        // Subtle intermediate nodes for visual telemetry precision
        for (i in 0 until coords.lastIndex) {
            drawCircle(
                color = lineColor.copy(alpha = 0.35f),
                radius = 1.6.dp.toPx(),
                center = coords[i]
            )
        }

        // Glowing live endpoint dot
        val last = coords.last()
        drawCircle(
            color = lineColor.copy(alpha = 0.28f),
            radius = 5.5.dp.toPx(),
            center = last
        )
        drawCircle(
            color = lineColor,
            radius = 2.6.dp.toPx(),
            center = last
        )
    }
}

