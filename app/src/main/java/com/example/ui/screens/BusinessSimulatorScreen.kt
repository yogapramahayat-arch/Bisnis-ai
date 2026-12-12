package com.example.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoGraph
import androidx.compose.material.icons.rounded.Science
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.core.CurrencyFormatter
import com.example.data.model.SimulatorScenario
import com.example.domain.RatioStatus
import com.example.ui.WorkspaceUiState
import com.example.ui.WorkspaceViewModel
import com.example.ui.components.GlassCard
import com.example.ui.components.GroupedBarChart2D
import com.example.ui.components.RevenueProfitTrendChart
import com.example.ui.components.SectionHeader
import com.example.ui.components.StatusPill
import com.example.ui.theme.LocalBizColors
import kotlin.math.roundToInt

@Composable
fun BusinessSimulatorScreen(
    state: WorkspaceUiState,
    viewModel: WorkspaceViewModel
) {
    val cur = state.profile.currencyCode
    val biz = LocalBizColors.current
    val input = state.simulatorInput
    val result = state.simulatorResult

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Header & Mode Distinction Badge
        item {
            GlassCard(
                containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.4f)
            ) {
                SectionHeader(
                    title = "Business Simulator (What-If)",
                    subtitle = "Uji keputusan bisnis sebelum dieksekusi dengan perhitungan real-time.",
                    icon = Icons.Rounded.Science,
                    trailing = { StatusPill("SIMULASI (PROYEKSI)", RatioStatus.NEUTRAL) }
                )
                Spacer(Modifier.height(10.dp))
                Text(
                    "Catatan Transparansi: Seluruh angka pada layar ini adalah hasil SIMULASI PROYEKSI terpisah dari pembukuan aktual di Financial Management.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        SimulatorScenario.entries.forEach { sc ->
                            FilterChip(
                                selected = input.scenario == sc,
                                onClick = { viewModel.updateSimulatorInput { it.copy(scenario = sc) } },
                                label = { Text(sc.label) },
                                modifier = Modifier.testTag("sim_scenario_${sc.name.lowercase()}")
                            )
                        }
                    }
                }
                Spacer(Modifier.height(6.dp))
                OutlinedButton(
                    onClick = { viewModel.syncSimulatorFromActual() },
                    modifier = Modifier.fillMaxWidth().testTag("sim_sync_actual_btn")
                ) {
                    Icon(Icons.Rounded.Sync, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Sinkronkan Basis dari Data Aktual Workspace")
                }
            }
        }

        // Real-Time Simulation Output KPIs
        item {
            GlassCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Hasil Simulasi Bulanan (${input.scenario.label})", style = MaterialTheme.typography.titleMedium)
                    StatusPill("Risiko ${result.riskLevel}", result.riskStatus)
                }
                Spacer(Modifier.height(6.dp))
                Text(
                    result.riskReason,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(12.dp))
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    SimResultBox(
                        label = "Est. Pendapatan/Bln",
                        value = CurrencyFormatter.formatCompact(result.estimatedMonthlyRevenue, cur),
                        sub = "${input.branchCount} cabang",
                        modifier = Modifier.weight(1f)
                    )
                    SimResultBox(
                        label = "Est. Laba Bersih/Bln",
                        value = CurrencyFormatter.formatCompact(result.estimatedMonthlyNetProfit, cur),
                        sub = "Margin ${CurrencyFormatter.formatPercent(result.netMarginPct)}",
                        highlight = if (result.estimatedMonthlyNetProfit >= 0) biz.success else biz.danger,
                        modifier = Modifier.weight(1f)
                    )
                }
                Spacer(Modifier.height(8.dp))
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    SimResultBox(
                        label = "Est. Arus Kas/Bln",
                        value = CurrencyFormatter.formatCompact(result.estimatedMonthlyCashFlow, cur),
                        sub = "Konversi kas 92%",
                        highlight = if (result.estimatedMonthlyCashFlow >= 0) biz.success else biz.danger,
                        modifier = Modifier.weight(1f)
                    )
                    SimResultBox(
                        label = "Titik Impas (BEP)",
                        value = result.breakEvenUnits?.let { "${it.roundToInt()} unit" } ?: "N/A",
                        sub = result.breakEvenRevenue?.let { CurrencyFormatter.formatCompact(it, cur) } ?: "Margin negatif",
                        modifier = Modifier.weight(1f)
                    )
                }
                Spacer(Modifier.height(8.dp))
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    SimResultBox(
                        label = "Kebutuhan Modal",
                        value = CurrencyFormatter.formatCompact(result.requiredCapital, cur),
                        sub = "Termasuk buffer 2.5 bln",
                        modifier = Modifier.weight(1f)
                    )
                    SimResultBox(
                        label = "Balik Modal (Payback)",
                        value = result.paybackMonths?.let { CurrencyFormatter.formatRatio(it, " bln") } ?: "Tidak tercapai",
                        sub = "Target sehat <= 18 bln",
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }

        // 2D Real-Time Charts: 6-Month Trajectory + Actual vs Simulated Comparison
        item {
            val actualMonthlyRev = if (state.summary.monthlyTrend.isNotEmpty()) {
                state.summary.monthlyTrend.last().revenue
            } else state.summary.totalRevenue
            val actualMonthlyProfit = if (state.summary.monthlyTrend.isNotEmpty()) {
                state.summary.monthlyTrend.last().netProfit
            } else state.summary.netProfit

            GlassCard {
                SectionHeader(
                    title = "Proyeksi 6 Bulan & Perbandingan Aktual",
                    subtitle = "Grafik 2D presisi tinggi — diperbarui langsung saat slider digeser",
                    icon = Icons.Rounded.AutoGraph
                )
                Spacer(Modifier.height(10.dp))
                RevenueProfitTrendChart(
                    actualPoints = emptyList(),
                    forecastPoints = result.projection6Months,
                    currencyCode = cur
                )
                Spacer(Modifier.height(14.dp))
                GroupedBarChart2D(
                    items = listOf(
                        Triple("Pendapatan", actualMonthlyRev, result.estimatedMonthlyRevenue),
                        Triple("Laba", actualMonthlyProfit, result.estimatedMonthlyNetProfit),
                        Triple("Arus Kas", state.summary.operatingCashFlow, result.estimatedMonthlyCashFlow)
                    ),
                    seriesALabel = "Aktual",
                    seriesBLabel = "Simulasi (${input.scenario.label})",
                    currencyCode = cur
                )
            }
        }

        // 9 Interactive Parameters
        item {
            GlassCard {
                SectionHeader(
                    title = "9 Parameter Simulasi Bisnis",
                    subtitle = "Geser untuk melihat sensitivitas laba, BEP, dan risiko",
                    icon = Icons.Rounded.Tune
                )
                Spacer(Modifier.height(12.dp))

                SimSliderRow(
                    label = "1. Harga Jual per Unit",
                    valueText = CurrencyFormatter.formatFull(input.sellingPrice, cur),
                    value = input.sellingPrice.toFloat(),
                    range = 10_000f..1_000_000f,
                    testTag = "sim_slider_price",
                    onChange = { v -> viewModel.updateSimulatorInput { it.copy(sellingPrice = v.toDouble()) } }
                )
                SimSliderRow(
                    label = "2. Volume Penjualan / Bulan / Cabang",
                    valueText = "${input.monthlyVolume.roundToInt()} unit",
                    value = input.monthlyVolume.toFloat(),
                    range = 50f..10_000f,
                    testTag = "sim_slider_volume",
                    onChange = { v -> viewModel.updateSimulatorInput { it.copy(monthlyVolume = v.toDouble()) } }
                )
                SimSliderRow(
                    label = "3. Harga Bahan Baku / HPP per Unit",
                    valueText = CurrencyFormatter.formatFull(input.materialCostPerUnit, cur),
                    value = input.materialCostPerUnit.toFloat(),
                    range = 5_000f..700_000f,
                    testTag = "sim_slider_cogs",
                    onChange = { v -> viewModel.updateSimulatorInput { it.copy(materialCostPerUnit = v.toDouble()) } }
                )
                SimSliderRow(
                    label = "4. Biaya Operasional Tetap / Cabang",
                    valueText = CurrencyFormatter.formatCompact(input.monthlyOpex, cur),
                    value = input.monthlyOpex.toFloat(),
                    range = 2_000_000f..250_000_000f,
                    testTag = "sim_slider_opex",
                    onChange = { v -> viewModel.updateSimulatorInput { it.copy(monthlyOpex = v.toDouble()) } }
                )
                SimSliderRow(
                    label = "5. Jumlah Karyawan / Cabang",
                    valueText = "${input.employeeCount} orang (Gaji ${CurrencyFormatter.formatCompact(input.avgSalaryPerEmployee, cur)})",
                    value = input.employeeCount.toFloat(),
                    range = 1f..60f,
                    testTag = "sim_slider_employees",
                    onChange = { v -> viewModel.updateSimulatorInput { it.copy(employeeCount = v.roundToInt()) } }
                )
                SimSliderRow(
                    label = "6. Anggaran Pemasaran / Cabang",
                    valueText = CurrencyFormatter.formatCompact(input.marketingBudget, cur),
                    value = input.marketingBudget.toFloat(),
                    range = 0f..100_000_000f,
                    testTag = "sim_slider_marketing",
                    onChange = { v -> viewModel.updateSimulatorInput { it.copy(marketingBudget = v.toDouble()) } }
                )
                SimSliderRow(
                    label = "7. Modal Awal / Investasi per Cabang",
                    valueText = CurrencyFormatter.formatCompact(input.initialCapital, cur),
                    value = input.initialCapital.toFloat(),
                    range = 10_000_000f..2_000_000_000f,
                    testTag = "sim_slider_capital",
                    onChange = { v -> viewModel.updateSimulatorInput { it.copy(initialCapital = v.toDouble()) } }
                )
                SimSliderRow(
                    label = "8. Tingkat Pertumbuhan Bulanan",
                    valueText = CurrencyFormatter.formatPercent(input.monthlyGrowthPct, includeSign = true),
                    value = input.monthlyGrowthPct.toFloat(),
                    range = -15f..30f,
                    testTag = "sim_slider_growth",
                    onChange = { v -> viewModel.updateSimulatorInput { it.copy(monthlyGrowthPct = v.toDouble()) } }
                )
                SimSliderRow(
                    label = "9. Jumlah Cabang / Outlet",
                    valueText = "${input.branchCount} cabang",
                    value = input.branchCount.toFloat(),
                    range = 1f..15f,
                    testTag = "sim_slider_branches",
                    onChange = { v -> viewModel.updateSimulatorInput { it.copy(branchCount = v.roundToInt().coerceAtLeast(1)) } }
                )
            }
        }
    }
}

@Composable
private fun SimResultBox(
    label: String,
    value: String,
    sub: String,
    modifier: Modifier = Modifier,
    highlight: androidx.compose.ui.graphics.Color? = null
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
    ) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(
                value,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = highlight ?: MaterialTheme.colorScheme.onSurface
            )
            Text(sub, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun SimSliderRow(
    label: String,
    valueText: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    testTag: String,
    onChange: (Float) -> Unit
) {
    Column(modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(label, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Medium)
            Text(valueText, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
        }
        Slider(
            value = value.coerceIn(range.start, range.endInclusive),
            onValueChange = onChange,
            valueRange = range,
            modifier = Modifier.testTag(testTag)
        )
    }
}
