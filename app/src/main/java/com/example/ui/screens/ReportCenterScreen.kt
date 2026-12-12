package com.example.ui.screens

import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Article
import androidx.compose.material.icons.rounded.FileDownload
import androidx.compose.material.icons.rounded.PictureAsPdf
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Slideshow
import androidx.compose.material.icons.rounded.TableChart
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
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
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.core.CurrencyFormatter
import com.example.data.model.PptxTheme
import com.example.data.model.WordTemplate
import com.example.domain.RatioStatus
import com.example.domain.ReportGeneratorEngine
import com.example.ui.WorkspaceUiState
import com.example.ui.WorkspaceViewModel
import com.example.ui.components.ErrorBannerCard
import com.example.ui.components.GlassCard
import com.example.ui.components.SectionHeader
import com.example.ui.components.StatusPill
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private data class PendingExport(
    val formatLabel: String,
    val fileName: String,
    val mimeType: String,
    val bytes: ByteArray
)

@Composable
fun ReportCenterScreen(
    state: WorkspaceUiState,
    viewModel: WorkspaceViewModel
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val cur = state.profile.currencyCode
    val slug = state.profile.companyName.lowercase().replace(Regex("[^a-z0-9]+"), "_").trim('_').ifBlank { "bizconsult" }

    var selectedPptxSlides by remember { mutableIntStateOf(11) }
    var selectedPptxTheme by remember { mutableStateOf(PptxTheme.ICE_BLUE) }
    var selectedWordTemplate by remember { mutableStateOf(WordTemplate.CONSULTING_REPORT) }

    var busyFormat by remember { mutableStateOf<String?>(null) }
    var exportError by remember { mutableStateOf<String?>(null) }
    var previewTitle by remember { mutableStateOf<String?>(null) }
    var previewLines by remember { mutableStateOf<List<String>>(emptyList()) }
    var pendingSave by remember { mutableStateOf<PendingExport?>(null) }

    // SAF CreateDocument launchers (zero storage permission required)
    val saveXlsxLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet")
    ) { uri ->
        val pending = pendingSave
        if (uri != null && pending != null) {
            scope.launch {
                try {
                    ReportGeneratorEngine.writeBytesToUri(context, uri, pending.bytes)
                    viewModel.logReportExport(pending.formatLabel, pending.fileName)
                    viewModel.showMessage("${pending.fileName} berhasil disimpan.")
                } catch (e: Exception) {
                    exportError = e.localizedMessage ?: "Gagal menyimpan file Excel."
                } finally {
                    pendingSave = null
                }
            }
        }
    }

    val savePptxLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/vnd.openxmlformats-officedocument.presentationml.presentation")
    ) { uri ->
        val pending = pendingSave
        if (uri != null && pending != null) {
            scope.launch {
                try {
                    ReportGeneratorEngine.writeBytesToUri(context, uri, pending.bytes)
                    viewModel.logReportExport(pending.formatLabel, pending.fileName)
                    viewModel.showMessage("${pending.fileName} berhasil disimpan.")
                } catch (e: Exception) {
                    exportError = e.localizedMessage ?: "Gagal menyimpan file PowerPoint."
                } finally {
                    pendingSave = null
                }
            }
        }
    }

    val savePdfLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/pdf")
    ) { uri ->
        val pending = pendingSave
        if (uri != null && pending != null) {
            scope.launch {
                try {
                    ReportGeneratorEngine.writeBytesToUri(context, uri, pending.bytes)
                    viewModel.logReportExport(pending.formatLabel, pending.fileName)
                    viewModel.showMessage("${pending.fileName} berhasil disimpan.")
                } catch (e: Exception) {
                    exportError = e.localizedMessage ?: "Gagal menyimpan file PDF."
                } finally {
                    pendingSave = null
                }
            }
        }
    }

    val saveDocxLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/vnd.openxmlformats-officedocument.wordprocessingml.document")
    ) { uri ->
        val pending = pendingSave
        if (uri != null && pending != null) {
            scope.launch {
                try {
                    ReportGeneratorEngine.writeBytesToUri(context, uri, pending.bytes)
                    viewModel.logReportExport(pending.formatLabel, pending.fileName)
                    viewModel.showMessage("${pending.fileName} berhasil disimpan.")
                } catch (e: Exception) {
                    exportError = e.localizedMessage ?: "Gagal menyimpan file Word."
                } finally {
                    pendingSave = null
                }
            }
        }
    }

    fun launchShare(formatLabel: String, fileName: String, mimeType: String, generator: () -> ByteArray) {
        exportError = null
        busyFormat = formatLabel
        scope.launch {
            try {
                val bytes = withContext(Dispatchers.Default) { generator() }
                val shareIntent = ReportGeneratorEngine.saveAndCreateShareIntent(context, fileName, mimeType, bytes)
                viewModel.logReportExport(formatLabel, fileName)
                context.startActivity(Intent.createChooser(shareIntent, "Bagikan $fileName"))
                viewModel.showMessage("$fileName siap dibagikan.")
            } catch (e: Exception) {
                exportError = e.localizedMessage ?: "Gagal membuat laporan $formatLabel."
            } finally {
                busyFormat = null
            }
        }
    }

    fun launchSave(
        formatLabel: String,
        fileName: String,
        mimeType: String,
        generator: () -> ByteArray,
        openPicker: (String) -> Unit
    ) {
        exportError = null
        busyFormat = formatLabel
        scope.launch {
            try {
                val bytes = withContext(Dispatchers.Default) { generator() }
                pendingSave = PendingExport(formatLabel, fileName, mimeType, bytes)
                openPicker(fileName)
            } catch (e: Exception) {
                exportError = e.localizedMessage ?: "Gagal menyusun $formatLabel."
            } finally {
                busyFormat = null
            }
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            GlassCard(containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.4f)) {
                SectionHeader(
                    title = "Report Center — Ekspor Asli",
                    subtitle = "Hasilkan file Excel (.xlsx), PowerPoint (.pptx), PDF (.pdf), dan Word (.docx) dari data aktual workspace Anda.",
                    icon = Icons.Rounded.FileDownload,
                    trailing = { StatusPill("${state.transactions.size} Transaksi", RatioStatus.NEUTRAL) }
                )
                Spacer(Modifier.height(8.dp))
                Text(
                    "Entitas: ${state.profile.companyName} • Skor Kesehatan: ${state.summary.healthDiagnostic.totalScore}/100 • ${state.actionPlans.size} Action Plan • ${state.analyses.size} Studi Analisis.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        if (exportError != null) {
            item {
                ErrorBannerCard(message = exportError!!, onRetry = { exportError = null })
            }
        }

        // 1. EXCEL (.xlsx)
        item {
            ExportFormatCard(
                icon = Icons.Rounded.TableChart,
                title = "Laporan Keuangan Excel (.xlsx)",
                badge = "7 Sheet + Rumus Aktif",
                description = "Workbook OOXML asli dengan 7 sheet (Dashboard, Laba_Rugi, Arus_Kas, Data_Asli, Proyeksi, Rekomendasi, Action_Plan), rumus SUM/IF aktif, freeze header, dan AutoFilter.",
                isBusy = busyFormat == "Excel (.xlsx)",
                testTagPrefix = "export_xlsx",
                onPreview = {
                    val s = state.summary
                    previewTitle = "Pratinjau Excel (.xlsx) — 7 Sheet"
                    previewLines = listOf(
                        "Sheet 1 — Dashboard: KPI terhubung langsung ke Laba_Rugi & Arus_Kas via rumus aktif.",
                        "Sheet 2 — Laba_Rugi: Pendapatan ${CurrencyFormatter.formatFull(s.totalRevenue, cur)}, HPP ${CurrencyFormatter.formatFull(s.totalCogs, cur)}, Laba Bersih ${CurrencyFormatter.formatFull(s.netProfit, cur)}.",
                        "Sheet 3 — Arus_Kas: Operasi ${CurrencyFormatter.formatFull(s.operatingCashFlow, cur)}, Investasi ${CurrencyFormatter.formatFull(s.investingCashFlow, cur)}, Pendanaan ${CurrencyFormatter.formatFull(s.financingCashFlow, cur)}.",
                        "Sheet 4 — Data_Asli: ${state.transactions.size} baris transaksi + rumus SUM total.",
                        "Sheet 5 — Proyeksi: ${s.monthlyTrend.size} bulan aktual + ${s.forecastTrend.size} bulan proyeksi.",
                        "Sheet 6 — Rekomendasi: ${s.healthDiagnostic.riskIndicators.size} risiko & ${s.healthDiagnostic.priorityRecommendations.size} rekomendasi.",
                        "Sheet 7 — Action_Plan: ${state.actionPlans.size} rencana aksi beserta PIC, biaya & progres."
                    )
                },
                onSave = {
                    val bundle = viewModel.buildCurrentReportBundle()
                    launchSave(
                        formatLabel = "Excel (.xlsx)",
                        fileName = "BizConsult_${slug}_Keuangan.xlsx",
                        mimeType = "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
                        generator = { ReportGeneratorEngine.generateXlsxBytes(bundle) },
                        openPicker = { saveXlsxLauncher.launch(it) }
                    )
                },
                onShare = {
                    val bundle = viewModel.buildCurrentReportBundle()
                    launchShare(
                        formatLabel = "Excel (.xlsx)",
                        fileName = "BizConsult_${slug}_Keuangan.xlsx",
                        mimeType = "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
                        generator = { ReportGeneratorEngine.generateXlsxBytes(bundle) }
                    )
                }
            )
        }

        // 2. POWERPOINT (.pptx)
        item {
            ExportFormatCard(
                icon = Icons.Rounded.Slideshow,
                title = "Presentasi Eksekutif PowerPoint (.pptx)",
                badge = "$selectedPptxSlides Slide Editable",
                description = "Deck presentasi 16:9 editable dengan tata letak eksekutif, ringkasan KPI, rasio inti, analisis 7 pilar, proyeksi, dan action plan.",
                isBusy = busyFormat == "PowerPoint (.pptx)",
                testTagPrefix = "export_pptx",
                extraControls = {
                    Text("Jumlah Slide:", style = MaterialTheme.typography.labelSmall)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(6, 9, 11).forEach { count ->
                            FilterChip(
                                selected = selectedPptxSlides == count,
                                onClick = { selectedPptxSlides = count },
                                label = { Text("$count Slide") }
                            )
                        }
                    }
                    Spacer(Modifier.height(6.dp))
                    Text("Tema Presentasi:", style = MaterialTheme.typography.labelSmall)
                    Row(
                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        PptxTheme.entries.forEach { theme ->
                            FilterChip(
                                selected = selectedPptxTheme == theme,
                                onClick = { selectedPptxTheme = theme },
                                label = { Text(theme.label) }
                            )
                        }
                    }
                },
                onPreview = {
                    previewTitle = "Pratinjau PowerPoint ($selectedPptxSlides Slide • ${selectedPptxTheme.label})"
                    previewLines = listOf(
                        "Slide 1: Cover — ${state.profile.companyName} (Health Score ${state.summary.healthDiagnostic.totalScore}/100)",
                        "Slide 2: Executive Summary — Pendapatan, Laba Bersih & Narasi AI",
                        "Slide 3: Profil Perusahaan & Pencapaian Target Bulanan",
                        "Slide 4: Identifikasi Masalah & Risiko Utama",
                        "Slide 5: Analisis 5 Rasio Keuangan Inti",
                        "Slide 6: Ringkasan Laba Rugi, Arus Kas & Modal Kerja",
                        "Slide 7–11: 7 Pilar Kesehatan, Strategi, Proyeksi 4 Bulan, Action Plan & Kesimpulan"
                    )
                },
                onSave = {
                    val bundle = viewModel.buildCurrentReportBundle()
                    val slides = selectedPptxSlides
                    val theme = selectedPptxTheme
                    launchSave(
                        formatLabel = "PowerPoint (.pptx)",
                        fileName = "BizConsult_${slug}_Presentasi.pptx",
                        mimeType = "application/vnd.openxmlformats-officedocument.presentationml.presentation",
                        generator = { ReportGeneratorEngine.generatePptxBytes(bundle, slides, theme) },
                        openPicker = { savePptxLauncher.launch(it) }
                    )
                },
                onShare = {
                    val bundle = viewModel.buildCurrentReportBundle()
                    val slides = selectedPptxSlides
                    val theme = selectedPptxTheme
                    launchShare(
                        formatLabel = "PowerPoint (.pptx)",
                        fileName = "BizConsult_${slug}_Presentasi.pptx",
                        mimeType = "application/vnd.openxmlformats-officedocument.presentationml.presentation",
                        generator = { ReportGeneratorEngine.generatePptxBytes(bundle, slides, theme) }
                    )
                }
            )
        }

        // 3. PDF (.pdf)
        item {
            ExportFormatCard(
                icon = Icons.Rounded.PictureAsPdf,
                title = "Laporan Konsultasi PDF (.pdf)",
                badge = "4 Halaman A4 + Grafik 2D",
                description = "Dokumen PDF siap cetak dengan sampul eksekutif Ice Blue & Navy, daftar isi, grafik vektor 2D tren pendapatan-laba, 12 rasio keuangan, dan roadmap.",
                isBusy = busyFormat == "PDF (.pdf)",
                testTagPrefix = "export_pdf",
                onPreview = {
                    previewTitle = "Pratinjau PDF Eksekutif (4 Halaman A4)"
                    previewLines = listOf(
                        "Halaman 1: Cover Eksekutif ${state.profile.companyName}, Kartu Ringkasan KPI & Daftar Isi",
                        "Halaman 2: Narasi Eksekutif, Grafik Vektor 2D Pendapatan vs Laba, & Tabel Laba Rugi + Neraca",
                        "Halaman 3: Tabel Lengkap 12 Rasio Keuangan beserta Rumus & Tolok Ukur",
                        "Halaman 4: Indikator Risiko, Rekomendasi Prioritas & Roadmap Action Plan"
                    )
                },
                onSave = {
                    val bundle = viewModel.buildCurrentReportBundle()
                    launchSave(
                        formatLabel = "PDF (.pdf)",
                        fileName = "BizConsult_${slug}_Laporan.pdf",
                        mimeType = "application/pdf",
                        generator = { ReportGeneratorEngine.generatePdfBytes(bundle) },
                        openPicker = { savePdfLauncher.launch(it) }
                    )
                },
                onShare = {
                    val bundle = viewModel.buildCurrentReportBundle()
                    launchShare(
                        formatLabel = "PDF (.pdf)",
                        fileName = "BizConsult_${slug}_Laporan.pdf",
                        mimeType = "application/pdf",
                        generator = { ReportGeneratorEngine.generatePdfBytes(bundle) }
                    )
                }
            )
        }

        // 4. WORD (.docx)
        item {
            ExportFormatCard(
                icon = Icons.Rounded.Article,
                title = "Dokumen Bisnis Word (.docx)",
                badge = "8 Template Resmi",
                description = "Dokumen OOXML editable lengkap dengan heading terstruktur, tabel KPI keuangan, studi analisis, action plan, dan referensi sumber data.",
                isBusy = busyFormat == "Word (.docx)",
                testTagPrefix = "export_docx",
                extraControls = {
                    Text("Pilih Template Dokumen:", style = MaterialTheme.typography.labelSmall)
                    Row(
                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        WordTemplate.entries.forEach { tpl ->
                            FilterChip(
                                selected = selectedWordTemplate == tpl,
                                onClick = { selectedWordTemplate = tpl },
                                label = { Text(tpl.label) }
                            )
                        }
                    }
                    Text(
                        selectedWordTemplate.subtitle,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                },
                onPreview = {
                    previewTitle = "Pratinjau Word (.docx) — ${selectedWordTemplate.label}"
                    previewLines = listOf(
                        "Judul: ${selectedWordTemplate.label.uppercase()} — ${state.profile.companyName}",
                        "Bagian 1: Ringkasan Eksekutif berbasis data keuangan & AI Insights",
                        "Bagian 2: Tabel 6 Metrik Keuangan Terverifikasi",
                        "Bagian 3: Identifikasi Risiko & Rekomendasi Strategis",
                        "Bagian 4: ${state.analyses.size} Studi Analisis Bisnis Tersimpan",
                        "Bagian 5: Tabel Action Plan (${state.actionPlans.size} item)",
                        "Bagian 6: Referensi Data Sumber (${state.transactions.size} transaksi, ${state.documents.size} dokumen)"
                    )
                },
                onSave = {
                    val bundle = viewModel.buildCurrentReportBundle()
                    val tpl = selectedWordTemplate
                    launchSave(
                        formatLabel = "Word (.docx)",
                        fileName = "BizConsult_${slug}_${tpl.name.lowercase()}.docx",
                        mimeType = "application/vnd.openxmlformats-officedocument.wordprocessingml.document",
                        generator = { ReportGeneratorEngine.generateDocxBytes(bundle, tpl) },
                        openPicker = { saveDocxLauncher.launch(it) }
                    )
                },
                onShare = {
                    val bundle = viewModel.buildCurrentReportBundle()
                    val tpl = selectedWordTemplate
                    launchShare(
                        formatLabel = "Word (.docx)",
                        fileName = "BizConsult_${slug}_${tpl.name.lowercase()}.docx",
                        mimeType = "application/vnd.openxmlformats-officedocument.wordprocessingml.document",
                        generator = { ReportGeneratorEngine.generateDocxBytes(bundle, tpl) }
                    )
                }
            )
        }
    }

    if (previewTitle != null) {
        AlertDialog(
            onDismissRequest = { previewTitle = null },
            title = { Text(previewTitle!!) },
            text = {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    previewLines.forEach { line ->
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = line,
                                style = MaterialTheme.typography.bodySmall,
                                modifier = Modifier.padding(10.dp)
                            )
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { previewTitle = null }) { Text("Tutup") } }
        )
    }
}

