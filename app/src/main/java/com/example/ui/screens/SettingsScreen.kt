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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccountCircle
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Business
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Group
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Logout
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.core.CurrencyFormatter
import com.example.data.model.TeamMember
import com.example.domain.RatioStatus
import com.example.ui.WorkspaceUiState
import com.example.ui.WorkspaceViewModel
import com.example.ui.auth.signOutSafely
import com.example.ui.components.ConfirmDeleteDialog
import com.example.ui.components.GlassCard
import com.example.ui.components.SectionHeader
import com.example.ui.components.StatusPill
import com.example.ui.theme.LocalBizColors
import com.google.firebase.Firebase
import com.google.firebase.auth.auth

@Composable
fun SettingsScreen(
    state: WorkspaceUiState,
    viewModel: WorkspaceViewModel
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val biz = LocalBizColors.current
    val user = Firebase.auth.currentUser
    val profile = state.profile

    var companyName by remember { mutableStateOf(profile.companyName) }
    var industry by remember { mutableStateOf(profile.industry) }
    var scale by remember { mutableStateOf(profile.businessScale) }
    var currency by remember { mutableStateOf(profile.currencyCode) }
    var activeMode by remember { mutableStateOf(profile.activeMode) }
    var revTargetStr by remember { mutableStateOf(profile.monthlyRevenueTarget.toLong().toString()) }
    var profitTargetStr by remember { mutableStateOf(profile.monthlyProfitTarget.toLong().toString()) }

    LaunchedEffect(profile.id, profile.updatedAt) {
        companyName = profile.companyName
        industry = profile.industry
        scale = profile.businessScale
        currency = profile.currencyCode
        activeMode = profile.activeMode
        revTargetStr = profile.monthlyRevenueTarget.toLong().toString()
        profitTargetStr = profile.monthlyProfitTarget.toLong().toString()
    }

    var showAddMemberDialog by remember { mutableStateOf(false) }
    var memberToDelete by remember { mutableStateOf<TeamMember?>(null) }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // 1. Account & Sign Out
        item {
            GlassCard {
                SectionHeader(
                    title = "Akun Google & Keamanan",
                    subtitle = "Workspace terisolasi penuh berdasarkan UID akun Anda",
                    icon = Icons.Rounded.AccountCircle
                )
                Spacer(Modifier.height(10.dp))
                Text(
                    text = user?.displayName ?: "Pengguna BizConsult AI",
                    style = MaterialTheme.typography.titleMedium
                )
                Text(
                    text = user?.email ?: state.profile.userId,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(12.dp))
                OutlinedButton(
                    onClick = { signOutSafely(context, scope) },
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = biz.danger),
                    modifier = Modifier.testTag("sign_out_button")
                ) {
                    Icon(Icons.Rounded.Logout, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Keluar dari Akun")
                }
            }
        }

        // 2. Company Profile & Preferences
        item {
            GlassCard {
                SectionHeader(
                    title = "Profil Perusahaan & Target Bisnis",
                    subtitle = "Digunakan oleh AI Consultant, Budget vs Actual, dan Report Center",
                    icon = Icons.Rounded.Business
                )
                Spacer(Modifier.height(10.dp))
                OutlinedTextField(
                    value = companyName,
                    onValueChange = { companyName = it },
                    label = { Text("Nama Perusahaan / Usaha") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("settings_company_name")
                )
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = industry,
                    onValueChange = { industry = it },
                    label = { Text("Industri / Bidang Usaha") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(8.dp))
                Text("Skala Bisnis:", style = MaterialTheme.typography.labelSmall)
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    listOf("UMKM", "MENENGAH", "KORPORAT").forEach { sc ->
                        FilterChip(selected = scale == sc, onClick = { scale = sc }, label = { Text(sc) })
                    }
                }
                Spacer(Modifier.height(6.dp))
                Text("Mode Antarmuka:", style = MaterialTheme.typography.labelSmall)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = activeMode == "FULL",
                        onClick = { activeMode = "FULL" },
                        label = { Text("Mode Bisnis Lengkap") }
                    )
                    FilterChip(
                        selected = activeMode == "UMKM",
                        onClick = { activeMode = "UMKM" },
                        label = { Text("Mode UMKM & Retail") }
                    )
                }
                Spacer(Modifier.height(6.dp))
                Text("Mata Uang Tampilan:", style = MaterialTheme.typography.labelSmall)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("IDR", "USD", "SGD", "EUR").forEach { c ->
                        FilterChip(selected = currency == c, onClick = { currency = c }, label = { Text(c) })
                    }
                }
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = revTargetStr,
                        onValueChange = { revTargetStr = it },
                        label = { Text("Target Omzet/Bln (IDR)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = profitTargetStr,
                        onValueChange = { profitTargetStr = it },
                        label = { Text("Target Laba/Bln (IDR)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }
                Spacer(Modifier.height(12.dp))
                Button(
                    onClick = {
                        viewModel.updateWorkspaceSettings(
                            companyName = companyName.trim().ifBlank { "Bisnis Saya" },
                            industry = industry.trim().ifBlank { "Retail & Layanan" },
                            businessScale = scale,
                            currencyCode = currency,
                            activeMode = activeMode,
                            monthlyRevenueTarget = revTargetStr.toDoubleOrNull()?.coerceAtLeast(0.0) ?: profile.monthlyRevenueTarget,
                            monthlyProfitTarget = profitTargetStr.toDoubleOrNull()?.coerceAtLeast(0.0) ?: profile.monthlyProfitTarget
                        )
                    },
                    modifier = Modifier.fillMaxWidth().testTag("settings_save_profile_btn")
                ) {
                    Icon(Icons.Rounded.Save, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Simpan Profil & Preferensi")
                }
            }
        }

        // 3. Appearance & Accessibility (Dark Mode + Reduced Motion)
        item {
            GlassCard {
                SectionHeader(
                    title = "Tampilan & Aksesibilitas",
                    subtitle = "Light Mode Ice Blue aktif secara default; tersedia Dark Mode & Reduced Motion",
                    icon = Icons.Rounded.Palette
                )
                Spacer(Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Dark Mode (Navy Gelap)", style = MaterialTheme.typography.titleSmall)
                        Text("Mengubah permukaan menjadi tema malam nyaman mata", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Switch(
                        checked = profile.darkMode,
                        onCheckedChange = { enabled -> viewModel.updateWorkspaceSettings(darkMode = enabled) },
                        modifier = Modifier.testTag("settings_dark_mode_switch")
                    )
                }
                HorizontalDivider(Modifier.padding(vertical = 8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Reduced Motion (Kurangi Animasi)", style = MaterialTheme.typography.titleSmall)
                        Text("Menonaktifkan animasi shimmer/transisi untuk kenyamanan mata & performa", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Switch(
                        checked = profile.reducedMotion,
                        onCheckedChange = { enabled -> viewModel.updateWorkspaceSettings(reducedMotion = enabled) },
                        modifier = Modifier.testTag("settings_reduced_motion_switch")
                    )
                }
            }
        }

        // 4. Team Management
        item {
            GlassCard {
                SectionHeader(
                    title = "Manajemen Tim & PIC",
                    subtitle = "${state.teamMembers.size} anggota tim terdaftar",
                    icon = Icons.Rounded.Group,
                    trailing = {
                        Button(
                            onClick = { showAddMemberDialog = true },
                            modifier = Modifier.testTag("settings_add_team_btn")
                        ) {
                            Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Anggota")
                        }
                    }
                )
                Spacer(Modifier.height(8.dp))
                if (state.teamMembers.isEmpty()) {
                    Text(
                        "Belum ada anggota tim ditambahkan. Daftarkan manajer, staf keuangan, atau operasional sebagai referensi PIC Action Plan.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    state.teamMembers.forEachIndexed { idx, m ->
                        if (idx > 0) HorizontalDivider(Modifier.padding(vertical = 6.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(m.name, style = MaterialTheme.typography.titleSmall)
                                Text(
                                    "${m.roleTitle} • ${m.department}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            StatusPill(m.accessLevel, RatioStatus.NEUTRAL)
                            IconButton(onClick = { memberToDelete = m }) {
                                Icon(Icons.Rounded.DeleteOutline, contentDescription = "Hapus anggota", tint = biz.danger)
                            }
                        }
                    }
                }
            }
        }

        // 5. Activity Audit Trail
        item {
            SectionHeader(
                title = "Riwayat Aktivitas Workspace",
                subtitle = "Log audit otomatis untuk transaksi, dokumen, analisis AI & ekspor",
                icon = Icons.Rounded.History
            )
        }

        if (state.activityLogs.isEmpty()) {
            item {
                GlassCard {
                    Text(
                        "Belum ada aktivitas tercatat.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        } else {
            items(state.activityLogs.take(25), key = { it.id }) { log ->
                GlassCard(contentPadding = PaddingValues(12.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(log.action, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                        StatusPill(log.module, RatioStatus.NEUTRAL)
                    }
                    if (log.details.isNotBlank()) {
                        Text(log.details, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    log.createdAt?.let { ts ->
                        Text(
                            CurrencyFormatter.formatDateTime(ts.toDate().time),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }

    if (showAddMemberDialog) {
        AddTeamMemberDialog(
            onDismiss = { showAddMemberDialog = false },
            onSave = { member ->
                viewModel.addTeamMember(member)
                showAddMemberDialog = false
            }
        )
    }

    memberToDelete?.let { m ->
        ConfirmDeleteDialog(
            title = "Hapus Anggota Tim?",
            message = "\"${m.name}\" (${m.roleTitle}) akan dihapus dari daftar tim workspace.",
            onConfirm = {
                viewModel.deleteTeamMember(m.id)
                memberToDelete = null
            },
            onDismiss = { memberToDelete = null }
        )
    }
}

@Composable
private fun AddTeamMemberDialog(
    onDismiss: () -> Unit,
    onSave: (TeamMember) -> Unit
) {
    var name by remember { mutableStateOf("") }
    var role by remember { mutableStateOf("Manajer Keuangan") }
    var dept by remember { mutableStateOf("Finance") }
    var level by remember { mutableStateOf("MANAGER") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Tambah Anggota Tim") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Nama Lengkap *") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("team_name_input")
                )
                OutlinedTextField(
                    value = role,
                    onValueChange = { role = it },
                    label = { Text("Jabatan") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = dept,
                    onValueChange = { dept = it },
                    label = { Text("Departemen") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Text("Hak Akses:", style = MaterialTheme.typography.labelSmall)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf("OWNER", "MANAGER", "ANALYST", "VIEWER").forEach { lvl ->
                        FilterChip(selected = level == lvl, onClick = { level = lvl }, label = { Text(lvl) })
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (name.isNotBlank()) {
                        onSave(
                            TeamMember(
                                name = name.trim(),
                                roleTitle = role.trim().ifBlank { "Staf" },
                                department = dept.trim().ifBlank { "Operasional" },
                                accessLevel = level
                            )
                        )
                    }
                },
                modifier = Modifier.testTag("team_save_button")
            ) { Text("Tambah") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Batal") } }
    )
}
