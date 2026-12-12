package com.example.ui.screens

import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccountBalanceWallet
import androidx.compose.material.icons.rounded.AddTask
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.BarChart
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Insights
import androidx.compose.material.icons.rounded.MonitorHeart
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.ShowChart
import androidx.compose.material.icons.rounded.Storefront
import androidx.compose.material.icons.rounded.TrendingUp
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.core.CurrencyFormatter
import com.example.data.model.AppModule
import com.example.data.model.TimePeriodFilter
import com.example.domain.RatioStatus
import com.example.ui.WorkspaceUiState
import com.example.ui.WorkspaceViewModel
import com.example.ui.components.BusinessHealthGauge
import com.example.ui.components.EmptyWorkspaceCard
import com.example.ui.components.ErrorBannerCard
import com.example.ui.components.ExpenseBreakdownBars
import com.example.ui.components.GlassCard
import com.example.ui.components.GroupedBarChart2D
import com.example.ui.components.Hero3DBanner
import com.example.ui.components.RevenueProfitTrendChart
import com.example.ui.components.SectionHeader
import com.example.ui.components.ShimmerSkeletonCard
import com.example.ui.components.StatusPill
import com.example.ui.components.TopProductsBars
import com.example.ui.theme.LocalBizColors

private data class KpiDetailModalData(
    val title: String,
    val primaryValue: String,
    val formula: String,
    val explanation: String,
    val statusText: String,
    val status: RatioStatus,
    val targetModule: AppModule
)

