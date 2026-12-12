package com.example.data.model

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

// ---------------- Navigation & Domain Enums ----------------

enum class AppModule(val route: String, val label: String, val shortLabel: String) {
    DASHBOARD("dashboard", "Dashboard", "Beranda"),
    AI_CONSULTANT("ai_consultant", "AI Consultant", "Konsultan"),
    DOCUMENT_INTELLIGENCE("document_intelligence", "Document Intelligence", "Dokumen"),
    BUSINESS_ANALYTICS("business_analytics", "Business Analytics", "Analitik"),
    FINANCIAL_MANAGEMENT("financial_management", "Financial Management", "Keuangan"),
    ACTION_PLAN("action_plan", "Strategy & Action Plan", "Aksi"),
    BUSINESS_SIMULATOR("business_simulator", "Business Simulator", "Simulasi"),
    REPORT_CENTER("report_center", "Report Center", "Laporan"),
    SETTINGS("settings", "Pengaturan", "Setelan");

    companion object {
        fun fromRoute(route: String?): AppModule =
            entries.firstOrNull { it.route == route } ?: DASHBOARD
    }
}

enum class TransactionType(val label: String, val isIncomeStatement: Boolean, val defaultCashFlow: String) {
    REVENUE("Pendapatan", true, "OPERATING"),
    COGS("HPP / Bahan Baku", true, "OPERATING"),
    OPEX("Beban Operasional", true, "OPERATING"),
    CAPITAL("Modal / Ekuitas", false, "FINANCING"),
    ASSET("Aset / Investasi", false, "INVESTING"),
    LIABILITY("Pinjaman / Kewajiban", false, "FINANCING"),
    RECEIVABLE("Piutang Usaha", false, "NON_CASH"),
    PAYABLE("Utang Usaha", false, "NON_CASH");

    companion object {
        fun safeValueOf(raw: String?): TransactionType =
            entries.firstOrNull { it.name == raw } ?: REVENUE
    }
}

enum class CashFlowCategory(val label: String) {
    OPERATING("Arus Kas Operasi"),
    INVESTING("Arus Kas Investasi"),
    FINANCING("Arus Kas Pendanaan"),
    NON_CASH("Non-Kas / Akrual");

    companion object {
        fun safeValueOf(raw: String?): CashFlowCategory =
            entries.firstOrNull { it.name == raw } ?: OPERATING
    }
}

enum class ActionPriority(val label: String) {
    TINGGI("Tinggi"),
    SEDANG("Sedang"),
    RENDAH("Rendah");

    companion object {
        fun safeValueOf(raw: String?): ActionPriority =
            entries.firstOrNull { it.name == raw } ?: SEDANG
    }
}

enum class ActionStatus(val label: String) {
    BELUM_MULAI("Belum Mulai"),
    BERJALAN("Berjalan"),
    SELESAI("Selesai"),
    TERTUNDA("Tertunda");

    companion object {
        fun safeValueOf(raw: String?): ActionStatus =
            entries.firstOrNull { it.name == raw } ?: BELUM_MULAI
    }
}

enum class ConsultantPersona(
    val displayName: String,
    val shortTitle: String,
    val focusArea: String,
    val systemDirective: String
) {
    CEO(
        "CEO Strategic Advisor",
        "CEO Advisor",
        "Strategi korporat, ekspansi, alokasi modal, keunggulan kompetitif",
        "Anda adalah CEO Strategic Advisor senior bergaya McKinsey/BCG. Fokus pada keputusan eksekutif berdampak tinggi, prioritas strategis, keunggulan kompetitif, dan roadmap implementasi terukur."
    ),
    CFO(
        "CFO Financial Advisor",
        "CFO Advisor",
        "Laba rugi, arus kas, efisiensi biaya, struktur modal, kelayakan investasi",
        "Anda adalah CFO Financial Advisor berpengalaman. Selalu analisis berbasis rasio keuangan terverifikasi, lindungi arus kas, identifikasi kebocoran biaya, dan hitung dampak finansial yang terukur."
    ),
    MARKETING(
        "Marketing Consultant",
        "Marketing",
        "Pertumbuhan penjualan, CAC/LTV, positioning, kanal akuisisi, retensi",
        "Anda adalah Growth & Marketing Consultant. Berikan strategi akuisisi, konversi, retensi, dan penetapan harga yang konkret dengan metrik KPI yang dapat diuji."
    ),
    BIZDEV(
        "Business Development Consultant",
        "BizDev",
        "Kemitraan strategis, ekspansi pasar, diversifikasi produk, B2B/B2C",
        "Anda adalah Business Development Consultant. Fokus pada pembukaan pasar baru, kemitraan strategis, model monetisasi baru, dan pertumbuhan pendapatan berkelanjutan."
    ),
    OPERATIONS(
        "Operations Consultant",
        "Operations",
        "Efisiensi rantai pasok, SOP, produktivitas tim, manajemen inventori",
        "Anda adalah Operations & Supply Chain Consultant. Fokus pada eliminasi bottleneck, optimalisasi stok, SOP operasional, dan penurunan biaya unit."
    ),
    HR(
        "HR Consultant",
        "HR & Org",
        "Struktur organisasi, KPI tim, produktivitas SDM, kompensasi",
        "Anda adalah HR & Organizational Consultant. Fokus pada desain struktur tim, sistem KPI/OKR, retensi talenta, dan rasio produktivitas karyawan terhadap pendapatan."
    ),
    UMKM(
        "Retail and UMKM Consultant",
        "UMKM & Retail",
        "Bahasa sederhana, HPP, perputaran stok, kas harian, promosi praktis",
        "Anda adalah Konsultan UMKM & Retail yang ramah dan sangat praktis. Gunakan bahasa sehari-hari yang mudah dipahami pedagang tanpa istilah akuntansi rumit, berikan contoh nyata dan langkah harian."
    ),
    RISK(
        "Risk Management Consultant",
        "Risk Mgmt",
        "Mitigasi risiko finansial, operasional, kepatuhan, dan kontinjensi",
        "Anda adalah Enterprise Risk Management Consultant. Identifikasi risiko utama, probabilitas, dampak finansial, serta rencana mitigasi berlapis."
    ),
    DATA_ANALYST(
        "Data Analyst",
        "Data Analyst",
        "Statistik, anomali data, korelasi vs kausalitas, proyeksi tren",
        "Anda adalah Lead Business Data Analyst. Bedakan dengan tegas antara korelasi, dugaan penyebab, dan kausalitas berbasis bukti angka. Rujuk sumber data atau sel secara eksplisit."
    )
}

