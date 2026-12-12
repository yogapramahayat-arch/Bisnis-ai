package com.example.domain

import com.example.core.CurrencyFormatter
import com.example.data.model.ActionPlanItem
import com.example.data.model.ActionStatus
import com.example.data.model.CashFlowCategory
import com.example.data.model.FinancialTransaction
import com.example.data.model.InventoryItem
import com.example.data.model.SimulatorScenario
import com.example.data.model.TimePeriodFilter
import com.example.data.model.TransactionType
import com.example.data.model.WorkspaceProfile
import java.util.Calendar
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt

data class FinancialRatioDetail(
    val id: String,
    val name: String,
    val valueDisplay: String,
    val rawValue: Double?,
    val formula: String,
    val sourceDataNote: String,
    val assumption: String,
    val status: RatioStatus,
    val benchmark: String
)

enum class RatioStatus { GOOD, WARNING, DANGER, NEUTRAL }

data class MonthlyPoint(
    val label: String,
    val yearMonthKey: Int,
    val revenue: Double,
    val cogs: Double,
    val opex: Double,
    val netProfit: Double,
    val cashFlow: Double,
    val isForecast: Boolean = false
)

data class CategoryBreakdown(
    val category: String,
    val amount: Double,
    val percentage: Double
)

data class ProductPerformance(
    val name: String,
    val revenue: Double,
    val estimatedProfit: Double,
    val marginPct: Double,
    val unitsSold: Long
)

data class HealthPillarScore(
    val name: String,
    val weightPct: Int,
    val score: Double, // 0..100
    val benchmark: String,
    val explanation: String,
    val status: RatioStatus
)

data class BusinessHealthDiagnostic(
    val canAssess: Boolean,
    val totalScore: Int,
    val category: String,
    val status: RatioStatus,
    val missingDataRequirements: List<String>,
    val pillars: List<HealthPillarScore>,
    val riskIndicators: List<String>,
    val priorityRecommendations: List<String>,
    val methodologyNote: String
)

data class FinancialSummary(
    val hasData: Boolean,
    val totalRevenue: Double,
    val totalCogs: Double,
    val grossProfit: Double,
    val totalOpex: Double,
    val totalExpenses: Double,
    val netProfit: Double,
    val operatingCashFlow: Double,
    val investingCashFlow: Double,
    val financingCashFlow: Double,
    val netCashFlow: Double,
    val totalAssets: Double,
    val currentAssets: Double,
    val totalLiabilities: Double,
    val currentLiabilities: Double,
    val totalEquity: Double,
    val totalReceivables: Double,
    val unpaidReceivables: Double,
    val totalPayables: Double,
    val unpaidPayables: Double,
    val grossProfitMarginPct: Double?,
    val netProfitMarginPct: Double?,
    val salesGrowthPct: Double?,
    val roiPct: Double?,
    val roaPct: Double?,
    val roePct: Double?,
    val breakEvenRevenue: Double?,
    val currentRatio: Double?,
    val debtToEquityRatio: Double?,
    val workingCapital: Double,
    val paybackPeriodMonths: Double?,
    val npv12Months: Double?,
    val irrAnnualPct: Double?,
    val budgetRevenueTarget: Double,
    val budgetAchievementPct: Double?,
    val actionPlanCompletionPct: Double,
    val ratios: List<FinancialRatioDetail>,
    val monthlyTrend: List<MonthlyPoint>,
    val forecastTrend: List<MonthlyPoint>,
    val expenseBreakdown: List<CategoryBreakdown>,
    val topProducts: List<ProductPerformance>,
    val healthDiagnostic: BusinessHealthDiagnostic
)

data class SimulatorInput(
    val sellingPrice: Double = 125_000.0,
    val monthlyVolume: Double = 1_600.0,
    val materialCostPerUnit: Double = 62_000.0,
    val monthlyOpex: Double = 48_000_000.0,
    val employeeCount: Int = 8,
    val avgSalaryPerEmployee: Double = 4_500_000.0,
    val marketingBudget: Double = 14_000_000.0,
    val initialCapital: Double = 250_000_000.0,
    val monthlyGrowthPct: Double = 6.0,
    val branchCount: Int = 1,
    val scenario: SimulatorScenario = SimulatorScenario.MODERAT
)

data class SimulatorResult(
    val estimatedMonthlyRevenue: Double,
    val estimatedMonthlyCogs: Double,
    val estimatedMonthlyOpexTotal: Double,
    val estimatedMonthlyNetProfit: Double,
    val estimatedMonthlyCashFlow: Double,
    val netMarginPct: Double,
    val breakEvenUnits: Double?,
    val breakEvenRevenue: Double?,
    val requiredCapital: Double,
    val paybackMonths: Double?,
    val riskLevel: String,
    val riskStatus: RatioStatus,
    val riskReason: String,
    val projection6Months: List<MonthlyPoint>
)

object FinancialEngine {

    fun filterByPeriod(
        transactions: List<FinancialTransaction>,
        filter: TimePeriodFilter,
        nowMs: Long = System.currentTimeMillis()
    ): List<FinancialTransaction> {
        val days = filter.daysBack ?: return transactions
        val cutoff = nowMs - (days * 86_400_000L)
        return transactions.filter { it.dateEpochMs >= cutoff }
    }

