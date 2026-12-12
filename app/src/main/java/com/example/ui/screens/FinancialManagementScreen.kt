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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccountBalance
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Calculate
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Inventory2
import androidx.compose.material.icons.rounded.MonitorHeart
import androidx.compose.material.icons.rounded.ReceiptLong
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Storefront
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.ScrollableTabRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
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
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.core.CurrencyFormatter
import com.example.data.model.CashFlowCategory
import com.example.data.model.FinancialTransaction
import com.example.data.model.InventoryItem
import com.example.data.model.TransactionType
import com.example.domain.FinancialRatioDetail
import com.example.domain.RatioStatus
import com.example.ui.WorkspaceUiState
import com.example.ui.WorkspaceViewModel
import com.example.ui.components.BusinessHealthGauge
import com.example.ui.components.ConfirmDeleteDialog
import com.example.ui.components.GlassCard
import com.example.ui.components.Hero3DBanner
import com.example.ui.components.SectionHeader
import com.example.ui.components.StatusPill
import com.example.ui.theme.LocalBizColors
import kotlin.math.max

@Composable
fun FinancialManagementScreen(
    state: WorkspaceUiState,
    viewModel: WorkspaceViewModel
) {
    val cur = state.profile.currencyCode
    val summary = state.summary
    val biz = LocalBizColors.current

    var selectedTab by remember { mutableIntStateOf(if (state.profile.activeMode == "UMKM") 3 else 0) }
    LaunchedEffect(state.profile.activeMode) {
        if (state.profile.activeMode == "UMKM") {
            selectedTab = 3
        }
    }

    var searchTx by remember { mutableStateOf("") }
    var selectedTxTypeFilter by remember { mutableStateOf<TransactionType?>(null) }
    var editingTx by remember { mutableStateOf<FinancialTransaction?>(null) }
    var showTxDialog by remember { mutableStateOf(false) }
    var presetTxType by remember { mutableStateOf(TransactionType.REVENUE) }
    var txToDelete by remember { mutableStateOf<FinancialTransaction?>(null) }

    var editingItem by remember { mutableStateOf<InventoryItem?>(null) }
    var showInventoryDialog by remember { mutableStateOf(false) }
    var itemToDelete by remember { mutableStateOf<InventoryItem?>(null) }

    // UMKM HPP & Margin Calculator state
    var calcCostPrice by remember { mutableStateOf("45000") }
    var calcPackaging by remember { mutableStateOf("5000") }
    var calcOverhead by remember { mutableStateOf("6000") }
    var calcTargetMargin by remember { mutableStateOf("35") }
    var calcMonthlyQty by remember { mutableStateOf("250") }

    val tabs = listOf(
        "Laporan Keuangan",
        "12 Rasio & Kesehatan",
        "Transaksi & Piutang",
        "Mode UMKM & Retail"
    )

    Column(modifier = Modifier.fillMaxSize()) {
        ScrollableTabRow(
            selectedTabIndex = selectedTab,
            containerColor = MaterialTheme.colorScheme.surface,
            edgePadding = 12.dp
        ) {
            tabs.forEachIndexed { idx, title ->
                Tab(
                    selected = selectedTab == idx,
                    onClick = { selectedTab = idx },
                    modifier = Modifier.testTag("finance_tab_$idx"),
                    text = { Text(title, maxLines = 1, overflow = TextOverflow.Ellipsis) }
                )
            }
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // ================= TAB 0: LAPORAN KEUANGAN (P&L, NERACA, ARUS KAS) =================
            if (selectedTab == 0) {
                item {
                    Hero3DBanner(
                        title = "Laporan Keuangan Terintegrasi",
                        subtitle = "Laba Rugi, Neraca, dan Arus Kas otomatis dihitung deterministik dari transaksi aktual (bukan tebakan AI).",
                        badge = "FINANCIAL INTELLIGENCE",
                        imageRes = R.drawable.img_financial_analytics_3d_1797087420131,
                        action = {
                            Button(
                                onClick = {
                                    editingTx = null
                                    presetTxType = TransactionType.REVENUE
                                    showTxDialog = true
                                },
                                modifier = Modifier.testTag("finance_quick_add_tx_btn")
                            ) {
                                Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Catat Transaksi")
                            }
                        }
                    )
                }

                // 1. Laba Rugi (Income Statement)
                item {
                    GlassCard {
                        SectionHeader(
                            title = "Laporan Laba Rugi (P&L)",
                            subtitle = "Pendapatan, HPP, Laba Kotor, Beban Operasional & Laba Bersih",
                            icon = Icons.Rounded.ReceiptLong
                        )
                        Spacer(Modifier.height(10.dp))
                        StatementRow("Total Pendapatan (Revenue)", CurrencyFormatter.formatFull(summary.totalRevenue, cur), bold = true)
                        StatementRow("Harga Pokok Penjualan (COGS/HPP)", "- ${CurrencyFormatter.formatFull(summary.totalCogs, cur)}")
                        HorizontalDivider(Modifier.padding(vertical = 6.dp))
                        StatementRow(
                            "Laba Kotor (GPM ${summary.grossProfitMarginPct?.let { CurrencyFormatter.formatPercent(it) } ?: "N/A"})",
                            CurrencyFormatter.formatFull(summary.grossProfit, cur),
                            bold = true
                        )
                        StatementRow("Beban Operasional (OpEx)", "- ${CurrencyFormatter.formatFull(summary.totalOpex, cur)}")
                        HorizontalDivider(Modifier.padding(vertical = 6.dp))
                        StatementRow(
                            "Laba Bersih (NPM ${summary.netProfitMarginPct?.let { CurrencyFormatter.formatPercent(it) } ?: "N/A"})",
                            CurrencyFormatter.formatFull(summary.netProfit, cur),
                            bold = true,
                            highlightColor = if (summary.netProfit >= 0) biz.success else biz.danger
                        )
                    }
                }

                // 2. Neraca (Balance Sheet)
                item {
                    GlassCard {
                        SectionHeader(
                            title = "Neraca Ringkas (Balance Sheet)",
                            subtitle = "Posisi Aset, Kewajiban, Piutang/Utang, dan Ekuitas",
                            icon = Icons.Rounded.AccountBalance
                        )
                        Spacer(Modifier.height(10.dp))
                        StatementRow("Aset Lancar (Kas + Piutang + Stok)", CurrencyFormatter.formatFull(summary.currentAssets, cur))
                        StatementRow("Total Aset", CurrencyFormatter.formatFull(summary.totalAssets, cur), bold = true)
                        HorizontalDivider(Modifier.padding(vertical = 6.dp))
                        StatementRow("Piutang Usaha Belum Tertagih", CurrencyFormatter.formatFull(summary.unpaidReceivables, cur))
                        StatementRow("Utang Usaha Belum Lunas", CurrencyFormatter.formatFull(summary.unpaidPayables, cur))
                        StatementRow("Kewajiban Lancar", CurrencyFormatter.formatFull(summary.currentLiabilities, cur))
                        StatementRow("Total Kewajiban (Liabilities)", CurrencyFormatter.formatFull(summary.totalLiabilities, cur), bold = true)
                        HorizontalDivider(Modifier.padding(vertical = 6.dp))
                        StatementRow("Total Ekuitas (Modal + Laba Ditahan)", CurrencyFormatter.formatFull(summary.totalEquity, cur), bold = true)
                        StatementRow(
                            "Modal Kerja (Working Capital)",
                            CurrencyFormatter.formatFull(summary.workingCapital, cur),
                            highlightColor = if (summary.workingCapital >= 0) biz.success else biz.danger
                        )
                    }
                }

                // 3. Arus Kas (Cash Flow Statement)
                item {
                    GlassCard {
                        SectionHeader(
                            title = "Laporan Arus Kas (Cash Flow)",
                            subtitle = "Pemisahan kas operasi, investasi aset, dan pendanaan",
                            icon = Icons.Rounded.AccountBalance
                        )
                        Spacer(Modifier.height(10.dp))
                        StatementRow("Arus Kas Operasi (Operating)", CurrencyFormatter.formatFull(summary.operatingCashFlow, cur))
                        StatementRow("Arus Kas Investasi (Investing)", CurrencyFormatter.formatFull(summary.investingCashFlow, cur))
                        StatementRow("Arus Kas Pendanaan (Financing)", CurrencyFormatter.formatFull(summary.financingCashFlow, cur))
                        HorizontalDivider(Modifier.padding(vertical = 6.dp))
                        StatementRow(
                            "Arus Kas Bersih (Net Cash Flow)",
                            CurrencyFormatter.formatFull(summary.netCashFlow, cur),
                            bold = true,
                            highlightColor = if (summary.netCashFlow >= 0) biz.success else biz.danger
                        )
                    }
                }
            }

            // ================= TAB 1: 12 RASIO KEUANGAN & DIAGNOSIS KESEHATAN =================
            if (selectedTab == 1) {
                item {
                    val diag = summary.healthDiagnostic
                    GlassCard {
                        SectionHeader(
                            title = "Business Health Diagnostic",
                            subtitle = diag.methodologyNote,
                            icon = Icons.Rounded.MonitorHeart,
                            trailing = { StatusPill(diag.category, diag.status) }
                        )
                        Spacer(Modifier.height(12.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(16.dp)
                        ) {
                            BusinessHealthGauge(
                                score = diag.totalScore,
                                category = diag.category,
                                status = diag.status,
                                canAssess = diag.canAssess
                            )
                            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                if (!diag.canAssess) {
                                    Text("Data belum cukup untuk penilaian:", style = MaterialTheme.typography.titleSmall)
                                    diag.missingDataRequirements.forEach {
                                        Text("• $it", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                } else {
                                    Text("Indikator Risiko Utama:", style = MaterialTheme.typography.titleSmall)
                                    diag.riskIndicators.take(3).forEach {
                                        Text("• $it", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                }
                            }
                        }

                        if (diag.pillars.isNotEmpty()) {
                            Spacer(Modifier.height(14.dp))
                            HorizontalDivider()
                            Spacer(Modifier.height(10.dp))
                            diag.pillars.forEach { pillar ->
                                Column(
                                    modifier = Modifier.padding(vertical = 5.dp),
                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            "${pillar.name} (${pillar.weightPct}%)",
                                            style = MaterialTheme.typography.titleSmall
                                        )
                                        StatusPill("${pillar.score.toInt()}/100", pillar.status)
                                    }
                                    LinearProgressIndicator(
                                        progress = { (pillar.score / 100.0).toFloat().coerceIn(0f, 1f) },
                                        modifier = Modifier.fillMaxWidth().height(7.dp).clip(RoundedCornerShape(50)),
                                        color = when (pillar.status) {
                                            RatioStatus.GOOD -> biz.success
                                            RatioStatus.WARNING -> biz.warning
                                            RatioStatus.DANGER -> biz.danger
                                            RatioStatus.NEUTRAL -> MaterialTheme.colorScheme.primary
                                        },
                                        trackColor = MaterialTheme.colorScheme.primaryContainer
                                    )
                                    Text(
                                        "${pillar.explanation} (${pillar.benchmark})",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                }

                item {
                    SectionHeader(
                        title = "12 Rasio Keuangan Transparan",
                        subtitle = "Setiap rasio menampilkan nilai, rumus, sumber data, asumsi, dan tolok ukur."
                    )
                }

                items(summary.ratios, key = { it.id }) { ratio ->
                    RatioDetailCard(ratio)
                }
            }

            // ================= TAB 2: TRANSAKSI, PIUTANG & UTANG =================
            if (selectedTab == 2) {
                item {
                    GlassCard {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Buku Transaksi & Piutang/Utang", style = MaterialTheme.typography.titleMedium)
                                Text(
                                    "${state.transactions.size} transaksi tersimpan di cloud",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Button(
                                onClick = {
                                    editingTx = null
                                    presetTxType = TransactionType.REVENUE
                                    showTxDialog = true
                                },
                                modifier = Modifier.testTag("add_transaction_button")
                            ) {
                                Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Tambah")
                            }
                        }
                        Spacer(Modifier.height(10.dp))
                        OutlinedTextField(
                            value = searchTx,
                            onValueChange = { searchTx = it },
                            placeholder = { Text("Cari judul, kategori, mitra, atau produk...") },
                            leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                            singleLine = true,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.fillMaxWidth().testTag("search_transactions_input")
                        )
                        Spacer(Modifier.height(8.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            FilterChip(
                                selected = selectedTxTypeFilter == null,
                                onClick = { selectedTxTypeFilter = null },
                                label = { Text("Semua") }
                            )
                            TransactionType.entries.forEach { t ->
                                FilterChip(
                                    selected = selectedTxTypeFilter == t,
                                    onClick = { selectedTxTypeFilter = if (selectedTxTypeFilter == t) null else t },
                                    label = { Text(t.label) }
                                )
                            }
                        }
                    }
                }

                val filteredTxs = state.transactions.filter { tx ->
                    val matchesType = selectedTxTypeFilter == null || tx.type == selectedTxTypeFilter!!.name
                    val q = searchTx.trim()
                    val matchesQuery = q.isEmpty() ||
                        tx.title.contains(q, ignoreCase = true) ||
                        tx.category.contains(q, ignoreCase = true) ||
                        (tx.counterparty?.contains(q, ignoreCase = true) == true) ||
                        (tx.productName?.contains(q, ignoreCase = true) == true)
                    matchesType && matchesQuery
                }

                if (filteredTxs.isEmpty()) {
                    item {
                        GlassCard {
                            Text(
                                "Belum ada transaksi sesuai filter. Tekan tombol Tambah untuk mencatat pendapatan, HPP, beban, modal, aset, piutang, atau utang.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                } else {
                    items(filteredTxs, key = { it.id }) { tx ->
                        val typeEnum = TransactionType.safeValueOf(tx.type)
                        val isPositive = typeEnum == TransactionType.REVENUE || typeEnum == TransactionType.CAPITAL
                        GlassCard {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.Top
                            ) {
                                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                    Row(
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            tx.title,
                                            style = MaterialTheme.typography.titleSmall,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f, fill = false)
                                        )
                                        if (tx.demoRecord) {
                                            StatusPill("DEMO", RatioStatus.NEUTRAL)
                                        }
                                    }
                                    Text(
                                        "${typeEnum.label} • ${tx.category} • ${CurrencyFormatter.formatDate(tx.dateEpochMs)}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    if (!tx.counterparty.isNullOrBlank() || !tx.productName.isNullOrBlank()) {
                                        Text(
                                            listOfNotNull(
                                                tx.productName?.takeIf { it.isNotBlank() }?.let { "Produk: $it" },
                                                tx.counterparty?.takeIf { it.isNotBlank() }?.let { "Mitra: $it" }
                                            ).joinToString(" • "),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.primary
                                        )
                                    }
                                }
                                Column(horizontalAlignment = Alignment.End) {
                                    Text(
                                        CurrencyFormatter.formatFull(tx.amount, cur),
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = if (isPositive) biz.success else MaterialTheme.colorScheme.onSurface
                                    )
                                    Spacer(Modifier.height(4.dp))
                                    StatusPill(
                                        text = if (tx.settled) "Lunas" else "Belum Lunas",
                                        status = if (tx.settled) RatioStatus.GOOD else RatioStatus.WARNING
                                    )
                                }
                            }
                            Spacer(Modifier.height(8.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.End,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                TextButton(
                                    onClick = { viewModel.saveTransaction(tx.copy(settled = !tx.settled)) }
                                ) {
                                    Icon(Icons.Rounded.CheckCircle, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text(if (tx.settled) "Tandai Belum Lunas" else "Tandai Lunas")
                                }
                                IconButton(
                                    onClick = {
                                        editingTx = tx
                                        presetTxType = typeEnum
                                        showTxDialog = true
                                    }
                                ) {
                                    Icon(Icons.Rounded.Edit, contentDescription = "Edit transaksi")
                                }
                                IconButton(onClick = { txToDelete = tx }) {
                                    Icon(Icons.Rounded.DeleteOutline, contentDescription = "Hapus transaksi", tint = biz.danger)
                                }
                            }
                        }
                    }
                }
            }

            // ================= TAB 3: MODE UMKM & RETAIL =================
            if (selectedTab == 3) {
                item {
                    GlassCard(
                        containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
                    ) {
                        SectionHeader(
                            title = "Mode UMKM & Pedagang Praktis",
                            subtitle = "Catat pemasukan, pengeluaran, hitung harga jual & untung, serta pantau stok habis tanpa istilah rumit.",
                            icon = Icons.Rounded.Storefront
                        )
                        Spacer(Modifier.height(12.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Button(
                                onClick = {
                                    editingTx = null
                                    presetTxType = TransactionType.REVENUE
                                    showTxDialog = true
                                },
                                modifier = Modifier.weight(1f).testTag("umkm_quick_income_btn")
                            ) {
                                Text("+ Pemasukan", maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                            OutlinedButton(
                                onClick = {
                                    editingTx = null
                                    presetTxType = TransactionType.OPEX
                                    showTxDialog = true
                                },
                                modifier = Modifier.weight(1f).testTag("umkm_quick_expense_btn")
                            ) {
                                Text("- Pengeluaran", maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                            OutlinedButton(
                                onClick = {
                                    editingTx = null
                                    presetTxType = TransactionType.CAPITAL
                                    showTxDialog = true
                                },
                                modifier = Modifier.weight(1f).testTag("umkm_quick_capital_btn")
                            ) {
                                Text("+ Modal", maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }
                    }
                }

                // Ringkasan Usaha Sederhana
                item {
                    val dailyRev = summary.totalRevenue / 30.0
                    val dailyProfit = summary.netProfit / 30.0
                    GlassCard {
                        Text("Ringkasan Usaha Harian & Bulanan", style = MaterialTheme.typography.titleMedium)
                        Spacer(Modifier.height(10.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Surface(
                                modifier = Modifier.weight(1f),
                                shape = RoundedCornerShape(14.dp),
                                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
                            ) {
                                Column(Modifier.padding(12.dp)) {
                                    Text("Omzet Rata-rata/Hari", style = MaterialTheme.typography.labelSmall)
                                    Text(
                                        CurrencyFormatter.formatCompact(dailyRev, cur),
                                        style = MaterialTheme.typography.titleMedium,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }
                            }
                            Surface(
                                modifier = Modifier.weight(1f),
                                shape = RoundedCornerShape(14.dp),
                                color = biz.successContainer.copy(alpha = 0.7f)
                            ) {
                                Column(Modifier.padding(12.dp)) {
                                    Text("Untung Bersih/Hari", style = MaterialTheme.typography.labelSmall)
                                    Text(
                                        CurrencyFormatter.formatCompact(dailyProfit, cur),
                                        style = MaterialTheme.typography.titleMedium,
                                        color = if (dailyProfit >= 0) biz.success else biz.danger
                                    )
                                }
                            }
                        }
                    }
                }

                // Kalkulator HPP, Harga Jual & Untung UMKM
                item {
                    val cost = calcCostPrice.toDoubleOrNull() ?: 0.0
                    val pack = calcPackaging.toDoubleOrNull() ?: 0.0
                    val over = calcOverhead.toDoubleOrNull() ?: 0.0
                    val marginPct = (calcTargetMargin.toDoubleOrNull() ?: 30.0).coerceIn(1.0, 90.0)
                    val qty = max(1L, calcMonthlyQty.toLongOrNull() ?: 100L)
                    val totalHpp = cost + pack + over
                    val recommendedPrice = totalHpp / (1.0 - marginPct / 100.0)
                    val unitProfit = recommendedPrice - totalHpp
                    val monthlyProfit = unitProfit * qty

                    GlassCard {
                        SectionHeader(
                            title = "Kalkulator HPP, Harga Jual & Untung",
                            subtitle = "Hitung otomatis harga jual ideal agar tidak salah pasang harga.",
                            icon = Icons.Rounded.Calculate
                        )
                        Spacer(Modifier.height(10.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(
                                value = calcCostPrice,
                                onValueChange = { calcCostPrice = it },
                                label = { Text("Bahan Baku") },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                            OutlinedTextField(
                                value = calcPackaging,
                                onValueChange = { calcPackaging = it },
                                label = { Text("Kemasan") },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                        }
                        Spacer(Modifier.height(8.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(
                                value = calcOverhead,
                                onValueChange = { calcOverhead = it },
                                label = { Text("Biaya Lain/Unit") },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                            OutlinedTextField(
                                value = calcTargetMargin,
                                onValueChange = { calcTargetMargin = it },
                                label = { Text("Target Margin (%)") },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                            OutlinedTextField(
                                value = calcMonthlyQty,
                                onValueChange = { calcMonthlyQty = it },
                                label = { Text("Target Qty/Bln") },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                        }
                        Spacer(Modifier.height(12.dp))
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                StatementRow("Total HPP per Unit", CurrencyFormatter.formatFull(totalHpp, cur))
                                StatementRow("Rekomendasi Harga Jual", CurrencyFormatter.formatFull(recommendedPrice, cur), bold = true)
                                StatementRow("Keuntungan per Unit", CurrencyFormatter.formatFull(unitProfit, cur), highlightColor = biz.success)
                                StatementRow("Estimasi Laba Bulanan ($qty unit)", CurrencyFormatter.formatFull(monthlyProfit, cur), bold = true, highlightColor = biz.success)
                            }
                        }
                    }
                }

                // Produk Terlaris & Margin Tertinggi
                if (state.inventory.isNotEmpty()) {
                    val bestSeller = state.inventory.maxByOrNull { it.monthlyUnitsSold }
                    val bestMargin = state.inventory.maxByOrNull { it.marginPct }
                    item {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            if (bestSeller != null) {
                                GlassCard(modifier = Modifier.weight(1f)) {
                                    Text("Produk Terlaris", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                                    Text(bestSeller.name, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text("${bestSeller.monthlyUnitsSold} unit/bln", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                            if (bestMargin != null) {
                                GlassCard(modifier = Modifier.weight(1f)) {
                                    Text("Margin Tertinggi", style = MaterialTheme.typography.labelSmall, color = biz.success)
                                    Text(bestMargin.name, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text("Margin ${CurrencyFormatter.formatPercent(bestMargin.marginPct)}", style = MaterialTheme.typography.bodySmall, color = biz.success)
                                }
                            }
                        }
                    }
                }

                // Manajemen Persediaan & Stok Menipis
                item {
                    SectionHeader(
                        title = "Persediaan & Peringatan Stok",
                        subtitle = "${state.inventory.size} produk • ${state.inventory.count { it.isLowStock }} stok menipis",
                        icon = Icons.Rounded.Inventory2,
                        trailing = {
                            Button(
                                onClick = {
                                    editingItem = null
                                    showInventoryDialog = true
                                },
                                modifier = Modifier.testTag("add_inventory_button")
                            ) {
                                Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Produk")
                            }
                        }
                    )
                }

                if (state.inventory.isEmpty()) {
                    item {
                        GlassCard {
                            Text(
                                "Belum ada produk tercatat. Tambahkan produk untuk memantau HPP, margin keuntungan, dan notifikasi stok menipis.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                } else {
                    items(state.inventory, key = { it.id }) { item ->
                        GlassCard {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.Top
                            ) {
                                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                                        Text(item.name, style = MaterialTheme.typography.titleSmall)
                                        if (item.isLowStock) {
                                            StatusPill("Stok Menipis!", RatioStatus.DANGER)
                                        }
                                    }
                                    Text(
                                        "SKU: ${item.sku.ifBlank { "-" }} • ${item.category}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Text(
                                        "HPP ${CurrencyFormatter.formatCompact(item.costPrice, cur)} • Jual ${CurrencyFormatter.formatCompact(item.sellingPrice, cur)} • Margin ${CurrencyFormatter.formatPercent(item.marginPct)}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Text(
                                        "Stok: ${item.stockQty} (Min: ${item.minStockAlert}) • Terjual: ${item.monthlyUnitsSold}/bln",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (item.isLowStock) biz.danger else MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Row {
                                    IconButton(onClick = {
                                        editingItem = item
                                        showInventoryDialog = true
                                    }) {
                                        Icon(Icons.Rounded.Edit, contentDescription = "Edit produk")
                                    }
                                    IconButton(onClick = { itemToDelete = item }) {
                                        Icon(Icons.Rounded.DeleteOutline, contentDescription = "Hapus produk", tint = biz.danger)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    // ---------------- Add / Edit Transaction Dialog ----------------
    if (showTxDialog) {
        TransactionEditorDialog(
            existing = editingTx,
            defaultType = presetTxType,
            onDismiss = { showTxDialog = false },
            onSave = { tx ->
                viewModel.saveTransaction(tx)
                showTxDialog = false
            }
        )
    }

    // ---------------- Add / Edit Inventory Dialog ----------------
    if (showInventoryDialog) {
        InventoryEditorDialog(
            existing = editingItem,
            onDismiss = { showInventoryDialog = false },
            onSave = { item ->
                viewModel.saveInventoryItem(item)
                showInventoryDialog = false
            }
        )
    }

    txToDelete?.let { tx ->
        ConfirmDeleteDialog(
            title = "Hapus Transaksi?",
            message = "Transaksi \"${tx.title}\" akan dihapus permanen dan laporan keuangan otomatis dihitung ulang.",
            onConfirm = {
                viewModel.deleteTransaction(tx.id)
                txToDelete = null
            },
            onDismiss = { txToDelete = null }
        )
    }

    itemToDelete?.let { item ->
        ConfirmDeleteDialog(
            title = "Hapus Produk?",
            message = "Produk \"${item.name}\" akan dihapus dari daftar persediaan UMKM.",
            onConfirm = {
                viewModel.deleteInventoryItem(item.id)
                itemToDelete = null
            },
            onDismiss = { itemToDelete = null }
        )
    }
}

@Composable
private fun StatementRow(
    label: String,
    value: String,
    bold: Boolean = false,
    highlightColor: androidx.compose.ui.graphics.Color? = null
) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = if (bold) MaterialTheme.typography.titleSmall else MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.weight(1f)
        )
        Text(
            text = value,
            style = if (bold) MaterialTheme.typography.titleSmall else MaterialTheme.typography.bodyMedium,
            fontWeight = if (bold) FontWeight.Bold else FontWeight.Medium,
            color = highlightColor ?: MaterialTheme.colorScheme.onSurface
        )
    }
}

@Composable
private fun RatioDetailCard(ratio: FinancialRatioDetail) {
    GlassCard {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(ratio.name, style = MaterialTheme.typography.titleSmall)
                Text(ratio.benchmark, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
            }
            StatusPill(ratio.valueDisplay, ratio.status)
        }
        Spacer(Modifier.height(8.dp))
        Text("Rumus: ${ratio.formula}", style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Medium)
        Text("Sumber Data: ${ratio.sourceDataNote}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text("Asumsi: ${ratio.assumption}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun TransactionEditorDialog(
    existing: FinancialTransaction?,
    defaultType: TransactionType,
    onDismiss: () -> Unit,
    onSave: (FinancialTransaction) -> Unit
) {
    var title by remember { mutableStateOf(existing?.title ?: "") }
    var type by remember { mutableStateOf(existing?.let { TransactionType.safeValueOf(it.type) } ?: defaultType) }
    var category by remember { mutableStateOf(existing?.category ?: "Penjualan Utama") }
    var amountStr by remember { mutableStateOf(existing?.amount?.toLong()?.toString() ?: "") }
    var productName by remember { mutableStateOf(existing?.productName ?: "") }
    var counterparty by remember { mutableStateOf(existing?.counterparty ?: "") }
    var notes by remember { mutableStateOf(existing?.notes ?: "") }
    var settled by remember { mutableStateOf(existing?.settled ?: true) }
    var validationError by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (existing == null) "Catat Transaksi Baru" else "Edit Transaksi") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text("Jenis Akun (Memisahkan P&L, Modal, Aset & Piutang/Utang):", style = MaterialTheme.typography.labelSmall)
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    TransactionType.entries.forEach { t ->
                        FilterChip(
                            selected = type == t,
                            onClick = { type = t },
                            label = { Text(t.label) }
                        )
                    }
                }
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text("Judul Transaksi *") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("tx_title_input")
                )
                OutlinedTextField(
                    value = amountStr,
                    onValueChange = { amountStr = it },
                    label = { Text("Nominal (IDR) *") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("tx_amount_input")
                )
                OutlinedTextField(
                    value = category,
                    onValueChange = { category = it },
                    label = { Text("Kategori") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = productName,
                    onValueChange = { productName = it },
                    label = { Text("Nama Produk (Opsional)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = counterparty,
                    onValueChange = { counterparty = it },
                    label = { Text("Pelanggan / Pemasok (Opsional)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = notes,
                    onValueChange = { notes = it },
                    label = { Text("Catatan") },
                    modifier = Modifier.fillMaxWidth()
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(checked = settled, onCheckedChange = { settled = it })
                    Text("Sudah Lunas / Kas Diterima-Dibayar", style = MaterialTheme.typography.bodySmall)
                }
                if (validationError != null) {
                    Text(validationError!!, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val amt = amountStr.replace(",", "").replace(".", "").toDoubleOrNull()
                    if (title.isBlank() || amt == null || amt <= 0.0) {
                        validationError = "Judul dan nominal positif wajib diisi."
                        return@Button
                    }
                    val cf = CashFlowCategory.safeValueOf(type.defaultCashFlow).name
                    onSave(
                        (existing ?: FinancialTransaction()).copy(
                            title = title.trim(),
                            type = type.name,
                            category = category.trim().ifBlank { type.label },
                            cashFlowCategory = cf,
                            amount = amt,
                            dateEpochMs = existing?.dateEpochMs?.takeIf { it > 0L } ?: System.currentTimeMillis(),
                            productName = productName.trim().ifBlank { null },
                            counterparty = counterparty.trim().ifBlank { null },
                            notes = notes.trim().ifBlank { null },
                            settled = settled
                        )
                    )
                },
                modifier = Modifier.testTag("tx_save_button")
            ) { Text("Simpan") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Batal") } }
    )
}

@Composable
private fun InventoryEditorDialog(
    existing: InventoryItem?,
    onDismiss: () -> Unit,
    onSave: (InventoryItem) -> Unit
) {
    var name by remember { mutableStateOf(existing?.name ?: "") }
    var sku by remember { mutableStateOf(existing?.sku ?: "") }
    var category by remember { mutableStateOf(existing?.category ?: "Produk Utama") }
    var costStr by remember { mutableStateOf(existing?.costPrice?.toLong()?.toString() ?: "") }
    var sellStr by remember { mutableStateOf(existing?.sellingPrice?.toLong()?.toString() ?: "") }
    var stockStr by remember { mutableStateOf(existing?.stockQty?.toString() ?: "20") }
    var minStockStr by remember { mutableStateOf(existing?.minStockAlert?.toString() ?: "10") }
    var soldStr by remember { mutableStateOf(existing?.monthlyUnitsSold?.toString() ?: "50") }
    var err by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (existing == null) "Tambah Produk Persediaan" else "Edit Produk") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Nama Produk *") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("inv_name_input")
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = sku,
                        onValueChange = { sku = it },
                        label = { Text("SKU") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = category,
                        onValueChange = { category = it },
                        label = { Text("Kategori") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = costStr,
                        onValueChange = { costStr = it },
                        label = { Text("HPP / Modal *") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = sellStr,
                        onValueChange = { sellStr = it },
                        label = { Text("Harga Jual *") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = stockStr,
                        onValueChange = { stockStr = it },
                        label = { Text("Stok Saat Ini") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = minStockStr,
                        onValueChange = { minStockStr = it },
                        label = { Text("Batas Alert") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }
                OutlinedTextField(
                    value = soldStr,
                    onValueChange = { soldStr = it },
                    label = { Text("Rata-rata Terjual / Bulan") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                if (err != null) {
                    Text(err!!, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val cost = costStr.toDoubleOrNull()
                    val sell = sellStr.toDoubleOrNull()
                    if (name.isBlank() || cost == null || sell == null || sell < 0.0 || cost < 0.0) {
                        err = "Nama produk, HPP, dan Harga Jual wajib diisi valid."
                        return@Button
                    }
                    onSave(
                        (existing ?: InventoryItem()).copy(
                            name = name.trim(),
                            sku = sku.trim(),
                            category = category.trim().ifBlank { "Umum" },
                            costPrice = cost,
                            sellingPrice = sell,
                            stockQty = stockStr.toLongOrNull()?.coerceAtLeast(0L) ?: 0L,
                            minStockAlert = minStockStr.toLongOrNull()?.coerceAtLeast(0L) ?: 5L,
                            monthlyUnitsSold = soldStr.toLongOrNull()?.coerceAtLeast(0L) ?: 0L
                        )
                    )
                },
                modifier = Modifier.testTag("inv_save_button")
            ) { Text("Simpan") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Batal") } }
    )
}
