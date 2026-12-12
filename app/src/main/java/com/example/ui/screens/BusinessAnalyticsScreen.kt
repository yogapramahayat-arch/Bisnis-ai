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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AddTask
import androidx.compose.material.icons.rounded.Analytics
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.model.AnalysisMethod
import com.example.data.model.BusinessAnalysisRecord
import com.example.domain.RatioStatus
import com.example.ui.WorkspaceUiState
import com.example.ui.WorkspaceViewModel
import com.example.ui.components.ConfirmDeleteDialog
import com.example.ui.components.ErrorBannerCard
import com.example.ui.components.GlassCard
import com.example.ui.components.SectionHeader
import com.example.ui.components.StatusPill

@Composable
fun BusinessAnalyticsScreen(
    state: WorkspaceUiState,
    viewModel: WorkspaceViewModel
) {
    var selectedMethod by remember { mutableStateOf(AnalysisMethod.AUTO) }
    var problemInput by remember { mutableStateOf("") }
    var searchHistory by remember { mutableStateOf("") }
    var detailRecord by remember { mutableStateOf<BusinessAnalysisRecord?>(null) }
    var recordToDelete by remember { mutableStateOf<BusinessAnalysisRecord?>(null) }

    val filteredHistory = remember(state.analyses, searchHistory) {
        if (searchHistory.isBlank()) state.analyses
        else state.analyses.filter {
            it.title.contains(searchHistory, ignoreCase = true) ||
                it.method.contains(searchHistory, ignoreCase = true)
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            SectionHeader(
                title = "Advanced Business Analysis",
                subtitle = "13 kerangka konsultan profesional dengan pemilihan otomatis sesuai masalah & bukti data",
                icon = Icons.Rounded.Analytics
            )
        }

        // Method Selector Chips
        item {
            GlassCard(modifier = Modifier.fillMaxWidth()) {
                Text("Pilih Metode Analisis (atau Otomatis):", style = MaterialTheme.typography.titleSmall)
                Spacer(Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    AnalysisMethod.entries.forEach { method ->
                        FilterChip(
                            selected = selectedMethod == method,
                            onClick = { selectedMethod = method },
                            label = { Text(method.displayName, style = MaterialTheme.typography.labelSmall) },
                            modifier = Modifier.testTag("analysis_method_${method.code.lowercase()}")
                        )
                    }
                }
                Spacer(Modifier.height(6.dp))
                Text(
                    text = "Cocok untuk: ${selectedMethod.bestFor}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.primary
                )
                Spacer(Modifier.height(10.dp))
                OutlinedTextField(
                    value = problemInput,
                    onValueChange = { problemInput = it },
                    label = { Text("Deskripsikan Masalah / Tujuan Bisnis Anda") },
                    placeholder = { Text("Contoh: Penjualan turun 18% dalam 2 bulan terakhir sementara biaya iklan meningkat...") },
                    minLines = 3,
                    maxLines = 5,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth().testTag("analysis_problem_input")
                )
                Spacer(Modifier.height(10.dp))
                Button(
                    onClick = { viewModel.runBusinessFrameworkAnalysis(selectedMethod, problemInput) },
                    enabled = problemInput.isNotBlank() && !state.isRunningFramework,
                    modifier = Modifier.fillMaxWidth().testTag("run_business_analysis_button")
                ) {
                    if (state.isRunningFramework) {
                        CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp, color = MaterialTheme.colorScheme.onPrimary)
                        Spacer(Modifier.width(8.dp))
                        Text("Menyusun Analisis Profesional...")
                    } else {
                        Icon(Icons.Rounded.AutoAwesome, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Jalankan ${selectedMethod.displayName}")
                    }
                }
            }
        }

        if (state.frameworkError != null) {
            item {
                ErrorBannerCard(
                    message = state.frameworkError,
                    onRetry = { viewModel.runBusinessFrameworkAnalysis(selectedMethod, problemInput) }
                )
            }
        }

        if (state.latestFrameworkResult.isNotBlank()) {
            item {
                GlassCard(modifier = Modifier.fillMaxWidth()) {
                    Text("Hasil Analisis Terbaru", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
                    Spacer(Modifier.height(8.dp))
                    Text(state.latestFrameworkResult, style = MaterialTheme.typography.bodyMedium)
                    Spacer(Modifier.height(10.dp))
                    OutlinedButton(
                        onClick = {
                            viewModel.convertRecommendationToActionPlan(
                                title = "Tindak Lanjut ${selectedMethod.displayName}",
                                detail = state.latestFrameworkResult.take(1600),
                                sourceModule = "Business Analytics (${selectedMethod.displayName})"
                            )
                        },
                        modifier = Modifier.testTag("analysis_to_action_plan_btn")
                    ) {
                        Icon(Icons.Rounded.AddTask, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Konversi ke Action Plan")
                    }
                }
            }
        }

        item {
            SectionHeader(
                title = "Riwayat Studi Analisis (${state.analyses.size})",
                subtitle = "Tersimpan permanen & siap dimasukkan ke ekspor laporan",
                icon = Icons.Rounded.Search
            )
        }

        item {
            OutlinedTextField(
                value = searchHistory,
                onValueChange = { searchHistory = it },
                placeholder = { Text("Cari metode (SWOT, 5 Whys, Pareto...) atau judul...") },
                leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth()
            )
        }

        if (filteredHistory.isEmpty()) {
            item {
                GlassCard(modifier = Modifier.fillMaxWidth()) {
                    Text("Belum ada studi analisis tersimpan. Pilih metode di atas dan jalankan analisis pertama Anda.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        } else {
            items(filteredHistory, key = { it.id }) { rec ->
                GlassCard(
                    onClick = { detailRecord = rec },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            StatusPill(text = rec.method, status = RatioStatus.NEUTRAL)
                            Text(rec.title, style = MaterialTheme.typography.titleSmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
                            Text(rec.evidenceSummary, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        }
                        IconButton(onClick = { recordToDelete = rec }) {
                            Icon(Icons.Rounded.DeleteOutline, contentDescription = "Hapus analisis")
                        }
                    }
                }
            }
        }

        item { Spacer(Modifier.height(24.dp)) }
    }

    detailRecord?.let { rec ->
        AlertDialog(
            onDismissRequest = { detailRecord = null },
            title = { Text(rec.title) },
            text = {
                Column(modifier = Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    StatusPill(text = rec.method, status = RatioStatus.NEUTRAL)
                    Text("Bukti: ${rec.evidenceSummary}", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                    HorizontalDivider()
                    Text(rec.fullAnalysis, style = MaterialTheme.typography.bodySmall)
                }
            },
            confirmButton = {
                Button(onClick = {
                    viewModel.convertRecommendationToActionPlan(
                        title = "Eksekusi ${rec.title.take(100)}",
                        detail = rec.recommendations.ifBlank { rec.fullAnalysis.take(1200) },
                        sourceModule = "Business Analytics"
                    )
                    detailRecord = null
                }) {
                    Text("+ Action Plan")
                }
            },
            dismissButton = {
                TextButton(onClick = { detailRecord = null }) { Text("Tutup") }
            }
        )
    }

    recordToDelete?.let { rec ->
        ConfirmDeleteDialog(
            title = "Hapus Studi Analisis?",
            message = "Analisis \"${rec.title}\" akan dihapus permanen.",
            onConfirm = {
                viewModel.deleteAnalysis(rec.id)
                recordToDelete = null
            },
            onDismiss = { recordToDelete = null }
        )
    }
}
