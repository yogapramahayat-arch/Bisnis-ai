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
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AssignmentTurnedIn
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Timeline
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.core.CurrencyFormatter
import com.example.data.model.ActionPlanItem
import com.example.data.model.ActionPriority
import com.example.data.model.ActionStatus
import com.example.domain.RatioStatus
import com.example.ui.WorkspaceUiState
import com.example.ui.WorkspaceViewModel
import com.example.ui.components.ConfirmDeleteDialog
import com.example.ui.components.GlassCard
import com.example.ui.components.SectionHeader
import com.example.ui.components.StatusPill
import com.example.ui.theme.LocalBizColors
import kotlin.math.roundToLong

@Composable
fun ActionPlanScreen(
    state: WorkspaceUiState,
    viewModel: WorkspaceViewModel
) {
    val cur = state.profile.currencyCode
    val biz = LocalBizColors.current

    var statusFilter by remember { mutableStateOf<ActionStatus?>(null) }
    var searchQuery by remember { mutableStateOf("") }
    var editingPlan by remember { mutableStateOf<ActionPlanItem?>(null) }
    var showEditorDialog by remember { mutableStateOf(false) }
    var planToDelete by remember { mutableStateOf<ActionPlanItem?>(null) }
    var evaluationCadence by remember { mutableStateOf("Mingguan") }

    val plans = state.actionPlans
    val completedCount = plans.count { it.status == ActionStatus.SELESAI.name }
    val avgBaselineRev = plans.map { it.baselineRevenue }.filter { it > 0.0 }.average().takeIf { !it.isNaN() } ?: 0.0
    val avgPostRev = plans.map { it.postRevenue }.filter { it > 0.0 }.average().takeIf { !it.isNaN() } ?: state.summary.totalRevenue
    val avgBaselineMargin = plans.map { it.baselineMargin }.filter { it != 0.0 }.average().takeIf { !it.isNaN() } ?: 0.0
    val avgPostMargin = plans.map { it.postMargin }.filter { it != 0.0 }.average().takeIf { !it.isNaN() } ?: (state.summary.netProfitMarginPct ?: 0.0)

    val filteredPlans = plans.filter { p ->
        val matchStatus = statusFilter == null || p.status == statusFilter!!.name
        val q = searchQuery.trim()
        val matchQuery = q.isEmpty() ||
            p.title.contains(q, ignoreCase = true) ||
            p.ownerName.contains(q, ignoreCase = true) ||
            p.description.contains(q, ignoreCase = true)
        matchStatus && matchQuery
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Summary & Before-After Impact Comparison
        item {
            GlassCard {
                SectionHeader(
                    title = "Strategy & Action Plan Tracker",
                    subtitle = "Pantau eksekusi rekomendasi konsultan & dampak sebelum-sesudah.",
                    icon = Icons.Rounded.AssignmentTurnedIn,
                    trailing = {
                        Button(
                            onClick = {
                                editingPlan = null
                                showEditorDialog = true
                            },
                            modifier = Modifier.testTag("add_action_plan_button")
                        ) {
                            Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Baru")
                        }
                    }
                )
                Spacer(Modifier.height(12.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Surface(
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f)
                    ) {
                        Column(Modifier.padding(12.dp)) {
                            Text("Progres Keseluruhan", style = MaterialTheme.typography.labelSmall)
                            Text(
                                CurrencyFormatter.formatPercent(state.summary.actionPlanCompletionPct),
                                style = MaterialTheme.typography.headlineSmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                            Text("$completedCount dari ${plans.size} selesai", style = MaterialTheme.typography.labelSmall)
                        }
                    }
                    Surface(
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(14.dp),
                        color = biz.successContainer.copy(alpha = 0.65f)
                    ) {
                        Column(Modifier.padding(12.dp)) {
                            Text("Dampak Margin", style = MaterialTheme.typography.labelSmall)
                            val deltaMargin = avgPostMargin - avgBaselineMargin
                            Text(
                                CurrencyFormatter.formatPercent(deltaMargin, includeSign = true),
                                style = MaterialTheme.typography.headlineSmall,
                                color = if (deltaMargin >= 0) biz.success else biz.danger
                            )
                            Text(
                                "${CurrencyFormatter.formatPercent(avgBaselineMargin)} → ${CurrencyFormatter.formatPercent(avgPostMargin)}",
                                style = MaterialTheme.typography.labelSmall
                            )
                        }
                    }
                }
                if (avgBaselineRev > 0.0) {
                    Spacer(Modifier.height(8.dp))
                    Text(
                        "Perbandingan Omzet Sebelum vs Sesudah: ${CurrencyFormatter.formatCompact(avgBaselineRev, cur)} → ${CurrencyFormatter.formatCompact(avgPostRev, cur)}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        // Periodic Evaluation Card (Mingguan / Bulanan / Kuartalan)
        item {
            GlassCard {
                SectionHeader(
                    title = "Evaluasi Pendampingan Berkala",
                    subtitle = "Ringkasan perkembangan implementasi berbasis data aktual terbaru",
                    icon = Icons.Rounded.Timeline
                )
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("Mingguan", "Bulanan", "Kuartalan").forEach { cadence ->
                        FilterChip(
                            selected = evaluationCadence == cadence,
                            onClick = { evaluationCadence = cadence },
                            label = { Text(cadence) }
                        )
                    }
                }
                Spacer(Modifier.height(8.dp))
                val inProgressCount = plans.count { it.status == ActionStatus.BERJALAN.name }
                val delayedCount = plans.count { it.status == ActionStatus.TERTUNDA.name }
                Text(
                    text = "Evaluasi $evaluationCadence • Skor Kesehatan Bisnis: ${state.summary.healthDiagnostic.totalScore}/100 (${state.summary.healthDiagnostic.category}). " +
                        "Terdapat $inProgressCount rencana sedang berjalan, $completedCount telah selesai (terkunci untuk audit dampak), dan $delayedCount tertunda. " +
                        if (delayedCount > 0) "Prioritaskan penyelesaian tugas tertunda atau revisi PIC/tenggat." else "Ritme eksekusi konsisten; lanjutkan pemantauan margin bersih.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        // Filter & Search
        item {
            GlassCard {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    placeholder = { Text("Cari action plan atau penanggung jawab (PIC)...") },
                    leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth().testTag("action_plan_search_input")
                )
                Spacer(Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilterChip(
                        selected = statusFilter == null,
                        onClick = { statusFilter = null },
                        label = { Text("Semua (${plans.size})") }
                    )
                    ActionStatus.entries.forEach { st ->
                        FilterChip(
                            selected = statusFilter == st,
                            onClick = { statusFilter = if (statusFilter == st) null else st },
                            label = { Text(st.label) }
                        )
                    }
                }
            }
        }

        // Action Plan Items
        if (filteredPlans.isEmpty()) {
            item {
                GlassCard {
                    Text(
                        "Belum ada action plan yang sesuai. Buat rencana aksi manual atau konversikan langsung dari rekomendasi AI Consultant / Document Intelligence.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        } else {
            items(filteredPlans, key = { it.id }) { plan ->
                val statusEnum = ActionStatus.safeValueOf(plan.status)
                val priorityEnum = ActionPriority.safeValueOf(plan.priority)
                val isCompleted = statusEnum == ActionStatus.SELESAI
                val statusColor = when (statusEnum) {
                    ActionStatus.SELESAI -> RatioStatus.GOOD
                    ActionStatus.BERJALAN -> RatioStatus.NEUTRAL
                    ActionStatus.TERTUNDA -> RatioStatus.DANGER
                    ActionStatus.BELUM_MULAI -> RatioStatus.WARNING
                }
                GlassCard {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.Top
                    ) {
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                                StatusPill(priorityEnum.label, when (priorityEnum) {
                                    ActionPriority.TINGGI -> RatioStatus.DANGER
                                    ActionPriority.SEDANG -> RatioStatus.WARNING
                                    ActionPriority.RENDAH -> RatioStatus.GOOD
                                })
                                StatusPill(statusEnum.label, statusColor)
                                if (isCompleted) {
                                    Icon(Icons.Rounded.Lock, contentDescription = "Terkunci audit", modifier = Modifier.size(14.dp), tint = biz.success)
                                }
                            }
                            Text(plan.title, style = MaterialTheme.typography.titleMedium)
                            if (plan.description.isNotBlank()) {
                                Text(plan.description, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                        Row {
                            IconButton(onClick = {
                                editingPlan = plan
                                showEditorDialog = true
                            }) {
                                Icon(Icons.Rounded.Edit, contentDescription = "Edit action plan")
                            }
                            IconButton(onClick = { planToDelete = plan }) {
                                Icon(Icons.Rounded.DeleteOutline, contentDescription = "Hapus action plan", tint = biz.danger)
                            }
                        }
                    }

                    Spacer(Modifier.height(8.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text("PIC: ${plan.ownerName}", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.SemiBold)
                        Text("Tenggat: ${CurrencyFormatter.formatDate(plan.deadlineEpochMs)}", style = MaterialTheme.typography.labelSmall)
                    }
                    Spacer(Modifier.height(6.dp))
                    LinearProgressIndicator(
                        progress = { (plan.progressPercent / 100f).coerceIn(0f, 1f) },
                        modifier = Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(50)),
                        color = if (isCompleted) biz.success else MaterialTheme.colorScheme.primary,
                        trackColor = MaterialTheme.colorScheme.primaryContainer
                    )
                    Spacer(Modifier.height(6.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text("Progres: ${plan.progressPercent}%", style = MaterialTheme.typography.labelSmall)
                        Text("Est. Biaya: ${CurrencyFormatter.formatCompact(plan.estimatedCost, cur)}", style = MaterialTheme.typography.labelSmall)
                    }
                    if (plan.successTarget.isNotBlank()) {
                        Spacer(Modifier.height(4.dp))
                        Text("Target KPI: ${plan.successTarget}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                    }
                    if (plan.evaluationNotes.isNotBlank()) {
                        HorizontalDivider(Modifier.padding(vertical = 6.dp))
                        Text("Evaluasi: ${plan.evaluationNotes}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }
    }

    if (showEditorDialog) {
        ActionPlanEditorDialog(
            existing = editingPlan,
            baselineRevenue = state.summary.totalRevenue,
            baselineMargin = state.summary.netProfitMarginPct ?: 0.0,
            onDismiss = { showEditorDialog = false },
            onSave = { item, existingIsCompleted ->
                viewModel.saveActionPlan(item, existingIsCompleted = existingIsCompleted)
                showEditorDialog = false
            }
        )
    }

    planToDelete?.let { plan ->
        ConfirmDeleteDialog(
            title = "Hapus Action Plan?",
            message = "Rencana aksi \"${plan.title}\" akan dihapus permanen dari workspace.",
            onConfirm = {
                viewModel.deleteActionPlan(plan.id)
                planToDelete = null
            },
            onDismiss = { planToDelete = null }
        )
    }
}

@Composable
private fun ActionPlanEditorDialog(
    existing: ActionPlanItem?,
    baselineRevenue: Double,
    baselineMargin: Double,
    onDismiss: () -> Unit,
    onSave: (ActionPlanItem, Boolean) -> Unit
) {
    val isLockedCompleted = existing?.status == ActionStatus.SELESAI.name

    var title by remember { mutableStateOf(existing?.title ?: "") }
    var description by remember { mutableStateOf(existing?.description ?: "") }
    var priority by remember { mutableStateOf(existing?.let { ActionPriority.safeValueOf(it.priority) } ?: ActionPriority.TINGGI) }
    var ownerName by remember { mutableStateOf(existing?.ownerName ?: "Pemilik Bisnis") }
    var daysFromNow by remember { mutableStateOf("14") }
    var estimatedCostStr by remember { mutableStateOf(existing?.estimatedCost?.toLong()?.toString() ?: "0") }
    var successTarget by remember { mutableStateOf(existing?.successTarget ?: "") }
    var status by remember { mutableStateOf(existing?.let { ActionStatus.safeValueOf(it.status) } ?: ActionStatus.BELUM_MULAI) }
    var progress by remember { mutableFloatStateOf((existing?.progressPercent ?: 0L).toFloat()) }
    var evaluationNotes by remember { mutableStateOf(existing?.evaluationNotes ?: "") }
    var postRevStr by remember { mutableStateOf((existing?.postRevenue?.takeIf { it > 0.0 } ?: baselineRevenue).toLong().toString()) }
    var postMarginStr by remember { mutableStateOf(String.format("%.1f", existing?.postMargin?.takeIf { it != 0.0 } ?: baselineMargin)) }
    var err by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                when {
                    existing == null -> "Buat Action Plan Baru"
                    isLockedCompleted -> "Evaluasi Pasca-Selesai (Terkunci)"
                    else -> "Edit Action Plan"
                }
            )
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (isLockedCompleted) {
                    Text(
                        "Tugas berstatus SELESAI terkunci untuk menjaga integritas audit. Anda dapat memperbarui Catatan Evaluasi serta Omzet & Margin pasca-implementasi.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                } else {
                    OutlinedTextField(
                        value = title,
                        onValueChange = { title = it },
                        label = { Text("Judul Rencana Aksi *") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("ap_title_input")
                    )
                    OutlinedTextField(
                        value = description,
                        onValueChange = { description = it },
                        label = { Text("Deskripsi & Langkah Kerja") },
                        modifier = Modifier.fillMaxWidth()
                    )
                    Text("Prioritas:", style = MaterialTheme.typography.labelSmall)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        ActionPriority.entries.forEach { p ->
                            FilterChip(selected = priority == p, onClick = { priority = p }, label = { Text(p.label) })
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = ownerName,
                            onValueChange = { ownerName = it },
                            label = { Text("PIC") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        if (existing == null) {
                            OutlinedTextField(
                                value = daysFromNow,
                                onValueChange = { daysFromNow = it },
                                label = { Text("Tenggat (Hari)") },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = estimatedCostStr,
                            onValueChange = { estimatedCostStr = it },
                            label = { Text("Est. Biaya (IDR)") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = successTarget,
                            onValueChange = { successTarget = it },
                            label = { Text("Target KPI") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    Text("Status:", style = MaterialTheme.typography.labelSmall)
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        ActionStatus.entries.forEach { st ->
                            FilterChip(
                                selected = status == st,
                                onClick = {
                                    status = st
                                    if (st == ActionStatus.SELESAI) progress = 100f
                                },
                                label = { Text(st.label) }
                            )
                        }
                    }
                    Text("Progres: ${progress.toInt()}%", style = MaterialTheme.typography.labelSmall)
                    Slider(
                        value = progress,
                        onValueChange = { progress = it },
                        valueRange = 0f..100f
                    )
                }

                // Evaluation fields (always editable, including terminal SELESAI records)
                OutlinedTextField(
                    value = evaluationNotes,
                    onValueChange = { evaluationNotes = it },
                    label = { Text("Catatan Evaluasi & Dampak") },
                    modifier = Modifier.fillMaxWidth().testTag("ap_eval_input")
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = postRevStr,
                        onValueChange = { postRevStr = it },
                        label = { Text("Omzet Pasca-Aksi") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = postMarginStr,
                        onValueChange = { postMarginStr = it },
                        label = { Text("Margin Pasca (%)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }

                if (err != null) {
                    Text(err!!, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (!isLockedCompleted && title.isBlank()) {
                        err = "Judul action plan wajib diisi."
                        return@Button
                    }
                    val deadlineMs = existing?.deadlineEpochMs?.takeIf { it > 0L }
                        ?: (System.currentTimeMillis() + (daysFromNow.toLongOrNull()?.coerceIn(1L, 730L) ?: 14L) * 86_400_000L)
                    val updated = (existing ?: ActionPlanItem(
                        baselineRevenue = baselineRevenue,
                        baselineMargin = baselineMargin,
                        sourceModule = "Action Plan"
                    )).copy(
                        title = if (isLockedCompleted) existing!!.title else title.trim(),
                        description = if (isLockedCompleted) existing!!.description else description.trim(),
                        priority = if (isLockedCompleted) existing!!.priority else priority.name,
                        ownerName = if (isLockedCompleted) existing!!.ownerName else ownerName.trim().ifBlank { "Pemilik Bisnis" },
                        deadlineEpochMs = deadlineMs,
                        estimatedCost = if (isLockedCompleted) existing!!.estimatedCost else (estimatedCostStr.toDoubleOrNull()?.coerceAtLeast(0.0) ?: 0.0),
                        successTarget = if (isLockedCompleted) existing!!.successTarget else successTarget.trim(),
                        status = if (isLockedCompleted) existing!!.status else status.name,
                        progressPercent = if (isLockedCompleted) existing!!.progressPercent else progress.roundToLong().coerceIn(0L, 100L),
                        evaluationNotes = evaluationNotes.trim(),
                        postRevenue = postRevStr.toDoubleOrNull() ?: baselineRevenue,
                        postMargin = postMarginStr.replace(",", ".").toDoubleOrNull() ?: baselineMargin
                    )
                    onSave(updated, isLockedCompleted)
                },
                modifier = Modifier.testTag("ap_save_button")
            ) { Text("Simpan") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Batal") } }
    )
}
