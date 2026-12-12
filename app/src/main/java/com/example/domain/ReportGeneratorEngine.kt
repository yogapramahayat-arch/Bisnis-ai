package com.example.domain

import android.content.Context
import android.content.Intent
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.net.Uri
import androidx.core.content.FileProvider
import com.example.core.CurrencyFormatter
import com.example.data.model.ActionPlanItem
import com.example.data.model.BusinessAnalysisRecord
import com.example.data.model.BusinessDocument
import com.example.data.model.FinancialTransaction
import com.example.data.model.PptxTheme
import com.example.data.model.WordTemplate
import com.example.data.model.WorkspaceProfile
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.io.OutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import kotlin.math.max

data class ReportBundle(
    val profile: WorkspaceProfile,
    val summary: FinancialSummary,
    val transactions: List<FinancialTransaction>,
    val actionPlans: List<ActionPlanItem>,
    val documents: List<BusinessDocument>,
    val analyses: List<BusinessAnalysisRecord>,
    val aiExecutiveNarrative: String = ""
)

object ReportGeneratorEngine {

    // =========================================================================
    // 1. REAL EXCEL (.xlsx) OOXML GENERATOR (7 Sheets, Live Formulas, Freeze Header, AutoFilter)
    // =========================================================================
    fun generateXlsxBytes(bundle: ReportBundle): ByteArray {
        val baos = ByteArrayOutputStream()
        ZipOutputStream(baos).use { zip ->
            val sheets = listOf(
                "Dashboard" to buildXlsxDashboardSheet(bundle),
                "Laba_Rugi" to buildXlsxPnlSheet(bundle),
                "Arus_Kas" to buildXlsxCashFlowSheet(bundle),
                "Data_Asli" to buildXlsxTransactionsSheet(bundle),
                "Proyeksi" to buildXlsxForecastSheet(bundle),
                "Rekomendasi" to buildXlsxRecommendationsSheet(bundle),
                "Action_Plan" to buildXlsxActionPlanSheet(bundle)
            )

            putZipEntry(zip, "[Content_Types].xml", buildXlsxContentTypes(sheets.size))
            putZipEntry(zip, "_rels/.rels", buildRootRels("xl/workbook.xml", "http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument"))
            putZipEntry(zip, "xl/workbook.xml", buildXlsxWorkbookXml(sheets.map { it.first }))
            putZipEntry(zip, "xl/_rels/workbook.xml.rels", buildXlsxWorkbookRels(sheets.size))
            putZipEntry(zip, "xl/styles.xml", buildXlsxStylesXml())

            sheets.forEachIndexed { idx, (_, xml) ->
                putZipEntry(zip, "xl/worksheets/sheet${idx + 1}.xml", xml)
            }
        }
        return baos.toByteArray()
    }

    private fun buildXlsxDashboardSheet(b: ReportBundle): String {
        val rows = mutableListOf<List<XCell>>()
        rows.add(listOf(XCell.str("BIZCONSULT AI — EXECUTIVE FINANCIAL DASHBOARD (${b.profile.companyName})", 1)))
        rows.add(listOf(XCell.str("Industri: ${b.profile.industry} | Mata Uang: ${b.profile.currencyCode} | Skor Kesehatan: ${b.summary.healthDiagnostic.totalScore}/100 (${b.summary.healthDiagnostic.category})", 2)))
        rows.add(emptyList())
        rows.add(listOf(XCell.str("Indikator KPI", 1), XCell.str("Nilai Aktual", 1), XCell.str("Formula / Keterangan", 1), XCell.str("Status", 1)))
        rows.add(listOf(XCell.str("Total Pendapatan"), XCell.formula("Laba_Rugi!B4", b.summary.totalRevenue, 3), XCell.str("Tautan aktif ke sheet Laba_Rugi"), XCell.str("Aktual")))
        rows.add(listOf(XCell.str("Laba Kotor"), XCell.formula("Laba_Rugi!B6", b.summary.grossProfit, 3), XCell.str("Pendapatan - HPP"), XCell.str(b.summary.grossProfitMarginPct?.let { CurrencyFormatter.formatPercent(it) } ?: "N/A")))
        rows.add(listOf(XCell.str("Total Pengeluaran (HPP+OpEx)"), XCell.formula("Laba_Rugi!B5+Laba_Rugi!B7", b.summary.totalExpenses, 3), XCell.str("Total biaya Laba Rugi"), XCell.str("Terkendali")))
        rows.add(listOf(XCell.str("Laba Bersih"), XCell.formula("Laba_Rugi!B8", b.summary.netProfit, 3), XCell.str("Laba Kotor - Beban Operasional"), XCell.str(if (b.summary.netProfit >= 0) "Profit" else "Rugi")))
        rows.add(listOf(XCell.str("Arus Kas Bersih"), XCell.formula("Arus_Kas!B7", b.summary.netCashFlow, 3), XCell.str("Operasi + Investasi + Pendanaan"), XCell.str(if (b.summary.netCashFlow >= 0) "Positif" else "Defisit")))
        rows.add(listOf(XCell.str("Net Profit Margin (%)"), XCell.formula("IF(B5>0,B8/B5,0)", (b.summary.netProfitMarginPct ?: 0.0) / 100.0, 4), XCell.str("Laba Bersih / Pendapatan"), XCell.str("Target >= 15%")))
        rows.add(listOf(XCell.str("Gross Profit Margin (%)"), XCell.formula("IF(B5>0,B6/B5,0)", (b.summary.grossProfitMarginPct ?: 0.0) / 100.0, 4), XCell.str("Laba Kotor / Pendapatan"), XCell.str("Target >= 35%")))
        rows.add(listOf(XCell.str("Total Action Plan"), XCell.num(b.actionPlans.size.toDouble()), XCell.str("Rata-rata progres ${CurrencyFormatter.formatPercent(b.summary.actionPlanCompletionPct)}"), XCell.str("Aktif")))
        return buildSheetXml(rows, freezeHeaderRow = 4, autoFilterRange = "A4:D12")
    }

