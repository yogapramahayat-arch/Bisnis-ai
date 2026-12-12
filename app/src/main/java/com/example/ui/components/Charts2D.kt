package com.example.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.core.CurrencyFormatter
import com.example.domain.CategoryBreakdown
import com.example.domain.MonthlyPoint
import com.example.domain.ProductPerformance
import com.example.domain.RatioStatus
import com.example.ui.theme.LocalBizColors
import kotlin.math.abs
import kotlin.math.max

/**
 * Accurate 2D Dual Line + Area Trend Chart (Revenue + Net Profit + Dashed Forecast).
 * Never uses 3D distortion on data visualizations.
 */
@Composable
fun RevenueProfitTrendChart(
    actualPoints: List<MonthlyPoint>,
    forecastPoints: List<MonthlyPoint> = emptyList(),
    currencyCode: String = "IDR",
    modifier: Modifier = Modifier
) {
    val primary = MaterialTheme.colorScheme.primary
    val biz = LocalBizColors.current
    val gridColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.45f)
    val allPoints = actualPoints + forecastPoints

    if (allPoints.isEmpty()) {
        Text(
            text = "Tambahkan data transaksi untuk menampilkan grafik tren 2D.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = modifier.padding(vertical = 20.dp)
        )
        return
    }

    val maxVal = max(1.0, allPoints.maxOf { max(it.revenue, max(it.netProfit, 0.0)) }) * 1.12
    val minVal = minOf(0.0, allPoints.minOf { it.netProfit }) * 1.1

    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) {
            ChartLegendDot(color = primary, label = "Pendapatan")
            ChartLegendDot(color = biz.success, label = "Laba Bersih")
            if (forecastPoints.isNotEmpty()) {
                ChartLegendDot(color = biz.skyAccent, label = "Proyeksi (Putus)")
            }
        }

        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(175.dp)
        ) {
            val w = size.width
            val h = size.height
            val padTop = 12f
            val padBottom = 10f
            val usableH = (h - padTop - padBottom).coerceAtLeast(1f)
            val range = (maxVal - minVal).coerceAtLeast(1.0)

            fun yFor(v: Double): Float {
                val ratio = ((v - minVal) / range).toFloat()
                return padTop + usableH * (1f - ratio)
            }

            // 4 crisp horizontal 2D gridlines
            for (i in 0..3) {
                val y = padTop + usableH * (i / 3f)
                drawLine(
                    color = gridColor,
                    start = Offset(0f, y),
                    end = Offset(w, y),
                    strokeWidth = 1.dp.toPx()
                )
            }

            val stepX = if (allPoints.size <= 1) 0f else w / (allPoints.size - 1)
            val revCoords = allPoints.mapIndexed { idx, p -> Offset(idx * stepX, yFor(p.revenue)) }
            val profCoords = allPoints.mapIndexed { idx, p -> Offset(idx * stepX, yFor(p.netProfit)) }

            val actualEndIdx = (actualPoints.size - 1).coerceAtLeast(0)

            // Area fill under actual revenue
            if (revCoords.size >= 2) {
                val areaPath = Path().apply {
                    moveTo(revCoords.first().x, yFor(0.0))
                    revCoords.take(actualPoints.size.coerceAtLeast(1)).forEach { lineTo(it.x, it.y) }
                    lineTo(revCoords[actualEndIdx].x, yFor(0.0))
                    close()
                }
                drawPath(
                    path = areaPath,
                    brush = Brush.verticalGradient(
                        listOf(primary.copy(alpha = 0.24f), primary.copy(alpha = 0.01f))
                    )
                )
            }

            // Draw actual segments solid, forecast segments dashed
            for (i in 0 until allPoints.lastIndex) {
                val isForecastSeg = allPoints[i + 1].isForecast
                val effect = if (isForecastSeg) PathEffect.dashPathEffect(floatArrayOf(12f, 8f), 0f) else null
                drawLine(
                    color = if (isForecastSeg) biz.skyAccent else primary,
                    start = revCoords[i],
                    end = revCoords[i + 1],
                    strokeWidth = 2.8.dp.toPx(),
                    cap = StrokeCap.Round,
                    pathEffect = effect
                )
                drawLine(
                    color = if (isForecastSeg) biz.success.copy(alpha = 0.65f) else biz.success,
                    start = profCoords[i],
                    end = profCoords[i + 1],
                    strokeWidth = 2.4.dp.toPx(),
                    cap = StrokeCap.Round,
                    pathEffect = effect
                )
            }

            // Data point dots
            revCoords.forEachIndexed { idx, pt ->
                drawCircle(
                    color = if (allPoints[idx].isForecast) biz.skyAccent else primary,
                    radius = 3.5.dp.toPx(),
                    center = pt
                )
            }
            profCoords.forEach { pt ->
                drawCircle(color = biz.success, radius = 3.dp.toPx(), center = pt)
            }
        }

        // X-Axis labels + min/max reference
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            val step = max(1, allPoints.size / 5)
            allPoints.filterIndexed { idx, _ -> idx % step == 0 || idx == allPoints.lastIndex }
                .forEach { pt ->
                    Text(
                        text = pt.label,
                        style = MaterialTheme.typography.labelSmall,
                        color = if (pt.isForecast) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
        }
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(
                text = "Puncak: ${CurrencyFormatter.formatCompact(allPoints.maxOf { it.revenue }, currencyCode)}",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = "Laba terakhir: ${CurrencyFormatter.formatCompact(allPoints.last().netProfit, currencyCode)}",
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.SemiBold,
                color = if (allPoints.last().netProfit >= 0) biz.success else biz.danger
            )
        }
    }
}

