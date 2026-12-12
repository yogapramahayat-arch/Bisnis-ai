package com.example.ui.screens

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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AddTask
import androidx.compose.material.icons.rounded.AttachFile
import androidx.compose.material.icons.rounded.BookmarkAdd
import androidx.compose.material.icons.rounded.Calculate
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.FileDownload
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.ShowChart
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
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.core.CurrencyFormatter
import com.example.data.model.AppModule
import com.example.data.model.ChatSession
import com.example.data.model.ConsultantPersona
import com.example.ui.LiveChatMessage
import com.example.ui.WorkspaceUiState
import com.example.ui.WorkspaceViewModel
import com.example.ui.components.ConfirmDeleteDialog
import com.example.ui.components.ErrorBannerCard
import com.example.ui.components.GlassCard
import com.example.ui.components.Hero3DBanner
import com.example.ui.components.RevenueProfitTrendChart
import com.example.ui.theme.LocalBizColors

@Composable
fun AiConsultantScreen(
    state: WorkspaceUiState,
    viewModel: WorkspaceViewModel,
    onNavigate: (AppModule) -> Unit
) {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val listState = rememberLazyListState()

    var inputText by remember { mutableStateOf("") }
    var showHistoryDialog by remember { mutableStateOf(false) }
    var showDocPickerDialog by remember { mutableStateOf(false) }
    var showCalculatorDialog by remember { mutableStateOf(false) }
    var showInlineChart by remember { mutableStateOf(false) }
    var sessionToDelete by remember { mutableStateOf<ChatSession?>(null) }

    val directDocUploadLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments()
    ) { uris ->
        if (uris.isNotEmpty()) {
            viewModel.processUploadedDocuments(context, uris)
        }
    }

    LaunchedEffect(state.chatMessages.size) {
        if (state.chatMessages.isNotEmpty()) {
            listState.animateScrollToItem(state.chatMessages.lastIndex)
        }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        // Top Toolbar: Persona chips + Utility Actions
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = state.activePersona.displayName,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.primary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                    IconButton(onClick = { showInlineChart = !showInlineChart }, modifier = Modifier.testTag("chat_toggle_chart_btn")) {
                        Icon(Icons.Rounded.ShowChart, contentDescription = "Tampilkan grafik data dalam chat", tint = if (showInlineChart) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    IconButton(onClick = { showCalculatorDialog = true }, modifier = Modifier.testTag("chat_calculator_btn")) {
                        Icon(Icons.Rounded.Calculate, contentDescription = "Kalkulator Bisnis")
                    }
                    IconButton(onClick = { showHistoryDialog = true }, modifier = Modifier.testTag("chat_history_btn")) {
                        Icon(Icons.Rounded.History, contentDescription = "Riwayat Percakapan")
                    }
                    IconButton(onClick = { viewModel.saveCurrentChatSession() }, modifier = Modifier.testTag("chat_save_btn")) {
                        Icon(Icons.Rounded.BookmarkAdd, contentDescription = "Simpan Konsultasi")
                    }
                    IconButton(onClick = { viewModel.startNewChat() }, modifier = Modifier.testTag("chat_new_btn")) {
                        Icon(Icons.Rounded.Add, contentDescription = "Sesi Baru")
                    }
                }
            }

            // 9 Consultant Personas Selector
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                ConsultantPersona.entries.forEach { persona ->
                    FilterChip(
                        selected = state.activePersona == persona,
                        onClick = { viewModel.selectPersona(persona) },
                        label = { Text(persona.shortTitle, style = MaterialTheme.typography.labelSmall) },
                        modifier = Modifier.testTag("persona_chip_${persona.name.lowercase()}")
                    )
                }
            }

            // Active Document Context Bar
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(
                    onClick = { showDocPickerDialog = true },
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                    modifier = Modifier.testTag("chat_attach_doc_btn")
                ) {
                    Icon(Icons.Rounded.Description, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text(
                        text = if (state.attachedDocIds.isEmpty()) "Konteks Dokumen (0)" else "${state.attachedDocIds.size} Dokumen Aktif",
                        style = MaterialTheme.typography.labelSmall
                    )
                }
                OutlinedButton(
                    onClick = {
                        directDocUploadLauncher.launch(arrayOf("*/*"))
                    },
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                    modifier = Modifier.testTag("chat_upload_doc_btn")
                ) {
                    Icon(Icons.Rounded.AttachFile, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Unggah File", style = MaterialTheme.typography.labelSmall)
                }
                Spacer(Modifier.weight(1f))
                TextButton(
                    onClick = { onNavigate(AppModule.REPORT_CENTER) },
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                    modifier = Modifier.testTag("chat_export_report_btn")
                ) {
                    Icon(Icons.Rounded.FileDownload, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Ekspor", style = MaterialTheme.typography.labelSmall)
                }
            }
        }

        // Optional inline 2D chart inside consultation room
        if (showInlineChart && state.summary.hasData) {
            GlassCard(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
                contentPadding = PaddingValues(12.dp)
            ) {
                Text("Grafik Data Aktual (Konteks Konsultasi)", style = MaterialTheme.typography.labelLarge)
                Spacer(Modifier.height(6.dp))
                RevenueProfitTrendChart(
                    actualPoints = state.summary.monthlyTrend,
                    forecastPoints = state.summary.forecastTrend,
                    currencyCode = state.profile.currencyCode
                )
            }
        }

        // Chat Stream Area
        LazyColumn(
            state = listState,
            modifier = Modifier.weight(1f).fillMaxWidth(),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (state.chatMessages.isEmpty()) {
                item {
                    Hero3DBanner(
                        title = "Konsultan ${state.activePersona.shortTitle}",
                        subtitle = state.activePersona.focusArea,
                        badge = "PENDAMPINGAN BERKELANJUTAN",
                        imageRes = R.drawable.img_ai_consultant_3d_1797087425001
                    )
                }
                item {
                    Text(
                        "Mulai Konsultasi Cepat:",
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.height(8.dp))
                    val prompts = listOf(
                        "Analisis akar penyebab penurunan margin laba dan susun 3 alternatif solusi terukur.",
                        "Bagaimana strategi memperbaiki arus kas dan mempercepat penagihan piutang usaha?",
                        "Evaluasi kelayakan ekspansi cabang baru berdasarkan kondisi keuangan kami saat ini.",
                        "Susun strategi pemasaran 30 hari dengan KPI jelas untuk menaikkan omzet 15%."
                    )
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        prompts.forEachIndexed { idx, p ->
                            GlassCard(
                                onClick = { viewModel.sendChatMessage(p) },
                                contentPadding = PaddingValues(12.dp),
                                modifier = Modifier.fillMaxWidth().testTag("quick_prompt_$idx")
                            ) {
                                Text(p, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurface)
                            }
                        }
                    }
                }
            }

            items(state.chatMessages, key = { it.id }) { msg ->
                ChatBubbleItem(
                    message = msg,
                    isStreaming = state.isStreamingChat && msg.id == state.chatMessages.lastOrNull()?.id && !msg.isUser,
                    onCopy = {
                        clipboard.setText(AnnotatedString(msg.text))
                        viewModel.showMessage("Jawaban konsultan disalin.")
                    },
                    onRegenerate = { viewModel.regenerateLastResponse() },
                    onConvertActionPlan = {
                        viewModel.convertRecommendationToActionPlan(
                            title = "Rekomendasi ${msg.personaName}",
                            detail = msg.text.take(1600),
                            sourceModule = "AI Consultant (${msg.personaName})"
                        )
                    }
                )
            }

            if (state.chatError != null) {
                item {
                    ErrorBannerCard(
                        message = state.chatError,
                        onRetry = { viewModel.regenerateLastResponse() }
                    )
                }
            }
        }

        // Message Composer
        Surface(
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 3.dp,
            shadowElevation = 6.dp
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = inputText,
                    onValueChange = { inputText = it },
                    placeholder = { Text("Tanyakan masalah bisnis, angka, atau dokumen...") },
                    modifier = Modifier.weight(1f).testTag("chat_input_field"),
                    shape = RoundedCornerShape(16.dp),
                    maxLines = 4
                )
                Button(
                    onClick = {
                        val toSend = inputText
                        inputText = ""
                        viewModel.sendChatMessage(toSend)
                    },
                    enabled = inputText.isNotBlank() && !state.isStreamingChat,
                    shape = RoundedCornerShape(14.dp),
                    contentPadding = PaddingValues(14.dp),
                    modifier = Modifier.testTag("chat_send_button")
                ) {
                    if (state.isStreamingChat) {
                        CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp, color = MaterialTheme.colorScheme.onPrimary)
                    } else {
                        Icon(Icons.AutoMirrored.Rounded.Send, contentDescription = "Kirim")
                    }
                }
            }
        }
    }

    // Active Document Context Picker Dialog
    if (showDocPickerDialog) {
        AlertDialog(
            onDismissRequest = { showDocPickerDialog = false },
            title = { Text("Pilih Konteks Dokumen Aktif") },
            text = {
                if (state.documents.isEmpty()) {
                    Text("Belum ada dokumen terunggah. Unggah Excel, CSV, PDF, atau Word untuk menjadi referensi langsung AI.")
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        state.documents.take(8).forEach { doc ->
                            val selected = doc.id in state.attachedDocIds
                            FilterChip(
                                selected = selected,
                                onClick = { viewModel.toggleAttachedDocument(doc.id) },
                                label = {
                                    Text("${doc.fileName} (${doc.fileFormat})", maxLines = 1, overflow = TextOverflow.Ellipsis)
                                },
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }
                }
            },
            confirmButton = {
                Button(onClick = { showDocPickerDialog = false }) { Text("Selesai") }
            }
        )
    }

    // Saved Conversation History Dialog
    if (showHistoryDialog) {
        AlertDialog(
            onDismissRequest = { showHistoryDialog = false },
            title = { Text("Riwayat Konsultasi Tersimpan") },
            text = {
                if (state.chatSessions.isEmpty()) {
                    Text("Belum ada riwayat konsultasi tersimpan.")
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        state.chatSessions.take(8).forEach { session ->
                            GlassCard(
                                onClick = {
                                    viewModel.loadChatSession(session)
                                    showHistoryDialog = false
                                },
                                contentPadding = PaddingValues(10.dp)
                            ) {
                                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                    Column(Modifier.weight(1f)) {
                                        Text(session.title, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        Text(session.persona, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                                    }
                                    IconButton(onClick = { sessionToDelete = session }) {
                                        Icon(Icons.Rounded.DeleteOutline, contentDescription = "Hapus sesi")
                                    }
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showHistoryDialog = false }) { Text("Tutup") }
            }
        )
    }

    // Business Quick Calculator Dialog inside Chat
    if (showCalculatorDialog) {
        QuickBusinessCalculatorDialog(
            currencyCode = state.profile.currencyCode,
            onDismiss = { showCalculatorDialog = false }
        )
    }

    sessionToDelete?.let { sess ->
        ConfirmDeleteDialog(
            title = "Hapus Riwayat Konsultasi?",
            message = "Sesi \"${sess.title}\" akan dihapus permanen dari cloud.",
            onConfirm = {
                viewModel.deleteChatSession(sess.id)
                sessionToDelete = null
            },
            onDismiss = { sessionToDelete = null }
        )
    }
}

@Composable
private fun ChatBubbleItem(
    message: LiveChatMessage,
    isStreaming: Boolean,
    onCopy: () -> Unit,
    onRegenerate: () -> Unit,
    onConvertActionPlan: () -> Unit
) {
    val biz = LocalBizColors.current
    val isUser = message.isUser
    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = if (isUser) Alignment.End else Alignment.Start
    ) {
        Surface(
            shape = RoundedCornerShape(
                topStart = 18.dp,
                topEnd = 18.dp,
                bottomStart = if (isUser) 18.dp else 4.dp,
                bottomEnd = if (isUser) 4.dp else 18.dp
            ),
            color = if (isUser) MaterialTheme.colorScheme.primary else biz.glassSurface,
            border = if (isUser) null else androidx.compose.foundation.BorderStroke(1.dp, biz.glassBorder),
            modifier = Modifier.fillMaxWidth(if (isUser) 0.86f else 0.96f)
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (!isUser) {
                    Text(
                        text = message.personaName,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
                if (message.text.isBlank() && isStreaming) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp)
                        Text("Menyusun rekomendasi berbasis data...", style = MaterialTheme.typography.bodySmall)
                    }
                } else {
                    RenderStructuredChatText(
                        text = message.text,
                        textColor = if (isUser) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface
                    )
                }

                if (!isUser && !isStreaming && message.text.isNotBlank()) {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.4f))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        TextButton(onClick = onCopy, contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)) {
                            Icon(Icons.Rounded.ContentCopy, contentDescription = null, modifier = Modifier.size(14.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Salin", style = MaterialTheme.typography.labelSmall)
                        }
                        TextButton(onClick = onRegenerate, contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)) {
                            Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(14.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Ulangi", style = MaterialTheme.typography.labelSmall)
                        }
                        TextButton(onClick = onConvertActionPlan, contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)) {
                            Icon(Icons.Rounded.AddTask, contentDescription = null, modifier = Modifier.size(14.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("+ Action Plan", style = MaterialTheme.typography.labelSmall)
                        }
                    }
                }
            }
        }
    }
}