    private fun buildXlsxPnlSheet(b: ReportBundle): String {
        val rows = listOf(
            listOf(XCell.str("LAPORAN LABA RUGI (INCOME STATEMENT)", 1)),
            listOf(XCell.str("Perusahaan: ${b.profile.companyName}", 2)),
            listOf(XCell.str("Komponen Akun", 1), XCell.str("Nominal (${b.profile.currencyCode})", 1), XCell.str("Persentase Pendapatan", 1)),
            listOf(XCell.str("Total Pendapatan (Revenue)"), XCell.num(b.summary.totalRevenue, 3), XCell.formula("IF(B4>0,B4/B4,0)", 1.0, 4)),
            listOf(XCell.str("Harga Pokok Penjualan (COGS / HPP)"), XCell.num(b.summary.totalCogs, 3), XCell.formula("IF(B4>0,B5/B4,0)", if (b.summary.totalRevenue > 0) b.summary.totalCogs / b.summary.totalRevenue else 0.0, 4)),
            listOf(XCell.str("Laba Kotor (Gross Profit)", 2), XCell.formula("B4-B5", b.summary.grossProfit, 3), XCell.formula("IF(B4>0,B6/B4,0)", (b.summary.grossProfitMarginPct ?: 0.0) / 100.0, 4)),
            listOf(XCell.str("Beban Operasional (OpEx)"), XCell.num(b.summary.totalOpex, 3), XCell.formula("IF(B4>0,B7/B4,0)", if (b.summary.totalRevenue > 0) b.summary.totalOpex / b.summary.totalRevenue else 0.0, 4)),
            listOf(XCell.str("Laba Bersih (Net Profit)", 1), XCell.formula("B6-B7", b.summary.netProfit, 3), XCell.formula("IF(B4>0,B8/B4,0)", (b.summary.netProfitMarginPct ?: 0.0) / 100.0, 4))
        )
        return buildSheetXml(rows, freezeHeaderRow = 3, autoFilterRange = "A3:C8")
    }

    private fun buildXlsxCashFlowSheet(b: ReportBundle): String {
        val rows = listOf(
            listOf(XCell.str("LAPORAN ARUS KAS (CASH FLOW STATEMENT)", 1)),
            listOf(XCell.str("Perusahaan: ${b.profile.companyName}", 2)),
            listOf(XCell.str("Aktivitas Arus Kas", 1), XCell.str("Nilai Kas (${b.profile.currencyCode})", 1), XCell.str("Catatan", 1)),
            listOf(XCell.str("Arus Kas Operasi (Operating)"), XCell.num(b.summary.operatingCashFlow, 3), XCell.str("Kas masuk penjualan - kas keluar HPP & OpEx")),
            listOf(XCell.str("Arus Kas Investasi (Investing)"), XCell.num(b.summary.investingCashFlow, 3), XCell.str("Pembelian aset produktif & peralatan")),
            listOf(XCell.str("Arus Kas Pendanaan (Financing)"), XCell.num(b.summary.financingCashFlow, 3), XCell.str("Setoran modal & pinjaman")),
            listOf(XCell.str("Arus Kas Bersih (Net Cash Flow)", 1), XCell.formula("SUM(B4:B6)", b.summary.netCashFlow, 3), XCell.str("Perubahan kas bersih periode"))
        )
        return buildSheetXml(rows, freezeHeaderRow = 3, autoFilterRange = "A3:C7")
    }

    private fun buildXlsxTransactionsSheet(b: ReportBundle): String {
        val rows = mutableListOf<List<XCell>>()
        rows.add(listOf(
            XCell.str("Tanggal", 1), XCell.str("Judul Transaksi", 1), XCell.str("Tipe Akun", 1),
            XCell.str("Kategori", 1), XCell.str("Arus Kas", 1), XCell.str("Nominal", 1), XCell.str("Status", 1), XCell.str("Label Demo", 1)
        ))
        b.transactions.forEach { tx ->
            rows.add(listOf(
                XCell.str(CurrencyFormatter.formatDate(tx.dateEpochMs)),
                XCell.str(tx.title),
                XCell.str(tx.type),
                XCell.str(tx.category),
                XCell.str(tx.cashFlowCategory),
                XCell.num(tx.amount, 3),
                XCell.str(if (tx.settled) "Lunas" else "Belum Lunas"),
                XCell.str(if (tx.demoRecord) "DEMO" else "AKTUAL")
            ))
        }
        val lastDataRow = rows.size
        if (b.transactions.isNotEmpty()) {
            rows.add(listOf(
                XCell.str("TOTAL", 1), XCell.str("${b.transactions.size} Transaksi", 2),
                XCell.str(""), XCell.str(""), XCell.str(""),
                XCell.formula("SUM(F2:F$lastDataRow)", b.transactions.sumOf { it.amount }, 3),
                XCell.str(""), XCell.str("")
            ))
        }
        return buildSheetXml(rows, freezeHeaderRow = 1, autoFilterRange = "A1:H${max(1, lastDataRow)}")
    }

    private fun buildXlsxForecastSheet(b: ReportBundle): String {
        val rows = mutableListOf<List<XCell>>()
        rows.add(listOf(XCell.str("Periode", 1), XCell.str("Jenis", 1), XCell.str("Pendapatan", 1), XCell.str("Laba Bersih", 1), XCell.str("Arus Kas", 1)))
        (b.summary.monthlyTrend + b.summary.forecastTrend).forEach { pt ->
            rows.add(listOf(
                XCell.str(pt.label),
                XCell.str(if (pt.isForecast) "Proyeksi" else "Aktual"),
                XCell.num(pt.revenue, 3),
                XCell.num(pt.netProfit, 3),
                XCell.num(pt.cashFlow, 3)
            ))
        }
        return buildSheetXml(rows, freezeHeaderRow = 1, autoFilterRange = "A1:E${max(1, rows.size)}")
    }

    private fun buildXlsxRecommendationsSheet(b: ReportBundle): String {
        val rows = mutableListOf<List<XCell>>()
        rows.add(listOf(XCell.str("Sumber", 1), XCell.str("Temuan / Rekomendasi Strategis", 1)))
        b.summary.healthDiagnostic.riskIndicators.forEach { rows.add(listOf(XCell.str("Risiko Bisnis"), XCell.str(it))) }
        b.summary.healthDiagnostic.priorityRecommendations.forEach { rows.add(listOf(XCell.str("Rekomendasi Prioritas"), XCell.str(it))) }
        b.analyses.take(5).forEach { an ->
            rows.add(listOf(XCell.str("Analisis ${an.method}"), XCell.str("${an.title}: ${an.recommendations.take(400)}")))
        }
        if (b.aiExecutiveNarrative.isNotBlank()) {
            rows.add(listOf(XCell.str("AI Executive Insight"), XCell.str(b.aiExecutiveNarrative.take(800))))
        }
        return buildSheetXml(rows, freezeHeaderRow = 1, autoFilterRange = "A1:B${max(1, rows.size)}")
    }

    private fun buildXlsxActionPlanSheet(b: ReportBundle): String {
        val rows = mutableListOf<List<XCell>>()
        rows.add(listOf(
            XCell.str("Tindakan", 1), XCell.str("Prioritas", 1), XCell.str("PIC", 1),
            XCell.str("Deadline", 1), XCell.str("Est. Biaya", 1), XCell.str("Target", 1),
            XCell.str("Status", 1), XCell.str("Progres (%)", 1)
        ))
        b.actionPlans.forEach { p ->
            rows.add(listOf(
                XCell.str(p.title),
                XCell.str(p.priority),
                XCell.str(p.ownerName),
                XCell.str(CurrencyFormatter.formatDate(p.deadlineEpochMs)),
                XCell.num(p.estimatedCost, 3),
                XCell.str(p.successTarget),
                XCell.str(p.status),
                XCell.num(p.progressPercent.toDouble())
            ))
        }
        return buildSheetXml(rows, freezeHeaderRow = 1, autoFilterRange = "A1:H${max(1, rows.size)}")
    }