    fun computeSummary(
        allTransactions: List<FinancialTransaction>,
        inventory: List<InventoryItem>,
        actionPlans: List<ActionPlanItem>,
        profile: WorkspaceProfile,
        periodFilter: TimePeriodFilter = TimePeriodFilter.ALL
    ): FinancialSummary {
        val txs = filterByPeriod(allTransactions, periodFilter)
        val hasData = txs.isNotEmpty() || inventory.isNotEmpty()
        val currency = profile.currencyCode

        var totalRevenue = 0.0
        var totalCogs = 0.0
        var totalOpex = 0.0
        var totalCapital = 0.0
        var totalFixedAssets = 0.0
        var totalLoans = 0.0
        var totalReceivables = 0.0
        var unpaidReceivables = 0.0
        var totalPayables = 0.0
        var unpaidPayables = 0.0

        var operatingIn = 0.0
        var operatingOut = 0.0
        var investingCash = 0.0
        var financingCash = 0.0

        val expenseByCategory = linkedMapOf<String, Double>()
        val productRevenueMap = linkedMapOf<String, Double>()

        for (tx in txs) {
            val amount = max(0.0, tx.amount)
            val type = TransactionType.safeValueOf(tx.type)
            val cfCat = CashFlowCategory.safeValueOf(tx.cashFlowCategory)

            when (type) {
                TransactionType.REVENUE -> {
                    totalRevenue += amount
                    if (tx.settled && cfCat != CashFlowCategory.NON_CASH) operatingIn += amount
                    val prod = tx.productName?.takeIf { it.isNotBlank() } ?: tx.category
                    productRevenueMap[prod] = (productRevenueMap[prod] ?: 0.0) + amount
                }
                TransactionType.COGS -> {
                    totalCogs += amount
                    expenseByCategory["HPP: ${tx.category}"] =
                        (expenseByCategory["HPP: ${tx.category}"] ?: 0.0) + amount
                    if (tx.settled && cfCat != CashFlowCategory.NON_CASH) operatingOut += amount
                }
                TransactionType.OPEX -> {
                    totalOpex += amount
                    expenseByCategory[tx.category] =
                        (expenseByCategory[tx.category] ?: 0.0) + amount
                    if (tx.settled && cfCat != CashFlowCategory.NON_CASH) operatingOut += amount
                }
                TransactionType.CAPITAL -> {
                    totalCapital += amount
                    if (cfCat != CashFlowCategory.NON_CASH) financingCash += amount
                }
                TransactionType.ASSET -> {
                    totalFixedAssets += amount
                    if (cfCat != CashFlowCategory.NON_CASH) investingCash -= amount
                }
                TransactionType.LIABILITY -> {
                    totalLoans += amount
                    if (cfCat != CashFlowCategory.NON_CASH) financingCash += amount
                }
                TransactionType.RECEIVABLE -> {
                    totalReceivables += amount
                    if (!tx.settled) unpaidReceivables += amount else operatingIn += amount
                }
                TransactionType.PAYABLE -> {
                    totalPayables += amount
                    if (!tx.settled) unpaidPayables += amount else operatingOut += amount
                }
            }
        }

        val grossProfit = totalRevenue - totalCogs
        val totalExpenses = totalCogs + totalOpex
        val netProfit = grossProfit - totalOpex
        val operatingCashFlow = operatingIn - operatingOut
        val netCashFlow = operatingCashFlow + investingCash + financingCash

        val inventoryValue = inventory.sumOf { it.costPrice * it.stockQty }
        val cashOnHand = max(0.0, netCashFlow)
        val currentAssets = cashOnHand + unpaidReceivables + inventoryValue
        val totalAssets = currentAssets + totalFixedAssets
        val currentLiabilities = unpaidPayables + (totalLoans * 0.25)
        val totalLiabilities = unpaidPayables + totalLoans
        val totalEquity = max(0.0, totalCapital + netProfit)
        val workingCapital = currentAssets - currentLiabilities

        val gpm = safeDivPct(grossProfit, totalRevenue)
        val npm = safeDivPct(netProfit, totalRevenue)
        val investedCapital = max(totalCapital, totalFixedAssets)
        val roi = safeDivPct(netProfit, investedCapital)
        val roa = safeDivPct(netProfit, totalAssets)
        val roe = safeDivPct(netProfit, totalEquity)
        val currentRatio = safeDiv(currentAssets, currentLiabilities)
        val der = safeDiv(totalLiabilities, totalEquity)

        // Break Even Point (Revenue) = Fixed Costs (OpEx) / Gross Profit Margin Ratio
        val gpmRatio = safeDiv(grossProfit, totalRevenue)
        val bepRevenue = if (gpmRatio != null && gpmRatio > 0.01 && totalOpex > 0.0) {
            totalOpex / gpmRatio
        } else null

        val monthlyPoints = buildMonthlyTrend(txs)
        val salesGrowth = computeSalesGrowthPct(monthlyPoints)
        val forecastPoints = buildForecast(monthlyPoints, 4)

        val avgMonthlyNetCash = if (monthlyPoints.isNotEmpty()) {
            monthlyPoints.map { it.cashFlow }.average()
        } else netCashFlow

        val paybackMonths = if (investedCapital > 0.0 && avgMonthlyNetCash > 0.0) {
            investedCapital / avgMonthlyNetCash
        } else null

        // NPV (12-month horizon at 10% annual discount rate)
        val npv12 = if (investedCapital > 0.0 && monthlyPoints.isNotEmpty()) {
            val monthlyRate = 0.10 / 12.0
            var pv = -investedCapital
            for (m in 1..12) {
                pv += avgMonthlyNetCash / (1.0 + monthlyRate).pow(m)
            }
            pv
        } else null

        // IRR (annualized via Newton-Raphson on 12-month cashflows)
        val irrAnnual = if (investedCapital > 0.0 && avgMonthlyNetCash > 0.0) {
            computeAnnualIrr(investedCapital, avgMonthlyNetCash, 12)
        } else null

        val monthsSpan = max(1, monthlyPoints.size)
        val budgetTargetForPeriod = profile.monthlyRevenueTarget * monthsSpan
        val budgetAchPct = safeDivPct(totalRevenue, budgetTargetForPeriod)

        val actionPlanCompletion = if (actionPlans.isEmpty()) 0.0 else {
            actionPlans.map {
                if (ActionStatus.safeValueOf(it.status) == ActionStatus.SELESAI) 100.0
                else it.progressPercent.toDouble()
            }.average()
        }

        val expenseBreakdown = expenseByCategory.entries
            .sortedByDescending { it.value }
            .take(6)
            .map { (cat, amt) ->
                CategoryBreakdown(
                    category = cat,
                    amount = amt,
                    percentage = if (totalExpenses > 0.0) (amt / totalExpenses) * 100.0 else 0.0
                )
            }

        val topProducts = buildTopProducts(inventory, productRevenueMap, gpm ?: 25.0)

        val ratios = listOf(
            FinancialRatioDetail(
                id = "gpm",
                name = "Gross Profit Margin (GPM)",
                valueDisplay = gpm?.let { CurrencyFormatter.formatPercent(it) } ?: "N/A",
                rawValue = gpm,
                formula = "(Pendapatan − HPP) ÷ Pendapatan × 100%",
                sourceDataNote = "Pendapatan ${CurrencyFormatter.formatCompact(totalRevenue, currency)}, HPP ${CurrencyFormatter.formatCompact(totalCogs, currency)}",
                assumption = "Hanya transaksi tipe REVENUE dan COGS (bukan modal/aset).",
                status = when {
                    gpm == null -> RatioStatus.NEUTRAL
                    gpm >= 35.0 -> RatioStatus.GOOD
                    gpm >= 20.0 -> RatioStatus.WARNING
                    else -> RatioStatus.DANGER
                },
                benchmark = "Sehat ≥ 35% (Retail/UMKM ≥ 25%)"
            ),
            FinancialRatioDetail(
                id = "npm",
                name = "Net Profit Margin (NPM)",
                valueDisplay = npm?.let { CurrencyFormatter.formatPercent(it) } ?: "N/A",
                rawValue = npm,
                formula = "Laba Bersih ÷ Pendapatan × 100%",
                sourceDataNote = "Laba Bersih ${CurrencyFormatter.formatCompact(netProfit, currency)}",
                assumption = "Laba sebelum pajak; pengeluaran modal/aset dipisahkan dari Laba Rugi.",
                status = when {
                    npm == null -> RatioStatus.NEUTRAL
                    npm >= 15.0 -> RatioStatus.GOOD
                    npm >= 5.0 -> RatioStatus.WARNING
                    else -> RatioStatus.DANGER
                },
                benchmark = "Sehat ≥ 15% | Perhatian 5–14%"
            ),
            FinancialRatioDetail(
                id = "roi",
                name = "Return on Investment (ROI)",
                valueDisplay = roi?.let { CurrencyFormatter.formatPercent(it) } ?: "N/A",
                rawValue = roi,
                formula = "Laba Bersih ÷ Modal/Investasi × 100%",
                sourceDataNote = "Basis investasi ${CurrencyFormatter.formatCompact(investedCapital, currency)}",
                assumption = "Menggunakan nilai terbesar antara Modal disetor dan Aset investasi.",
                status = when {
                    roi == null -> RatioStatus.NEUTRAL
                    roi >= 20.0 -> RatioStatus.GOOD
                    roi >= 8.0 -> RatioStatus.WARNING
                    else -> RatioStatus.DANGER
                },
                benchmark = "Target ≥ 20% per periode"
            ),
            FinancialRatioDetail(
                id = "roa",
                name = "Return on Assets (ROA)",
                valueDisplay = roa?.let { CurrencyFormatter.formatPercent(it) } ?: "N/A",
                rawValue = roa,
                formula = "Laba Bersih ÷ Total Aset × 100%",
                sourceDataNote = "Total Aset ${CurrencyFormatter.formatCompact(totalAssets, currency)} (Kas + Piutang + Stok + Aset Tetap)",
                assumption = "Nilai persediaan dihitung berdasarkan HPP × jumlah stok.",
                status = when {
                    roa == null -> RatioStatus.NEUTRAL
                    roa >= 10.0 -> RatioStatus.GOOD
                    roa >= 4.0 -> RatioStatus.WARNING
                    else -> RatioStatus.DANGER
                },
                benchmark = "Optimal ≥ 10%"
            ),
            FinancialRatioDetail(
                id = "roe",
                name = "Return on Equity (ROE)",
                valueDisplay = roe?.let { CurrencyFormatter.formatPercent(it) } ?: "N/A",
                rawValue = roe,
                formula = "Laba Bersih ÷ Total Ekuitas × 100%",
                sourceDataNote = "Ekuitas ${CurrencyFormatter.formatCompact(totalEquity, currency)}",
                assumption = "Ekuitas = Modal Disetor + Laba Ditahan periode berjalan.",
                status = when {
                    roe == null -> RatioStatus.NEUTRAL
                    roe >= 18.0 -> RatioStatus.GOOD
                    roe >= 8.0 -> RatioStatus.WARNING
                    else -> RatioStatus.DANGER
                },
                benchmark = "Optimal ≥ 18%"
            ),
            FinancialRatioDetail(
                id = "bep",
                name = "Break Even Point (BEP)",
                valueDisplay = bepRevenue?.let { CurrencyFormatter.formatCompact(it, currency) } ?: "N/A",
                rawValue = bepRevenue,
                formula = "Beban Operasional ÷ Rasio Margin Kotor",
                sourceDataNote = "OpEx ${CurrencyFormatter.formatCompact(totalOpex, currency)}, GPM ${gpm?.let { CurrencyFormatter.formatPercent(it) } ?: "N/A"}",
                assumption = "Beban operasional diperlakukan sebagai biaya tetap periode berjalan.",
                status = when {
                    bepRevenue == null -> RatioStatus.NEUTRAL
                    totalRevenue >= bepRevenue * 1.25 -> RatioStatus.GOOD
                    totalRevenue >= bepRevenue -> RatioStatus.WARNING
                    else -> RatioStatus.DANGER
                },
                benchmark = "Pendapatan aktual harus > BEP"
            ),
            FinancialRatioDetail(
                id = "current_ratio",
                name = "Current Ratio (Likuiditas)",
                valueDisplay = currentRatio?.let { CurrencyFormatter.formatRatio(it) } ?: "N/A",
                rawValue = currentRatio,
                formula = "Aset Lancar ÷ Kewajiban Lancar",
                sourceDataNote = "Aset Lancar ${CurrencyFormatter.formatCompact(currentAssets, currency)}, Kewajiban Lancar ${CurrencyFormatter.formatCompact(currentLiabilities, currency)}",
                assumption = "25% pinjaman jangka panjang diasumsikan jatuh tempo < 12 bulan.",
                status = when {
                    currentRatio == null -> RatioStatus.NEUTRAL
                    currentRatio >= 1.5 -> RatioStatus.GOOD
                    currentRatio >= 1.0 -> RatioStatus.WARNING
                    else -> RatioStatus.DANGER
                },
                benchmark = "Sehat 1.5x – 3.0x"
            ),
            FinancialRatioDetail(
                id = "der",
                name = "Debt to Equity Ratio (DER)",
                valueDisplay = der?.let { CurrencyFormatter.formatRatio(it) } ?: "N/A",
                rawValue = der,
                formula = "Total Kewajiban ÷ Total Ekuitas",
                sourceDataNote = "Kewajiban ${CurrencyFormatter.formatCompact(totalLiabilities, currency)}, Ekuitas ${CurrencyFormatter.formatCompact(totalEquity, currency)}",
                assumption = "Mencakup utang usaha belum lunas dan total pinjaman aktif.",
                status = when {
                    der == null -> RatioStatus.NEUTRAL
                    der <= 1.0 -> RatioStatus.GOOD
                    der <= 2.0 -> RatioStatus.WARNING
                    else -> RatioStatus.DANGER
                },
                benchmark = "Aman ≤ 1.0x | Waspada > 2.0x"
            ),
            FinancialRatioDetail(
                id = "wc",
                name = "Working Capital (Modal Kerja)",
                valueDisplay = CurrencyFormatter.formatCompact(workingCapital, currency),
                rawValue = workingCapital,
                formula = "Aset Lancar − Kewajiban Lancar",
                sourceDataNote = "Kas + Piutang + Stok − Utang Lancar",
                assumption = "Modal kerja positif menjamin kelancaran operasi harian.",
                status = if (workingCapital > 0) RatioStatus.GOOD else if (workingCapital == 0.0) RatioStatus.WARNING else RatioStatus.DANGER,
                benchmark = "Harus bernilai positif (> 0)"
            ),
            FinancialRatioDetail(
                id = "payback",
                name = "Payback Period",
                valueDisplay = paybackMonths?.let { "${CurrencyFormatter.formatRatio(it, " bln")}" } ?: "N/A",
                rawValue = paybackMonths,
                formula = "Investasi Awal ÷ Rata-rata Arus Kas Bulanan",
                sourceDataNote = "Arus kas rata-rata ${CurrencyFormatter.formatCompact(avgMonthlyNetCash, currency)}/bln",
                assumption = "Membutuhkan arus kas bulanan positif dan catatan modal/investasi.",
                status = when {
                    paybackMonths == null -> RatioStatus.NEUTRAL
                    paybackMonths <= 18.0 -> RatioStatus.GOOD
                    paybackMonths <= 36.0 -> RatioStatus.WARNING
                    else -> RatioStatus.DANGER
                },
                benchmark = "Cepat ≤ 18 bulan"
            ),
            FinancialRatioDetail(
                id = "npv",
                name = "Net Present Value (NPV 12 Bln)",
                valueDisplay = npv12?.let { CurrencyFormatter.formatCompact(it, currency) } ?: "N/A",
                rawValue = npv12,
                formula = "Σ [CF_t ÷ (1 + r)^t] − Investasi Awal",
                sourceDataNote = "Tingkat diskonto 10%/tahun, horizon 12 bulan",
                assumption = "Proyeksi arus kas stabil sebesar rata-rata historis.",
                status = when {
                    npv12 == null -> RatioStatus.NEUTRAL
                    npv12 > 0.0 -> RatioStatus.GOOD
                    else -> RatioStatus.DANGER
                },
                benchmark = "Layak jika NPV > 0"
            ),
            FinancialRatioDetail(
                id = "irr",
                name = "Internal Rate of Return (IRR)",
                valueDisplay = irrAnnual?.let { CurrencyFormatter.formatPercent(it) } ?: "N/A",
                rawValue = irrAnnual,
                formula = "Tingkat diskonto (tahunan) di mana NPV = 0",
                sourceDataNote = "Dihitung numerik (Newton-Raphson) 12 periode",
                assumption = "Bandingkan dengan biaya modal (WACC/bunga pinjaman ~10–12%).",
                status = when {
                    irrAnnual == null -> RatioStatus.NEUTRAL
                    irrAnnual >= 15.0 -> RatioStatus.GOOD
                    irrAnnual >= 10.0 -> RatioStatus.WARNING
                    else -> RatioStatus.DANGER
                },
                benchmark = "Layak jika IRR > 12%"
            )
        )

        val healthDiagnostic = evaluateBusinessHealth(
            totalRevenue = totalRevenue,
            totalExpenses = totalExpenses,
            netProfit = netProfit,
            gpm = gpm,
            npm = npm,
            currentRatio = currentRatio,
            salesGrowth = salesGrowth,
            operatingCashFlow = operatingCashFlow,
            der = der,
            unpaidReceivables = unpaidReceivables,
            inventory = inventory,
            txCount = txs.size
        )

        return FinancialSummary(
            hasData = hasData,
            totalRevenue = totalRevenue,
            totalCogs = totalCogs,
            grossProfit = grossProfit,
            totalOpex = totalOpex,
            totalExpenses = totalExpenses,
            netProfit = netProfit,
            operatingCashFlow = operatingCashFlow,
            investingCashFlow = investingCash,
            financingCashFlow = financingCash,
            netCashFlow = netCashFlow,
            totalAssets = totalAssets,
            currentAssets = currentAssets,
            totalLiabilities = totalLiabilities,
            currentLiabilities = currentLiabilities,
            totalEquity = totalEquity,
            totalReceivables = totalReceivables,
            unpaidReceivables = unpaidReceivables,
            totalPayables = totalPayables,
            unpaidPayables = unpaidPayables,
            grossProfitMarginPct = gpm,
            netProfitMarginPct = npm,
            salesGrowthPct = salesGrowth,
            roiPct = roi,
            roaPct = roa,
            roePct = roe,
            breakEvenRevenue = bepRevenue,
            currentRatio = currentRatio,
            debtToEquityRatio = der,
            workingCapital = workingCapital,
            paybackPeriodMonths = paybackMonths,
            npv12Months = npv12,
            irrAnnualPct = irrAnnual,
            budgetRevenueTarget = budgetTargetForPeriod,
            budgetAchievementPct = budgetAchPct,
            actionPlanCompletionPct = actionPlanCompletion,
            ratios = ratios,
            monthlyTrend = monthlyPoints,
            forecastTrend = forecastPoints,
            expenseBreakdown = expenseBreakdown,
            topProducts = topProducts,
            healthDiagnostic = healthDiagnostic
        )
    }