/**
 * Renders chat text including clean structured tables when AI emits Markdown pipe tables.
 */
@Composable
private fun RenderStructuredChatText(text: String, textColor: androidx.compose.ui.graphics.Color) {
    val lines = text.lines()
    val blocks = mutableListOf<Pair<Boolean, List<String>>>()
    var i = 0
    while (i < lines.size) {
        if (lines[i].trim().startsWith("|") && lines[i].trim().endsWith("|")) {
            val tableLines = mutableListOf<String>()
            while (i < lines.size && lines[i].trim().startsWith("|")) {
                if (!lines[i].contains("---")) tableLines.add(lines[i])
                i++
            }
            if (tableLines.isNotEmpty()) blocks.add(true to tableLines)
        } else {
            val paraLines = mutableListOf<String>()
            while (i < lines.size && !(lines[i].trim().startsWith("|") && lines[i].trim().endsWith("|"))) {
                paraLines.add(lines[i])
                i++
            }
            val joined = paraLines.joinToString("\n").trim()
            if (joined.isNotEmpty()) blocks.add(false to listOf(joined))
        }
    }

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        blocks.forEach { (isTable, contentLines) ->
            if (!isTable) {
                Text(
                    text = contentLines.first(),
                    style = MaterialTheme.typography.bodyMedium,
                    color = textColor
                )
            } else {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
                ) {
                    Column(modifier = Modifier.fillMaxWidth().padding(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        contentLines.forEachIndexed { rIdx, rowLine ->
                            val cells = rowLine.trim().trim('|').split("|").map { it.trim() }
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                cells.forEach { cell ->
                                    Text(
                                        text = cell,
                                        style = if (rIdx == 0) MaterialTheme.typography.labelSmall else MaterialTheme.typography.bodySmall,
                                        fontWeight = if (rIdx == 0) FontWeight.Bold else FontWeight.Normal,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                            }
                            if (rIdx == 0) HorizontalDivider()
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun QuickBusinessCalculatorDialog(currencyCode: String, onDismiss: () -> Unit) {
    var hppText by remember { mutableStateOf("50000") }
    var priceText by remember { mutableStateOf("95000") }
    var fixedCostText by remember { mutableStateOf("18000000") }

    val hpp = hppText.toDoubleOrNull() ?: 0.0
    val price = priceText.toDoubleOrNull() ?: 0.0
    val fixed = fixedCostText.toDoubleOrNull() ?: 0.0
    val profitUnit = price - hpp
    val marginPct = if (price > 0.0) (profitUnit / price) * 100.0 else 0.0
    val markupPct = if (hpp > 0.0) (profitUnit / hpp) * 100.0 else 0.0
    val bepUnits = if (profitUnit > 0.0) fixed / profitUnit else null

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Kalkulator Bisnis Cepat") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = hppText,
                    onValueChange = { hppText = it.filter { c -> c.isDigit() || c == '.' } },
                    label = { Text("HPP / Modal per Unit ($currencyCode)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true
                )
                OutlinedTextField(
                    value = priceText,
                    onValueChange = { priceText = it.filter { c -> c.isDigit() || c == '.' } },
                    label = { Text("Harga Jual per Unit ($currencyCode)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true
                )
                OutlinedTextField(
                    value = fixedCostText,
                    onValueChange = { fixedCostText = it.filter { c -> c.isDigit() || c == '.' } },
                    label = { Text("Biaya Tetap Bulanan ($currencyCode)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true
                )
                Surface(shape = RoundedCornerShape(12.dp), color = MaterialTheme.colorScheme.primaryContainer) {
                    Column(Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text("Laba per Unit: ${CurrencyFormatter.formatFull(profitUnit, currencyCode)}", style = MaterialTheme.typography.titleSmall)
                        Text("Margin: ${CurrencyFormatter.formatPercent(marginPct)}  |  Markup: ${CurrencyFormatter.formatPercent(markupPct)}", style = MaterialTheme.typography.bodySmall)
                        Text(
                            "Break Even Point: ${bepUnits?.let { "${it.toInt()} unit (${CurrencyFormatter.formatCompact(it * price, currencyCode)})" } ?: "Harga jual harus > HPP"}",
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(onClick = onDismiss) { Text("Selesai") }
        }
    )
}
