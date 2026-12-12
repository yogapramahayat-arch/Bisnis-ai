package com.example.ui

import android.content.Context
import android.net.Uri
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.model.ActionPlanItem
import com.example.data.model.ActionPriority
import com.example.data.model.ActionStatus
import com.example.data.model.ActivityLog
import com.example.data.model.AnalysisMethod
import com.example.data.model.BusinessAnalysisRecord
import com.example.data.model.BusinessDocument
import com.example.data.model.ChatSession
import com.example.data.model.ConsultantPersona
import com.example.data.model.FinancialTransaction
import com.example.data.model.InventoryItem
import com.example.data.model.TeamMember
import com.example.data.model.TimePeriodFilter
import com.example.data.model.WorkspaceProfile
import com.example.data.repository.BizConsultAiRepository
import com.example.data.repository.BizConsultRepository
import com.example.domain.DocumentParserEngine
import com.example.domain.FinancialEngine
import com.example.domain.FinancialSummary
import com.example.domain.ReportBundle
import com.example.domain.SimulatorInput
import com.example.domain.SimulatorResult
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class LiveChatMessage(
    val id: String,
    val isUser: Boolean,
    val text: String,
    val personaName: String,
    val timestampMs: Long = System.currentTimeMillis()
)

data class DocumentWorkflowProgress(
    val active: Boolean = false,
    val fileName: String = "",
    val currentStageIndex: Int = 0, // 1..13
    val currentStageLabel: String = "",
    val error: String? = null
)

data class WorkspaceUiState(
    val isLoading: Boolean = true,
    val errorMessage: String? = null,
    val snackbarMessage: String? = null,
    val profile: WorkspaceProfile = WorkspaceProfile(),
    val transactions: List<FinancialTransaction> = emptyList(),
    val inventory: List<InventoryItem> = emptyList(),
    val documents: List<BusinessDocument> = emptyList(),
    val actionPlans: List<ActionPlanItem> = emptyList(),
    val analyses: List<BusinessAnalysisRecord> = emptyList(),
    val chatSessions: List<ChatSession> = emptyList(),
    val teamMembers: List<TeamMember> = emptyList(),
    val activityLogs: List<ActivityLog> = emptyList(),
    val periodFilter: TimePeriodFilter = TimePeriodFilter.ALL,
    val summary: FinancialSummary = FinancialEngine.computeSummary(
        emptyList(), emptyList(), emptyList(), WorkspaceProfile(), TimePeriodFilter.ALL
    ),
    val isBusyAction: Boolean = false,
    // Dashboard AI Strategic Insights
    val dashboardInsights: String = "",
    val isGeneratingInsights: Boolean = false,
    val insightsError: String? = null,
    // AI Consultant Chat
    val activePersona: ConsultantPersona = ConsultantPersona.CEO,
    val attachedDocIds: Set<String> = emptySet(),
    val chatMessages: List<LiveChatMessage> = emptyList(),
    val isStreamingChat: Boolean = false,
    val chatError: String? = null,
    // Document Intelligence
    val docProgress: DocumentWorkflowProgress = DocumentWorkflowProgress(),
    val crossAnalysisResult: String = "",
    val isRunningCrossAnalysis: Boolean = false,
    val crossAnalysisError: String? = null,
    val revisedWordDraft: String = "",
    val isGeneratingRevision: Boolean = false,
    // Business Analytics (13 methods)
    val isRunningFramework: Boolean = false,
    val frameworkError: String? = null,
    val latestFrameworkResult: String = "",
    // Business Simulator
    val simulatorInput: SimulatorInput = SimulatorInput(),
    val simulatorResult: SimulatorResult = FinancialEngine.simulate(SimulatorInput())
)