    private fun evaluateBusinessHealth(
        totalRevenue: Double,
        totalExpenses: Double,
        netProfit: Double,
        gpm: Double?,
        npm: Double?,
        currentRatio: Double?,
        salesGrowth: Double?,
        operatingCashFlow: Double,
        der: Double?,
        unpaidReceivables: Double,
        inventory: List<InventoryItem>,
        txCount: Int
    ): BusinessHealthDiagnostic {
        val missing = mutableListOf<String>()
        if (txCount < 2) missing.add("Minimal 2 transaksi keuangan (pendapatan & biaya)")
        if (totalRevenue <= 0.0) missing.add("Data pendapatan (REVENUE) belum tersedia")
        if (totalExpenses <= 0.0) missing.add("Data beban operasional atau HPP belum tersedia")

        if (missing.isNotEmpty()) {
            return BusinessHealthDiagnostic(
                canAssess = false,
                totalScore = 0,
                category = "Belum Dapat Dinilai",
                status = RatioStatus.NEUTRAL,
                missingDataRequirements = missing,
                pillars = emptyList(),
                riskIndicators = listOf("Data historis belum memadai untuk diagnosis kesehatan bisnis."),
                priorityRecommendations = listOf(
                    "Tambahkan transaksi pendapatan dan pengeluaran di modul Financial Management, atau unggah laporan Excel/CSV di Document Intelligence.",
                    "Atau aktifkan Data Demo berlabel dari Dashboard untuk melihat simulasi diagnosis lengkap."
                ),
                methodologyNote = "Skor 0–100 dihitung dari 7 pilar berbobot: Profitabilitas (25%), Likuiditas (15%), Pertumbuhan (15%), Efisiensi Operasional (15%), Stabilitas Arus Kas (15%), Tingkat Utang (10%), Kondisi Pelanggan & Produk (5%)."
            )
        }

        // 1. Profitabilitas (25%)
        val profScore = when {
            (npm ?: 0.0) >= 20.0 -> 95.0
            (npm ?: 0.0) >= 12.0 -> 82.0
            (npm ?: 0.0) >= 5.0 -> 65.0
            (npm ?: 0.0) > 0.0 -> 45.0
            else -> 20.0
        }

        // 2. Likuiditas (15%)
        val liqScore = when {
            currentRatio == null -> 75.0 // No current liabilities recorded
            currentRatio >= 2.0 -> 95.0
            currentRatio >= 1.5 -> 82.0
            currentRatio >= 1.0 -> 62.0
            else -> 30.0
        }

        // 3. Pertumbuhan (15%)
        val growthScore = when {
            salesGrowth == null -> 60.0
            salesGrowth >= 15.0 -> 95.0
            salesGrowth >= 5.0 -> 80.0
            salesGrowth >= 0.0 -> 65.0
            salesGrowth >= -10.0 -> 42.0
            else -> 22.0
        }

        // 4. Efisiensi Operasional (15%)
        val expenseRatio = if (totalRevenue > 0.0) (totalExpenses / totalRevenue) * 100.0 else 100.0
        val effScore = when {
            expenseRatio <= 65.0 -> 94.0
            expenseRatio <= 78.0 -> 80.0
            expenseRatio <= 90.0 -> 62.0
            expenseRatio <= 100.0 -> 40.0
            else -> 18.0
        }

        // 5. Stabilitas Arus Kas (15%)
        val cfRatio = if (totalRevenue > 0.0) (operatingCashFlow / totalRevenue) * 100.0 else 0.0
        val cfScore = when {
            cfRatio >= 18.0 -> 94.0
            cfRatio >= 8.0 -> 80.0
            cfRatio > 0.0 -> 64.0
            cfRatio >= -5.0 -> 40.0
            else -> 20.0
        }

        // 6. Tingkat Utang (10%)
        val debtScore = when {
            der == null -> 80.0
            der <= 0.5 -> 95.0
            der <= 1.0 -> 80.0
            der <= 2.0 -> 55.0
            else -> 25.0
        }

        // 7. Kondisi Pelanggan & Produk (5%)
        val receivableRatio = if (totalRevenue > 0.0) (unpaidReceivables / totalRevenue) * 100.0 else 0.0
        val lowStockCount = inventory.count { it.isLowStock }
        val custScore = when {
            receivableRatio <= 10.0 && lowStockCount == 0 -> 90.0
            receivableRatio <= 25.0 && lowStockCount <= 2 -> 74.0
            else -> 48.0
        }

        val pillars = listOf(
            HealthPillarScore(
                name = "Profitabilitas",
                weightPct = 25,
                score = profScore,
                benchmark = "NPM sehat ≥ 15%, GPM ≥ 35%",
                explanation = "NPM saat ini ${npm?.let { CurrencyFormatter.formatPercent(it) } ?: "N/A"} dengan GPM ${gpm?.let { CurrencyFormatter.formatPercent(it) } ?: "N/A"}.",
                status = scoreToStatus(profScore)
            ),
            HealthPillarScore(
                name = "Likuiditas",
                weightPct = 15,
                score = liqScore,
                benchmark = "Current Ratio ideal 1.5x–3.0x",
                explanation = if (currentRatio != null) "Current Ratio ${CurrencyFormatter.formatRatio(currentRatio)} terhadap kewajiban jangka pendek." else "Belum ada kewajiban lancar tercatat; likuiditas kas aman.",
                status = scoreToStatus(liqScore)
            ),
            HealthPillarScore(
                name = "Pertumbuhan",
                weightPct = 15,
                score = growthScore,
                benchmark = "Pertumbuhan bulanan ≥ 5–10%",
                explanation = if (salesGrowth != null) "Tren penjualan berubah ${CurrencyFormatter.formatPercent(salesGrowth, true)} dibanding periode sebelumnya." else "Butuh ≥ 2 bulan data untuk tren pertumbuhan akurat.",
                status = scoreToStatus(growthScore)
            ),
            HealthPillarScore(
                name = "Efisiensi Operasional",
                weightPct = 15,
                score = effScore,
                benchmark = "Rasio biaya terhadap pendapatan ≤ 75%",
                explanation = "Total HPP & beban operasional menyerap ${CurrencyFormatter.formatPercent(expenseRatio)} dari pendapatan.",
                status = scoreToStatus(effScore)
            ),
            HealthPillarScore(
                name = "Stabilitas Arus Kas",
                weightPct = 15,
                score = cfScore,
                benchmark = "Operating Cash Flow ≥ 12% pendapatan",
                explanation = "Arus kas operasi sebesar ${CurrencyFormatter.formatPercent(cfRatio)} dari total pendapatan.",
                status = scoreToStatus(cfScore)
            ),
            HealthPillarScore(
                name = "Tingkat Utang",
                weightPct = 10,
                score = debtScore,
                benchmark = "Debt-to-Equity Ratio aman ≤ 1.0x",
                explanation = if (der != null) "DER saat ini ${CurrencyFormatter.formatRatio(der)}." else "Tidak ada utang berbunga signifikan tercatat.",
                status = scoreToStatus(debtScore)
            ),
            HealthPillarScore(
                name = "Pelanggan & Stok",
                weightPct = 5,
                score = custScore,
                benchmark = "Piutang macet < 10%, stok menipis = 0",
                explanation = "Piutang belum tertagih ${CurrencyFormatter.formatPercent(receivableRatio)} dari omzet; $lowStockCount produk stok menipis.",
                status = scoreToStatus(custScore)
            )
        )

        val weightedTotal = pillars.sumOf { it.score * (it.weightPct / 100.0) }.roundToInt().coerceIn(0, 100)
        val (category, status) = when {
            weightedTotal >= 85 -> "Sangat Sehat" to RatioStatus.GOOD
            weightedTotal >= 70 -> "Sehat" to RatioStatus.GOOD
            weightedTotal >= 55 -> "Perlu Perhatian" to RatioStatus.WARNING
            weightedTotal >= 40 -> "Berisiko" to RatioStatus.WARNING
            else -> "Kritis" to RatioStatus.DANGER
        }

        val risks = mutableListOf<String>()
        val recs = mutableListOf<String>()
        if (netProfit <= 0.0) {
            risks.add("Bisnis mengalami rugi bersih — arus kas berisiko tergerus cepat.")
            recs.add("Audit pos biaya terbesar di Expense Breakdown dan evaluasi ulang harga jual terhadap HPP.")
        }
        if ((npm ?: 0.0) in 0.01..10.0) {
            risks.add("Margin bersih tipis (${CurrencyFormatter.formatPercent(npm ?: 0.0)}), rentan terhadap kenaikan harga bahan baku.")
            recs.add("Naikkan porsi penjualan produk margin tinggi dan negosiasi ulang kontrak pemasok utama.")
        }
        if (operatingCashFlow < 0.0) {
            risks.add("Arus kas operasi negatif — penerimaan kas lebih lambat daripada pengeluaran.")
            recs.add("Percepat penagihan piutang usaha dan terapkan termin pembayaran bertahap pada vendor.")
        }
        if (salesGrowth != null && salesGrowth < 0.0) {
            risks.add("Penjualan turun ${CurrencyFormatter.formatPercent(salesGrowth)} dibanding bulan sebelumnya.")
            recs.add("Gunakan AI Marketing Consultant untuk audit kanal akuisisi dan aktifkan promo retensi pelanggan.")
        }
        if (lowStockCount > 0) {
            risks.add("$lowStockCount produk mendekati habis stok (risiko kehilangan omzet).")
            recs.add("Segera lakukan restock pada produk fast-moving di tab Mode UMKM & Persediaan.")
        }
        if (risks.isEmpty()) {
            risks.add("Tidak ditemukan risiko kritis; pertahankan disiplin arus kas dan cadangan modal kerja.")
        }
        if (recs.isEmpty()) {
            recs.add("Simulasikan ekspansi kapasitas atau cabang baru di Business Simulator dengan target margin terjaga.")
        }

        return BusinessHealthDiagnostic(
            canAssess = true,
            totalScore = weightedTotal,
            category = category,
            status = status,
            missingDataRequirements = emptyList(),
            pillars = pillars,
            riskIndicators = risks,
            priorityRecommendations = recs,
            methodologyNote = "Skor berbobot 0–100 dihitung deterministik: Profitabilitas 25%, Likuiditas 15%, Pertumbuhan 15%, Efisiensi 15%, Arus Kas 15%, Utang 10%, Pelanggan & Stok 5%."
        )
    }