@Composable
fun DashboardScreen(
    state: WorkspaceUiState,
    viewModel: WorkspaceViewModel,
    onNavigate: (AppModule) -> Unit
) {
    val biz = LocalBizColors.current
    val cur = state.profile.currencyCode
    val s = state.summary
    val isUmkmMode = state.profile.activeMode == "UMKM"

    var selectedKpi by remember { mutableStateOf<KpiDetailModalData?>(null) }
    var showHealthDetail by remember { mutableStateOf(false) }
    var chartTab by remember { mutableIntStateOf(0) }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // 1. Hero 3D Executive Banner
        item {
            Hero3DBanner(
                title = state.profile.companyName,
                subtitle = if (isUmkmMode) {
                    "Mode UMKM & Retail Aktif • Pantau omzet, HPP, stok, dan untung bersih dengan bahasa sederhana."
                } else {
                    "${state.profile.industry} • Intelijen bisnis, keuangan, dokumen, dan konsultan AI terpadu."
                },
                badge = if (state.profile.demoDataActive) "DATA DEMO AKTIF" else "YOUR INTELLIGENT BUSINESS PARTNER",
                imageRes = R.drawable.img_financial_analytics_3d_1797087420131,
                action = {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(
                            onClick = {
                                viewModel.updateWorkspaceSettings(
                                    activeMode = if (isUmkmMode) "FULL" else "UMKM"
                                )
                            },
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                            modifier = Modifier.testTag("toggle_umkm_mode_button")
                        ) {
                            Icon(Icons.Rounded.Storefront, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(if (isUmkmMode) "Ke Mode Lengkap" else "Mode UMKM", style = MaterialTheme.typography.labelMedium)
                        }
                    }
                }
            )
        }

        // Demo Data Banner if Active
        if (state.profile.demoDataActive) {
            item {
                GlassCard(
                    containerColor = biz.warningContainer.copy(alpha = 0.72f),
                    borderColor = biz.warning.copy(alpha = 0.55f),
                    contentPadding = PaddingValues(12.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            modifier = Modifier.weight(1f),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(Icons.Rounded.WarningAmber, contentDescription = null, tint = biz.warning)
                            Text(
                                text = "Menampilkan Data Demo [DEMO]. Bersihkan kapan saja untuk mulai dengan data aktual perusahaan Anda.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                        TextButton(
                            onClick = { viewModel.clearDemoData() },
                            enabled = !state.isBusyAction,
                            modifier = Modifier.testTag("clear_demo_data_button")
                        ) {
                            Text("Hapus Demo")
                        }
                    }
                }
            }
        }

        // Loading Skeleton
        if (state.isLoading) {
            item { ShimmerSkeletonCard(height = 120.dp) }
            item { ShimmerSkeletonCard(height = 180.dp) }
            return@LazyColumn
        }

        // Empty State when no business data yet
        if (!s.hasData) {
            item {
                EmptyWorkspaceCard(
                    title = "Workspace Bisnis Masih Kosong",
                    description = "Mulai dengan mencatat transaksi keuangan, mengunggah dokumen Excel/PDF/Word untuk dianalisis AI, atau muat Data Demo berlabel [DEMO] untuk mengeksplorasi seluruh grafik dan fitur.",
                    primaryButtonLabel = if (state.isBusyAction) "Memuat..." else "Muat Data Demo",
                    onPrimaryClick = { if (!state.isBusyAction) viewModel.loadDemoData() },
                    secondaryButtonLabel = "Catat Transaksi",
                    onSecondaryClick = { onNavigate(AppModule.FINANCIAL_MANAGEMENT) }
                )
            }
            return@LazyColumn
        }

        // 2. Period Filter Chips
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                TimePeriodFilter.entries.forEach { period ->
                    FilterChip(
                        selected = state.periodFilter == period,
                        onClick = { viewModel.setPeriodFilter(period) },
                        label = { Text(period.label) },
                        modifier = Modifier.testTag("period_filter_${period.name.lowercase()}")
                    )
                }
            }
        }

        // 3. Clickable KPI Grid (2 columns)
        item {
            SectionHeader(
                title = "Ringkasan KPI Bisnis",
                subtitle = "Ketuk kartu mana saja untuk melihat rumus & rincian sumber",
                icon = Icons.Rounded.ShowChart
            )
        }

        item {
            val kpiCards = listOf(
                KpiDetailModalData(
                    title = "Total Pendapatan",
                    primaryValue = CurrencyFormatter.formatCompact(s.totalRevenue, cur),
                    formula = "Σ seluruh transaksi tipe Pendapatan (REVENUE)",
                    explanation = "Nilai penuh: ${CurrencyFormatter.formatFull(s.totalRevenue, cur)}. Pencapaian target periode: ${s.budgetAchievementPct?.let { CurrencyFormatter.formatPercent(it) } ?: "N/A"}.",
                    statusText = s.salesGrowthPct?.let { CurrencyFormatter.formatPercent(it, true) } ?: "Aktual",
                    status = when {
                        (s.salesGrowthPct ?: 0.0) > 0 -> RatioStatus.GOOD
                        (s.salesGrowthPct ?: 0.0) < 0 -> RatioStatus.DANGER
                        else -> RatioStatus.NEUTRAL
                    },
                    targetModule = AppModule.FINANCIAL_MANAGEMENT
                ),
                KpiDetailModalData(
                    title = "Laba Bersih",
                    primaryValue = CurrencyFormatter.formatCompact(s.netProfit, cur),
                    formula = "Pendapatan − HPP − Beban Operasional",
                    explanation = "Nilai penuh: ${CurrencyFormatter.formatFull(s.netProfit, cur)} dengan Net Profit Margin ${s.netProfitMarginPct?.let { CurrencyFormatter.formatPercent(it) } ?: "N/A"}.",
                    statusText = s.netProfitMarginPct?.let { "NPM ${CurrencyFormatter.formatPercent(it)}" } ?: "N/A",
                    status = if (s.netProfit > 0) RatioStatus.GOOD else RatioStatus.DANGER,
                    targetModule = AppModule.FINANCIAL_MANAGEMENT
                ),
                KpiDetailModalData(
                    title = "Laba Kotor",
                    primaryValue = CurrencyFormatter.formatCompact(s.grossProfit, cur),
                    formula = "Pendapatan − HPP / Bahan Baku",
                    explanation = "Gross Profit Margin: ${s.grossProfitMarginPct?.let { CurrencyFormatter.formatPercent(it) } ?: "N/A"}. HPP tercatat ${CurrencyFormatter.formatFull(s.totalCogs, cur)}.",
                    statusText = s.grossProfitMarginPct?.let { "GPM ${CurrencyFormatter.formatPercent(it)}" } ?: "N/A",
                    status = if ((s.grossProfitMarginPct ?: 0.0) >= 30.0) RatioStatus.GOOD else RatioStatus.WARNING,
                    targetModule = AppModule.FINANCIAL_MANAGEMENT
                ),
                KpiDetailModalData(
                    title = "Total Pengeluaran",
                    primaryValue = CurrencyFormatter.formatCompact(s.totalExpenses, cur),
                    formula = "HPP (COGS) + Beban Operasional (OpEx)",
                    explanation = "Pengeluaran modal & pembelian aset tetap tidak dicampur ke beban Laba Rugi. HPP ${CurrencyFormatter.formatCompact(s.totalCogs, cur)} + OpEx ${CurrencyFormatter.formatCompact(s.totalOpex, cur)}.",
                    statusText = "${state.transactions.size} transaksi",
                    status = RatioStatus.NEUTRAL,
                    targetModule = AppModule.FINANCIAL_MANAGEMENT
                ),
                KpiDetailModalData(
                    title = "Arus Kas Bersih",
                    primaryValue = CurrencyFormatter.formatCompact(s.netCashFlow, cur),
                    formula = "Kas Operasi + Kas Investasi + Kas Pendanaan",
                    explanation = "Operasi: ${CurrencyFormatter.formatCompact(s.operatingCashFlow, cur)} | Investasi: ${CurrencyFormatter.formatCompact(s.investingCashFlow, cur)} | Pendanaan: ${CurrencyFormatter.formatCompact(s.financingCashFlow, cur)}.",
                    statusText = if (s.operatingCashFlow >= 0) "Operasi +" else "Defisit",
                    status = if (s.operatingCashFlow >= 0) RatioStatus.GOOD else RatioStatus.DANGER,
                    targetModule = AppModule.FINANCIAL_MANAGEMENT
                ),
                KpiDetailModalData(
                    title = "Target & Action Plan",
                    primaryValue = CurrencyFormatter.formatPercent(s.actionPlanCompletionPct),
                    formula = "Rata-rata progres seluruh rencana aksi aktif",
                    explanation = "Target omzet periode: ${CurrencyFormatter.formatCompact(s.budgetRevenueTarget, cur)} (${s.budgetAchievementPct?.let { CurrencyFormatter.formatPercent(it) } ?: "N/A"} tercapai). ${state.actionPlans.size} action plan terpantau.",
                    statusText = "${state.actionPlans.size} tugas",
                    status = if (s.actionPlanCompletionPct >= 60.0) RatioStatus.GOOD else RatioStatus.WARNING,
                    targetModule = AppModule.ACTION_PLAN
                )
            )

            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                kpiCards.chunked(2).forEach { pair ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        pair.forEach { card ->
                            GlassCard(
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("kpi_card_${card.title.lowercase().replace(" ", "_")}"),
                                onClick = { selectedKpi = card },
                                contentPadding = PaddingValues(14.dp)
                            ) {
                                Text(
                                    text = card.title,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Spacer(Modifier.height(6.dp))
                                Text(
                                    text = card.primaryValue,
                                    style = MaterialTheme.typography.titleLarge,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Spacer(Modifier.height(8.dp))
                                StatusPill(text = card.statusText, status = card.status)
                            }
                        }
                    }
                }
            }
        }

        // 4. Business Health Diagnostic Card (0-100)
        item {
            val health = s.healthDiagnostic
            GlassCard(
                onClick = { showHealthDetail = true },
                modifier = Modifier.fillMaxWidth().testTag("business_health_card")
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    BusinessHealthGauge(
                        score = health.totalScore,
                        category = health.category,
                        status = health.status,
                        canAssess = health.canAssess
                    )
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Icon(Icons.Rounded.MonitorHeart, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
                            Text("Business Health Score", style = MaterialTheme.typography.titleMedium)
                        }
                        Text(
                            text = health.riskIndicators.firstOrNull() ?: health.methodologyNote,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 3,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "Ketuk untuk rincian 7 pilar & bobot →",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }
        }

        // 5. Visualisasi Data 2D Akurat (8 Grafik Inti)
        item {
            SectionHeader(
                title = "Grafik Kinerja Bisnis (2D Presisi)",
                subtitle = "Tren, Laba Rugi, Arus Kas, Proyeksi, Biaya & Produk Unggulan",
                icon = Icons.Rounded.BarChart
            )
        }

        item {
            val chartTabs = listOf("Tren & Proyeksi", "Laba Rugi & Kas", "Anggaran", "Biaya & Produk")
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    chartTabs.forEachIndexed { idx, label ->
                        FilterChip(
                            selected = chartTab == idx,
                            onClick = { chartTab = idx },
                            label = { Text(label) },
                            modifier = Modifier.testTag("dashboard_chart_tab_$idx")
                        )
                    }
                }

                GlassCard(modifier = Modifier.fillMaxWidth()) {
                    when (chartTab) {
                        0 -> {
                            Text("Revenue Trend & 4-Month Linear Forecast", style = MaterialTheme.typography.titleSmall)
                            Spacer(Modifier.height(10.dp))
                            RevenueProfitTrendChart(
                                actualPoints = s.monthlyTrend,
                                forecastPoints = s.forecastTrend,
                                currencyCode = cur
                            )
                        }
                        1 -> {
                            Text("Perbandingan Pendapatan vs Pengeluaran & Arus Kas", style = MaterialTheme.typography.titleSmall)
                            Spacer(Modifier.height(10.dp))
                            GroupedBarChart2D(
                                items = s.monthlyTrend.takeLast(6).map {
                                    Triple(it.label, it.revenue, it.cogs + it.opex)
                                },
                                seriesALabel = "Pendapatan",
                                seriesBLabel = "Total Biaya",
                                seriesAColor = MaterialTheme.colorScheme.primary,
                                seriesBColor = biz.navyBrand,
                                currencyCode = cur
                            )
                            Spacer(Modifier.height(14.dp))
                            HorizontalDivider()
                            Spacer(Modifier.height(12.dp))
                            Text("Ringkasan Arus Kas per Aktivitas", style = MaterialTheme.typography.titleSmall)
                            Spacer(Modifier.height(8.dp))
                            GroupedBarChart2D(
                                items = listOf(
                                    Triple("Operasi", s.operatingCashFlow, s.netProfit),
                                    Triple("Investasi", s.investingCashFlow, 0.0),
                                    Triple("Pendanaan", s.financingCashFlow, 0.0),
                                    Triple("Kas Bersih", s.netCashFlow, s.workingCapital)
                                ),
                                seriesALabel = "Arus Kas",
                                seriesBLabel = "Laba / Modal Kerja",
                                seriesAColor = biz.success,
                                seriesBColor = MaterialTheme.colorScheme.primary,
                                currencyCode = cur
                            )
                        }
                        2 -> {
                            Text("Budget vs Actual Performance", style = MaterialTheme.typography.titleSmall)
                            Spacer(Modifier.height(10.dp))
                            GroupedBarChart2D(
                                items = listOf(
                                    Triple("Pendapatan", s.totalRevenue, s.budgetRevenueTarget),
                                    Triple("Laba Bersih", s.netProfit, state.profile.monthlyProfitTarget * maxOf(1, s.monthlyTrend.size))
                                ),
                                seriesALabel = "Aktual",
                                seriesBLabel = "Target Anggaran",
                                seriesAColor = MaterialTheme.colorScheme.primary,
                                seriesBColor = biz.skyAccent,
                                currencyCode = cur
                            )
                            Spacer(Modifier.height(10.dp))
                            val pct = ((s.budgetAchievementPct ?: 0.0) / 100.0).toFloat().coerceIn(0f, 1f)
                            Text(
                                "Realisasi Target Pendapatan: ${s.budgetAchievementPct?.let { CurrencyFormatter.formatPercent(it) } ?: "N/A"}",
                                style = MaterialTheme.typography.labelMedium
                            )
                            Spacer(Modifier.height(6.dp))
                            LinearProgressIndicator(
                                progress = { pct },
                                modifier = Modifier.fillMaxWidth().height(9.dp).clip(RoundedCornerShape(50))
                            )
                        }
                        else -> {
                            Text("Komposisi Pengeluaran (Expense Breakdown)", style = MaterialTheme.typography.titleSmall)
                            Spacer(Modifier.height(10.dp))
                            ExpenseBreakdownBars(items = s.expenseBreakdown, currencyCode = cur)
                            Spacer(Modifier.height(16.dp))
                            HorizontalDivider()
                            Spacer(Modifier.height(12.dp))
                            Text("Produk Unggulan (Top Performing Products)", style = MaterialTheme.typography.titleSmall)
                            Spacer(Modifier.height(10.dp))
                            TopProductsBars(products = s.topProducts, currencyCode = cur)
                        }
                    }
                }
            }
        }

        // 6. AI Strategic Insights Panel
        item {
            SectionHeader(
                title = "AI Strategic Insights",
                subtitle = "Masalah mendesak, peluang, risiko, penghematan & prioritas aksi",
                icon = Icons.Rounded.AutoAwesome,
                trailing = {
                    Button(
                        onClick = { viewModel.refreshDashboardInsights() },
                        enabled = !state.isGeneratingInsights,
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                        modifier = Modifier.testTag("refresh_ai_insights_button")
                    ) {
                        if (state.isGeneratingInsights) {
                            CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp, color = MaterialTheme.colorScheme.onPrimary)
                        } else {
                            Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                        }
                        Spacer(Modifier.width(6.dp))
                        Text(if (state.isGeneratingInsights) "Menganalisis..." else "Analisis AI", style = MaterialTheme.typography.labelMedium)
                    }
                }
            )
        }

        item {
            GlassCard(modifier = Modifier.fillMaxWidth()) {
                if (state.insightsError != null) {
                    ErrorBannerCard(
                        message = state.insightsError,
                        onRetry = { viewModel.refreshDashboardInsights() }
                    )
                    Spacer(Modifier.height(8.dp))
                }
                if (state.isGeneratingInsights) {
                    ShimmerSkeletonCard(height = 130.dp)
                } else if (state.dashboardInsights.isNotBlank()) {
                    Text(
                        text = state.dashboardInsights,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Spacer(Modifier.height(12.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(
                            onClick = {
                                viewModel.convertRecommendationToActionPlan(
                                    title = "Eksekusi Prioritas AI Strategic Insights",
                                    detail = state.dashboardInsights.take(1200),
                                    sourceModule = "Dashboard AI Insights"
                                )
                            },
                            modifier = Modifier.testTag("insights_to_action_plan_button")
                        ) {
                            Icon(Icons.Rounded.AddTask, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Jadikan Action Plan")
                        }
                        TextButton(onClick = { onNavigate(AppModule.AI_CONSULTANT) }) {
                            Text("Diskusikan di AI Consultant →")
                        }
                    }
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = "Tekan tombol \"Analisis AI\" untuk mendapatkan diagnosis strategis mendalam dari Gemini berdasarkan angka keuangan aktual Anda.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        s.healthDiagnostic.priorityRecommendations.forEach { rec ->
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Icon(Icons.Rounded.Bolt, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
                                Text(rec, style = MaterialTheme.typography.bodySmall)
                            }
                        }
                    }
                }
            }
        }

        // Quick Module Shortcuts
        item {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                GlassCard(
                    onClick = { onNavigate(AppModule.DOCUMENT_INTELLIGENCE) },
                    modifier = Modifier.weight(1f).testTag("quick_nav_documents"),
                    contentPadding = PaddingValues(14.dp)
                ) {
                    Icon(Icons.Rounded.Insights, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    Spacer(Modifier.height(6.dp))
                    Text("Analisis Dokumen", style = MaterialTheme.typography.titleSmall)
                    Text("${state.documents.size} dokumen terindeks", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                GlassCard(
                    onClick = { onNavigate(AppModule.BUSINESS_SIMULATOR) },
                    modifier = Modifier.weight(1f).testTag("quick_nav_simulator"),
                    contentPadding = PaddingValues(14.dp)
                ) {
                    Icon(Icons.Rounded.TrendingUp, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    Spacer(Modifier.height(6.dp))
                    Text("Business Simulator", style = MaterialTheme.typography.titleSmall)
                    Text("3 skenario real-time", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }

        item { Spacer(Modifier.height(24.dp)) }
    }

    // KPI Detail Dialog
    selectedKpi?.let { kpi ->
        AlertDialog(
            onDismissRequest = { selectedKpi = null },
            icon = { Icon(Icons.Rounded.AccountBalanceWallet, contentDescription = null, tint = MaterialTheme.colorScheme.primary) },
            title = { Text(kpi.title, style = MaterialTheme.typography.titleLarge) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(kpi.primaryValue, style = MaterialTheme.typography.headlineMedium, color = MaterialTheme.colorScheme.primary)
                    StatusPill(text = kpi.statusText, status = kpi.status)
                    Surface(shape = RoundedCornerShape(12.dp), color = MaterialTheme.colorScheme.primaryContainer) {
                        Text(
                            text = "Rumus: ${kpi.formula}",
                            style = MaterialTheme.typography.labelMedium,
                            modifier = Modifier.padding(10.dp)
                        )
                    }
                    Text(kpi.explanation, style = MaterialTheme.typography.bodyMedium)
                }
            },
            confirmButton = {
                Button(onClick = {
                    val dest = kpi.targetModule
                    selectedKpi = null
                    onNavigate(dest)
                }) {
                    Text("Buka Rincian")
                }
            },
            dismissButton = {
                TextButton(onClick = { selectedKpi = null }) { Text("Tutup") }
            }
        )
    }

    // Business Health 7-Pillar Dialog
    if (showHealthDetail) {
        val h = s.healthDiagnostic
        AlertDialog(
            onDismissRequest = { showHealthDetail = false },
            title = { Text("Diagnosis Kesehatan Bisnis (${h.totalScore}/100)") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    StatusPill(text = h.category, status = h.status)
                    Text(h.methodologyNote, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    HorizontalDivider()
                    if (!h.canAssess) {
                        Text("Data yang dibutuhkan:", style = MaterialTheme.typography.titleSmall)
                        h.missingDataRequirements.forEach { Text("• $it", style = MaterialTheme.typography.bodySmall) }
                    } else {
                        h.pillars.forEach { p ->
                            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                    Text("${p.name} (${p.weightPct}%)", style = MaterialTheme.typography.labelLarge)
                                    Text("${p.score.toInt()}/100", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                                }
                                Text(p.explanation, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                }
            },
            confirmButton = {
                Button(onClick = { showHealthDetail = false }) { Text("Mengerti") }
            }
        )
    }
}
