package com.example.ui.components

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material.icons.rounded.BatteryStd
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Thermostat
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.LiveSamplePoint
import com.example.telemetry.ActiveAlert
import com.example.telemetry.AlertSeverity
import com.example.telemetry.ChargingStatus
import com.example.telemetry.TemperatureUnit
import com.example.telemetry.ThermalSeverity
import com.example.telemetry.formatTemperature
import com.example.ui.theme.LocalThermalColors
import kotlin.math.cos
import kotlin.math.sin

@Composable
fun ThermalSeverity.accentColor(): Color {
    val thermalColors = LocalThermalColors.current
    return when (this) {
        ThermalSeverity.COOL -> thermalColors.cool
        ThermalSeverity.OPTIMAL -> thermalColors.optimal
        ThermalSeverity.WARM -> thermalColors.warm
        ThermalSeverity.HOT -> thermalColors.hot
        ThermalSeverity.CRITICAL -> thermalColors.critical
    }
}

@Composable
fun ThermalSeverity.labelText(): String {
    return when (this) {
        ThermalSeverity.COOL -> stringResource(R.string.thermal_cool)
        ThermalSeverity.OPTIMAL -> stringResource(R.string.thermal_optimal)
        ThermalSeverity.WARM -> stringResource(R.string.thermal_warm)
        ThermalSeverity.HOT -> stringResource(R.string.thermal_hot)
        ThermalSeverity.CRITICAL -> stringResource(R.string.thermal_critical)
    }
}