    fun simulate(input: SimulatorInput): SimulatorResult {
        val sc = input.scenario
        val branches = max(1, input.branchCount)
        val effPrice = max(0.0, input.sellingPrice)
        val effVolume = max(0.0, input.monthlyVolume) * branches * sc.revenueMultiplier
        val effMaterial = max(0.0, input.materialCostPerUnit) * sc.costMultiplier

        val monthlyRev = effPrice * effVolume
        val monthlyCogs = effMaterial * effVolume
        val salaryCost = input.employeeCount * max(0.0, input.avgSalaryPerEmployee) * branches
        val fixedOpex = (max(0.0, input.monthlyOpex) * branches + salaryCost + max(0.0, input.marketingBudget) * branches) * sc.costMultiplier
        val netProfit = monthlyRev - monthlyCogs - fixedOpex
        val netMargin = if (monthlyRev > 0.0) (netProfit / monthlyRev) * 100.0 else 0.0
        // Assume 92% cash conversion on revenue and 98% cash outflow on costs
        val monthlyCashFlow = (monthlyRev * 0.92) - ((monthlyCogs + fixedOpex) * 0.98)

        val contribMarginPerUnit = effPrice - effMaterial
        val bepUnits = if (contribMarginPerUnit > 0.0) fixedOpex / contribMarginPerUnit else null
        val bepRevenue = bepUnits?.let { it * effPrice }

        val requiredCapital = max(input.initialCapital * branches, fixedOpex * 2.5)
        val paybackMonths = if (monthlyCashFlow > 0.0) requiredCapital / monthlyCashFlow else null

        val (riskLevel, riskStatus, riskReason) = when {
            netProfit < 0.0 || monthlyCashFlow < 0.0 -> Triple(
                "Tinggi",
                RatioStatus.DANGER,
                "Estimasi laba atau arus kas negatif — perlu penyesuaian harga, volume, atau efisiensi biaya tetap."
            )
            netMargin < 10.0 || (paybackMonths != null && paybackMonths > 24.0) -> Triple(
                "Sedang",
                RatioStatus.WARNING,
                "Margin tipis (${CurrencyFormatter.formatPercent(netMargin)}) atau balik modal > 24 bulan."
            )
            else -> Triple(
                "Rendah",
                RatioStatus.GOOD,
                "Struktur margin sehat (${CurrencyFormatter.formatPercent(netMargin)}) dengan proyeksi arus kas positif."
            )
        }

        val effGrowthRate = (input.monthlyGrowthPct + sc.growthBonusPct) / 100.0
        val projection = (1..6).map { monthIdx ->
            val factor = (1.0 + effGrowthRate).pow(monthIdx - 1).coerceAtLeast(0.2)
            val rev = monthlyRev * factor
            val cogs = monthlyCogs * factor
            val opex = fixedOpex * (1.0 + max(0.0, effGrowthRate * 0.25) * (monthIdx - 1))
            val profit = rev - cogs - opex
            val cf = (rev * 0.92) - ((cogs + opex) * 0.98)
            MonthlyPoint(
                label = "Bln +$monthIdx",
                yearMonthKey = monthIdx,
                revenue = rev,
                cogs = cogs,
                opex = opex,
                netProfit = profit,
                cashFlow = cf,
                isForecast = true
            )
        }

        return SimulatorResult(
            estimatedMonthlyRevenue = monthlyRev,
            estimatedMonthlyCogs = monthlyCogs,
            estimatedMonthlyOpexTotal = fixedOpex,
            estimatedMonthlyNetProfit = netProfit,
            estimatedMonthlyCashFlow = monthlyCashFlow,
            netMarginPct = netMargin,
            breakEvenUnits = bepUnits,
            breakEvenRevenue = bepRevenue,
            requiredCapital = requiredCapital,
            paybackMonths = paybackMonths,
            riskLevel = riskLevel,
            riskStatus = riskStatus,
            riskReason = riskReason,
            projection6Months = projection
        )
    }

