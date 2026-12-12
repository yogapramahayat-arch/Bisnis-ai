package com.example.data.repository

import android.graphics.Bitmap
import android.util.Log
import com.example.core.CurrencyFormatter
import com.example.data.model.AnalysisMethod
import com.example.data.model.BusinessDocument
import com.example.data.model.ConsultantPersona
import com.example.data.model.WorkspaceProfile
import com.example.domain.FinancialSummary
import com.example.domain.ParsedDocumentResult
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.Content
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.withTimeout

private const val AI_TAG = "BizConsultAI"
private const val PRIMARY_TIMEOUT_MS = 25_000L
private const val FALLBACK_TIMEOUT_MS = 35_000L

private val TRANSIENT_HTTP_REGEX = Regex("\\b(?:429|503|504)\\b")
private val NON_TRANSIENT_HTTP_REGEX = Regex("\\b(?:400|401|403)\\b")
private val TRANSIENT_PHRASES = listOf(
    "unavailable", "overloaded", "high demand", "resource exhausted",
    "resource_exhausted", "quota", "rate limit", "too many requests", "deadline exceeded"
)

class BizConsultAiRepository {

    private fun createModel(
        modelName: String,
        level: ThinkingLevel,
        systemPrompt: String? = null
    ): GenerativeModel = Firebase.ai.generativeModel(
        modelName = modelName,
        generationConfig = generationConfig {
            thinkingConfig = thinkingConfig {
                thinkingLevel = level
            }
        },
        systemInstruction = systemPrompt?.let { content { text(it) } }
    )

    private val primaryGeneralModel by lazy {
        createModel("gemini-4-hydrogen", ThinkingLevel.LOW)
    }

    private val fallbackGeneralModel by lazy {
        createModel("gemini-3.5-flash-lite", ThinkingLevel.MINIMAL)
    }