@Composable
fun ThermalArcGauge(
    tempCelsius: Float,
    hasValidReading: Boolean,
    unit: TemperatureUnit,
    warningThresholdC: Float,
    criticalThresholdC: Float,
    batteryPercent: Int,
    chargingStatus: ChargingStatus,
    modifier: Modifier = Modifier,
) {
    val thermalColors = LocalThermalColors.current
    val severity = if (hasValidReading) {
        when {
            tempCelsius >= criticalThresholdC -> ThermalSeverity.CRITICAL
            tempCelsius >= warningThresholdC -> ThermalSeverity.HOT
            tempCelsius >= 35.5f -> ThermalSeverity.WARM
            tempCelsius >= 20f -> ThermalSeverity.OPTIMAL
            else -> ThermalSeverity.COOL
        }
    } else {
        ThermalSeverity.OPTIMAL
    }
    val activeColor = severity.accentColor()

    val minScaleC = 10f
    val maxScaleC = 60f
    val normalizedTarget = if (hasValidReading) {
        ((tempCelsius - minScaleC) / (maxScaleC - minScaleC)).coerceIn(0f, 1f)
    } else {
        0f
    }

    val animatedProgress by animateFloatAsState(
        targetValue = normalizedTarget,
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "thermal_gauge_progress",
    )

    val trackColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)
    val warnRatio = ((warningThresholdC - minScaleC) / (maxScaleC - minScaleC)).coerceIn(0f, 1f)
    val critRatio = ((criticalThresholdC - minScaleC) / (maxScaleC - minScaleC)).coerceIn(0f, 1f)

    Box(
        modifier = modifier
            .size(238.dp)
            .testTag("thermal_arc_gauge"),
        contentAlignment = Alignment.Center,
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val strokeWidth = 16.dp.toPx()
            val inset = strokeWidth / 2f + 12.dp.toPx()
            val arcSize = Size(size.width - inset * 2f, size.height - inset * 2f)
            val topLeft = Offset(inset, inset)
            val startAngle = 145f
            val totalSweep = 250f

            // Subtle ambient glow behind the active temperature
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        activeColor.copy(alpha = 0.16f),
                        Color.Transparent,
                    ),
                    center = center,
                    radius = size.minDimension * 0.45f,
                ),
            )

            // Background arc track
            drawArc(
                color = trackColor,
                startAngle = startAngle,
                sweepAngle = totalSweep,
                useCenter = false,
                topLeft = topLeft,
                size = arcSize,
                style = Stroke(width = strokeWidth, cap = StrokeCap.Round),
            )

            // Active temperature gradient sweep
            if (animatedProgress > 0.005f) {
                val sweepBrush = Brush.sweepGradient(
                    0.0f to thermalColors.cool,
                    0.35f to thermalColors.optimal,
                    0.62f to thermalColors.warm,
                    0.82f to thermalColors.hot,
                    1.0f to thermalColors.critical,
                    center = center,
                )
                drawArc(
                    brush = sweepBrush,
                    startAngle = startAngle,
                    sweepAngle = totalSweep * animatedProgress,
                    useCenter = false,
                    topLeft = topLeft,
                    size = arcSize,
                    style = Stroke(width = strokeWidth, cap = StrokeCap.Round),
                )
            }

            // Threshold markers (warning and critical ticks)
            val radius = arcSize.width / 2f
            fun drawThresholdTick(ratio: Float, tickColor: Color) {
                val angleDeg = startAngle + totalSweep * ratio
                val rad = Math.toRadians(angleDeg.toDouble())
                val innerR = radius - strokeWidth * 0.72f
                val outerR = radius + strokeWidth * 0.72f
                val start = Offset(
                    x = center.x + (innerR * cos(rad)).toFloat(),
                    y = center.y + (innerR * sin(rad)).toFloat(),
                )
                val end = Offset(
                    x = center.x + (outerR * cos(rad)).toFloat(),
                    y = center.y + (outerR * sin(rad)).toFloat(),
                )
                drawLine(
                    color = tickColor,
                    start = start,
                    end = end,
                    strokeWidth = 3.dp.toPx(),
                    cap = StrokeCap.Round,
                )
            }

            drawThresholdTick(warnRatio, thermalColors.warm)
            drawThresholdTick(critRatio, thermalColors.critical)

            // Indicator dot at tip of active arc
            val tipAngleDeg = startAngle + totalSweep * animatedProgress
            val tipRad = Math.toRadians(tipAngleDeg.toDouble())
            val tipCenter = Offset(
                x = center.x + (radius * cos(tipRad)).toFloat(),
                y = center.y + (radius * sin(tipRad)).toFloat(),
            )
            drawCircle(
                color = activeColor,
                radius = 7.dp.toPx(),
                center = tipCenter,
            )
            drawCircle(
                color = Color.White,
                radius = 3.dp.toPx(),
                center = tipCenter,
            )
        }

        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
            modifier = Modifier.padding(top = 8.dp),
        ) {
            Surface(
                color = activeColor.copy(alpha = 0.16f),
                shape = RoundedCornerShape(999.dp),
                border = BorderStroke(1.dp, activeColor.copy(alpha = 0.45f)),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Thermostat,
                        contentDescription = null,
                        tint = activeColor,
                        modifier = Modifier.size(14.dp),
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = severity.labelText().uppercase(),
                        style = MaterialTheme.typography.labelSmall,
                        color = activeColor,
                        fontWeight = FontWeight.Bold,
                    )
                }
            }

            Spacer(modifier = Modifier.height(6.dp))

            Text(
                text = if (hasValidReading) {
                    formatTemperature(tempCelsius, unit, includeUnit = true)
                } else {
                    "--°"
                },
                style = MaterialTheme.typography.displayLarge,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.testTag("hero_temperature_text"),
            )

            Spacer(modifier = Modifier.height(6.dp))

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center,
            ) {
                val isCharging = chargingStatus == ChargingStatus.CHARGING
                Icon(
                    imageVector = if (isCharging) {
                        Icons.Rounded.BatteryChargingFull
                    } else {
                        Icons.Rounded.BatteryStd
                    },
                    contentDescription = null,
                    tint = if (isCharging) thermalColors.optimal else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(16.dp),
                )
                Spacer(modifier = Modifier.width(4.dp))
                Text(
                    text = "$batteryPercent% • ${
                        chargingStatus.name.lowercase().replace('_', ' ')
                            .replaceFirstChar { it.uppercase() }
                    }",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
fun LiveThermalSparklineChart(
    samples: List<LiveSamplePoint>,
    unit: TemperatureUnit,
    warningThresholdCelsius: Float,
    modifier: Modifier = Modifier,
) {
    val thermalColors = LocalThermalColors.current
    val primaryColor = MaterialTheme.colorScheme.primary
    val warnColor = thermalColors.warm
    val gridColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.25f)

    if (samples.size < 2) {
        Box(
            modifier = modifier
                .fillMaxWidth()
                .height(132.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = stringResource(R.string.history_empty_readings),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        return
    }

    val temps = samples.map { it.tempCelsius }
    val rawMin = temps.minOrNull() ?: 25f
    val rawMax = temps.maxOrNull() ?: 40f
    val chartMin = minOf(rawMin - 2f, warningThresholdCelsius - 8f)
    val chartMax = maxOf(rawMax + 2f, warningThresholdCelsius + 3f)
    val span = (chartMax - chartMin).coerceAtLeast(4f)

    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = "MIN ${formatTemperature(rawMin, unit)}",
                style = MaterialTheme.typography.labelSmall,
                color = thermalColors.cool,
            )
            Text(
                text = "WARN ${formatTemperature(warningThresholdCelsius, unit)}",
                style = MaterialTheme.typography.labelSmall,
                color = warnColor,
            )
            Text(
                text = "PEAK ${formatTemperature(rawMax, unit)}",
                style = MaterialTheme.typography.labelSmall,
                color = if (rawMax >= warningThresholdCelsius) thermalColors.hot else primaryColor,
            )
        }

        Spacer(modifier = Modifier.height(10.dp))

        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(112.dp)
                .testTag("live_sparkline_canvas"),
        ) {
            val w = size.width
            val h = size.height
            val padTop = 8.dp.toPx()
            val padBottom = 8.dp.toPx()
            val drawH = (h - padTop - padBottom).coerceAtLeast(1f)

            fun yFor(tempC: Float): Float {
                val ratio = ((tempC - chartMin) / span).coerceIn(0f, 1f)
                return padTop + drawH * (1f - ratio)
            }

            // Subtle horizontal grid lines
            listOf(0.25f, 0.5f, 0.75f).forEach { frac ->
                val y = padTop + drawH * frac
                drawLine(
                    color = gridColor,
                    start = Offset(0f, y),
                    end = Offset(w, y),
                    strokeWidth = 1.dp.toPx(),
                )
            }

            // Dashed warning threshold line
            val warnY = yFor(warningThresholdCelsius)
            drawLine(
                color = warnColor.copy(alpha = 0.75f),
                start = Offset(0f, warnY),
                end = Offset(w, warnY),
                strokeWidth = 1.5.dp.toPx(),
                pathEffect = PathEffect.dashPathEffect(floatArrayOf(12f, 10f)),
            )

            val stepX = w / (samples.size - 1).coerceAtLeast(1)
            val linePath = Path()
            val fillPath = Path()

            samples.forEachIndexed { idx, point ->
                val x = idx * stepX
                val y = yFor(point.tempCelsius)
                if (idx == 0) {
                    linePath.moveTo(x, y)
                    fillPath.moveTo(x, h)
                    fillPath.lineTo(x, y)
                } else {
                    val prevX = (idx - 1) * stepX
                    val prevY = yFor(samples[idx - 1].tempCelsius)
                    val midX = (prevX + x) / 2f
                    linePath.cubicTo(midX, prevY, midX, y, x, y)
                    fillPath.cubicTo(midX, prevY, midX, y, x, y)
                }
                if (idx == samples.lastIndex) {
                    fillPath.lineTo(x, h)
                    fillPath.close()
                }
            }

            drawPath(
                path = fillPath,
                brush = Brush.verticalGradient(
                    colors = listOf(
                        primaryColor.copy(alpha = 0.30f),
                        primaryColor.copy(alpha = 0.0f),
                    ),
                ),
            )

            drawPath(
                path = linePath,
                color = primaryColor,
                style = Stroke(width = 2.5.dp.toPx(), cap = StrokeCap.Round),
            )

            val lastPoint = samples.last()
            val lastX = (samples.size - 1) * stepX
            val lastY = yFor(lastPoint.tempCelsius)
            val dotColor = if (lastPoint.tempCelsius >= warningThresholdCelsius) {
                thermalColors.hot
            } else {
                primaryColor
            }
            drawCircle(
                color = dotColor.copy(alpha = 0.28f),
                radius = 9.dp.toPx(),
                center = Offset(lastX, lastY),
            )
            drawCircle(
                color = dotColor,
                radius = 4.5.dp.toPx(),
                center = Offset(lastX, lastY),
            )
        }
    }
}