/**
 * Accurate 2D Grouped Bar Chart (e.g., Cash Flow, Profit & Loss, Budget vs Actual, Simulation).
 */
@Composable
fun GroupedBarChart2D(
    items: List<Triple<String, Double, Double>>, // label, seriesA, seriesB
    seriesALabel: String,
    seriesBLabel: String,
    seriesAColor: Color = MaterialTheme.colorScheme.primary,
    seriesBColor: Color = LocalBizColors.current.navyBrand,
    currencyCode: String = "IDR",
    modifier: Modifier = Modifier
) {
    val gridColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.45f)
    if (items.isEmpty()) {
        Text(
            text = "Belum ada data untuk grafik perbandingan.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = modifier.padding(vertical = 16.dp)
        )
        return
    }
    val maxVal = max(1.0, items.maxOf { max(abs(it.second), abs(it.third)) }) * 1.15

    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            ChartLegendDot(color = seriesAColor, label = seriesALabel)
            ChartLegendDot(color = seriesBColor, label = seriesBLabel)
        }
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(155.dp)
        ) {
            val w = size.width
            val h = size.height
            for (i in 0..3) {
                val y = h * (i / 3f)
                drawLine(gridColor, Offset(0f, y), Offset(w, y), 1.dp.toPx())
            }
            val slotW = w / items.size
            val barW = (slotW * 0.30f).coerceAtMost(24.dp.toPx())
            val gap = 4.dp.toPx()

            items.forEachIndexed { idx, (_, a, b) ->
                val centerX = idx * slotW + slotW / 2f
                val hA = ((abs(a) / maxVal) * (h - 8.dp.toPx())).toFloat().coerceAtLeast(3f)
                val hB = ((abs(b) / maxVal) * (h - 8.dp.toPx())).toFloat().coerceAtLeast(3f)
                val cr = CornerRadius(5.dp.toPx(), 5.dp.toPx())

                drawRoundRect(
                    color = seriesAColor,
                    topLeft = Offset(centerX - barW - gap / 2f, h - hA),
                    size = Size(barW, hA),
                    cornerRadius = cr
                )
                drawRoundRect(
                    color = seriesBColor,
                    topLeft = Offset(centerX + gap / 2f, h - hB),
                    size = Size(barW, hB),
                    cornerRadius = cr
                )
            }
        }
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceAround) {
            items.forEach { (label, a, _) ->
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = label.take(7),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1
                    )
                    Text(
                        text = CurrencyFormatter.formatCompact(a, currencyCode),
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Medium,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1
                    )
                }
            }
        }
    }
}