    private fun isTransientFailure(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) return true
        if (e is ServerException) {
            val msg = e.message.orEmpty().lowercase()
            if ("app check" in msg || NON_TRANSIENT_HTTP_REGEX.containsMatchIn(msg)) return false
            return TRANSIENT_HTTP_REGEX.containsMatchIn(msg) || TRANSIENT_PHRASES.any { it in msg }
        }
        return false
    }

    private suspend fun <T> runWithFallback(
        primary: GenerativeModel = primaryGeneralModel,
        fallback: GenerativeModel = fallbackGeneralModel,
        block: suspend (GenerativeModel) -> T
    ): T {
        try {
            return withTimeout(PRIMARY_TIMEOUT_MS) { block(primary) }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(AI_TAG, "Primary model timed out; switching to fallback", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientFailure(e)) throw e
            Log.w(AI_TAG, "Primary model transient error; switching to fallback", e)
        }
        return withTimeout(FALLBACK_TIMEOUT_MS) { block(fallback) }
    }

    // ---------------- 1. Streaming AI Consultant Chat ----------------
    fun streamConsultantReply(
        persona: ConsultantPersona,
        profile: WorkspaceProfile,
        summary: FinancialSummary,
        attachedDocs: List<BusinessDocument>,
        historyPairs: List<Pair<String, String>>,
        userMessage: String
    ): Flow<String> = flow {
        val sysPrompt = buildConsultantSystemPrompt(persona, profile, summary, attachedDocs)
        val primary = createModel("gemini-4-hydrogen", ThinkingLevel.LOW, sysPrompt)
        val fallback = createModel("gemini-3.5-flash-lite", ThinkingLevel.MINIMAL, sysPrompt)

        val historyContent: List<Content> = historyPairs.flatMap { (u, a) ->
            listOf(
                content("user") { text(u) },
                content("model") { text(a) }
            )
        }

        val fullText = runWithFallback(primary, fallback) { model ->
            val chat = model.startChat(history = historyContent)
            val sb = StringBuilder()
            chat.sendMessageStream(userMessage).collect { chunk ->
                val delta = chunk.text
                if (!delta.isNullOrEmpty()) {
                    sb.append(delta)
                    emit(sb.toString())
                }
            }
            sb.toString()
        }
        if (fullText.isBlank()) {
            throw IllegalStateException("Model AI mengembalikan respons kosong.")
        }
    }

    // ---------------- 2. Dashboard AI Strategic Insights ----------------
    suspend fun generateDashboardInsights(
        profile: WorkspaceProfile,
        summary: FinancialSummary,
        docsCount: Int
    ): String {
        val cur = profile.currencyCode
        val prompt = """
            Anda adalah BizConsult AI Strategic Intelligence Engine untuk perusahaan "${profile.companyName}" (Industri: ${profile.industry}, Skala: ${profile.businessScale}).
            DATA AKTUAL TERVERIFIKASI (jangan mengarang angka baru):
            - Pendapatan: ${CurrencyFormatter.formatFull(summary.totalRevenue, cur)}
            - Laba Kotor: ${CurrencyFormatter.formatFull(summary.grossProfit, cur)} (GPM: ${summary.grossProfitMarginPct?.let { CurrencyFormatter.formatPercent(it) } ?: "N/A"})
            - Laba Bersih: ${CurrencyFormatter.formatFull(summary.netProfit, cur)} (NPM: ${summary.netProfitMarginPct?.let { CurrencyFormatter.formatPercent(it) } ?: "N/A"})
            - Total Pengeluaran: ${CurrencyFormatter.formatFull(summary.totalExpenses, cur)}
            - Arus Kas Operasi: ${CurrencyFormatter.formatFull(summary.operatingCashFlow, cur)} | Arus Kas Bersih: ${CurrencyFormatter.formatFull(summary.netCashFlow, cur)}
            - Pertumbuhan Penjualan: ${summary.salesGrowthPct?.let { CurrencyFormatter.formatPercent(it, true) } ?: "Belum cukup data"}
            - Business Health Score: ${summary.healthDiagnostic.totalScore}/100 (${summary.healthDiagnostic.category})
            - Pengeluaran Terbesar: ${summary.expenseBreakdown.take(3).joinToString("; ") { "${it.category}: ${CurrencyFormatter.formatCompact(it.amount, cur)} (${CurrencyFormatter.formatPercent(it.percentage)})" }.ifBlank { "Belum tercatat" }}
            - Produk Unggulan: ${summary.topProducts.take(3).joinToString("; ") { "${it.name} (${CurrencyFormatter.formatCompact(it.revenue, cur)}, Margin ${CurrencyFormatter.formatPercent(it.marginPct)})" }.ifBlank { "Belum tercatat" }}
            - Jumlah Dokumen Teranalisis: $docsCount

            Berikan analisis ringkas, tajam, dan berbasis data dalam Bahasa Indonesia dengan struktur PERSIS 6 bagian berikut (singkat, padat, actionable, tanpa saran generik):
            1. MASALAH PALING MENDESAK:
            2. PELUANG PERTUMBUHAN:
            3. PERINGATAN RISIKO:
            4. REKOMENDASI PENGHEMATAN TERUKUR:
            5. PRIORITAS TINDAKAN BERIKUTNYA (Apa, Mengapa, Bagaimana, KPI):
            6. PERUBAHAN KONDISI BISNIS:
        """.trimIndent()

        return runWithFallback { model ->
            val sb = StringBuilder()
            model.generateContentStream(prompt).collect { chunk ->
                sb.append(chunk.text.orEmpty())
            }
            sb.toString().trim()
        }
    }

    // ---------------- 3. Deep Single-Document Analysis (11 Mandatory Sections) ----------------
    suspend fun analyzeDocument(
        parsed: ParsedDocumentResult,
        profile: WorkspaceProfile
    ): Pair<String, String> {
        val legalNote = if (parsed.documentCategory.contains("Kontrak", ignoreCase = true) ||
            parsed.documentCategory.contains("Legal", ignoreCase = true)
        ) {
            "\nPENTING: Ini dokumen hukum/kontrak — berikan analisis awal klausul, kewajiban, tenggat, dan tandai jelas bagian yang WAJIB ditinjau konsultan hukum/notaris profesional."
        } else ""

        val promptText = """
            Anda adalah BizConsult AI Document Intelligence Engine. Analisis dokumen bisnis berikut secara mendalam untuk "${profile.companyName}".
            METADATA DOKUMEN:
            - Nama File: ${parsed.fileName}
            - Format: ${parsed.fileFormat} | Kategori: ${parsed.documentCategory}
            - Jumlah Sheet/Halaman: ${parsed.sheetOrPageCount} | Baris/Paragraf: ${parsed.rowOrParagraphCount}
            - Kualitas Data: ${parsed.qualitySummary}
            - Anomali Terdeteksi Parser: ${parsed.anomalySummary}
            - Referensi Sumber: ${parsed.sourceCitations}
            - Status Parsial: ${if (parsed.isPartial) "YA (sebagian halaman/baris tidak termasuk — wajib nyatakan keterbatasan ini secara jujur)" else "TIDAK (utuh)"}
            $legalNote

            KONTEN TER-EKSTRAK:
            ${parsed.extractedText.take(14000)}

            ATURAN WAJIB:
            - Rujuk sumber spesifik (nama Sheet!Sel, nomor baris, nomor halaman, atau judul bagian) pada setiap temuan penting.
            - Jangan mengarang angka yang tidak ada di dokumen.
            - Jika ada gambar/halaman PDF terlampir, lakukan OCR & ekstraksi tabel/angka dari gambar tersebut terlebih dahulu.

            SUSUN LAPORAN DALAM BAHASA INDONESIA DENGAN 11 BAGIAN PERSIS BERIKUT:
            1. EXECUTIVE SUMMARY
            2. DOCUMENT OVERVIEW
            3. KEY FINDINGS (dengan referensi sel/halaman sumber)
            4. DATA ANALYSIS (angka, tren, produk/pos terbesar & terendah)
            5. ROOT CAUSE ANALYSIS
            6. FINANCIAL IMPACT
            7. RISK ASSESSMENT
            8. BUSINESS OPPORTUNITIES
            9. STRATEGIC RECOMMENDATIONS (Apa, Mengapa, Bagaimana, Metrik Keberhasilan)
            10. IMPLEMENTATION ROADMAP (30-60-90 Hari)
            11. CONCLUSION & KETERBATASAN ANALISIS
        """.trimIndent()

        val multimodalContent = content {
            parsed.ocrBitmaps.take(4).forEach { bmp: Bitmap ->
                image(bmp)
            }
            text(promptText)
        }

        val fullReport = runWithFallback { model ->
            val sb = StringBuilder()
            model.generateContentStream(multimodalContent).collect { chunk ->
                sb.append(chunk.text.orEmpty())
            }
            sb.toString().trim()
        }

        val execSummary = extractExecutiveSummary(fullReport)
        return execSummary to fullReport
    }

    // ---------------- 4. Multi-Document Cross Analysis ----------------
    suspend fun analyzeCrossDocuments(
        documents: List<BusinessDocument>,
        profile: WorkspaceProfile,
        summary: FinancialSummary
    ): String {
        val docsBlock = documents.take(5).mapIndexed { idx, d ->
            """
            [DOKUMEN ${idx + 1}] ${d.fileName} (${d.fileFormat} — ${d.documentCategory})
            - Ringkasan Kualitas: ${d.qualitySummary}
            - Anomali: ${d.anomalySummary}
            - Ringkasan Eksekutif: ${d.executiveSummary}
            - Cuplikan Data: ${d.extractedPreview.take(2200)}
            - Referensi Sumber: ${d.sourceCitations}
            """.trimIndent()
        }.joinToString("\n\n")

        val prompt = """
            Anda adalah BizConsult AI Multi-Document Cross-Intelligence Engine untuk "${profile.companyName}".
            Lakukan ANALISIS SILANG (Cross-Document Analysis) terhadap ${documents.size} dokumen berikut yang digabungkan dengan konteks keuangan aktual (Pendapatan ${CurrencyFormatter.formatCompact(summary.totalRevenue, profile.currencyCode)}, Laba Bersih ${CurrencyFormatter.formatCompact(summary.netProfit, profile.currencyCode)}):

            $docsBlock

            WAJIB MENCAKUP:
            1. REKONSILIASI ANGKA ANTAR-DOKUMEN (periode, mata uang, selisih nominal, duplikasi)
            2. DETEKSI INFORMASI BERTENTANGAN / INKONSISTENSI (sebutkan nama dokumen & sumbernya)
            3. HUBUNGAN ANTAR-DATA — WAJIB PISAHKAN SECARA TEGAS:
               - A. Bukti Kausalitas Langsung (didukung angka di dokumen)
               - B. Korelasi Statistik (terjadi bersamaan namun butuh verifikasi)
               - C. Hipotesis / Dugaan Penyebab (perlu audit lanjutan)
            4. AKAR MASALAH GABUNGAN & DAMPAK FINANSIAL
            5. REKOMENDASI TERINTEGRASI & ACTION PLAN PRIORITAS
        """.trimIndent()

        return runWithFallback { model ->
            val sb = StringBuilder()
            model.generateContentStream(prompt).collect { chunk ->
                sb.append(chunk.text.orEmpty())
            }
            sb.toString().trim()
        }
    }

    // ---------------- 5. 13-Method Professional Business Analysis ----------------
    suspend fun runBusinessFrameworkAnalysis(
        method: AnalysisMethod,
        problemContext: String,
        profile: WorkspaceProfile,
        summary: FinancialSummary,
        documents: List<BusinessDocument>
    ): String {
        val methodInstruction = if (method == AnalysisMethod.AUTO) {
            "PILIH SECARA OTOMATIS 1 metode paling tepat dari daftar berikut sesuai jenis masalah (jangan gabungkan semua metode): SWOT, PESTEL, Porter's Five Forces, Fishbone Diagram, 5 Whys, Pareto Analysis, Root Cause Analysis, Business Model Canvas, Value Chain Analysis, Cost Benefit Analysis, Balanced Scorecard, PDCA, atau SMART Goals. Sebutkan di baris pertama metode yang dipilih dan alasan pemilihannya."
        } else {
            "Gunakan kerangka analisis profesional: **${method.displayName}** (${method.bestFor})."
        }

        val prompt = """
            Anda adalah Senior Management Consultant untuk "${profile.companyName}" (Industri: ${profile.industry}, Skala: ${profile.businessScale}).
            $methodInstruction

            MASALAH / KONTEKS PENGGUNA:
            $problemContext

            BUKTI DATA AKTUAL WORKSPACE:
            - Pendapatan: ${CurrencyFormatter.formatFull(summary.totalRevenue, profile.currencyCode)} | Laba Bersih: ${CurrencyFormatter.formatFull(summary.netProfit, profile.currencyCode)}
            - GPM: ${summary.grossProfitMarginPct?.let { CurrencyFormatter.formatPercent(it) } ?: "N/A"} | NPM: ${summary.netProfitMarginPct?.let { CurrencyFormatter.formatPercent(it) } ?: "N/A"} | Arus Kas: ${CurrencyFormatter.formatFull(summary.netCashFlow, profile.currencyCode)}
            - Skor Kesehatan Bisnis: ${summary.healthDiagnostic.totalScore}/100 (${summary.healthDiagnostic.category})
            - Dokumen Tersedia: ${documents.take(3).joinToString("; ") { "${it.fileName}: ${it.executiveSummary.take(180)}" }.ifBlank { "Tidak ada dokumen terlampir" }}

            ATURAN KETAT:
            - Jangan membuat referensi pasar palsu atau statistik fiktif.
            - Susun output Bahasa Indonesia dengan 5 bagian jelas:
              1. METODE & ALASAN PEMILIHAN
              2. BUKTI DATA & ANALISIS KERANGKA (${method.displayName})
              3. KESIMPULAN UTAMA
              4. REKOMENDASI OPERASIONAL (Apa, Mengapa, Bagaimana, Target KPI)
              5. BATASAN ANALISIS & DATA TAMBAHAN YANG DIPERLUKAN
        """.trimIndent()

        return runWithFallback { model ->
            val sb = StringBuilder()
            model.generateContentStream(prompt).collect { chunk ->
                sb.append(chunk.text.orEmpty())
            }
            sb.toString().trim()
        }
    }

    // ---------------- 6. Word Document Revision Generator ----------------
    suspend fun generateRevisedWordDraft(
        doc: BusinessDocument,
        profile: WorkspaceProfile
    ): String {
        val prompt = """
            Bertindaklah sebagai Senior Business Consultant & Editor Dokumen untuk "${profile.companyName}".
            Berdasarkan dokumen asli "${doc.fileName}" (${doc.documentCategory}) dan hasil audit AI sebelumnya, tuliskan DRAF REVISI DOKUMEN YANG DIPERBAIKI secara profesional dalam Bahasa Indonesia yang siap diekspor ke Microsoft Word (.docx).
            Cuplikan dokumen asli:
            ${doc.extractedPreview.take(4000)}
            Hasil analisis & kelemahan:
            ${doc.analysisReport.take(4000)}

            Perbaiki struktur pembahasan, lengkapi kesenjangan informasi dengan bagian yang jelas, dan sajikan teks bersih siap pakai tanpa markdown rumit.
        """.trimIndent()

        return runWithFallback { model ->
            val sb = StringBuilder()
            model.generateContentStream(prompt).collect { chunk ->
                sb.append(chunk.text.orEmpty())
            }
            sb.toString().trim()
        }
    }

    private fun buildConsultantSystemPrompt(
        persona: ConsultantPersona,
        profile: WorkspaceProfile,
        summary: FinancialSummary,
        attachedDocs: List<BusinessDocument>
    ): String {
        val cur = profile.currencyCode
        val docsCtx = if (attachedDocs.isEmpty()) {
            "Tidak ada dokumen spesifik terlampir di sesi ini."
        } else {
            attachedDocs.take(3).joinToString("\n") { doc ->
                "- [${doc.fileName} | ${doc.fileFormat}] Ringkasan: ${doc.executiveSummary.take(350)} | Sumber: ${doc.sourceCitations.take(250)} | Preview: ${doc.extractedPreview.take(1200)}"
            }
        }
        return """
            ${persona.systemDirective}

            IDENTITAS: Anda adalah BizConsult AI ("Your Intelligent Business Partner") dalam mode ${persona.displayName}.
            KONTEKS BISNIS PENGGUNA:
            - Perusahaan: ${profile.companyName} | Industri: ${profile.industry} | Skala: ${profile.businessScale} | Mode: ${profile.activeMode}
            - Pendapatan Aktual: ${CurrencyFormatter.formatFull(summary.totalRevenue, cur)} | Laba Bersih: ${CurrencyFormatter.formatFull(summary.netProfit, cur)}
            - GPM: ${summary.grossProfitMarginPct?.let { CurrencyFormatter.formatPercent(it) } ?: "N/A"} | NPM: ${summary.netProfitMarginPct?.let { CurrencyFormatter.formatPercent(it) } ?: "N/A"} | Arus Kas: ${CurrencyFormatter.formatFull(summary.netCashFlow, cur)}
            - Business Health Score: ${summary.healthDiagnostic.totalScore}/100 (${summary.healthDiagnostic.category})

            DOKUMEN AKTIF TERLAMPIR:
            $docsCtx

            STANDAR KUALITAS JAWABAN:
            1. Jawab dalam Bahasa Indonesia yang profesional, sistematis, dan berorientasi penyelesaian masalah.
            2. JANGAN beri saran generik ("tingkatkan penjualan" atau "hemat biaya"). Jelaskan APA yang harus dilakukan, MENGAPA, BAGAIMANA langkahnya, dan BAGAIMANA mengukur keberhasilannya (KPI).
            3. Jika pengguna bertanya tentang dokumen yang terlampir, WAJIB merujuk nama file dan referensi sel/halaman/bagian secara eksplisit.
            4. Jika data penting belum tersedia, ajukan pertanyaan klarifikasi spesifik terlebih dahulu.
            5. Bila relevan, sajikan perbandingan dalam bentuk tabel Markdown sederhana (`| Kolom | Nilai |`) dan alternatif solusi beserta kelebihan/kekurangannya.
        """.trimIndent()
    }

    private fun extractExecutiveSummary(report: String): String {
        val lines = report.lines()
        val startIdx = lines.indexOfFirst { it.contains("EXECUTIVE SUMMARY", ignoreCase = true) }
        if (startIdx >= 0) {
            val snippet = lines.drop(startIdx + 1)
                .takeWhile { !it.trim().startsWith("2.") && !it.contains("DOCUMENT OVERVIEW", ignoreCase = true) }
                .joinToString(" ")
                .trim()
            if (snippet.length > 20) return snippet.take(600)
        }
        return report.take(600)
    }
}