@Composable
fun ActiveAlertBannerCard(
    alert: ActiveAlert,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val thermalColors = LocalThermalColors.current
    val accent = when (alert.severity) {
        AlertSeverity.CRITICAL -> thermalColors.critical
        AlertSeverity.WARNING -> thermalColors.warm
        AlertSeverity.INFO -> MaterialTheme.colorScheme.primary
    }
    val icon = when (alert.severity) {
        AlertSeverity.CRITICAL -> Icons.Rounded.ErrorOutline
        AlertSeverity.WARNING -> Icons.Rounded.WarningAmber
        AlertSeverity.INFO -> Icons.Rounded.Info
    }

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .testTag("active_alert_banner_${alert.category.name}"),
        shape = MaterialTheme.shapes.medium,
        color = accent.copy(alpha = 0.14f),
        border = BorderStroke(1.dp, accent.copy(alpha = 0.55f)),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = alert.title,
                tint = accent,
                modifier = Modifier.size(24.dp),
            )
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = alert.title,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = alert.message,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Spacer(modifier = Modifier.width(8.dp))
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.testTag("dismiss_alert_${alert.category.name}"),
            ) {
                Text(
                    text = stringResource(R.string.active_alert_dismiss),
                    color = accent,
                )
            }
        }
    }
}