    private fun buildMonthlyTrend(txs: List<FinancialTransaction>): List<MonthlyPoint> {
        if (txs.isEmpty()) return emptyList()
        val grouped = sortedMapOf<Int, MutableList<FinancialTransaction>>()
        val cal = Calendar.getInstance()
        for (tx in txs) {
            if (tx.dateEpochMs <= 0L) continue
            cal.timeInMillis = tx.dateEpochMs
            val key = cal.get(Calendar.YEAR) * 100 + (cal.get(Calendar.MONTH) + 1)
            grouped.getOrPut(key) { mutableListOf() }.add(tx)
        }

        return grouped.entries.toList().takeLast(12).map { (ym, list) ->
            var rev = 0.0
            var cogs = 0.0
            var opex = 0.0
            var cf = 0.0
            for (tx in list) {
                val amt = max(0.0, tx.amount)
                when (TransactionType.safeValueOf(tx.type)) {
                    TransactionType.REVENUE -> {
                        rev += amt
                        if (tx.settled) cf += amt
                    }
                    TransactionType.COGS -> {
                        cogs += amt
                        if (tx.settled) cf -= amt
                    }
                    TransactionType.OPEX -> {
                        opex += amt
                        if (tx.settled) cf -= amt
                    }
                    TransactionType.CAPITAL, TransactionType.LIABILITY -> cf += amt
                    TransactionType.ASSET -> cf -= amt
                    TransactionType.RECEIVABLE -> if (tx.settled) cf += amt
                    TransactionType.PAYABLE -> if (tx.settled) cf -= amt
                }
            }
            val repEpoch = list.first().dateEpochMs
            MonthlyPoint(
                label = CurrencyFormatter.formatMonthShort(repEpoch),
                yearMonthKey = ym,
                revenue = rev,
                cogs = cogs,
                opex = opex,
                netProfit = rev - cogs - opex,
                cashFlow = cf,
                isForecast = false
            )
        }
    }

