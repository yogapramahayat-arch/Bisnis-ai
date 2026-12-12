package com.example.data.repository

import android.content.Context
import com.example.R
import com.example.core.OperationType
import com.example.core.handleFirestoreError
import com.example.data.model.ActionPlanItem
import com.example.data.model.ActivityLog
import com.example.data.model.BusinessAnalysisRecord
import com.example.data.model.BusinessDocument
import com.example.data.model.ChatSession
import com.example.data.model.FinancialTransaction
import com.example.data.model.InventoryItem
import com.example.data.model.TeamMember
import com.example.data.model.WorkspaceProfile
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import java.util.Calendar

class BizConsultRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth
) {
    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private fun requireUserId(expectedUid: String? = null): String {
        val uid = auth.currentUser?.uid
            ?: throw IllegalStateException("Pengguna harus masuk dengan Google terlebih dahulu.")
        if (expectedUid != null) {
            check(uid == expectedUid) { "Sesi pengguna berubah; akses lintas pengguna ditolak." }
        }
        return uid
    }

    private fun userDoc(uid: String) = db.collection("users").document(uid)

    // ---------------- Observations (Real-time Flows with ServerTimestampBehavior.ESTIMATE) ----------------

    fun observeProfile(uid: String): Flow<WorkspaceProfile?> = flow {
        requireUserId(uid)
        val path = "users/$uid"
        emitAll(
            userDoc(uid).snapshots()
                .map { snap ->
                    if (snap.exists()) {
                        snap.toObject(WorkspaceProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    } else null
                }
                .catch { handleFlowError(it, OperationType.GET, path, uid) }
        )
    }

    fun observeTransactions(uid: String): Flow<List<FinancialTransaction>> = observeSubcollection(
        uid = uid,
        subcollection = "transactions",
        clazz = FinancialTransaction::class.java,
        orderByField = "dateEpochMs"
    )

    fun observeInventory(uid: String): Flow<List<InventoryItem>> = observeSubcollection(
        uid = uid,
        subcollection = "inventory",
        clazz = InventoryItem::class.java,
        orderByField = "updatedAt"
    )

    fun observeDocuments(uid: String): Flow<List<BusinessDocument>> = observeSubcollection(
        uid = uid,
        subcollection = "documents",
        clazz = BusinessDocument::class.java,
        orderByField = "createdAt"
    )

    fun observeActionPlans(uid: String): Flow<List<ActionPlanItem>> = observeSubcollection(
        uid = uid,
        subcollection = "actionPlans",
        clazz = ActionPlanItem::class.java,
        orderByField = "createdAt"
    )

    fun observeAnalyses(uid: String): Flow<List<BusinessAnalysisRecord>> = observeSubcollection(
        uid = uid,
        subcollection = "analyses",
        clazz = BusinessAnalysisRecord::class.java,
        orderByField = "createdAt"
    )

    fun observeChatSessions(uid: String): Flow<List<ChatSession>> = observeSubcollection(
        uid = uid,
        subcollection = "chatSessions",
        clazz = ChatSession::class.java,
        orderByField = "updatedAt"
    )

    fun observeTeamMembers(uid: String): Flow<List<TeamMember>> = observeSubcollection(
        uid = uid,
        subcollection = "teamMembers",
        clazz = TeamMember::class.java,
        orderByField = "createdAt"
    )

    fun observeActivityLogs(uid: String): Flow<List<ActivityLog>> = observeSubcollection(
        uid = uid,
        subcollection = "activityLogs",
        clazz = ActivityLog::class.java,
        orderByField = "createdAt"
    )

    private fun <T : Any> observeSubcollection(
        uid: String,
        subcollection: String,
        clazz: Class<T>,
        orderByField: String
    ): Flow<List<T>> = flow {
        requireUserId(uid)
        val path = "users/$uid/$subcollection"
        emitAll(
            userDoc(uid).collection(subcollection)
                .orderBy(orderByField, Query.Direction.DESCENDING)
                .snapshots()
                .map { snap -> snap.toObjects(clazz, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
                .catch { handleFlowError(it, OperationType.LIST, path, uid) }
        )
    }

    private fun handleFlowError(error: Throwable, op: OperationType, path: String, uid: String): Nothing {
        val firestoreError = generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
        if (firestoreError == null && error is CancellationException) throw error
        val exceptionToLog = firestoreError ?: (error as? Exception)
        if (exceptionToLog != null && auth.currentUser?.uid == uid) {
            handleFirestoreError(exceptionToLog, op, path)
        }
        throw error
    }

    // ---------------- Profile Mutations ----------------

    suspend fun ensureWorkspaceProfile(uid: String, defaultCompany: String = "Bisnis Saya"): Result<Unit> {
        val path = "users/$uid"
        return try {
            requireUserId(uid)
            val snap = userDoc(uid).get().await()
            if (!snap.exists()) {
                val payload = mapOf(
                    "userId" to uid,
                    "companyName" to defaultCompany.trim().take(120).ifEmpty { "Bisnis Saya" },
                    "industry" to "Retail & Distribusi",
                    "businessScale" to "MENENGAH",
                    "currencyCode" to "IDR",
                    "activeMode" to "FULL",
                    "monthlyRevenueTarget" to 200_000_000.0,
                    "monthlyProfitTarget" to 45_000_000.0,
                    "darkMode" to false,
                    "reducedMotion" to false,
                    "demoDataActive" to false,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                userDoc(uid).set(payload).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun updateProfile(
        uid: String,
        companyName: String? = null,
        industry: String? = null,
        businessScale: String? = null,
        currencyCode: String? = null,
        activeMode: String? = null,
        monthlyRevenueTarget: Double? = null,
        monthlyProfitTarget: Double? = null,
        darkMode: Boolean? = null,
        reducedMotion: Boolean? = null,
        demoDataActive: Boolean? = null
    ): Result<Unit> {
        val path = "users/$uid"
        return try {
            requireUserId(uid)
            val updates = mutableMapOf<String, Any>("updatedAt" to FieldValue.serverTimestamp())
            companyName?.trim()?.takeIf { it.isNotEmpty() }?.let { updates["companyName"] = it.take(120) }
            industry?.trim()?.takeIf { it.isNotEmpty() }?.let { updates["industry"] = it.take(80) }
            businessScale?.takeIf { it in listOf("UMKM", "MENENGAH", "KORPORAT") }?.let { updates["businessScale"] = it }
            currencyCode?.takeIf { it in listOf("IDR", "USD", "SGD", "EUR") }?.let { updates["currencyCode"] = it }
            activeMode?.takeIf { it in listOf("FULL", "UMKM") }?.let { updates["activeMode"] = it }
            monthlyRevenueTarget?.takeIf { it >= 0.0 }?.let { updates["monthlyRevenueTarget"] = it }
            monthlyProfitTarget?.takeIf { it >= 0.0 }?.let { updates["monthlyProfitTarget"] = it }
            darkMode?.let { updates["darkMode"] = it }
            reducedMotion?.let { updates["reducedMotion"] = it }
            demoDataActive?.let { updates["demoDataActive"] = it }

            userDoc(uid).update(updates).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    // ---------------- Transaction Mutations ----------------

    suspend fun saveTransaction(uid: String, tx: FinancialTransaction): Result<Unit> {
        val isUpdate = tx.id.isNotBlank()
        val col = userDoc(uid).collection("transactions")
        val docRef = if (isUpdate) col.document(tx.id) else col.document()
        val path = docRef.path
        return try {
            requireUserId(uid)
            val title = tx.title.trim().take(160)
            val category = tx.category.trim().take(80).ifEmpty { "Umum" }
            require(title.isNotEmpty()) { "Judul transaksi wajib diisi." }
            require(tx.amount >= 0.0) { "Nominal tidak boleh negatif." }

            if (isUpdate) {
                val updates = mapOf(
                    "title" to title,
                    "type" to tx.type,
                    "category" to category,
                    "cashFlowCategory" to tx.cashFlowCategory,
                    "amount" to tx.amount,
                    "dateEpochMs" to tx.dateEpochMs.coerceAtLeast(0L),
                    "productName" to tx.productName?.trim()?.take(120),
                    "counterparty" to tx.counterparty?.trim()?.take(120),
                    "notes" to tx.notes?.trim()?.take(500),
                    "settled" to tx.settled,
                    "updatedAt" to FieldValue.serverTimestamp()
                ).filterValues { it != null } as Map<String, Any>
                docRef.update(updates).await()
            } else {
                val payload = mapOf(
                    "userId" to uid,
                    "title" to title,
                    "type" to tx.type,
                    "category" to category,
                    "cashFlowCategory" to tx.cashFlowCategory,
                    "amount" to tx.amount,
                    "dateEpochMs" to tx.dateEpochMs.coerceAtLeast(0L),
                    "productName" to tx.productName?.trim()?.take(120),
                    "counterparty" to tx.counterparty?.trim()?.take(120),
                    "notes" to tx.notes?.trim()?.take(500),
                    "settled" to tx.settled,
                    "demoRecord" to tx.demoRecord,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                ).filterValues { it != null } as Map<String, Any>
                docRef.set(payload).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, if (isUpdate) OperationType.UPDATE else OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteTransaction(uid: String, id: String): Result<Unit> =
        deleteSubDoc(uid, "transactions", id)

    // ---------------- Inventory Mutations ----------------

    suspend fun saveInventoryItem(uid: String, item: InventoryItem): Result<Unit> {
        val isUpdate = item.id.isNotBlank()
        val col = userDoc(uid).collection("inventory")
        val docRef = if (isUpdate) col.document(item.id) else col.document()
        val path = docRef.path
        return try {
            requireUserId(uid)
            val name = item.name.trim().take(120)
            val sku = item.sku.trim().take(60).ifEmpty { "SKU-${System.currentTimeMillis() % 10000}" }
            val cat = item.category.trim().take(80).ifEmpty { "Umum" }
            require(name.isNotEmpty()) { "Nama produk wajib diisi." }
            require(item.costPrice >= 0.0 && item.sellingPrice >= 0.0) { "Harga tidak boleh negatif." }

            if (isUpdate) {
                docRef.update(
                    mapOf(
                        "name" to name,
                        "sku" to sku,
                        "category" to cat,
                        "costPrice" to item.costPrice,
                        "sellingPrice" to item.sellingPrice,
                        "stockQty" to item.stockQty.coerceAtLeast(0L),
                        "minStockAlert" to item.minStockAlert.coerceAtLeast(0L),
                        "monthlyUnitsSold" to item.monthlyUnitsSold.coerceAtLeast(0L),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                docRef.set(
                    mapOf(
                        "userId" to uid,
                        "name" to name,
                        "sku" to sku,
                        "category" to cat,
                        "costPrice" to item.costPrice,
                        "sellingPrice" to item.sellingPrice,
                        "stockQty" to item.stockQty.coerceAtLeast(0L),
                        "minStockAlert" to item.minStockAlert.coerceAtLeast(0L),
                        "monthlyUnitsSold" to item.monthlyUnitsSold.coerceAtLeast(0L),
                        "demoRecord" to item.demoRecord,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, if (isUpdate) OperationType.UPDATE else OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteInventoryItem(uid: String, id: String): Result<Unit> =
        deleteSubDoc(uid, "inventory", id)

    // ---------------- BusinessDocument Mutations ----------------

    suspend fun addDocument(uid: String, doc: BusinessDocument): Result<String> {
        val docRef = userDoc(uid).collection("documents").document()
        val path = docRef.path
        return try {
            requireUserId(uid)
            val payload = mapOf(
                "userId" to uid,
                "fileName" to doc.fileName.trim().take(200).ifEmpty { "Dokumen" },
                "fileFormat" to doc.fileFormat,
                "fileSizeBytes" to doc.fileSizeBytes.coerceAtLeast(0L),
                "documentCategory" to doc.documentCategory.trim().take(80).ifEmpty { "Dokumen Bisnis" },
                "sheetOrPageCount" to doc.sheetOrPageCount.coerceAtLeast(0L),
                "rowOrParagraphCount" to doc.rowOrParagraphCount.coerceAtLeast(0L),
                "extractedPreview" to doc.extractedPreview.take(15500),
                "qualitySummary" to doc.qualitySummary.take(3900),
                "anomalySummary" to doc.anomalySummary.take(3900),
                "executiveSummary" to doc.executiveSummary.take(4900),
                "analysisReport" to doc.analysisReport.take(27500),
                "sourceCitations" to doc.sourceCitations.take(5900),
                "status" to doc.status,
                "demoRecord" to doc.demoRecord,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            docRef.set(payload).await()
            Result.success(docRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteDocument(uid: String, id: String): Result<Unit> =
        deleteSubDoc(uid, "documents", id)

    // ---------------- ActionPlan Mutations ----------------

    suspend fun saveActionPlan(uid: String, plan: ActionPlanItem, existingIsCompleted: Boolean = false): Result<Unit> {
        val isUpdate = plan.id.isNotBlank()
        val col = userDoc(uid).collection("actionPlans")
        val docRef = if (isUpdate) col.document(plan.id) else col.document()
        val path = docRef.path
        return try {
            requireUserId(uid)
            val title = plan.title.trim().take(180)
            require(title.isNotEmpty()) { "Nama tindakan wajib diisi." }
            val owner = plan.ownerName.trim().take(100).ifEmpty { "Pemilik Bisnis" }
            val target = plan.successTarget.trim().take(300).ifEmpty { "Peningkatan KPI target" }

            if (isUpdate) {
                val updates = if (existingIsCompleted) {
                    // Terminal state lock: only evaluation metrics can be updated after SELESAI
                    mapOf(
                        "evaluationNotes" to plan.evaluationNotes.take(2400),
                        "postRevenue" to plan.postRevenue.coerceAtLeast(0.0),
                        "postMargin" to plan.postMargin,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                } else {
                    mapOf(
                        "title" to title,
                        "description" to plan.description.take(2400),
                        "priority" to plan.priority,
                        "ownerName" to owner,
                        "deadlineEpochMs" to plan.deadlineEpochMs.coerceAtLeast(0L),
                        "estimatedCost" to plan.estimatedCost.coerceAtLeast(0.0),
                        "successTarget" to target,
                        "status" to plan.status,
                        "progressPercent" to plan.progressPercent.coerceIn(0L, 100L),
                        "evaluationNotes" to plan.evaluationNotes.take(2400),
                        "postRevenue" to plan.postRevenue.coerceAtLeast(0.0),
                        "postMargin" to plan.postMargin,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                }
                docRef.update(updates).await()
            } else {
                docRef.set(
                    mapOf(
                        "userId" to uid,
                        "title" to title,
                        "description" to plan.description.take(2400),
                        "priority" to plan.priority,
                        "ownerName" to owner,
                        "deadlineEpochMs" to plan.deadlineEpochMs.coerceAtLeast(0L),
                        "estimatedCost" to plan.estimatedCost.coerceAtLeast(0.0),
                        "successTarget" to target,
                        "status" to plan.status,
                        "progressPercent" to plan.progressPercent.coerceIn(0L, 100L),
                        "evaluationNotes" to plan.evaluationNotes.take(2400),
                        "baselineRevenue" to plan.baselineRevenue.coerceAtLeast(0.0),
                        "baselineMargin" to plan.baselineMargin,
                        "postRevenue" to plan.postRevenue.coerceAtLeast(0.0),
                        "postMargin" to plan.postMargin,
                        "sourceModule" to plan.sourceModule.take(80).ifEmpty { "Manual" },
                        "demoRecord" to plan.demoRecord,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, if (isUpdate) OperationType.UPDATE else OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteActionPlan(uid: String, id: String): Result<Unit> =
        deleteSubDoc(uid, "actionPlans", id)

    // ---------------- BusinessAnalysis Mutations ----------------

    suspend fun addAnalysis(uid: String, record: BusinessAnalysisRecord): Result<Unit> {
        val docRef = userDoc(uid).collection("analyses").document()
        val path = docRef.path
        return try {
            requireUserId(uid)
            docRef.set(
                mapOf(
                    "userId" to uid,
                    "method" to record.method.take(60).ifEmpty { "SWOT" },
                    "title" to record.title.trim().take(180).ifEmpty { "Analisis Bisnis" },
                    "problemContext" to record.problemContext.take(3900),
                    "evidenceSummary" to record.evidenceSummary.take(4900),
                    "fullAnalysis" to record.fullAnalysis.take(27500),
                    "recommendations" to record.recommendations.take(5900),
                    "limitations" to record.limitations.take(2400),
                    "demoRecord" to record.demoRecord,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteAnalysis(uid: String, id: String): Result<Unit> =
        deleteSubDoc(uid, "analyses", id)

    // ---------------- ChatSession Mutations ----------------

    suspend fun saveChatSession(uid: String, session: ChatSession): Result<Unit> {
        val isUpdate = session.id.isNotBlank()
        val col = userDoc(uid).collection("chatSessions")
        val docRef = if (isUpdate) col.document(session.id) else col.document()
        val path = docRef.path
        return try {
            requireUserId(uid)
            val title = session.title.trim().take(160).ifEmpty { "Sesi Konsultasi AI" }
            val docs = session.attachedDocNames.take(20)
            if (isUpdate) {
                docRef.update(
                    mapOf(
                        "title" to title,
                        "persona" to session.persona.take(60),
                        "attachedDocNames" to docs,
                        "messagesSummary" to session.messagesSummary.take(31000),
                        "saved" to session.saved,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                docRef.set(
                    mapOf(
                        "userId" to uid,
                        "title" to title,
                        "persona" to session.persona.take(60),
                        "attachedDocNames" to docs,
                        "messagesSummary" to session.messagesSummary.take(31000),
                        "saved" to session.saved,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, if (isUpdate) OperationType.UPDATE else OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteChatSession(uid: String, id: String): Result<Unit> =
        deleteSubDoc(uid, "chatSessions", id)

    // ---------------- Team & ActivityLog Mutations ----------------

    suspend fun addTeamMember(uid: String, member: TeamMember): Result<Unit> {
        val docRef = userDoc(uid).collection("teamMembers").document()
        val path = docRef.path
        return try {
            requireUserId(uid)
            require(member.name.isNotBlank()) { "Nama anggota tim wajib diisi." }
            docRef.set(
                mapOf(
                    "userId" to uid,
                    "name" to member.name.trim().take(100),
                    "roleTitle" to member.roleTitle.trim().take(80).ifEmpty { "Staf" },
                    "department" to member.department.trim().take(80).ifEmpty { "Operasional" },
                    "accessLevel" to member.accessLevel.takeIf { it in listOf("OWNER", "MANAGER", "ANALYST", "VIEWER") }.orEmpty().ifEmpty { "ANALYST" },
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteTeamMember(uid: String, id: String): Result<Unit> =
        deleteSubDoc(uid, "teamMembers", id)

    suspend fun logActivity(uid: String, action: String, module: String, details: String): Result<Unit> {
        val docRef = userDoc(uid).collection("activityLogs").document()
        val path = docRef.path
        return try {
            requireUserId(uid)
            docRef.set(
                mapOf(
                    "userId" to uid,
                    "action" to action.trim().take(120).ifEmpty { "Aktivitas" },
                    "module" to module.trim().take(60).ifEmpty { "Workspace" },
                    "details" to details.trim().take(480),
                    "createdAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    private suspend fun deleteSubDoc(uid: String, subcollection: String, id: String): Result<Unit> {
        val path = "users/$uid/$subcollection/$id"
        return try {
            requireUserId(uid)
            require(id.isNotBlank()) { "ID dokumen tidak boleh kosong." }
            userDoc(uid).collection(subcollection).document(id).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    // ---------------- Explicitly Labeled Demo Data Loader & Cleaner ----------------

    suspend fun loadDemoBusinessData(uid: String): Result<Unit> {
        return try {
            requireUserId(uid)
            ensureWorkspaceProfile(uid, "PT Nusantara Niaga Mandiri (Demo)")
            updateProfile(
                uid = uid,
                companyName = "PT Nusantara Niaga Mandiri (Demo)",
                industry = "Retail F&B & Distribusi",
                businessScale = "MENENGAH",
                monthlyRevenueTarget = 220_000_000.0,
                monthlyProfitTarget = 48_000_000.0,
                demoDataActive = true
            )

            val batch = db.batch()
            val cal = Calendar.getInstance()

            fun monthsAgo(m: Int, day: Int): Long {
                val c = cal.clone() as Calendar
                c.add(Calendar.MONTH, -m)
                c.set(Calendar.DAY_OF_MONTH, day.coerceIn(1, 28))
                return c.timeInMillis
            }

            // 6 months realistic transactions (Revenue, COGS, OpEx, Capital, Asset, Receivable, Payable)
            val demoMonthly = listOf(
                Triple(5, 165_000_000.0, 91_000_000.0),
                Triple(4, 178_000_000.0, 96_000_000.0),
                Triple(3, 194_000_000.0, 102_000_000.0),
                Triple(2, 186_000_000.0, 108_000_000.0),
                Triple(1, 212_000_000.0, 114_000_000.0),
                Triple(0, 234_000_000.0, 121_000_000.0)
            )
            val txCol = userDoc(uid).collection("transactions")
            demoMonthly.forEach { (mAgo, rev, cogs) ->
                batch.set(txCol.document(), mapOf(
                    "userId" to uid, "title" to "[DEMO] Penjualan Retail & Grosir", "type" to "REVENUE",
                    "category" to "Penjualan Produk", "cashFlowCategory" to "OPERATING",
                    "amount" to rev, "dateEpochMs" to monthsAgo(mAgo, 18),
                    "productName" to "Kopi Arabika & Paket Kafe", "settled" to true, "demoRecord" to true,
                    "createdAt" to FieldValue.serverTimestamp(), "updatedAt" to FieldValue.serverTimestamp()
                ))
                batch.set(txCol.document(), mapOf(
                    "userId" to uid, "title" to "[DEMO] Pembelian Bahan Baku & Kemasan", "type" to "COGS",
                    "category" to "Bahan Baku", "cashFlowCategory" to "OPERATING",
                    "amount" to cogs, "dateEpochMs" to monthsAgo(mAgo, 10),
                    "settled" to true, "demoRecord" to true,
                    "createdAt" to FieldValue.serverTimestamp(), "updatedAt" to FieldValue.serverTimestamp()
                ))
                batch.set(txCol.document(), mapOf(
                    "userId" to uid, "title" to "[DEMO] Gaji Tim, Sewa & Pemasaran", "type" to "OPEX",
                    "category" to if (mAgo % 2 == 0) "Operasional & Gaji" else "Pemasaran Digital",
                    "cashFlowCategory" to "OPERATING",
                    "amount" to (46_000_000.0 + mAgo * 1_500_000.0), "dateEpochMs" to monthsAgo(mAgo, 25),
                    "settled" to true, "demoRecord" to true,
                    "createdAt" to FieldValue.serverTimestamp(), "updatedAt" to FieldValue.serverTimestamp()
                ))
            }

            // Capital, Fixed Asset, Receivable, Payable
            batch.set(txCol.document(), mapOf(
                "userId" to uid, "title" to "[DEMO] Modal Disetor Pemilik", "type" to "CAPITAL",
                "category" to "Ekuitas Awal", "cashFlowCategory" to "FINANCING",
                "amount" to 350_000_000.0, "dateEpochMs" to monthsAgo(5, 2),
                "settled" to true, "demoRecord" to true,
                "createdAt" to FieldValue.serverTimestamp(), "updatedAt" to FieldValue.serverTimestamp()
            ))
            batch.set(txCol.document(), mapOf(
                "userId" to uid, "title" to "[DEMO] Mesin Roasting & Cold Storage", "type" to "ASSET",
                "category" to "Peralatan Produksi", "cashFlowCategory" to "INVESTING",
                "amount" to 145_000_000.0, "dateEpochMs" to monthsAgo(4, 5),
                "settled" to true, "demoRecord" to true,
                "createdAt" to FieldValue.serverTimestamp(), "updatedAt" to FieldValue.serverTimestamp()
            ))
            batch.set(txCol.document(), mapOf(
                "userId" to uid, "title" to "[DEMO] Piutang Kafe Mitra B2B", "type" to "RECEIVABLE",
                "category" to "Piutang B2B", "cashFlowCategory" to "NON_CASH",
                "amount" to 34_500_000.0, "dateEpochMs" to monthsAgo(0, 12),
                "counterparty" to "Jaringan Kafe Senja", "settled" to false, "demoRecord" to true,
                "createdAt" to FieldValue.serverTimestamp(), "updatedAt" to FieldValue.serverTimestamp()
            ))
            batch.set(txCol.document(), mapOf(
                "userId" to uid, "title" to "[DEMO] Utang Pemasok Biji Kopi", "type" to "PAYABLE",
                "category" to "Utang Supplier", "cashFlowCategory" to "NON_CASH",
                "amount" to 22_000_000.0, "dateEpochMs" to monthsAgo(0, 14),
                "counterparty" to "Koperasi Gayo Sejahtera", "settled" to false, "demoRecord" to true,
                "createdAt" to FieldValue.serverTimestamp(), "updatedAt" to FieldValue.serverTimestamp()
            ))

            // Demo Inventory (UMKM & Retail)
            val invCol = userDoc(uid).collection("inventory")
            val demoProducts = listOf(
                listOf("Kopi Arabika Gayo 1kg", "KAG-1000", "Biji Kopi", 112_000.0, 195_000.0, 48L, 20L, 420L),
                listOf("House Blend Espresso 1kg", "HBE-1000", "Biji Kopi", 84_000.0, 148_000.0, 11L, 25L, 510L),
                listOf("Sirup Caramel Artisan 750ml", "SCA-750", "Bahan Kafe", 42_000.0, 88_000.0, 8L, 15L, 290L),
                listOf("Drip Bag Specialty Box (10s)", "DBS-10", "Retail", 36_000.0, 79_000.0, 65L, 20L, 340L),
                listOf("Matcha Ceremonial Tin 100g", "MCT-100", "Beverage", 72_000.0, 155_000.0, 6L, 12L, 180L)
            )
            demoProducts.forEach { p ->
                batch.set(invCol.document(), mapOf(
                    "userId" to uid, "name" to p[0], "sku" to p[1], "category" to p[2],
                    "costPrice" to p[3], "sellingPrice" to p[4], "stockQty" to p[5],
                    "minStockAlert" to p[6], "monthlyUnitsSold" to p[7], "demoRecord" to true,
                    "createdAt" to FieldValue.serverTimestamp(), "updatedAt" to FieldValue.serverTimestamp()
                ))
            }

            // Demo Action Plans
            val planCol = userDoc(uid).collection("actionPlans")
            batch.set(planCol.document(), mapOf(
                "userId" to uid,
                "title" to "[DEMO] Negosiasi Kontrak Supplier Biji Kopi & Kemasan",
                "description" to "Kunci harga kontrak 6 bulan untuk menurunkan HPP dari 54% menjadi 48%.",
                "priority" to "TINGGI", "ownerName" to "Tim Procurement",
                "deadlineEpochMs" to System.currentTimeMillis() + 86_400_000L * 14,
                "estimatedCost" to 3_500_000.0,
                "successTarget" to "Hemat HPP Rp 11 juta/bulan",
                "status" to "BERJALAN", "progressPercent" to 65L,
                "evaluationNotes" to "2 dari 3 vendor menyetujui diskon volume 7%.",
                "baselineRevenue" to 212_000_000.0, "baselineMargin" to 17.5,
                "postRevenue" to 234_000_000.0, "postMargin" to 21.8,
                "sourceModule" to "AI CFO Advisor", "demoRecord" to true,
                "createdAt" to FieldValue.serverTimestamp(), "updatedAt" to FieldValue.serverTimestamp()
            ))
            batch.set(planCol.document(), mapOf(
                "userId" to uid,
                "title" to "[DEMO] Penagihan Otomatis Piutang B2B > 14 Hari",
                "description" to "Terapkan termin Net-14 dan diskon pelunasan cepat 2% untuk mempercepat arus kas.",
                "priority" to "SEDANG", "ownerName" to "Finance Manager",
                "deadlineEpochMs" to System.currentTimeMillis() + 86_400_000L * 21,
                "estimatedCost" to 1_000_000.0,
                "successTarget" to "Piutang tertagih turun < Rp 15 juta",
                "status" to "BELUM_MULAI", "progressPercent" to 20L,
                "evaluationNotes" to "SOP penagihan selesai disusun.",
                "baselineRevenue" to 234_000_000.0, "baselineMargin" to 21.8,
                "postRevenue" to 234_000_000.0, "postMargin" to 21.8,
                "sourceModule" to "Dashboard Insights", "demoRecord" to true,
                "createdAt" to FieldValue.serverTimestamp(), "updatedAt" to FieldValue.serverTimestamp()
            ))

            batch.commit().await()
            logActivity(uid, "Muat Data Demo", "Dashboard", "Data demo berlabel [DEMO] dimuat untuk eksplorasi.")
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, "users/$uid/demo")
            Result.failure(e)
        }
    }

    suspend fun clearDemoBusinessData(uid: String): Result<Unit> {
        return try {
            requireUserId(uid)
            val collections = listOf("transactions", "inventory", "documents", "actionPlans", "analyses")
            for (colName in collections) {
                val snap = userDoc(uid).collection(colName).whereEqualTo("demoRecord", true).get().await()
                if (!snap.isEmpty) {
                    val batch = db.batch()
                    snap.documents.forEach { batch.delete(it.reference) }
                    batch.commit().await()
                }
            }
            updateProfile(uid = uid, companyName = "Bisnis Saya", demoDataActive = false)
            logActivity(uid, "Hapus Data Demo", "Dashboard", "Seluruh data demo berlabel telah dibersihkan.")
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, "users/$uid/demo")
            Result.failure(e)
        }
    }
}