@Composable
private fun ExportFormatCard(
    icon: ImageVector,
    title: String,
    badge: String,
    description: String,
    isBusy: Boolean,
    testTagPrefix: String,
    extraControls: (@Composable () -> Unit)? = null,
    onPreview: () -> Unit,
    onSave: () -> Unit,
    onShare: () -> Unit
) {
    GlassCard {
        SectionHeader(
            title = title,
            icon = icon,
            trailing = { StatusPill(badge, RatioStatus.GOOD) }
        )
        Spacer(Modifier.height(8.dp))
        Text(description, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        if (extraControls != null) {
            Spacer(Modifier.height(10.dp))
            HorizontalDivider()
            Spacer(Modifier.height(8.dp))
            extraControls()
        }
        Spacer(Modifier.height(12.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            OutlinedButton(
                onClick = onPreview,
                enabled = !isBusy,
                modifier = Modifier.testTag("${testTagPrefix}_preview_btn")
            ) {
                Icon(Icons.Rounded.Visibility, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text("Preview", maxLines = 1)
            }
            Button(
                onClick = onSave,
                enabled = !isBusy,
                modifier = Modifier.weight(1f).testTag("${testTagPrefix}_save_btn")
            ) {
                if (isBusy) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(16.dp),
                        color = MaterialTheme.colorScheme.onPrimary,
                        strokeWidth = 2.dp
                    )
                } else {
                    Icon(Icons.Rounded.FileDownload, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Simpan", maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
            OutlinedButton(
                onClick = onShare,
                enabled = !isBusy,
                modifier = Modifier.testTag("${testTagPrefix}_share_btn")
            ) {
                Icon(Icons.Rounded.Share, contentDescription = "Bagikan", modifier = Modifier.size(16.dp))
            }
        }
    }
}