enum class AnalysisMethod(
    val code: String,
    val displayName: String,
    val bestFor: String
) {
    AUTO("AUTO", "Otomatis (Pilih AI)", "Memilih metode paling tepat berdasarkan masalah bisnis"),
    SWOT("SWOT", "SWOT Analysis", "Evaluasi kekuatan, kelemahan, peluang, dan ancaman"),
    PESTEL("PESTEL", "PESTEL Analysis", "Faktor makroekonomi, regulasi, teknologi, dan pasar"),
    PORTERS("PORTERS_FIVE_FORCES", "Porter's Five Forces", "Analisis daya saing industri dan tekanan kompetitor"),
    FISHBONE("FISHBONE", "Fishbone Diagram (Ishikawa)", "Pemetaan akar masalah operasional & kualitas"),
    FIVE_WHYS("FIVE_WHYS", "5 Whys Analysis", "Penelusuran akar penyebab kerugian atau penurunan penjualan"),
    PARETO("PARETO", "Pareto Analysis (80/20)", "Identifikasi 20% sumber penyebab 80% masalah/keuntungan"),
    RCA("RCA", "Root Cause Analysis", "Investigasi menyeluruh penyebab utama berbasis bukti"),
    BMC("BMC", "Business Model Canvas", "Perancangan atau restrukturisasi model bisnis menyeluruh"),
    VALUE_CHAIN("VALUE_CHAIN", "Value Chain Analysis", "Optimalisasi margin dari rantai aktivitas utama & pendukung"),
    CBA("COST_BENEFIT", "Cost Benefit Analysis", "Kelayakan finansial proyek, ekspansi, atau pembelian aset"),
    BSC("BALANCED_SCORECARD", "Balanced Scorecard", "KPI terpadu: Keuangan, Pelanggan, Internal, Pembelajaran"),
    PDCA("PDCA", "PDCA Cycle", "Perbaikan operasional berkelanjutan (Plan-Do-Check-Act)"),
    SMART("SMART_GOALS", "SMART Goals", "Perumusan target bisnis spesifik, terukur, dan berbatas waktu")
}

enum class TimePeriodFilter(val label: String, val daysBack: Long?) {
    ALL("Semua Periode", null),
    MONTH("30 Hari", 30L),
    QUARTER("90 Hari", 90L),
    YEAR("12 Bulan", 365L)
}

enum class SimulatorScenario(
    val label: String,
    val revenueMultiplier: Double,
    val costMultiplier: Double,
    val growthBonusPct: Double
) {
    PESIMISTIS("Pesimistis", 0.85, 1.08, -4.0),
    MODERAT("Moderat", 1.00, 1.00, 0.0),
    OPTIMISTIS("Optimistis", 1.18, 0.94, 6.0)
}

enum class WordTemplate(val label: String, val subtitle: String) {
    CONSULTING_REPORT("Laporan Konsultasi Bisnis", "Diagnosis komprehensif & rekomendasi eksekutif"),
    BUSINESS_PROPOSAL("Proposal Bisnis", "Penawaran kerja sama & proyeksi nilai ekonomi"),
    BUSINESS_PLAN("Business Plan", "Rencana pengembangan usaha, pasar, dan finansial"),
    COMPANY_SOP("SOP Perusahaan", "Standar operasional prosedur terstruktur"),
    EVALUATION_REPORT("Laporan Evaluasi", "Evaluasi pencapaian target & progres action plan"),
    MANAGEMENT_REPORT("Laporan Manajemen", "Ringkasan kinerja bulanan/kuartalan direksi"),
    BUSINESS_STRATEGY("Strategi Bisnis", "Peta jalan pertumbuhan & mitigasi risiko"),
    ACTION_PLAN_DOC("Action Plan", "Rencana aksi detail dengan PIC, biaya, dan tenggat")
}