@Composable
fun DiagnosticScoreRing(
    score: Int,
    statusLabel: String,
    isHealthy: Boolean,
    modifier: Modifier = Modifier,
) {
    val thermalColors = LocalThermalColors.current
    val ringColor = when {
        !isHealthy && score < 55 -> thermalColors.critical
        score >= 85 -> thermalColors.optimal
        score >= 65 -> thermalColors.warm
        else -> thermalColors.hot
    }
    val trackColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.30f)
    val animatedSweep by animateFloatAsState(
        targetValue = (score / 100f).coerceIn(0f, 1f) * 360f,
        animationSpec = spring(stiffness = Spring.StiffnessLow),
        label = "health_score_ring",
    )

    Box(
        modifier = modifier
            .size(132.dp)
            .testTag("diagnostic_score_ring"),
        contentAlignment = Alignment.Center,
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val stroke = 11.dp.toPx()
            val inset = stroke / 2f + 4.dp.toPx()
            val arcSize = Size(size.width - inset * 2f, size.height - inset * 2f)
            val topLeft = Offset(inset, inset)

            drawArc(
                color = trackColor,
                startAngle = 0f,
                sweepAngle = 360f,
                useCenter = false,
                topLeft = topLeft,
                size = arcSize,
                style = Stroke(width = stroke),
            )
            drawArc(
                color = ringColor,
                startAngle = -90f,
                sweepAngle = animatedSweep,
                useCenter = false,
                topLeft = topLeft,
                size = arcSize,
                style = Stroke(width = stroke, cap = StrokeCap.Round),
            )
        }

        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                text = "$score",
                style = MaterialTheme.typography.displayMedium,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = if (isHealthy) Icons.Rounded.CheckCircle else Icons.Rounded.WarningAmber,
                    contentDescription = null,
                    tint = ringColor,
                    modifier = Modifier.size(14.dp),
                )
                Spacer(modifier = Modifier.width(4.dp))
                Text(
                    text = statusLabel,
                    style = MaterialTheme.typography.labelSmall,
                    color = ringColor,
                    fontWeight = FontWeight.Bold,
                )
            }
        }
    }
}