class WorkspaceViewModel(
    private val repository: BizConsultRepository,
    private val aiRepository: BizConsultAiRepository,
    val currentUserId: String
) : ViewModel() {

    private val _periodFilter = MutableStateFlow(TimePeriodFilter.ALL)
    private val _localState = MutableStateFlow(WorkspaceUiState())

    private val profileFlow = repository.observeProfile(currentUserId)
        .catch { handleStreamError("profil", it); emit(null) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), null)

    private val transactionsFlow = repository.observeTransactions(currentUserId)
        .catch { handleStreamError("transaksi", it); emit(emptyList()) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    private val inventoryFlow = repository.observeInventory(currentUserId)
        .catch { handleStreamError("persediaan", it); emit(emptyList()) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    private val documentsFlow = repository.observeDocuments(currentUserId)
        .catch { handleStreamError("dokumen", it); emit(emptyList()) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    private val actionPlansFlow = repository.observeActionPlans(currentUserId)
        .catch { handleStreamError("action plan", it); emit(emptyList()) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    private val analysesFlow = repository.observeAnalyses(currentUserId)
        .catch { handleStreamError("analisis bisnis", it); emit(emptyList()) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    private val chatSessionsFlow = repository.observeChatSessions(currentUserId)
        .catch { handleStreamError("riwayat chat", it); emit(emptyList()) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    private val teamFlow = repository.observeTeamMembers(currentUserId)
        .catch { handleStreamError("tim", it); emit(emptyList()) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    private val logsFlow = repository.observeActivityLogs(currentUserId)
        .catch { handleStreamError("log aktivitas", it); emit(emptyList()) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    private val _uiState = MutableStateFlow(WorkspaceUiState())
    val uiState: StateFlow<WorkspaceUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            repository.ensureWorkspaceProfile(currentUserId)
                .onFailure { err ->
                    _localState.update { it.copy(errorMessage = err.localizedMessage ?: "Gagal memuat profil workspace.") }
                }
        }

        // Combine Firestore real-time streams + local UI state into single reactive UiState
        viewModelScope.launch {
            val coreFlow = combine(
                profileFlow,
                transactionsFlow,
                inventoryFlow,
                documentsFlow,
                actionPlansFlow
            ) { prof, txs, inv, docs, plans ->
                CoreDataBundle(prof ?: WorkspaceProfile(userId = currentUserId), txs, inv, docs, plans)
            }
            val secondaryFlow = combine(
                analysesFlow,
                chatSessionsFlow,
                teamFlow,
                logsFlow,
                _periodFilter
            ) { analyses, chats, team, logs, period ->
                SecondaryDataBundle(analyses, chats, team, logs, period)
            }

            combine(coreFlow, secondaryFlow, _localState) { core, sec, local ->
                val computedSummary = FinancialEngine.computeSummary(
                    allTransactions = core.transactions,
                    inventory = core.inventory,
                    actionPlans = core.actionPlans,
                    profile = core.profile,
                    periodFilter = sec.period
                )
                local.copy(
                    isLoading = false,
                    profile = core.profile,
                    transactions = core.transactions,
                    inventory = core.inventory,
                    documents = core.documents,
                    actionPlans = core.actionPlans,
                    analyses = sec.analyses,
                    chatSessions = sec.chats,
                    teamMembers = sec.team,
                    activityLogs = sec.logs,
                    periodFilter = sec.period,
                    summary = computedSummary
                )
            }.collect { combined ->
                _uiState.value = combined
            }
        }
    }

    private data class CoreDataBundle(
        val profile: WorkspaceProfile,
        val transactions: List<FinancialTransaction>,
        val inventory: List<InventoryItem>,
        val documents: List<BusinessDocument>,
        val actionPlans: List<ActionPlanItem>
    )

    private data class SecondaryDataBundle(
        val analyses: List<BusinessAnalysisRecord>,
        val chats: List<ChatSession>,
        val team: List<TeamMember>,
        val logs: List<ActivityLog>,
        val period: TimePeriodFilter
    )

    private fun handleStreamError(label: String, error: Throwable) {
        val firestoreError = generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
        if (firestoreError == null && error is CancellationException) throw error
        val root = firestoreError ?: error
        Log.w(TAG, "Stream error on $label", root)
        _localState.update { it.copy(errorMessage = "Gagal sinkronisasi $label: ${root.message}") }
    }

    fun clearSnackbar() = _localState.update { it.copy(snackbarMessage = null) }
    fun clearError() = _localState.update { it.copy(errorMessage = null) }
    fun setPeriodFilter(filter: TimePeriodFilter) { _periodFilter.value = filter }

    fun showMessage(msg: String) = _localState.update { it.copy(snackbarMessage = msg) }

    // ---------------- Demo Data & Workspace Profile ----------------

    fun loadDemoData() {
        viewModelScope.launch {
            _localState.update { it.copy(isBusyAction = true) }
            repository.loadDemoBusinessData(currentUserId)
                .onSuccess { _localState.update { it.copy(isBusyAction = false, snackbarMessage = "Data Demo [DEMO] berhasil dimuat.") } }
                .onFailure { e -> _localState.update { it.copy(isBusyAction = false, errorMessage = e.localizedMessage ?: "Gagal memuat data demo.") } }
        }
    }

    fun clearDemoData() {
        viewModelScope.launch {
            _localState.update { it.copy(isBusyAction = true) }
            repository.clearDemoBusinessData(currentUserId)
                .onSuccess { _localState.update { it.copy(isBusyAction = false, snackbarMessage = "Seluruh Data Demo telah dibersihkan.") } }
                .onFailure { e -> _localState.update { it.copy(isBusyAction = false, errorMessage = e.localizedMessage ?: "Gagal menghapus data demo.") } }
        }
    }

    fun updateWorkspaceSettings(
        companyName: String? = null,
        industry: String? = null,
        businessScale: String? = null,
        currencyCode: String? = null,
        activeMode: String? = null,
        monthlyRevenueTarget: Double? = null,
        monthlyProfitTarget: Double? = null,
        darkMode: Boolean? = null,
        reducedMotion: Boolean? = null
    ) {
        viewModelScope.launch {
            repository.updateProfile(
                uid = currentUserId,
                companyName = companyName,
                industry = industry,
                businessScale = businessScale,
                currencyCode = currencyCode,
                activeMode = activeMode,
                monthlyRevenueTarget = monthlyRevenueTarget,
                monthlyProfitTarget = monthlyProfitTarget,
                darkMode = darkMode,
                reducedMotion = reducedMotion
            ).onSuccess {
                _localState.update { it.copy(snackbarMessage = "Pengaturan workspace diperbarui.") }
                repository.logActivity(currentUserId, "Perbarui Pengaturan", "Settings", "Profil atau preferensi workspace diubah.")
            }.onFailure { e ->
                _localState.update { it.copy(errorMessage = e.localizedMessage ?: "Gagal menyimpan pengaturan.") }
            }
        }
    }

    // ---------------- Dashboard AI Strategic Insights ----------------

    fun refreshDashboardInsights() {
        val state = _uiState.value
        if (!state.summary.hasData) {
            _localState.update {
                it.copy(insightsError = "Belum ada data keuangan aktual. Tambahkan transaksi atau muat Data Demo terlebih dahulu.")
            }
            return
        }
        viewModelScope.launch {
            _localState.update { it.copy(isGeneratingInsights = true, insightsError = null) }
            try {
                val text = aiRepository.generateDashboardInsights(
                    profile = state.profile,
                    summary = state.summary,
                    docsCount = state.documents.size
                )
                _localState.update { it.copy(isGeneratingInsights = false, dashboardInsights = text) }
                repository.logActivity(currentUserId, "Generate AI Insights", "Dashboard", "Analisis strategis dashboard diperbarui.")
            } catch (e: TimeoutCancellationException) {
                _localState.update { it.copy(isGeneratingInsights = false, insightsError = "Permintaan AI melebihi batas waktu. Silakan coba lagi.") }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Dashboard insights failed", e)
                _localState.update { it.copy(isGeneratingInsights = false, insightsError = e.localizedMessage ?: "Gagal menghasilkan AI Strategic Insights.") }
            }
        }
    }

    // ---------------- Financial Transactions & UMKM Inventory ----------------

    fun saveTransaction(tx: FinancialTransaction) {
        viewModelScope.launch {
            _localState.update { it.copy(isBusyAction = true) }
            repository.saveTransaction(currentUserId, tx)
                .onSuccess {
                    _localState.update { it.copy(isBusyAction = false, snackbarMessage = "Transaksi berhasil disimpan.") }
                    repository.logActivity(currentUserId, "Simpan Transaksi", "Financial", "${tx.title} (${tx.type})")
                }
                .onFailure { e ->
                    _localState.update { it.copy(isBusyAction = false, errorMessage = e.localizedMessage ?: "Gagal menyimpan transaksi.") }
                }
        }
    }

    fun deleteTransaction(id: String) {
        viewModelScope.launch {
            repository.deleteTransaction(currentUserId, id)
                .onSuccess {
                    _localState.update { it.copy(snackbarMessage = "Transaksi dihapus.") }
                    repository.logActivity(currentUserId, "Hapus Transaksi", "Financial", "Menghapus transaksi $id")
                }
                .onFailure { e -> _localState.update { it.copy(errorMessage = e.localizedMessage ?: "Gagal menghapus transaksi.") } }
        }
    }

    fun saveInventoryItem(item: InventoryItem) {
        viewModelScope.launch {
            _localState.update { it.copy(isBusyAction = true) }
            repository.saveInventoryItem(currentUserId, item)
                .onSuccess {
                    _localState.update { it.copy(isBusyAction = false, snackbarMessage = "Data produk persediaan disimpan.") }
                    repository.logActivity(currentUserId, "Simpan Persediaan", "UMKM & Retail", item.name)
                }
                .onFailure { e ->
                    _localState.update { it.copy(isBusyAction = false, errorMessage = e.localizedMessage ?: "Gagal menyimpan produk.") }
                }
        }
    }

    fun deleteInventoryItem(id: String) {
        viewModelScope.launch {
            repository.deleteInventoryItem(currentUserId, id)
                .onSuccess { _localState.update { it.copy(snackbarMessage = "Produk dihapus dari persediaan.") } }
                .onFailure { e -> _localState.update { it.copy(errorMessage = e.localizedMessage ?: "Gagal menghapus produk.") } }
        }
    }

    // ---------------- AI Consultant Streaming Chat ----------------

    fun selectPersona(persona: ConsultantPersona) {
        _localState.update { it.copy(activePersona = persona, chatError = null) }
    }

    fun toggleAttachedDocument(docId: String) {
        _localState.update { state ->
            val updated = state.attachedDocIds.toMutableSet()
            if (!updated.add(docId)) updated.remove(docId)
            state.copy(attachedDocIds = updated)
        }
    }

    fun startNewChat() {
        _localState.update { it.copy(chatMessages = emptyList(), chatError = null) }
    }

    fun loadChatSession(session: ChatSession) {
        val persona = ConsultantPersona.entries.firstOrNull { it.displayName == session.persona } ?: ConsultantPersona.CEO
        val restored = listOf(
            LiveChatMessage(
                id = "restored_${session.id}",
                isUser = false,
                text = "Riwayat Konsultasi Tersimpan (${session.title}):\n\n${session.messagesSummary}",
                personaName = persona.displayName
            )
        )
        _localState.update { it.copy(activePersona = persona, chatMessages = restored, chatError = null, snackbarMessage = "Sesi konsultasi dimuat.") }
    }

    fun sendChatMessage(prompt: String) {
        val clean = prompt.trim()
        if (clean.isEmpty() || _localState.value.isStreamingChat) return
        val snapshot = _uiState.value
        val persona = snapshot.activePersona
        val attachedDocs = snapshot.documents.filter { it.id in snapshot.attachedDocIds }

        val historyPairs = snapshot.chatMessages.chunked(2).mapNotNull { pair ->
            if (pair.size == 2 && pair[0].isUser && !pair[1].isUser) pair[0].text to pair[1].text else null
        }.takeLast(6)

        val userMsg = LiveChatMessage("u_${System.currentTimeMillis()}", true, clean, persona.displayName)
        val aiMsgId = "a_${System.currentTimeMillis() + 1}"
        val placeholderAi = LiveChatMessage(aiMsgId, false, "", persona.displayName)

        _localState.update {
            it.copy(
                chatMessages = it.chatMessages + userMsg + placeholderAi,
                isStreamingChat = true,
                chatError = null
            )
        }

        viewModelScope.launch {
            try {
                aiRepository.streamConsultantReply(
                    persona = persona,
                    profile = snapshot.profile,
                    summary = snapshot.summary,
                    attachedDocs = attachedDocs,
                    historyPairs = historyPairs,
                    userMessage = clean
                ).collect { accumulated ->
                    _localState.update { st ->
                        st.copy(
                            chatMessages = st.chatMessages.map { m ->
                                if (m.id == aiMsgId) m.copy(text = accumulated) else m
                            }
                        )
                    }
                }
                _localState.update { it.copy(isStreamingChat = false) }
            } catch (e: TimeoutCancellationException) {
                _localState.update { st ->
                    st.copy(
                        isStreamingChat = false,
                        chatMessages = st.chatMessages.filterNot { it.id == aiMsgId && it.text.isBlank() },
                        chatError = "Respons konsultan AI melebihi batas waktu. Tekan Coba Lagi."
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Chat streaming failed", e)
                _localState.update { st ->
                    st.copy(
                        isStreamingChat = false,
                        chatMessages = st.chatMessages.filterNot { it.id == aiMsgId && it.text.isBlank() },
                        chatError = e.localizedMessage ?: "Gagal menerima jawaban AI Consultant."
                    )
                }
            }
        }
    }

    fun regenerateLastResponse() {
        val msgs = _localState.value.chatMessages
        val lastUser = msgs.lastOrNull { it.isUser } ?: return
        val trimmed = msgs.dropLastWhile { !it.isUser }.dropLast(1)
        _localState.update { it.copy(chatMessages = trimmed) }
        sendChatMessage(lastUser.text)
    }

    fun saveCurrentChatSession() {
        val state = _uiState.value
        if (state.chatMessages.isEmpty()) {
            showMessage("Belum ada percakapan untuk disimpan.")
            return
        }
        val title = state.chatMessages.firstOrNull { it.isUser }?.text?.take(70) ?: "Konsultasi ${state.activePersona.shortTitle}"
        val transcript = state.chatMessages.joinToString("\n\n") { m ->
            val who = if (m.isUser) "Anda" else m.personaName
            "[$who]: ${m.text}"
        }
        val docNames = state.documents.filter { it.id in state.attachedDocIds }.map { it.fileName }
        viewModelScope.launch {
            repository.saveChatSession(
                currentUserId,
                ChatSession(
                    title = title,
                    persona = state.activePersona.displayName,
                    attachedDocNames = docNames,
                    messagesSummary = transcript,
                    saved = true
                )
            ).onSuccess {
                showMessage("Hasil konsultasi berhasil disimpan ke riwayat.")
                repository.logActivity(currentUserId, "Simpan Konsultasi AI", "AI Consultant", title)
            }.onFailure { e ->
                _localState.update { it.copy(errorMessage = e.localizedMessage ?: "Gagal menyimpan sesi.") }
            }
        }
    }

    fun deleteChatSession(id: String) {
        viewModelScope.launch {
            repository.deleteChatSession(currentUserId, id)
                .onSuccess { showMessage("Riwayat konsultasi dihapus.") }
                .onFailure { e -> _localState.update { it.copy(errorMessage = e.localizedMessage ?: "Gagal menghapus sesi.") } }
        }
    }

    fun convertRecommendationToActionPlan(title: String, detail: String, sourceModule: String) {
        val summary = _uiState.value.summary
        val plan = ActionPlanItem(
            title = title.trim().take(160).ifEmpty { "Tindak Lanjut Rekomendasi AI" },
            description = detail.trim().take(2000),
            priority = ActionPriority.TINGGI.name,
            ownerName = "Pemilik Bisnis",
            deadlineEpochMs = System.currentTimeMillis() + 86_400_000L * 14,
            estimatedCost = 0.0,
            successTarget = "Perbaikan KPI margin dan efisiensi operasional terukur",
            status = ActionStatus.BELUM_MULAI.name,
            progressPercent = 0L,
            evaluationNotes = "Dikonversi langsung dari $sourceModule",
            baselineRevenue = summary.totalRevenue,
            baselineMargin = summary.netProfitMarginPct ?: 0.0,
            postRevenue = summary.totalRevenue,
            postMargin = summary.netProfitMarginPct ?: 0.0,
            sourceModule = sourceModule
        )
        saveActionPlan(plan, existingIsCompleted = false)
    }

    // ---------------- Document Intelligence (13-Stage Automatic Workflow + Cross Analysis) ----------------

    fun processUploadedDocuments(context: Context, uris: List<Uri>) {
        if (uris.isEmpty()) return
        val profile = _uiState.value.profile
        viewModelScope.launch {
            for ((index, uri) in uris.withIndex()) {
                val labelPrefix = if (uris.size > 1) "(${index + 1}/${uris.size}) " else ""
                try {
                    updateDocStage(1, "${labelPrefix}1/13 Validasi file & keamanan format...", "")
                    updateDocStage(2, "${labelPrefix}2/13 Ekstraksi teks, tabel, rumus & metadata...", "")
                    val parsed = DocumentParserEngine.parseUri(context, uri)

                    updateDocStage(3, "${labelPrefix}3/13 Identifikasi jenis: ${parsed.documentCategory}", parsed.fileName)
                    updateDocStage(4, "${labelPrefix}4/13 Pemeriksaan kelengkapan & kualitas data...", parsed.fileName)
                    updateDocStage(5, "${labelPrefix}5/13 Data cleaning non-destruktif...", parsed.fileName)
                    updateDocStage(6, "${labelPrefix}6/13 Perhitungan statistik & anomali angka...", parsed.fileName)
                    updateDocStage(7, "${labelPrefix}7/13 Identifikasi pola, risiko & akar masalah via AI...", parsed.fileName)
                    updateDocStage(9, "${labelPrefix}9/13 Menyusun analisis mendalam 11 bagian...", parsed.fileName)

                    val (execSummary, fullReport) = aiRepository.analyzeDocument(parsed, profile)

                    updateDocStage(11, "${labelPrefix}11/13 Menyusun rekomendasi & roadmap implementasi...", parsed.fileName)
                    val docRecord = BusinessDocument(
                        fileName = parsed.fileName,
                        fileFormat = parsed.fileFormat,
                        fileSizeBytes = parsed.fileSizeBytes,
                        documentCategory = parsed.documentCategory,
                        sheetOrPageCount = parsed.sheetOrPageCount.toLong(),
                        rowOrParagraphCount = parsed.rowOrParagraphCount.toLong(),
                        extractedPreview = parsed.extractedPreview,
                        qualitySummary = parsed.qualitySummary,
                        anomalySummary = parsed.anomalySummary,
                        executiveSummary = execSummary,
                        analysisReport = fullReport,
                        sourceCitations = parsed.sourceCitations,
                        status = if (parsed.isPartial) "PARTIAL" else "COMPLETED",
                        demoRecord = false
                    )
                    updateDocStage(12, "${labelPrefix}12/13 Menyimpan hasil analisis ke cloud...", parsed.fileName)
                    repository.addDocument(currentUserId, docRecord).getOrThrow()
                    repository.logActivity(currentUserId, "Analisis Dokumen", "Document Intelligence", "${parsed.fileName} (${parsed.fileFormat})")
                    updateDocStage(13, "${labelPrefix}13/13 Selesai — siap diekspor & dikonsultasikan!", parsed.fileName)
                } catch (e: TimeoutCancellationException) {
                    _localState.update {
                        it.copy(
                            docProgress = DocumentWorkflowProgress(
                                active = false,
                                error = "Analisis dokumen melebihi batas waktu. Silakan coba lagi."
                            )
                        )
                    }
                    return@launch
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    Log.e(TAG, "Document processing failed", e)
                    _localState.update {
                        it.copy(
                            docProgress = DocumentWorkflowProgress(
                                active = false,
                                error = e.localizedMessage ?: "Gagal memproses dokumen."
                            )
                        )
                    }
                    return@launch
                }
            }
            _localState.update {
                it.copy(
                    docProgress = DocumentWorkflowProgress(active = false),
                    snackbarMessage = "${uris.size} dokumen berhasil dianalisis mendalam."
                )
            }
        }
    }

    private fun updateDocStage(stage: Int, label: String, fileName: String) {
        _localState.update {
            it.copy(
                docProgress = DocumentWorkflowProgress(
                    active = true,
                    fileName = fileName,
                    currentStageIndex = stage,
                    currentStageLabel = label,
                    error = null
                )
            )
        }
    }

    fun deleteDocument(id: String) {
        viewModelScope.launch {
            repository.deleteDocument(currentUserId, id)
                .onSuccess { showMessage("Dokumen dihapus.") }
                .onFailure { e -> _localState.update { it.copy(errorMessage = e.localizedMessage ?: "Gagal menghapus dokumen.") } }
        }
    }

    fun runMultiDocumentCrossAnalysis(selectedDocIds: Set<String>) {
        val state = _uiState.value
        val docs = state.documents.filter { it.id in selectedDocIds }
        if (docs.size < 2) {
            _localState.update { it.copy(crossAnalysisError = "Pilih minimal 2 dokumen untuk Multi-Document Cross Analysis.") }
            return
        }
        viewModelScope.launch {
            _localState.update { it.copy(isRunningCrossAnalysis = true, crossAnalysisError = null) }
            try {
                val result = aiRepository.analyzeCrossDocuments(docs, state.profile, state.summary)
                _localState.update { it.copy(isRunningCrossAnalysis = false, crossAnalysisResult = result) }
                repository.addAnalysis(
                    currentUserId,
                    BusinessAnalysisRecord(
                        method = "CROSS_DOC",
                        title = "Cross-Analysis: ${docs.joinToString(" + ") { it.fileName }.take(120)}",
                        problemContext = "Rekonsiliasi & korelasi lintas ${docs.size} dokumen bisnis.",
                        evidenceSummary = docs.joinToString(" | ") { "${it.fileName} (${it.sourceCitations.take(80)})" },
                        fullAnalysis = result,
                        recommendations = result.take(1200),
                        limitations = "Analisis didasarkan pada bagian dokumen yang terekstrak."
                    )
                )
                repository.logActivity(currentUserId, "Cross-Document Analysis", "Document Intelligence", "${docs.size} dokumen dianalisis silang")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Cross analysis failed", e)
                _localState.update { it.copy(isRunningCrossAnalysis = false, crossAnalysisError = e.localizedMessage ?: "Cross-analysis gagal.") }
            }
        }
    }

    fun generateRevisedWordDraft(doc: BusinessDocument, onReady: (String) -> Unit) {
        val profile = _uiState.value.profile
        viewModelScope.launch {
            _localState.update { it.copy(isGeneratingRevision = true) }
            try {
                val draft = aiRepository.generateRevisedWordDraft(doc, profile)
                _localState.update { it.copy(isGeneratingRevision = false, revisedWordDraft = draft) }
                onReady(draft)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _localState.update { it.copy(isGeneratingRevision = false, errorMessage = e.localizedMessage ?: "Gagal membuat revisi Word.") }
            }
        }
    }

    // ---------------- Business Analytics (13 Professional Methods) ----------------

    fun runBusinessFrameworkAnalysis(method: AnalysisMethod, problemContext: String) {
        val clean = problemContext.trim()
        if (clean.isEmpty()) {
            _localState.update { it.copy(frameworkError = "Jelaskan masalah atau tujuan bisnis yang ingin dianalisis terlebih dahulu.") }
            return
        }
        val state = _uiState.value
        viewModelScope.launch {
            _localState.update { it.copy(isRunningFramework = true, frameworkError = null) }
            try {
                val result = aiRepository.runBusinessFrameworkAnalysis(
                    method = method,
                    problemContext = clean,
                    profile = state.profile,
                    summary = state.summary,
                    documents = state.documents
                )
                _localState.update { it.copy(isRunningFramework = false, latestFrameworkResult = result) }
                repository.addAnalysis(
                    currentUserId,
                    BusinessAnalysisRecord(
                        method = method.code,
                        title = "${method.displayName}: ${clean.take(90)}",
                        problemContext = clean,
                        evidenceSummary = "Pendapatan ${state.summary.totalRevenue.toLong()}, Laba ${state.summary.netProfit.toLong()}, Health ${state.summary.healthDiagnostic.totalScore}/100",
                        fullAnalysis = result,
                        recommendations = result.take(1500),
                        limitations = "Berdasarkan data aktual workspace & dokumen terunggah hingga saat ini."
                    )
                )
                repository.logActivity(currentUserId, "Analisis ${method.displayName}", "Business Analytics", clean.take(120))
                showMessage("Analisis ${method.displayName} selesai & tersimpan.")
            } catch (e: TimeoutCancellationException) {
                _localState.update { it.copy(isRunningFramework = false, frameworkError = "Analisis AI melebihi batas waktu. Coba lagi.") }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Business framework analysis failed", e)
                _localState.update { it.copy(isRunningFramework = false, frameworkError = e.localizedMessage ?: "Gagal menjalankan analisis.") }
            }
        }
    }

    fun deleteAnalysis(id: String) {
        viewModelScope.launch {
            repository.deleteAnalysis(currentUserId, id)
                .onSuccess { showMessage("Riwayat analisis dihapus.") }
                .onFailure { e -> _localState.update { it.copy(errorMessage = e.localizedMessage ?: "Gagal menghapus analisis.") } }
        }
    }

    // ---------------- Action Plan CRUD ----------------

    fun saveActionPlan(plan: ActionPlanItem, existingIsCompleted: Boolean = false) {
        viewModelScope.launch {
            repository.saveActionPlan(currentUserId, plan, existingIsCompleted)
                .onSuccess {
                    showMessage("Action plan berhasil disimpan.")
                    repository.logActivity(currentUserId, "Simpan Action Plan", "Action Plan", plan.title)
                }
                .onFailure { e -> _localState.update { it.copy(errorMessage = e.localizedMessage ?: "Gagal menyimpan action plan.") } }
        }
    }

    fun deleteActionPlan(id: String) {
        viewModelScope.launch {
            repository.deleteActionPlan(currentUserId, id)
                .onSuccess { showMessage("Action plan dihapus.") }
                .onFailure { e -> _localState.update { it.copy(errorMessage = e.localizedMessage ?: "Gagal menghapus action plan.") } }
        }
    }

    // ---------------- Business Simulator (Real-time Deterministic) ----------------

    fun updateSimulatorInput(transform: (SimulatorInput) -> SimulatorInput) {
        _localState.update { st ->
            val next = transform(st.simulatorInput)
            st.copy(
                simulatorInput = next,
                simulatorResult = FinancialEngine.simulate(next)
            )
        }
    }

    fun syncSimulatorFromActual() {
        val s = _uiState.value.summary
        val months = s.monthlyTrend.size.coerceAtLeast(1)
        val monthlyRev = if (s.totalRevenue > 0.0) s.totalRevenue / months else 200_000_000.0
        val avgPrice = 125_000.0
        val vol = (monthlyRev / avgPrice).coerceIn(50.0, 50_000.0)
        val cogsRatio = if (s.totalRevenue > 0.0) (s.totalCogs / s.totalRevenue).coerceIn(0.2, 0.85) else 0.5
        val monthlyOpex = if (s.totalOpex > 0.0) (s.totalOpex / months) * 0.55 else 45_000_000.0
        updateSimulatorInput { cur ->
            cur.copy(
                sellingPrice = avgPrice,
                monthlyVolume = vol,
                materialCostPerUnit = avgPrice * cogsRatio,
                monthlyOpex = monthlyOpex
            )
        }
        showMessage("Parameter simulator disinkronkan dengan data aktual.")
    }

    // ---------------- Team Management ----------------

    fun addTeamMember(member: TeamMember) {
        viewModelScope.launch {
            repository.addTeamMember(currentUserId, member)
                .onSuccess {
                    showMessage("Anggota tim ditambahkan.")
                    repository.logActivity(currentUserId, "Tambah Anggota Tim", "Settings", "${member.name} (${member.roleTitle})")
                }
                .onFailure { e -> _localState.update { it.copy(errorMessage = e.localizedMessage ?: "Gagal menambah anggota tim.") } }
        }
    }

    fun deleteTeamMember(id: String) {
        viewModelScope.launch {
            repository.deleteTeamMember(currentUserId, id)
                .onSuccess { showMessage("Anggota tim dihapus.") }
                .onFailure { e -> _localState.update { it.copy(errorMessage = e.localizedMessage ?: "Gagal menghapus anggota tim.") } }
        }
    }

    // ---------------- Report Bundle Builder ----------------

    fun buildCurrentReportBundle(): ReportBundle {
        val st = _uiState.value
        return ReportBundle(
            profile = st.profile,
            summary = st.summary,
            transactions = st.transactions,
            actionPlans = st.actionPlans,
            documents = st.documents,
            analyses = st.analyses,
            aiExecutiveNarrative = st.dashboardInsights
        )
    }

    fun logReportExport(formatLabel: String, fileName: String) {
        viewModelScope.launch {
            repository.logActivity(currentUserId, "Ekspor $formatLabel", "Report Center", fileName)
        }
    }

    private companion object {
        const val TAG = "WorkspaceVM"
    }
}