enum class PptxTheme(val label: String, val primaryHex: String, val accentHex: String, val bgHex: String) {
    ICE_BLUE("Ice Blue Executive", "17365D", "3B82F6", "F4F9FF"),
    NAVY_BOARDROOM("Navy Boardroom", "0F172A", "7DD3FC", "EFF6FF"),
    CLEAN_MINIMAL("Clean Minimal", "1E293B", "2563EB", "FFFFFF")
}

// ---------------- Firestore Entities ----------------

@Keep
@IgnoreExtraProperties
data class WorkspaceProfile(
    @DocumentId val id: String = "",
    val userId: String = "",
    val companyName: String = "Bisnis Saya",
    val industry: String = "Retail & Layanan",
    val businessScale: String = "MENENGAH",
    val currencyCode: String = "IDR",
    val activeMode: String = "FULL",
    val monthlyRevenueTarget: Double = 200_000_000.0,
    val monthlyProfitTarget: Double = 45_000_000.0,
    val darkMode: Boolean = false,
    val reducedMotion: Boolean = false,
    val demoDataActive: Boolean = false,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class FinancialTransaction(
    @DocumentId val id: String = "",
    val userId: String = "",
    val title: String = "",
    val type: String = "REVENUE",
    val category: String = "Penjualan",
    val cashFlowCategory: String = "OPERATING",
    val amount: Double = 0.0,
    val dateEpochMs: Long = 0L,
    val productName: String? = null,
    val counterparty: String? = null,
    val notes: String? = null,
    val settled: Boolean = true,
    val demoRecord: Boolean = false,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class InventoryItem(
    @DocumentId val id: String = "",
    val userId: String = "",
    val name: String = "",
    val sku: String = "",
    val category: String = "Umum",
    val costPrice: Double = 0.0,
    val sellingPrice: Double = 0.0,
    val stockQty: Long = 0L,
    val minStockAlert: Long = 10L,
    val monthlyUnitsSold: Long = 0L,
    val demoRecord: Boolean = false,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    val unitProfit: Double get() = sellingPrice - costPrice
    val marginPct: Double get() = if (sellingPrice > 0.0) ((sellingPrice - costPrice) / sellingPrice) * 100.0 else 0.0
    val isLowStock: Boolean get() = stockQty <= minStockAlert
    val monthlyRevenue: Double get() = sellingPrice * monthlyUnitsSold
    val monthlyProfit: Double get() = unitProfit * monthlyUnitsSold
}

@Keep
@IgnoreExtraProperties
data class BusinessDocument(
    @DocumentId val id: String = "",
    val userId: String = "",
    val fileName: String = "",
    val fileFormat: String = "CSV",
    val fileSizeBytes: Long = 0L,
    val documentCategory: String = "Dokumen Bisnis",
    val sheetOrPageCount: Long = 1L,
    val rowOrParagraphCount: Long = 0L,
    val extractedPreview: String = "",
    val qualitySummary: String = "",
    val anomalySummary: String = "",
    val executiveSummary: String = "",
    val analysisReport: String = "",
    val sourceCitations: String = "",
    val status: String = "COMPLETED",
    val demoRecord: Boolean = false,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class ActionPlanItem(
    @DocumentId val id: String = "",
    val userId: String = "",
    val title: String = "",
    val description: String = "",
    val priority: String = "SEDANG",
    val ownerName: String = "Pemilik Bisnis",
    val deadlineEpochMs: Long = 0L,
    val estimatedCost: Double = 0.0,
    val successTarget: String = "",
    val status: String = "BELUM_MULAI",
    val progressPercent: Long = 0L,
    val evaluationNotes: String = "",
    val baselineRevenue: Double = 0.0,
    val baselineMargin: Double = 0.0,
    val postRevenue: Double = 0.0,
    val postMargin: Double = 0.0,
    val sourceModule: String = "Manual",
    val demoRecord: Boolean = false,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class BusinessAnalysisRecord(
    @DocumentId val id: String = "",
    val userId: String = "",
    val method: String = "SWOT",
    val title: String = "",
    val problemContext: String = "",
    val evidenceSummary: String = "",
    val fullAnalysis: String = "",
    val recommendations: String = "",
    val limitations: String = "",
    val demoRecord: Boolean = false,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class ChatSession(
    @DocumentId val id: String = "",
    val userId: String = "",
    val title: String = "",
    val persona: String = ConsultantPersona.CEO.displayName,
    val attachedDocNames: List<String> = emptyList(),
    val messagesSummary: String = "",
    val saved: Boolean = true,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class TeamMember(
    @DocumentId val id: String = "",
    val userId: String = "",
    val name: String = "",
    val roleTitle: String = "",
    val department: String = "",
    val accessLevel: String = "ANALYST",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class ActivityLog(
    @DocumentId val id: String = "",
    val userId: String = "",
    val action: String = "",
    val module: String = "",
    val details: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null
)