    private data class XCell(val text: String? = null, val number: Double? = null, val formula: String? = null, val style: Int = 0) {
        companion object {
            fun str(v: String, style: Int = 0) = XCell(text = v, style = style)
            fun num(v: Double, style: Int = 0) = XCell(number = v, style = style)
            fun formula(f: String, cached: Double, style: Int = 0) = XCell(number = cached, formula = f, style = style)
        }
    }

    private fun buildSheetXml(rows: List<List<XCell>>, freezeHeaderRow: Int, autoFilterRange: String): String {
        val sb = StringBuilder()
        sb.append("""<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""")
        sb.append("""<worksheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main">""")
        sb.append("""<sheetViews><sheetView workbookViewId="0"><pane ySplit="$freezeHeaderRow" topLeftCell="A${freezeHeaderRow + 1}" activePane="bottomLeft" state="frozen"/></sheetView></sheetViews>""")
        sb.append("""<cols><col min="1" max="1" width="32" customWidth="1"/><col min="2" max="8" width="22" customWidth="1"/></cols>""")
        sb.append("<sheetData>")
        rows.forEachIndexed { rIdx, cells ->
            val rNum = rIdx + 1
            sb.append("""<row r="$rNum">""")
            cells.forEachIndexed { cIdx, cell ->
                val ref = "${colLetter(cIdx + 1)}$rNum"
                val sAttr = if (cell.style > 0) """ s="${cell.style}"""" else ""
                when {
                    cell.formula != null -> {
                        sb.append("""<c r="$ref"$sAttr><f>${xmlEsc(cell.formula)}</f><v>${cell.number ?: 0.0}</v></c>""")
                    }
                    cell.number != null -> {
                        sb.append("""<c r="$ref"$sAttr><v>${cell.number}</v></c>""")
                    }
                    else -> {
                        sb.append("""<c r="$ref" t="inlineStr"$sAttr><is><t>${xmlEsc(cell.text.orEmpty())}</t></is></c>""")
                    }
                }
            }
            sb.append("</row>")
        }
        sb.append("</sheetData>")
        sb.append("""<autoFilter ref="$autoFilterRange"/>""")
        sb.append("</worksheet>")
        return sb.toString()
    }