    private fun computeSalesGrowthPct(points: List<MonthlyPoint>): Double? {
        if (points.size < 2) return null
        val prev = points[points.size - 2].revenue
        val curr = points.last().revenue
        if (prev <= 0.0) return null
        return ((curr - prev) / prev) * 100.0
    }

    private fun buildForecast(history: List<MonthlyPoint>, monthsAhead: Int): List<MonthlyPoint> {
        if (history.isEmpty()) return emptyList()
        val n = history.size
        // Simple linear regression slope on revenue & netProfit
        val avgX = (0 until n).average()
        val avgRev = history.map { it.revenue }.average()
        val avgProfit = history.map { it.netProfit }.average()
        val avgCf = history.map { it.cashFlow }.average()
        val denom = (0 until n).sumOf { (it - avgX).pow(2) }
        val revSlope = if (denom > 0.0) {
            (0 until n).sumOf { (it - avgX) * (history[it].revenue - avgRev) } / denom
        } else 0.0
        val profitSlope = if (denom > 0.0) {
            (0 until n).sumOf { (it - avgX) * (history[it].netProfit - avgProfit) } / denom
        } else 0.0

        val lastYm = history.last().yearMonthKey
        return (1..monthsAhead).map { step ->
            val x = (n - 1) + step
            val projRev = max(0.0, avgRev + revSlope * (x - avgX))
            val projProfit = avgProfit + profitSlope * (x - avgX)
            val projCogs = projRev * 0.52
            val projOpex = max(0.0, projRev - projCogs - projProfit)
            MonthlyPoint(
                label = "Proy +$step",
                yearMonthKey = lastYm + step,
                revenue = projRev,
                cogs = projCogs,
                opex = projOpex,
                netProfit = projProfit,
                cashFlow = avgCf + profitSlope * step * 0.9,
                isForecast = true
            )
        }
    }

