package com.example.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AddTask
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.CompareArrows
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.EditNote
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Source
import androidx.compose.material.icons.rounded.UploadFile
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.core.CurrencyFormatter
import com.example.data.model.BusinessDocument
import com.example.data.model.WordTemplate
import com.example.domain.RatioStatus
import com.example.domain.ReportGeneratorEngine
import com.example.ui.WorkspaceUiState
import com.example.ui.WorkspaceViewModel
import com.example.ui.components.ConfirmDeleteDialog
import com.example.ui.components.ErrorBannerCard
import com.example.ui.components.GlassCard
import com.example.ui.components.Hero3DBanner
import com.example.ui.components.SectionHeader
import com.example.ui.components.StatusPill
import kotlinx.coroutines.launch

@Composable
fun DocumentIntelligenceScreen(
    state: WorkspaceUiState,
    viewModel: WorkspaceViewModel
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var activeTab by remember { mutableIntStateOf(0) } // 0 = Dokumen & Analisis, 1 = Multi-Document Cross Analysis
    var searchQuery by remember { mutableStateOf("") }
    var selectedDocForReport by remember { mutableStateOf<BusinessDocument?>(null) }
    var selectedDocForSource by remember { mutableStateOf<BusinessDocument?>(null) }
    var docToDelete by remember { mutableStateOf<BusinessDocument?>(null) }
    var crossDocSelection by remember { mutableStateOf(setOf<String>()) }
    var pendingRevisedDocxBytes by remember { mutableStateOf<ByteArray?>(null) }

    // Zero-permission SAF multi-document picker (XLSX, XLS, CSV, PDF, DOCX, DOC, PPTX, TXT)
    val multiDocPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments()
    ) { uris ->
        if (uris.isNotEmpty()) {
            viewModel.processUploadedDocuments(context, uris)
        }
    }

    // Zero-permission Android Photo Picker for Receipt / Invoice / Scan OCR
    val photoOcrPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickMultipleVisualMedia(maxItems = 5)
    ) { uris ->
        if (uris.isNotEmpty()) {
            viewModel.processUploadedDocuments(context, uris)
        }
    }

    // SAF CreateDocument launcher for exporting AI-revised Word (.docx)
    val saveRevisedWordLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/vnd.openxmlformats-officedocument.wordprocessingml.document")
    ) { uri ->
        val bytes = pendingRevisedDocxBytes
        if (uri != null && bytes != null) {
            scope.launch {
                try {
                    ReportGeneratorEngine.writeBytesToUri(context, uri, bytes)
                    viewModel.showMessage("Dokumen Word hasil revisi AI berhasil disimpan (.docx).")
                } catch (e: Exception) {
                    viewModel.showMessage("Gagal menyimpan file Word: ${e.localizedMessage}")
                } finally {
                    pendingRevisedDocxBytes = null
                }
            }
        }
    }

    val filteredDocs = remember(state.documents, searchQuery) {
        if (searchQuery.isBlank()) state.documents
        else state.documents.filter {
            it.fileName.contains(searchQuery, ignoreCase = true) ||
                it.documentCategory.contains(searchQuery, ignoreCase = true) ||
                it.executiveSummary.contains(searchQuery, ignoreCase = true)
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Hero3DBanner(
                title = "AI Document Intelligence",
                subtitle = "Baca & audit mendalam XLSX, XLS, CSV, PDF, DOCX, DOC, PPTX, TXT, dan foto nota/faktur (OCR) dengan referensi sel & halaman sumber.",
                badge = "PIPELINE OTOMATIS 13 TAHAP",
                imageRes = R.drawable.img_doc_intelligence_3d_1797087421236,
                action = {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = {
                                multiDocPicker.launch(
                                    arrayOf(
                                        "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
                                        "application/vnd.ms-excel",
                                        "text/csv",
                                        "text/comma-separated-values",
                                        "application/pdf",
                                        "application/vnd.openxmlformats-officedocument.wordprocessingml.document",
                                        "application/msword",
                                        "application/vnd.openxmlformats-officedocument.presentationml.presentation",
                                        "text/plain",
                                        "*/*"
                                    )
                                )
                            },
                            enabled = !state.docProgress.active,
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                            modifier = Modifier.testTag("upload_documents_button")
                        ) {
                            Icon(Icons.Rounded.UploadFile, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Unggah File", style = MaterialTheme.typography.labelMedium)
                        }
                        OutlinedButton(
                            onClick = {
                                photoOcrPicker.launch(
                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                )
                            },
                            enabled = !state.docProgress.active,
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                            modifier = Modifier.testTag("upload_ocr_image_button")
                        ) {
                            Icon(Icons.Rounded.CameraAlt, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Scan Nota", style = MaterialTheme.typography.labelMedium)
                        }
                    }
                }
            )
        }

        // 13-Stage Progress Indicator
        if (state.docProgress.active) {
            item {
                GlassCard(modifier = Modifier.fillMaxWidth()) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        CircularProgressIndicator(Modifier.size(22.dp), strokeWidth = 2.5.dp)
                        Column(Modifier.weight(1f)) {
                            Text(
                                text = state.docProgress.fileName.ifBlank { "Memproses Dokumen..." },
                                style = MaterialTheme.typography.titleSmall
                            )
                            Text(
                                text = state.docProgress.currentStageLabel,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                    Spacer(Modifier.height(10.dp))
                    LinearProgressIndicator(
                        progress = { (state.docProgress.currentStageIndex / 13f).coerceIn(0.05f, 1f) },
                        modifier = Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(50))
                    )
                }
            }
        }

        if (state.docProgress.error != null) {
            item {
                ErrorBannerCard(message = state.docProgress.error)
            }
        }

        // Sub-Tab Selector
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(
                    selected = activeTab == 0,
                    onClick = { activeTab = 0 },
                    label = { Text("Riwayat Dokumen (${state.documents.size})") },
                    modifier = Modifier.testTag("doc_tab_history")
                )
                FilterChip(
                    selected = activeTab == 1,
                    onClick = { activeTab = 1 },
                    label = { Text("Multi-Doc Cross Analysis") },
                    modifier = Modifier.testTag("doc_tab_cross")
                )
            }
        }

        if (activeTab == 0) {
            item {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    placeholder = { Text("Cari nama file, kategori, atau temuan...") },
                    leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                    singleLine = true,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth().testTag("doc_search_input")
                )
            }

            if (filteredDocs.isEmpty()) {
                item {
                    GlassCard(modifier = Modifier.fillMaxWidth()) {
                        Text("Belum ada dokumen teranalisis", style = MaterialTheme.typography.titleMedium)
                        Spacer(Modifier.height(4.dp))
                        Text(
                            "Unggah laporan penjualan Excel (.xlsx/.csv), laporan keuangan PDF, proposal/SOP Word (.docx), presentasi (.pptx), atau foto faktur/nota untuk analisis 11 bagian otomatis.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            } else {
                items(filteredDocs, key = { it.id }) { doc ->
                    GlassCard(
                        onClick = { selectedDocForReport = doc },
                        modifier = Modifier.fillMaxWidth().testTag("doc_item_${doc.id}")
                    ) {
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = MaterialTheme.colorScheme.primaryContainer,
                                modifier = Modifier.size(44.dp)
                            ) {
                                Icon(
                                    Icons.Rounded.Description,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.padding(10.dp)
                                )
                            }
                            Spacer(Modifier.width(12.dp))
                            Column(Modifier.weight(1f)) {
                                Text(doc.fileName, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(
                                    "${doc.fileFormat} • ${doc.documentCategory} • ${CurrencyFormatter.formatFileSize(doc.fileSizeBytes)}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            StatusPill(
                                text = if (doc.status == "PARTIAL") "Parsial" else "Lengkap",
                                status = if (doc.status == "PARTIAL") RatioStatus.WARNING else RatioStatus.GOOD
                            )
                            IconButton(onClick = { docToDelete = doc }) {
                                Icon(Icons.Rounded.DeleteOutline, contentDescription = "Hapus dokumen")
                            }
                        }
                        Spacer(Modifier.height(8.dp))
                        Text(
                            text = doc.executiveSummary.ifBlank { doc.qualitySummary },
                            style = MaterialTheme.typography.bodySmall,
                            maxLines = 3,
                            overflow = TextOverflow.Ellipsis
                        )
                        Spacer(Modifier.height(10.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(
                                onClick = { selectedDocForSource = doc },
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                            ) {
                                Icon(Icons.Rounded.Source, contentDescription = null, modifier = Modifier.size(15.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Data Sumber", style = MaterialTheme.typography.labelSmall)
                            }
                            Button(
                                onClick = { selectedDocForReport = doc },
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp)
                            ) {
                                Text("Laporan 11 Bagian", style = MaterialTheme.typography.labelSmall)
                            }
                        }
                    }
                }
            }
        } else {
            // Multi-Document Cross Analysis Tab
            item {
                SectionHeader(
                    title = "Multi-Document Cross Analysis",
                    subtitle = "Pilih ≥ 2 dokumen untuk rekonsiliasi angka, deteksi kontradiksi & pemisahan korelasi vs kausalitas",
                    icon = Icons.Rounded.CompareArrows
                )
            }
            item {
                GlassCard(modifier = Modifier.fillMaxWidth()) {
                    if (state.documents.size < 2) {
                        Text(
                            "Unggah minimal 2 dokumen (mis. Laporan Penjualan Excel + Laporan Keuangan PDF + Data Persediaan) untuk menjalankan analisis silang.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            state.documents.forEach { doc ->
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Checkbox(
                                        checked = doc.id in crossDocSelection,
                                        onCheckedChange = { checked ->
                                            crossDocSelection = if (checked) crossDocSelection + doc.id else crossDocSelection - doc.id
                                        }
                                    )
                                    Column(Modifier.weight(1f)) {
                                        Text(doc.fileName, style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        Text("${doc.fileFormat} • ${doc.documentCategory}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                }
                            }
                            Spacer(Modifier.height(6.dp))
                            Button(
                                onClick = { viewModel.runMultiDocumentCrossAnalysis(crossDocSelection) },
                                enabled = crossDocSelection.size >= 2 && !state.isRunningCrossAnalysis,
                                modifier = Modifier.fillMaxWidth().testTag("run_cross_analysis_button")
                            ) {
                                if (state.isRunningCrossAnalysis) {
                                    CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp, color = MaterialTheme.colorScheme.onPrimary)
                                    Spacer(Modifier.width(8.dp))
                                    Text("Merekonsiliasi ${crossDocSelection.size} Dokumen...")
                                } else {
                                    Text("Jalankan Cross-Analysis (${crossDocSelection.size} Dipilih)")
                                }
                            }
                        }
                    }
                }
            }
            if (state.crossAnalysisError != null) {
                item { ErrorBannerCard(state.crossAnalysisError) }
            }
            if (state.crossAnalysisResult.isNotBlank()) {
                item {
                    GlassCard(modifier = Modifier.fillMaxWidth()) {
                        Text("Hasil Multi-Document Cross Analysis", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
                        Spacer(Modifier.height(8.dp))
                        Text(state.crossAnalysisResult, style = MaterialTheme.typography.bodyMedium)
                        Spacer(Modifier.height(10.dp))
                        OutlinedButton(
                            onClick = {
                                viewModel.convertRecommendationToActionPlan(
                                    title = "Tindak Lanjut Rekonsiliasi Multi-Dokumen",
                                    detail = state.crossAnalysisResult.take(1500),
                                    sourceModule = "Multi-Doc Cross Analysis"
                                )
                            }
                        ) {
                            Icon(Icons.Rounded.AddTask, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Ubah ke Action Plan")
                        }
                    }
                }
            }
        }

        item { Spacer(Modifier.height(24.dp)) }
    }

    // 11-Section Report Dialog + Revised Word Export
    selectedDocForReport?.let { doc ->
        AlertDialog(
            onDismissRequest = { selectedDocForReport = null },
            title = { Text(doc.fileName, maxLines = 2, overflow = TextOverflow.Ellipsis) },
            text = {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text("Kualitas Data: ${doc.qualitySummary}", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                    Text("Anomali: ${doc.anomalySummary}", style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Medium)
                    HorizontalDivider()
                    Text(doc.analysisReport, style = MaterialTheme.typography.bodySmall)
                }
            },
            confirmButton = {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    OutlinedButton(
                        onClick = {
                            viewModel.generateRevisedWordDraft(doc) { draft ->
                                val bundle = viewModel.buildCurrentReportBundle()
                                pendingRevisedDocxBytes = ReportGeneratorEngine.generateDocxBytes(
                                    bundle = bundle,
                                    template = WordTemplate.CONSULTING_REPORT,
                                    customBodyText = draft
                                )
                                saveRevisedWordLauncher.launch("Revisi_${doc.fileName.substringBeforeLast('.')}.docx")
                            }
                        },
                        enabled = !state.isGeneratingRevision
                    ) {
                        Icon(Icons.Rounded.EditNote, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(if (state.isGeneratingRevision) "Menyusun..." else "Revisi .DOCX")
                    }
                    Button(onClick = {
                        viewModel.convertRecommendationToActionPlan(
                            title = "Tindak Lanjut Audit ${doc.fileName}",
                            detail = doc.executiveSummary.ifBlank { doc.analysisReport.take(1200) },
                            sourceModule = "Document Intelligence"
                        )
                        selectedDocForReport = null
                    }) {
                        Text("+ Action Plan")
                    }
                }
            },
            dismissButton = {
                TextButton(onClick = { selectedDocForReport = null }) { Text("Tutup") }
            }
        )
    }

    // Source Data Traceability Dialog (Sheet/Cell/Page citations + extracted preview)
    selectedDocForSource?.let { doc ->
        AlertDialog(
            onDismissRequest = { selectedDocForSource = null },
            title = { Text("Data Sumber: ${doc.fileName}") },
            text = {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Surface(shape = RoundedCornerShape(10.dp), color = MaterialTheme.colorScheme.primaryContainer) {
                        Column(Modifier.fillMaxWidth().padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text("Referensi Sel / Halaman / Bagian:", style = MaterialTheme.typography.labelLarge)
                            Text(doc.sourceCitations.ifBlank { "-" }, style = MaterialTheme.typography.bodySmall)
                        }
                    }
                    Text("Cuplikan Data Terekstrak (Non-Destruktif):", style = MaterialTheme.typography.labelLarge)
                    Text(doc.extractedPreview.ifBlank { "Tidak ada cuplikan teks." }, style = MaterialTheme.typography.bodySmall)
                }
            },
            confirmButton = {
                Button(onClick = { selectedDocForSource = null }) { Text("Tutup") }
            }
        )
    }

    docToDelete?.let { doc ->
        ConfirmDeleteDialog(
            title = "Hapus Dokumen?",
            message = "Dokumen \"${doc.fileName}\" dan hasil analisisnya akan dihapus permanen.",
            onConfirm = {
                viewModel.deleteDocument(doc.id)
                docToDelete = null
            },
            onDismiss = { docToDelete = null }
        )
    }
}