    private fun buildXlsxStylesXml(): String = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<styleSheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main">
  <numFmts count="2">
    <numFmt numFmtId="164" formatCode="#,##0"/>
    <numFmt numFmtId="165" formatCode="0.0%"/>
  </numFmts>
  <fonts count="3">
    <font><sz val="11"/><color rgb="FF1E293B"/><name val="Calibri"/></font>
    <font><b/><sz val="11"/><color rgb="FFFFFFFF"/><name val="Calibri"/></font>
    <font><b/><sz val="11"/><color rgb="FF17365D"/><name val="Calibri"/></font>
  </fonts>
  <fills count="4">
    <fill><patternFill patternType="none"/></fill>
    <fill><patternFill patternType="gray125"/></fill>
    <fill><patternFill patternType="solid"><fgColor rgb="FF17365D"/></patternFill></fill>
    <fill><patternFill patternType="solid"><fgColor rgb="FFE3F2FD"/></patternFill></fill>
  </fills>
  <borders count="2">
    <border><left/><right/><top/><bottom/><diagonal/></border>
    <border><left style="thin"><color rgb="FFBFDBFE"/></left><right style="thin"><color rgb="FFBFDBFE"/></right><top style="thin"><color rgb="FFBFDBFE"/></top><bottom style="thin"><color rgb="FFBFDBFE"/></bottom></border>
  </borders>
  <cellStyleXfs count="1"><xf numFmtId="0" fontId="0" fillId="0" borderId="0"/></cellStyleXfs>
  <cellXfs count="5">
    <xf numFmtId="0" fontId="0" fillId="0" borderId="1" xfId="0"/>
    <xf numFmtId="0" fontId="1" fillId="2" borderId="1" xfId="0" applyFont="1" applyFill="1"/>
    <xf numFmtId="0" fontId="2" fillId="3" borderId="1" xfId="0" applyFont="1" applyFill="1"/>
    <xf numFmtId="164" fontId="0" fillId="0" borderId="1" xfId="0" applyNumberFormat="1"/>
    <xf numFmtId="165" fontId="2" fillId="3" borderId="1" xfId="0" applyNumberFormat="1" applyFont="1" applyFill="1"/>
  </cellXfs>
</styleSheet>"""

    private fun buildXlsxContentTypes(sheetCount: Int): String = buildString {
        append("""<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""")
        append("""<Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types">""")
        append("""<Default Extension="rels" ContentType="application/vnd.openxmlformats-package.relationships+xml"/>""")
        append("""<Default Extension="xml" ContentType="application/xml"/>""")
        append("""<Override PartName="/xl/workbook.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.sheet.main+xml"/>""")
        append("""<Override PartName="/xl/styles.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.styles+xml"/>""")
        for (i in 1..sheetCount) {
            append("""<Override PartName="/xl/worksheets/sheet$i.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.worksheet+xml"/>""")
        }
        append("</Types>")
    }

    private fun buildXlsxWorkbookXml(names: List<String>): String = buildString {
        append("""<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""")
        append("""<workbook xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main" xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships"><sheets>""")
        names.forEachIndexed { idx, name ->
            append("""<sheet name="${xmlEsc(name)}" sheetId="${idx + 1}" r:id="rId${idx + 1}"/>""")
        }
        append("</sheets></workbook>")
    }

    private fun buildXlsxWorkbookRels(sheetCount: Int): String = buildString {
        append("""<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""")
        append("""<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">""")
        for (i in 1..sheetCount) {
            append("""<Relationship Id="rId$i" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/worksheet" Target="worksheets/sheet$i.xml"/>""")
        }
        append("""<Relationship Id="rId${sheetCount + 1}" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/styles" Target="styles.xml"/>""")
        append("</Relationships>")
    }

    // =========================================================================
    // 2. REAL POWERPOINT (.pptx) OOXML GENERATOR (Editable Ice Blue / Navy Slides)
    // =========================================================================
    fun generatePptxBytes(bundle: ReportBundle, slideCountOption: Int = 11, theme: PptxTheme = PptxTheme.ICE_BLUE): ByteArray {
        val cur = bundle.profile.currencyCode
        val s = bundle.summary
        val allSlides = listOf(
            "BIZCONSULT AI — EXECUTIVE CONSULTING DECK" to listOf(
                bundle.profile.companyName,
                "Industri: ${bundle.profile.industry} (${bundle.profile.businessScale})",
                "Skor Kesehatan Bisnis: ${s.healthDiagnostic.totalScore}/100 — ${s.healthDiagnostic.category}",
                "Disusun otomatis berbasis data aktual | Your Intelligent Business Partner"
            ),
            "1. Executive Summary" to listOf(
                "Total Pendapatan: ${CurrencyFormatter.formatFull(s.totalRevenue, cur)}",
                "Laba Bersih: ${CurrencyFormatter.formatFull(s.netProfit, cur)} (NPM ${s.netProfitMarginPct?.let { CurrencyFormatter.formatPercent(it) } ?: "N/A"})",
                "Arus Kas Bersih: ${CurrencyFormatter.formatFull(s.netCashFlow, cur)}",
                bundle.aiExecutiveNarrative.take(260).ifBlank { s.healthDiagnostic.priorityRecommendations.firstOrNull().orEmpty() }
            ),
            "2. Profil Perusahaan & Target" to listOf(
                "Nama Entitas: ${bundle.profile.companyName}",
                "Sektor Industri: ${bundle.profile.industry}",
                "Target Pendapatan Bulanan: ${CurrencyFormatter.formatFull(bundle.profile.monthlyRevenueTarget, cur)}",
                "Pencapaian Target Periode: ${s.budgetAchievementPct?.let { CurrencyFormatter.formatPercent(it) } ?: "N/A"}"
            ),
            "3. Identifikasi Masalah Utama" to (
                s.healthDiagnostic.riskIndicators.take(4).ifEmpty { listOf("Belum ditemukan risiko kritis pada data saat ini.") }
            ),
            "4. Analisis Data & Rasio Inti" to s.ratios.take(5).map { "${it.name}: ${it.valueDisplay} (${it.benchmark})" },
            "5. Ringkasan Keuangan (P&L & Arus Kas)" to listOf(
                "Pendapatan: ${CurrencyFormatter.formatFull(s.totalRevenue, cur)} | HPP: ${CurrencyFormatter.formatFull(s.totalCogs, cur)}",
                "Laba Kotor: ${CurrencyFormatter.formatFull(s.grossProfit, cur)} | OpEx: ${CurrencyFormatter.formatFull(s.totalOpex, cur)}",
                "Arus Kas Operasi: ${CurrencyFormatter.formatFull(s.operatingCashFlow, cur)}",
                "Modal Kerja (Working Capital): ${CurrencyFormatter.formatFull(s.workingCapital, cur)}"
            ),
            "6. Analisis Risiko & Kesehatan 7 Pilar" to s.healthDiagnostic.pillars.take(5).map {
                "${it.name} (Bobot ${it.weightPct}%): Skor ${it.score.toInt()}/100 — ${it.explanation}"
            }.ifEmpty { listOf("Tambahkan data transaksi untuk melihat rincian 7 pilar.") },
            "7. Strategi Penyelesaian" to (
                s.healthDiagnostic.priorityRecommendations.take(4) +
                    bundle.analyses.take(2).map { "${it.method}: ${it.recommendations.take(140)}" }
            ).take(5),
            "8. Proyeksi 4 Bulan Mendatang" to s.forecastTrend.map { pt ->
                "${pt.label}: Est. Pendapatan ${CurrencyFormatter.formatCompact(pt.revenue, cur)} | Est. Laba ${CurrencyFormatter.formatCompact(pt.netProfit, cur)}"
            }.ifEmpty { listOf("Data historis minimal 2 bulan dibutuhkan untuk proyeksi regresi linear.") },
            "9. Action Plan & Implementasi" to bundle.actionPlans.take(5).map { p ->
                "[${p.priority}] ${p.title} — PIC: ${p.ownerName} (${p.progressPercent}% | ${p.status})"
            }.ifEmpty { listOf("Belum ada action plan aktif; konversikan rekomendasi AI menjadi tugas terukur.") },
            "10. Kesimpulan & Langkah Berikutnya" to listOf(
                "Kategori Kesehatan: ${s.healthDiagnostic.category} (${s.healthDiagnostic.totalScore}/100)",
                "Dokumen Teranalisis: ${bundle.documents.size} dokumen | Analisis Bisnis: ${bundle.analyses.size} studi",
                "Fokus 30 Hari: Eksekusi action plan prioritas tinggi dan monitor rasio arus kas mingguan.",
                "BizConsult AI — Pendamping Konsultan Bisnis Berkelanjutan"
            )
        )

        val selectedSlides = allSlides.take(slideCountOption.coerceIn(5, allSlides.size))

        val baos = ByteArrayOutputStream()
        ZipOutputStream(baos).use { zip ->
            putZipEntry(zip, "[Content_Types].xml", buildPptxContentTypes(selectedSlides.size))
            putZipEntry(zip, "_rels/.rels", buildRootRels("ppt/presentation.xml", "http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument"))
            putZipEntry(zip, "ppt/presentation.xml", buildPptxPresentationXml(selectedSlides.size))
            putZipEntry(zip, "ppt/_rels/presentation.xml.rels", buildPptxPresentationRels(selectedSlides.size))

            selectedSlides.forEachIndexed { idx, (title, bullets) ->
                putZipEntry(
                    zip,
                    "ppt/slides/slide${idx + 1}.xml",
                    buildPptxSlideXml(title, bullets, idx + 1, selectedSlides.size, theme)
                )
            }
        }
        return baos.toByteArray()
    }

    private fun buildPptxContentTypes(count: Int): String = buildString {
        append("""<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""")
        append("""<Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types">""")
        append("""<Default Extension="rels" ContentType="application/vnd.openxmlformats-package.relationships+xml"/>""")
        append("""<Default Extension="xml" ContentType="application/xml"/>""")
        append("""<Override PartName="/ppt/presentation.xml" ContentType="application/vnd.openxmlformats-officedocument.presentationml.presentation.main+xml"/>""")
        for (i in 1..count) {
            append("""<Override PartName="/ppt/slides/slide$i.xml" ContentType="application/vnd.openxmlformats-officedocument.presentationml.slide+xml"/>""")
        }
        append("</Types>")
    }

    private fun buildPptxPresentationXml(count: Int): String = buildString {
        append("""<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""")
        append("""<p:presentation xmlns:a="http://schemas.openxmlformats.org/drawingml/2006/main" xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships" xmlns:p="http://schemas.openxmlformats.org/presentationml/2006/main">""")
        append("<p:sldIdLst>")
        for (i in 1..count) {
            append("""<p:sldId id="${255 + i}" r:id="rId$i"/>""")
        }
        append("</p:sldIdLst>")
        append("""<p:sldSz cx="12192000" cy="6858000" type="screen16x9"/><p:notesSz cx="6858000" cy="9144000"/></p:presentation>""")
    }

    private fun buildPptxPresentationRels(count: Int): String = buildString {
        append("""<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""")
        append("""<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">""")
        for (i in 1..count) {
            append("""<Relationship Id="rId$i" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/slide" Target="slides/slide$i.xml"/>""")
        }
        append("</Relationships>")
    }

    private fun buildPptxSlideXml(
        title: String,
        bullets: List<String>,
        slideNumber: Int,
        totalSlides: Int,
        theme: PptxTheme
    ): String {
        val bulletParas = bullets.joinToString("") { b ->
            """<a:p><a:pPr marL="228600" indent="-228600"><a:buChar char="•"/></a:pPr><a:r><a:rPr lang="id-ID" sz="1800"><a:solidFill><a:srgbClr val="1E293B"/></a:solidFill></a:rPr><a:t>${xmlEsc(b)}</a:t></a:r></a:p>"""
        }
        return """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<p:sld xmlns:a="http://schemas.openxmlformats.org/drawingml/2006/main" xmlns:p="http://schemas.openxmlformats.org/presentationml/2006/main">
  <p:cSld>
    <p:bg><p:bgPr><a:solidFill><a:srgbClr val="${theme.bgHex}"/></a:solidFill></p:bgPr></p:bg>
    <p:spTree>
      <p:nvGrpSpPr><p:cNvPr id="1" name=""/><p:cNvGrpSpPr/><p:nvPr/></p:nvGrpSpPr>
      <p:grpSpPr/>
      <p:sp>
        <p:nvSpPr><p:cNvPr id="2" name="HeaderBar"/><p:cNvSpPr/><p:nvPr/></p:nvSpPr>
        <p:spPr>
          <a:xfrm><a:off x="0" y="0"/><a:ext cx="12192000" cy="1150000"/></a:xfrm>
          <a:prstGeom prst="rect"><a:avLst/></a:prstGeom>
          <a:solidFill><a:srgbClr val="${theme.primaryHex}"/></a:solidFill>
        </p:spPr>
        <p:txBody>
          <a:bodyPr anchor="ctr" lIns="540000" rIns="540000"/>
          <a:lstStyle/>
          <a:p><a:r><a:rPr lang="id-ID" sz="2600" b="1"><a:solidFill><a:srgbClr val="FFFFFF"/></a:solidFill></a:rPr><a:t>${xmlEsc(title)}</a:t></a:r></a:p>
        </p:txBody>
      </p:sp>
      <p:sp>
        <p:nvSpPr><p:cNvPr id="3" name="AccentStripe"/><p:cNvSpPr/><p:nvPr/></p:nvSpPr>
        <p:spPr>
          <a:xfrm><a:off x="0" y="1150000"/><a:ext cx="12192000" cy="70000"/></a:xfrm>
          <a:prstGeom prst="rect"><a:avLst/></a:prstGeom>
          <a:solidFill><a:srgbClr val="${theme.accentHex}"/></a:solidFill>
        </p:spPr>
      </p:sp>
      <p:sp>
        <p:nvSpPr><p:cNvPr id="4" name="ContentCard"/><p:cNvSpPr/><p:nvPr/></p:nvSpPr>
        <p:spPr>
          <a:xfrm><a:off x="540000" y="1550000"/><a:ext cx="11112000" cy="4500000"/></a:xfrm>
          <a:prstGeom prst="roundRect"><a:avLst/></a:prstGeom>
          <a:solidFill><a:srgbClr val="FFFFFF"/></a:solidFill>
          <a:ln w="12700"><a:solidFill><a:srgbClr val="BFDBFE"/></a:solidFill></a:ln>
        </p:spPr>
        <p:txBody>
          <a:bodyPr wrap="square" lIns="360000" rIns="360000" tIns="280000" bIns="280000"/>
          <a:lstStyle/>
          $bulletParas
        </p:txBody>
      </p:sp>
      <p:sp>
        <p:nvSpPr><p:cNvPr id="5" name="Footer"/><p:cNvSpPr/><p:nvPr/></p:nvSpPr>
        <p:spPr><a:xfrm><a:off x="540000" y="6250000"/><a:ext cx="11112000" cy="400000"/></a:xfrm><a:prstGeom prst="rect"><a:avLst/></a:prstGeom></p:spPr>
        <p:txBody>
          <a:bodyPr/><a:lstStyle/>
          <a:p><a:r><a:rPr lang="id-ID" sz="1100"><a:solidFill><a:srgbClr val="64748B"/></a:solidFill></a:rPr><a:t>BizConsult AI Executive Deck  |  Slide $slideNumber / $totalSlides</a:t></a:r></a:p>
        </p:txBody>
      </p:sp>
    </p:spTree>
  </p:cSld>
</p:sld>"""
    }

    // =========================================================================
    // 3. REAL WORD (.docx) OOXML GENERATOR (8 Business Templates, Headings, Tables)
    // =========================================================================
    fun generateDocxBytes(
        bundle: ReportBundle,
        template: WordTemplate,
        customBodyText: String = ""
    ): ByteArray {
        val cur = bundle.profile.currencyCode
        val s = bundle.summary
        val bodyXml = buildString {
            append(docxHeading1("${template.label.uppercase()} — ${bundle.profile.companyName}"))
            append(docxPara("Disusun oleh BizConsult AI | Industri: ${bundle.profile.industry} | Tanggal: ${CurrencyFormatter.formatDate(System.currentTimeMillis())}", italic = true))
            append(docxHeading2("1. Ringkasan Eksekutif"))
            append(docxPara(
                customBodyText.ifBlank {
                    bundle.aiExecutiveNarrative.ifBlank {
                        "Berdasarkan data keuangan dan operasional aktual ${bundle.profile.companyName}, total pendapatan tercatat sebesar ${CurrencyFormatter.formatFull(s.totalRevenue, cur)} dengan laba bersih ${CurrencyFormatter.formatFull(s.netProfit, cur)} dan skor kesehatan bisnis ${s.healthDiagnostic.totalScore}/100 (${s.healthDiagnostic.category})."
                    }
                }
            ))

            append(docxHeading2("2. Ringkasan Metrik Keuangan Terverifikasi"))
            append(docxTable(
                headers = listOf("Metrik Keuangan", "Nilai Aktual", "Tolok Ukur"),
                rows = listOf(
                    listOf("Total Pendapatan", CurrencyFormatter.formatFull(s.totalRevenue, cur), "Target: ${CurrencyFormatter.formatCompact(s.budgetRevenueTarget, cur)}"),
                    listOf("Laba Kotor (GPM)", "${CurrencyFormatter.formatFull(s.grossProfit, cur)} (${s.grossProfitMarginPct?.let { CurrencyFormatter.formatPercent(it) } ?: "N/A"})", "Sehat >= 35%"),
                    listOf("Laba Bersih (NPM)", "${CurrencyFormatter.formatFull(s.netProfit, cur)} (${s.netProfitMarginPct?.let { CurrencyFormatter.formatPercent(it) } ?: "N/A"})", "Sehat >= 15%"),
                    listOf("Arus Kas Bersih", CurrencyFormatter.formatFull(s.netCashFlow, cur), "Positif > 0"),
                    listOf("Current Ratio", s.currentRatio?.let { CurrencyFormatter.formatRatio(it) } ?: "N/A", "1.5x - 3.0x"),
                    listOf("Debt to Equity (DER)", s.debtToEquityRatio?.let { CurrencyFormatter.formatRatio(it) } ?: "N/A", "Aman <= 1.0x")
                )
            ))

            append(docxHeading2("3. Identifikasi Risiko & Rekomendasi Strategis"))
            s.healthDiagnostic.riskIndicators.forEach { append(docxPara("• Risiko: $it")) }
            s.healthDiagnostic.priorityRecommendations.forEach { append(docxPara("• Rekomendasi: $it")) }

            if (bundle.analyses.isNotEmpty()) {
                append(docxHeading2("4. Studi Analisis Bisnis Tersimpan"))
                bundle.analyses.take(4).forEach { an ->
                    append(docxPara("${an.method} — ${an.title}", bold = true))
                    append(docxPara(an.recommendations.ifBlank { an.fullAnalysis.take(600) }))
                }
            }

            append(docxHeading2("5. Rencana Implementasi (Action Plan)"))
            if (bundle.actionPlans.isEmpty()) {
                append(docxPara("Belum ada action plan yang didaftarkan."))
            } else {
                append(docxTable(
                    headers = listOf("Tindakan", "Prioritas", "PIC", "Status", "Progres"),
                    rows = bundle.actionPlans.take(12).map { p ->
                        listOf(p.title, p.priority, p.ownerName, p.status, "${p.progressPercent}%")
                    }
                ))
            }

            append(docxHeading2("6. Referensi Data Sumber"))
            append(docxPara("Total transaksi teraudit: ${bundle.transactions.size}. Dokumen bisnis teranalisis: ${bundle.documents.joinToString(", ") { it.fileName }.ifBlank { "Data transaksi langsung" }}."))
        }

        val documentXml = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<w:document xmlns:w="http://schemas.openxmlformats.org/wordprocessingml/2006/main">
  <w:body>
    $bodyXml
    <w:sectPr>
      <w:pgSz w:w="11906" w:h="16838"/>
      <w:pgMar w:top="1440" w:right="1440" w:bottom="1440" w:left="1440"/>
    </w:sectPr>
  </w:body>
</w:document>"""

        val contentTypes = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types">
  <Default Extension="rels" ContentType="application/vnd.openxmlformats-package.relationships+xml"/>
  <Default Extension="xml" ContentType="application/xml"/>
  <Override PartName="/word/document.xml" ContentType="application/vnd.openxmlformats-officedocument.wordprocessingml.document.main+xml"/>
</Types>"""

        val baos = ByteArrayOutputStream()
        ZipOutputStream(baos).use { zip ->
            putZipEntry(zip, "[Content_Types].xml", contentTypes)
            putZipEntry(zip, "_rels/.rels", buildRootRels("word/document.xml", "http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument"))
            putZipEntry(zip, "word/document.xml", documentXml)
        }
        return baos.toByteArray()
    }

    private fun docxHeading1(text: String): String =
        """<w:p><w:pPr><w:spacing w:after="160"/></w:pPr><w:r><w:rPr><w:b/><w:color w:val="17365D"/><w:sz w:val="32"/></w:rPr><w:t>${xmlEsc(text)}</w:t></w:r></w:p>"""

    private fun docxHeading2(text: String): String =
        """<w:p><w:pPr><w:spacing w:before="240" w:after="100"/></w:pPr><w:r><w:rPr><w:b/><w:color w:val="3B82F6"/><w:sz w:val="24"/></w:rPr><w:t>${xmlEsc(text)}</w:t></w:r></w:p>"""

    private fun docxPara(text: String, bold: Boolean = false, italic: Boolean = false): String {
        val bTag = if (bold) "<w:b/>" else ""
        val iTag = if (italic) "<w:i/>" else ""
        return """<w:p><w:pPr><w:spacing w:after="100"/></w:pPr><w:r><w:rPr>$bTag$iTag<w:color w:val="1E293B"/><w:sz w:val="21"/></w:rPr><w:t xml:space="preserve">${xmlEsc(text)}</w:t></w:r></w:p>"""
    }

    private fun docxTable(headers: List<String>, rows: List<List<String>>): String = buildString {
        append("""<w:tbl><w:tblPr><w:tblBorders><w:top w:val="single" w:sz="4" w:color="BFDBFE"/><w:bottom w:val="single" w:sz="4" w:color="BFDBFE"/><w:insideH w:val="single" w:sz="4" w:color="E3F2FD"/></w:tblBorders></w:tblPr>""")
        append("<w:tr>")
        headers.forEach { h ->
            append("""<w:tc><w:tcPr><w:shd w:val="clear" w:fill="17365D"/></w:tcPr><w:p><w:r><w:rPr><w:b/><w:color w:val="FFFFFF"/><w:sz w:val="19"/></w:rPr><w:t>${xmlEsc(h)}</w:t></w:r></w:p></w:tc>""")
        }
        append("</w:tr>")
        rows.forEach { row ->
            append("<w:tr>")
            row.forEach { cell ->
                append("""<w:tc><w:p><w:r><w:rPr><w:color w:val="1E293B"/><w:sz w:val="19"/></w:rPr><w:t>${xmlEsc(cell)}</w:t></w:r></w:p></w:tc>""")
            }
            append("</w:tr>")
        }
        append("</w:tbl>")
    }

    // =========================================================================
    // 4. REAL PDF (.pdf) GENERATOR (Android PdfDocument with Cover, Vector Chart, Tables, Pagination)
    // =========================================================================
    fun generatePdfBytes(bundle: ReportBundle): ByteArray {
        val pdf = PdfDocument()
        val pageWidth = 595 // A4 @ 72dpi
        val pageHeight = 842
        val margin = 42f
        val cur = bundle.profile.currencyCode
        val s = bundle.summary

        val navyPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#17365D") }
        val bluePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#3B82F6") }
        val icePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#E3F2FD") }
        val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#F4F9FF") }
        val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#1E293B"); textSize = 10.5f }
        val mutedPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#64748B"); textSize = 9.5f }
        val h1Paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#17365D"); textSize = 20f; typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val h2Paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#3B82F6"); textSize = 13.5f; typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val whiteBoldPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE; textSize = 12f; typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }

        // ---- Page 1: Executive Cover & Table of Contents ----
        var pageNum = 1
        var page = pdf.startPage(PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNum).create())
        var canvas = page.canvas
        canvas.drawRect(0f, 0f, pageWidth.toFloat(), pageHeight.toFloat(), bgPaint)
        canvas.drawRect(0f, 0f, pageWidth.toFloat(), 210f, navyPaint)
        canvas.drawRect(0f, 210f, pageWidth.toFloat(), 218f, bluePaint)

        val coverTitle = Paint(whiteBoldPaint).apply { textSize = 26f }
        val coverSub = Paint(whiteBoldPaint).apply { textSize = 13f; color = Color.parseColor("#BFDBFE") }
        canvas.drawText("BIZCONSULT AI", margin, 78f, coverSub)
        canvas.drawText("Laporan Konsultasi Bisnis & Keuangan", margin, 118f, coverTitle)
        canvas.drawText(bundle.profile.companyName, margin, 152f, coverSub)
        canvas.drawText(
            "Industri: ${bundle.profile.industry}  |  Tanggal: ${CurrencyFormatter.formatDate(System.currentTimeMillis())}",
            margin, 182f, Paint(mutedPaint).apply { color = Color.parseColor("#E3F2FD") }
        )

        // Health Score Summary Card on Cover
        val cardRect = RectF(margin, 250f, pageWidth - margin, 355f)
        canvas.drawRoundRect(cardRect, 14f, 14f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE })
        canvas.drawText("RINGKASAN EKSEKUTIF", margin + 18f, 278f, h2Paint)
        canvas.drawText("Pendapatan: ${CurrencyFormatter.formatFull(s.totalRevenue, cur)}", margin + 18f, 304f, textPaint)
        canvas.drawText("Laba Bersih: ${CurrencyFormatter.formatFull(s.netProfit, cur)} (${s.netProfitMarginPct?.let { CurrencyFormatter.formatPercent(it) } ?: "N/A"})", margin + 18f, 322f, textPaint)
        canvas.drawText("Business Health Score: ${s.healthDiagnostic.totalScore}/100 (${s.healthDiagnostic.category})", margin + 18f, 340f, Paint(textPaint).apply { typeface = Typeface.DEFAULT_BOLD })

        // Daftar Isi
        canvas.drawText("DAFTAR ISI", margin, 400f, h1Paint)
        val toc = listOf(
            "1. Executive Summary & Kinerja Utama ................................. Hal. 2",
            "2. Visualisasi Tren Pendapatan & Laba ................................ Hal. 2",
            "3. Tabel Rasio Keuangan & Kesehatan 7 Pilar .......................... Hal. 3",
            "4. Analisis Risiko, Rekomendasi & Roadmap Action Plan ................ Hal. 4"
        )
        var y = 432f
        toc.forEach { item ->
            canvas.drawText(item, margin + 8f, y, textPaint)
            y += 24f
        }
        drawPdfFooter(canvas, pageWidth, pageHeight, pageNum, bundle.profile.companyName)
        pdf.finishPage(page)

        // ---- Page 2: Executive Summary + Vector 2D Bar Chart ----
        pageNum++
        page = pdf.startPage(PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNum).create())
        canvas = page.canvas
        y = 56f
        canvas.drawText("1. Executive Summary & Tren Kinerja", margin, y, h1Paint)
        y += 28f
        val narrative = bundle.aiExecutiveNarrative.ifBlank {
            "Perusahaan ${bundle.profile.companyName} membukukan total pendapatan ${CurrencyFormatter.formatFull(s.totalRevenue, cur)} dengan laba kotor ${CurrencyFormatter.formatFull(s.grossProfit, cur)} dan laba bersih ${CurrencyFormatter.formatFull(s.netProfit, cur)}. Arus kas bersih berada di posisi ${CurrencyFormatter.formatFull(s.netCashFlow, cur)}."
        }
        y = drawWrappedText(canvas, narrative, margin, y, pageWidth - margin * 2, textPaint, 16f)
        y += 24f

        canvas.drawText("2. Grafik 2D Tren Pendapatan & Laba", margin, y, h2Paint)
        y += 18f
        drawPdfBarChart(canvas, s.monthlyTrend.ifEmpty { s.forecastTrend }, margin, y, pageWidth - margin * 2, 185f, bluePaint, navyPaint, mutedPaint)
        y += 215f

        canvas.drawText("Ringkasan Laporan Laba Rugi & Neraca", margin, y, h2Paint)
        y += 22f
        val tableRows = listOf(
            "Total Pendapatan" to CurrencyFormatter.formatFull(s.totalRevenue, cur),
            "Harga Pokok Penjualan (HPP)" to CurrencyFormatter.formatFull(s.totalCogs, cur),
            "Laba Kotor (Gross Profit)" to CurrencyFormatter.formatFull(s.grossProfit, cur),
            "Beban Operasional (OpEx)" to CurrencyFormatter.formatFull(s.totalOpex, cur),
            "Laba Bersih (Net Profit)" to CurrencyFormatter.formatFull(s.netProfit, cur),
            "Arus Kas Operasi" to CurrencyFormatter.formatFull(s.operatingCashFlow, cur),
            "Total Aset / Total Kewajiban" to "${CurrencyFormatter.formatCompact(s.totalAssets, cur)} / ${CurrencyFormatter.formatCompact(s.totalLiabilities, cur)}"
        )
        tableRows.forEachIndexed { idx, (k, v) ->
            if (idx % 2 == 0) canvas.drawRect(margin, y - 13f, pageWidth - margin, y + 7f, icePaint)
            canvas.drawText(k, margin + 8f, y, textPaint)
            canvas.drawText(v, pageWidth - margin - 180f, y, Paint(textPaint).apply { typeface = Typeface.DEFAULT_BOLD })
            y += 22f
        }
        drawPdfFooter(canvas, pageWidth, pageHeight, pageNum, bundle.profile.companyName)
        pdf.finishPage(page)

        // ---- Page 3: Financial Ratios & Health Pillars ----
        pageNum++
        page = pdf.startPage(PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNum).create())
        canvas = page.canvas
        y = 56f
        canvas.drawText("3. Rasio Keuangan Terverifikasi", margin, y, h1Paint)
        y += 26f
        s.ratios.forEachIndexed { idx, r ->
            if (y > pageHeight - 90f) return@forEachIndexed
            if (idx % 2 == 0) canvas.drawRect(margin, y - 12f, pageWidth - margin, y + 20f, icePaint)
            canvas.drawText(r.name, margin + 6f, y, Paint(textPaint).apply { typeface = Typeface.DEFAULT_BOLD })
            canvas.drawText(r.valueDisplay, pageWidth - margin - 110f, y, Paint(h2Paint).apply { textSize = 11f })
            canvas.drawText("Rumus: ${r.formula} | Tolok ukur: ${r.benchmark}", margin + 6f, y + 13f, mutedPaint)
            y += 34f
        }
        drawPdfFooter(canvas, pageWidth, pageHeight, pageNum, bundle.profile.companyName)
        pdf.finishPage(page)

        // ---- Page 4: Risks, Recommendations & Roadmap ----
        pageNum++
        page = pdf.startPage(PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNum).create())
        canvas = page.canvas
        y = 56f
        canvas.drawText("4. Risiko, Rekomendasi & Roadmap", margin, y, h1Paint)
        y += 28f
        canvas.drawText("Indikator Risiko Utama:", margin, y, h2Paint)
        y += 18f
        s.healthDiagnostic.riskIndicators.forEach { risk ->
            y = drawWrappedText(canvas, "• $risk", margin + 6f, y, pageWidth - margin * 2 - 10f, textPaint, 15f)
            y += 4f
        }
        y += 12f
        canvas.drawText("Rekomendasi Strategis:", margin, y, h2Paint)
        y += 18f
        s.healthDiagnostic.priorityRecommendations.forEach { rec ->
            y = drawWrappedText(canvas, "• $rec", margin + 6f, y, pageWidth - margin * 2 - 10f, textPaint, 15f)
            y += 4f
        }
        y += 14f
        canvas.drawText("Implementation Roadmap (Action Plan):", margin, y, h2Paint)
        y += 18f
        if (bundle.actionPlans.isEmpty()) {
            canvas.drawText("Belum ada rencana aksi tercatat.", margin + 6f, y, mutedPaint)
        } else {
            bundle.actionPlans.take(8).forEach { p ->
                if (y < pageHeight - 75f) {
                    y = drawWrappedText(
                        canvas,
                        "[${p.priority}] ${p.title} — PIC: ${p.ownerName} | Progres ${p.progressPercent}% (${p.status})",
                        margin + 6f, y, pageWidth - margin * 2 - 10f, textPaint, 15f
                    )
                    y += 5f
                }
            }
        }
        drawPdfFooter(canvas, pageWidth, pageHeight, pageNum, bundle.profile.companyName)
        pdf.finishPage(page)

        val baos = ByteArrayOutputStream()
        pdf.writeTo(baos)
        pdf.close()
        return baos.toByteArray()
    }

    private fun drawPdfBarChart(
        canvas: Canvas,
        points: List<MonthlyPoint>,
        left: Float,
        top: Float,
        width: Float,
        height: Float,
        revPaint: Paint,
        profitPaint: Paint,
        labelPaint: Paint
    ) {
        val bg = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#F8FAFC") }
        val border = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#BFDBFE"); style = Paint.Style.STROKE; strokeWidth = 1f
        }
        canvas.drawRoundRect(RectF(left, top, left + width, top + height), 8f, 8f, bg)
        canvas.drawRoundRect(RectF(left, top, left + width, top + height), 8f, 8f, border)
        if (points.isEmpty()) {
            canvas.drawText("Belum ada data bulanan untuk grafik.", left + 20f, top + height / 2f, labelPaint)
            return
        }
        val maxVal = max(1.0, points.maxOf { max(it.revenue, it.netProfit) })
        val padX = 20f
        val chartBottom = top + height - 26f
        val chartHeight = height - 46f
        val slotW = (width - padX * 2) / points.size
        points.forEachIndexed { idx, pt ->
            val xBase = left + padX + idx * slotW
            val barW = (slotW * 0.32f).coerceAtMost(24f)
            val revH = ((pt.revenue / maxVal) * chartHeight).toFloat().coerceAtLeast(2f)
            val profH = ((max(0.0, pt.netProfit) / maxVal) * chartHeight).toFloat().coerceAtLeast(2f)
            canvas.drawRoundRect(RectF(xBase + 4f, chartBottom - revH, xBase + 4f + barW, chartBottom), 3f, 3f, revPaint)
            canvas.drawRoundRect(RectF(xBase + 6f + barW, chartBottom - profH, xBase + 6f + barW * 2, chartBottom), 3f, 3f, profitPaint)
            canvas.drawText(pt.label.take(6), xBase + 2f, chartBottom + 14f, labelPaint)
        }
    }

    private fun drawWrappedText(
        canvas: Canvas,
        text: String,
        x: Float,
        startY: Float,
        maxWidth: Float,
        paint: Paint,
        lineHeight: Float
    ): Float {
        var y = startY
        val words = text.replace("\n", " ").split(Regex("\\s+"))
        var line = StringBuilder()
        for (word in words) {
            val test = if (line.isEmpty()) word else "$line $word"
            if (paint.measureText(test) > maxWidth) {
                canvas.drawText(line.toString(), x, y, paint)
                y += lineHeight
                line = StringBuilder(word)
            } else {
                line = StringBuilder(test)
            }
        }
        if (line.isNotEmpty()) {
            canvas.drawText(line.toString(), x, y, paint)
            y += lineHeight
        }
        return y
    }

    private fun drawPdfFooter(canvas: Canvas, pageWidth: Int, pageHeight: Int, pageNum: Int, companyName: String) {
        val footerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#64748B"); textSize = 8.5f }
        canvas.drawText("BizConsult AI • $companyName", 42f, pageHeight - 24f, footerPaint)
        canvas.drawText("Halaman $pageNum", pageWidth - 92f, pageHeight - 24f, footerPaint)
    }

    // =========================================================================
    // File Save & Share Helpers
    // =========================================================================
    suspend fun writeBytesToUri(context: Context, uri: Uri, bytes: ByteArray) = withContext(Dispatchers.IO) {
        val os: OutputStream = context.contentResolver.openOutputStream(uri)
            ?: throw IllegalStateException("Tidak dapat membuka tujuan penyimpanan file.")
        os.use { it.write(bytes); it.flush() }
    }

    suspend fun saveAndCreateShareIntent(
        context: Context,
        fileName: String,
        mimeType: String,
        bytes: ByteArray
    ): Intent = withContext(Dispatchers.IO) {
        val reportsDir = File(context.cacheDir, "reports").apply { mkdirs() }
        val outFile = File(reportsDir, fileName)
        FileOutputStream(outFile).use { it.write(bytes) }
        val contentUri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            outFile
        )
        Intent(Intent.ACTION_SEND).apply {
            type = mimeType
            putExtra(Intent.EXTRA_STREAM, contentUri)
            putExtra(Intent.EXTRA_SUBJECT, fileName)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
    }

    private fun putZipEntry(zip: ZipOutputStream, name: String, content: String) {
        zip.putNextEntry(ZipEntry(name))
        zip.write(content.toByteArray(Charsets.UTF_8))
        zip.closeEntry()
    }

    private fun buildRootRels(target: String, type: String): String =
        """<?xml version="1.0" encoding="UTF-8" standalone="yes"?><Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships"><Relationship Id="rId1" Type="$type" Target="$target"/></Relationships>"""

    private fun xmlEsc(raw: String): String = raw
        .replace("&", "&amp;")
        .replace("<", "&lt;")
        .replace(">", "&gt;")
        .replace("\"", "&quot;")
        .replace("'", "&apos;")

    private fun colLetter(colNumber: Int): String {
        var n = colNumber
        val sb = StringBuilder()
        while (n > 0) {
            val rem = (n - 1) % 26
            sb.insert(0, ('A' + rem))
            n = (n - 1) / 26
        }
        return sb.toString().ifEmpty { "A" }
    }
}