    private fun buildTopProducts(
        inventory: List<InventoryItem>,
        txProductRev: Map<String, Double>,
        fallbackMarginPct: Double
    ): List<ProductPerformance> {
        if (inventory.isNotEmpty()) {
            return inventory
                .sortedByDescending { it.monthlyRevenue }
                .take(6)
                .map { item ->
                    ProductPerformance(
                        name = item.name,
                        revenue = item.monthlyRevenue,
                        estimatedProfit = item.monthlyProfit,
                        marginPct = item.marginPct,
                        unitsSold = item.monthlyUnitsSold
                    )
                }
        }
        return txProductRev.entries
            .sortedByDescending { it.value }
            .take(6)
            .map { (name, rev) ->
                ProductPerformance(
                    name = name,
                    revenue = rev,
                    estimatedProfit = rev * (fallbackMarginPct / 100.0),
                    marginPct = fallbackMarginPct,
                    unitsSold = 0L
                )
            }
    }

    private fun computeAnnualIrr(investment: Double, monthlyCf: Double, periods: Int): Double? {
        if (investment <= 0.0 || monthlyCf <= 0.0) return null
        if (monthlyCf * periods <= investment) {
            // Negative IRR approximation
            return ((monthlyCf * periods - investment) / investment) * 100.0
        }
        var rate = 0.03
        repeat(30) {
            var f = -investment
            var df = 0.0
            for (t in 1..periods) {
                val denom = (1.0 + rate).pow(t)
                f += monthlyCf / denom
                df -= (t * monthlyCf) / (denom * (1.0 + rate))
            }
            if (abs(df) < 1e-9) return@repeat
            val next = rate - f / df
            if (abs(next - rate) < 1e-6) {
                rate = next
                return@repeat
            }
            rate = next.coerceIn(-0.9, 5.0)
        }
        val annual = ((1.0 + rate).pow(12) - 1.0) * 100.0
        return if (annual.isFinite()) min(annual, 999.0) else null
    }

    private fun safeDiv(num: Double, den: Double): Double? =
        if (abs(den) < 1e-9) null else num / den

    private fun safeDivPct(num: Double, den: Double): Double? =
        if (abs(den) < 1e-9) null else (num / den) * 100.0

    private fun scoreToStatus(score: Double): RatioStatus = when {
        score >= 75.0 -> RatioStatus.GOOD
        score >= 50.0 -> RatioStatus.WARNING
        else -> RatioStatus.DANGER
    }
}