@Composable
fun ExpenseBreakdownBars(
    items: List<CategoryBreakdown>,
    currencyCode: String = "IDR"
) {
    val primary = MaterialTheme.colorScheme.primary
    val biz = LocalBizColors.current
    if (items.isEmpty()) {
        Text(
            "Belum ada catatan pengeluaran untuk dipecah per kategori.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        return
    }
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        items.forEachIndexed { idx, item ->
            val barColor = when (idx) {
                0 -> biz.navyBrand
                1 -> primary
                2 -> biz.skyAccent
                else -> primary.copy(alpha = 0.65f)
            }
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(
                        text = item.category,
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    Text(
                        text = "${CurrencyFormatter.formatCompact(item.amount, currencyCode)} (${CurrencyFormatter.formatPercent(item.percentage)})",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
                LinearProgressIndicator(
                    progress = { (item.percentage / 100.0).toFloat().coerceIn(0f, 1f) },
                    modifier = Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(50)),
                    color = barColor,
                    trackColor = MaterialTheme.colorScheme.primaryContainer
                )
            }
        }
    }
}

@Composable
fun TopProductsBars(
    products: List<ProductPerformance>,
    currencyCode: String = "IDR"
) {
    val biz = LocalBizColors.current
    if (products.isEmpty()) {
        Text(
            "Tambahkan produk di Persediaan UMKM atau nama produk di transaksi untuk melihat peringkat produk.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        return
    }
    val maxRev = max(1.0, products.maxOf { it.revenue })
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        products.forEach { prod ->
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(
                        text = prod.name,
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    Text(
                        text = "${CurrencyFormatter.formatCompact(prod.revenue, currencyCode)} • Margin ${CurrencyFormatter.formatPercent(prod.marginPct)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = if (prod.marginPct >= 30.0) biz.success else MaterialTheme.colorScheme.primary
                    )
                }
                LinearProgressIndicator(
                    progress = { (prod.revenue / maxRev).toFloat().coerceIn(0f, 1f) },
                    modifier = Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(50)),
                    color = MaterialTheme.colorScheme.primary,
                    trackColor = MaterialTheme.colorScheme.primaryContainer
                )
            }
        }
    }
}

@Composable
fun BusinessHealthGauge(
    score: Int,
    category: String,
    status: RatioStatus,
    canAssess: Boolean,
    modifier: Modifier = Modifier
) {
    val biz = LocalBizColors.current
    val trackColor = MaterialTheme.colorScheme.primaryContainer
    val activeColor = when {
        !canAssess -> MaterialTheme.colorScheme.onSurfaceVariant
        status == RatioStatus.GOOD -> biz.success
        status == RatioStatus.WARNING -> biz.warning
        status == RatioStatus.DANGER -> biz.danger
        else -> MaterialTheme.colorScheme.primary
    }

    Box(
        modifier = modifier.size(132.dp),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.size(124.dp)) {
            val stroke = Stroke(width = 12.dp.toPx(), cap = StrokeCap.Round)
            drawArc(
                color = trackColor,
                startAngle = 140f,
                sweepAngle = 260f,
                useCenter = false,
                style = stroke
            )
            if (canAssess) {
                drawArc(
                    color = activeColor,
                    startAngle = 140f,
                    sweepAngle = 260f * (score.coerceIn(0, 100) / 100f),
                    useCenter = false,
                    style = stroke
                )
            }
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                text = if (canAssess) "$score" else "—",
                style = MaterialTheme.typography.headlineLarge,
                color = activeColor
            )
            Text(
                text = category,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1
            )
        }
    }
}

@Composable
private fun ChartLegendDot(color: Color, label: String) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
        Box(modifier = Modifier.size(8.dp).clip(CircleShape).background(color))
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}
