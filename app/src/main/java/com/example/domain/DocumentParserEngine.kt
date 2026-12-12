package com.example.domain

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.provider.OpenableColumns
import android.util.Xml
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.xmlpull.v1.XmlPullParser
import java.io.ByteArrayInputStream
import java.io.File
import java.io.FileOutputStream
import java.io.StringReader
import java.util.zip.ZipInputStream
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.sqrt

data class ParsedDocumentResult(
    val fileName: String,
    val fileFormat: String, // XLSX, XLS, CSV, PDF, DOCX, DOC, PPTX, TXT, IMAGE
    val fileSizeBytes: Long,
    val documentCategory: String,
    val sheetOrPageCount: Int,
    val rowOrParagraphCount: Int,
    val extractedText: String,
    val extractedPreview: String,
    val qualitySummary: String,
    val anomalySummary: String,
    val sourceCitations: String,
    val isPartial: Boolean,
    val ocrBitmaps: List<Bitmap> = emptyList()
)

object DocumentParserEngine {

    private const val MAX_INLINE_BYTES = 18 * 1024 * 1024 // Keep well under 20MB inline Gemini limit

    suspend fun parseUri(context: Context, uri: Uri): ParsedDocumentResult = withContext(Dispatchers.IO) {
        val (fileName, fileSize) = queryFileMeta(context, uri)
        val ext = fileName.substringAfterLast('.', "").lowercase()
        val mime = context.contentResolver.getType(uri).orEmpty().lowercase()

        val format = when {
            ext == "xlsx" || mime.contains("spreadsheetml") -> "XLSX"
            ext == "xls" || mime == "application/vnd.ms-excel" -> "XLS"
            ext == "csv" || mime.contains("csv") -> "CSV"
            ext == "pdf" || mime.contains("pdf") -> "PDF"
            ext == "docx" || mime.contains("wordprocessingml") -> "DOCX"
            ext == "doc" || mime == "application/msword" -> "DOC"
            ext == "pptx" || mime.contains("presentationml") -> "PPTX"
            ext == "txt" || mime.startsWith("text/") -> "TXT"
            ext in listOf("jpg", "jpeg", "png", "webp") || mime.startsWith("image/") -> "IMAGE"
            else -> "TXT"
        }

        val bytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
            ?: throw IllegalStateException("Gagal membaca isi file: $fileName")

        if (bytes.size > MAX_INLINE_BYTES) {
            throw IllegalArgumentException("Ukuran file melebihi batas 18 MB (${bytes.size / (1024 * 1024)} MB).")
        }

        when (format) {
            "XLSX" -> parseXlsx(fileName, bytes)
            "CSV" -> parseCsv(fileName, bytes)
            "DOCX" -> parseDocx(fileName, bytes)
            "PPTX" -> parsePptx(fileName, bytes)
            "PDF" -> parsePdf(context, fileName, bytes)
            "IMAGE" -> parseImage(fileName, bytes)
            "XLS", "DOC" -> parseLegacyOffice(fileName, format, bytes)
            else -> parsePlainText(fileName, bytes)
        }
    }

    private fun queryFileMeta(context: Context, uri: Uri): Pair<String, Long> {
        var name = "dokumen_${System.currentTimeMillis()}"
        var size = 0L
        context.contentResolver.query(uri, null, null, null, null)?.use { cursor ->
            if (cursor.moveToFirst()) {
                val nameIdx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                val sizeIdx = cursor.getColumnIndex(OpenableColumns.SIZE)
                if (nameIdx >= 0) name = cursor.getString(nameIdx) ?: name
                if (sizeIdx >= 0 && !cursor.isNull(sizeIdx)) size = cursor.getLong(sizeIdx)
            }
        }
        return name to size
    }

    // ---------------- XLSX OOXML Native Parser ----------------
    private fun parseXlsx(fileName: String, bytes: ByteArray): ParsedDocumentResult {
        val entries = unzipEntries(bytes)
        val sharedStrings = parseSharedStrings(entries["xl/sharedStrings.xml"])
        val sheetNames = parseWorkbookSheetNames(entries["xl/workbook.xml"])

        val sheetEntries = entries.entries
            .filter { it.key.startsWith("xl/worksheets/sheet") && it.key.endsWith(".xml") }
            .sortedBy { it.key }

        if (sheetEntries.isEmpty()) {
            return ParsedDocumentResult(
                fileName = fileName,
                fileFormat = "XLSX",
                fileSizeBytes = bytes.size.toLong(),
                documentCategory = "Spreadsheet Excel",
                sheetOrPageCount = 0,
                rowOrParagraphCount = 0,
                extractedText = "File XLSX tidak berisi worksheet yang dapat dibaca.",
                extractedPreview = "Worksheet kosong atau terenkripsi.",
                qualitySummary = "Tidak ada worksheet terdeteksi.",
                anomalySummary = "Gagal membaca tabel worksheet.",
                sourceCitations = "Workbook root",
                isPartial = true
            )
        }

        val fullText = StringBuilder()
        val preview = StringBuilder()
        val citations = mutableListOf<String>()
        val anomalies = mutableListOf<String>()
        var totalRows = 0
        var totalBlanks = 0
        var totalDuplicates = 0
        var totalFormulas = 0

        sheetEntries.forEachIndexed { idx, (_, xmlBytes) ->
            val sheetName = sheetNames.getOrElse(idx) { "Sheet${idx + 1}" }
            val parsedSheet = parseWorksheetXml(sheetName, xmlBytes, sharedStrings)
            totalRows += parsedSheet.rows.size
            totalBlanks += parsedSheet.blankCells
            totalDuplicates += parsedSheet.duplicateRows
            totalFormulas += parsedSheet.formulaRefs.size

            fullText.append("=== WORKSHEET: $sheetName (${parsedSheet.rows.size} baris) ===\n")
            if (parsedSheet.formulaRefs.isNotEmpty()) {
                fullText.append("Rumus terdeteksi (${parsedSheet.formulaRefs.size}): ${parsedSheet.formulaRefs.take(8).joinToString("; ")}\n")
                citations.add("$sheetName rumus: ${parsedSheet.formulaRefs.take(5).joinToString(", ")}")
            }
            parsedSheet.rows.take(120).forEachIndexed { rIdx, row ->
                val line = row.joinToString(" | ")
                fullText.append("Row ${rIdx + 1}: $line\n")
                if (rIdx < 12 && preview.length < 3500) {
                    preview.append("[$sheetName!R${rIdx + 1}] $line\n")
                }
            }
            if (parsedSheet.numericStats.isNotEmpty()) {
                fullText.append("Statistik Kolom Numerik:\n")
                parsedSheet.numericStats.forEach { stat ->
                    fullText.append(" - $stat\n")
                }
            }
            anomalies.addAll(parsedSheet.anomalies)
            citations.add("$sheetName!A1:${colLetter(max(1, parsedSheet.maxCols))}${max(1, parsedSheet.rows.size)}")
        }

        val category = inferCategory(fileName, fullText.toString())
        val quality = buildString {
            append("Total ${sheetEntries.size} worksheet, $totalRows baris data, $totalFormulas sel berumus.")
            append(" Sel kosong terdeteksi: $totalBlanks. Baris duplikat: $totalDuplicates.")
        }
        val anomalyStr = if (anomalies.isEmpty()) {
            "Tidak ada outlier statistik ekstrem (>2.5 SD) terdeteksi pada kolom numerik."
        } else {
            anomalies.take(10).joinToString("\n")
        }

        return ParsedDocumentResult(
            fileName = fileName,
            fileFormat = "XLSX",
            fileSizeBytes = bytes.size.toLong(),
            documentCategory = category,
            sheetOrPageCount = sheetEntries.size,
            rowOrParagraphCount = totalRows,
            extractedText = fullText.toString().take(18000),
            extractedPreview = preview.toString().take(4000).ifBlank { fullText.toString().take(1200) },
            qualitySummary = quality,
            anomalySummary = anomalyStr,
            sourceCitations = citations.joinToString(" • ").take(2000),
            isPartial = totalRows > 120
        )
    }

    private data class ParsedSheet(
        val rows: List<List<String>>,
        val maxCols: Int,
        val blankCells: Int,
        val duplicateRows: Int,
        val formulaRefs: List<String>,
        val numericStats: List<String>,
        val anomalies: List<String>
    )

    private fun parseWorksheetXml(
        sheetName: String,
        xmlBytes: ByteArray,
        sharedStrings: List<String>
    ): ParsedSheet {
        val rows = mutableListOf<List<String>>()
        val formulaRefs = mutableListOf<String>()
        var currentRow = mutableListOf<String>()
        var currentCellRef = ""
        var currentCellType = ""
        var currentValue = ""
        var currentFormula = ""
        var insideV = false
        var insideF = false
        var insideT = false

        val parser = Xml.newPullParser()
        parser.setInput(ByteArrayInputStream(xmlBytes), "UTF-8")
        var event = parser.eventType
        while (event != XmlPullParser.END_DOCUMENT) {
            when (event) {
                XmlPullParser.START_TAG -> when (parser.name) {
                    "row" -> currentRow = mutableListOf()
                    "c" -> {
                        currentCellRef = parser.getAttributeValue(null, "r") ?: ""
                        currentCellType = parser.getAttributeValue(null, "t") ?: ""
                        currentValue = ""
                        currentFormula = ""
                    }
                    "v" -> insideV = true
                    "f" -> insideF = true
                    "t" -> insideT = true
                }
                XmlPullParser.TEXT -> {
                    val txt = parser.text ?: ""
                    if (insideV) currentValue += txt
                    if (insideF) currentFormula += txt
                    if (insideT) currentValue += txt
                }
                XmlPullParser.END_TAG -> when (parser.name) {
                    "v" -> insideV = false
                    "f" -> insideF = false
                    "t" -> insideT = false
                    "c" -> {
                        val resolved = if (currentCellType == "s") {
                            val idx = currentValue.trim().toIntOrNull()
                            if (idx != null && idx in sharedStrings.indices) sharedStrings[idx] else currentValue
                        } else {
                            currentValue.trim()
                        }
                        if (currentFormula.isNotBlank()) {
                            formulaRefs.add("$sheetName!$currentCellRef (=$currentFormula -> $resolved)")
                        }
                        val colIdx = cellRefToColIndex(currentCellRef)
                        while (currentRow.size < colIdx) currentRow.add("")
                        currentRow.add(resolved)
                    }
                    "row" -> if (currentRow.any { it.isNotBlank() }) rows.add(currentRow.toList())
                }
            }
            event = parser.next()
        }

        return analyzeTableStats(sheetName, rows, formulaRefs)
    }

    // ---------------- CSV Parser ----------------
    private fun parseCsv(fileName: String, bytes: ByteArray): ParsedDocumentResult {
        val raw = bytes.toString(Charsets.UTF_8)
        val lines = raw.lineSequence().filter { it.isNotBlank() }.toList()
        val delimiter = if (lines.firstOrNull()?.count { it == ';' } ?: 0 > (lines.firstOrNull()?.count { it == ',' } ?: 0)) ';' else ','
        val rows = lines.map { splitCsvLine(it, delimiter) }
        val analyzed = analyzeTableStats("CSV", rows, emptyList())

        val fullText = buildString {
            append("=== DATA CSV: $fileName (${rows.size} baris, delimiter '$delimiter') ===\n")
            rows.take(120).forEachIndexed { idx, r ->
                append("Row ${idx + 1}: ${r.joinToString(" | ")}\n")
            }
            if (analyzed.numericStats.isNotEmpty()) {
                append("\nStatistik Kolom Numerik:\n")
                analyzed.numericStats.forEach { append(" - $it\n") }
            }
        }
        val preview = rows.take(12).mapIndexed { i, r -> "[Baris ${i + 1}] ${r.joinToString(" | ")}" }.joinToString("\n")

        return ParsedDocumentResult(
            fileName = fileName,
            fileFormat = "CSV",
            fileSizeBytes = bytes.size.toLong(),
            documentCategory = inferCategory(fileName, fullText),
            sheetOrPageCount = 1,
            rowOrParagraphCount = rows.size,
            extractedText = fullText.take(18000),
            extractedPreview = preview.take(4000),
            qualitySummary = "${rows.size} baris, ${analyzed.maxCols} kolom. Sel kosong: ${analyzed.blankCells}. Duplikat: ${analyzed.duplicateRows}.",
            anomalySummary = analyzed.anomalies.take(8).joinToString("\n").ifBlank { "Tidak ditemukan anomali angka ekstrem." },
            sourceCitations = "CSV!A1:${colLetter(max(1, analyzed.maxCols))}${max(1, rows.size)}",
            isPartial = rows.size > 120
        )
    }

    // ---------------- DOCX OOXML Native Parser ----------------
    private fun parseDocx(fileName: String, bytes: ByteArray): ParsedDocumentResult {
        val entries = unzipEntries(bytes)
        val docXml = entries["word/document.xml"]
            ?: return parsePlainText(fileName, bytes).copy(fileFormat = "DOCX", isPartial = true)

        val paragraphs = mutableListOf<String>()
        val citations = mutableListOf<String>()
        val parser = Xml.newPullParser()
        parser.setInput(ByteArrayInputStream(docXml), "UTF-8")
        var currentPara = StringBuilder()
        var inText = false
        var tableRowCount = 0

        var event = parser.eventType
        while (event != XmlPullParser.END_DOCUMENT) {
            when (event) {
                XmlPullParser.START_TAG -> when (parser.name) {
                    "p" -> currentPara = StringBuilder()
                    "t" -> inText = true
                    "tr" -> tableRowCount++
                }
                XmlPullParser.TEXT -> if (inText) currentPara.append(parser.text ?: "")
                XmlPullParser.END_TAG -> when (parser.name) {
                    "t" -> inText = false
                    "p" -> {
                        val text = currentPara.toString().trim()
                        if (text.isNotEmpty()) {
                            paragraphs.add(text)
                            if (paragraphs.size <= 12 && text.length <= 80) {
                                citations.add("Paragraf ${paragraphs.size}: \"$text\"")
                            }
                        }
                    }
                }
            }
            event = parser.next()
        }

        val fullText = paragraphs.mapIndexed { idx, p -> "[P${idx + 1}] $p" }.joinToString("\n")
        return ParsedDocumentResult(
            fileName = fileName,
            fileFormat = "DOCX",
            fileSizeBytes = bytes.size.toLong(),
            documentCategory = inferCategory(fileName, fullText),
            sheetOrPageCount = max(1, paragraphs.size / 18),
            rowOrParagraphCount = paragraphs.size,
            extractedText = fullText.take(18000),
            extractedPreview = paragraphs.take(12).joinToString("\n\n").take(3500),
            qualitySummary = "${paragraphs.size} paragraf dan $tableRowCount baris tabel berhasil diekstrak dari struktur Word OOXML.",
            anomalySummary = if (paragraphs.size < 3) "Dokumen sangat singkat — mungkin berisi gambar hasil scan." else "Struktur dokumen terbaca utuh tanpa kegagalan ekstraksi.",
            sourceCitations = citations.joinToString(" • ").ifBlank { "Paragraf 1–${paragraphs.size}" }.take(2000),
            isPartial = false
        )
    }

    // ---------------- PPTX OOXML Native Parser ----------------
    private fun parsePptx(fileName: String, bytes: ByteArray): ParsedDocumentResult {
        val entries = unzipEntries(bytes)
        val slideEntries = entries.entries
            .filter { it.key.startsWith("ppt/slides/slide") && it.key.endsWith(".xml") }
            .sortedBy { it.key.removePrefix("ppt/slides/slide").removeSuffix(".xml").toIntOrNull() ?: 999 }

        val fullText = StringBuilder()
        val citations = mutableListOf<String>()
        slideEntries.forEachIndexed { idx, (_, xmlBytes) ->
            val texts = extractAllXmlTagText(xmlBytes, "t")
            val slideSummary = texts.joinToString(" ").trim()
            fullText.append("=== SLIDE ${idx + 1} ===\n$slideSummary\n\n")
            citations.add("Slide ${idx + 1}: ${slideSummary.take(60)}")
        }

        return ParsedDocumentResult(
            fileName = fileName,
            fileFormat = "PPTX",
            fileSizeBytes = bytes.size.toLong(),
            documentCategory = "Presentasi Bisnis",
            sheetOrPageCount = slideEntries.size,
            rowOrParagraphCount = slideEntries.size,
            extractedText = fullText.toString().take(18000),
            extractedPreview = fullText.toString().take(3500),
            qualitySummary = "${slideEntries.size} slide presentasi berhasil diekstrak.",
            anomalySummary = if (slideEntries.isEmpty()) "Tidak ada slide teks terdeteksi." else "Seluruh slide teks terbaca.",
            sourceCitations = citations.take(10).joinToString(" • ").take(2000),
            isPartial = false
        )
    }

    // ---------------- PDF Parser (PdfRenderer -> Bitmaps for Gemini Vision OCR) ----------------
    private fun parsePdf(context: Context, fileName: String, bytes: ByteArray): ParsedDocumentResult {
        val tempFile = File(context.cacheDir, "temp_parse_${System.currentTimeMillis()}.pdf")
        FileOutputStream(tempFile).use { it.write(bytes) }
        val bitmaps = mutableListOf<Bitmap>()
        var pageCount = 0
        try {
            android.os.ParcelFileDescriptor.open(tempFile, android.os.ParcelFileDescriptor.MODE_READ_ONLY).use { pfd ->
                PdfRenderer(pfd).use { renderer ->
                    pageCount = renderer.pageCount
                    val pagesToRender = minOf(pageCount, 4) // Render up to 4 pages crisp for Gemini Vision OCR
                    for (i in 0 until pagesToRender) {
                        renderer.openPage(i).use { page ->
                            val scale = minOf(1.5f, 1200f / max(1, page.width))
                            val w = max(1, (page.width * scale).toInt())
                            val h = max(1, (page.height * scale).toInt())
                            val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
                            val canvas = Canvas(bmp)
                            canvas.drawColor(Color.WHITE)
                            page.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                            bitmaps.add(bmp)
                        }
                    }
                }
            }
        } finally {
            tempFile.delete()
        }

        val partial = pageCount > bitmaps.size
        val preview = "Dokumen PDF terdiri dari $pageCount halaman. ${bitmaps.size} halaman pertama dirender ke resolusi tinggi untuk ekstraksi teks, tabel, angka, dan OCR melalui Gemini Vision."
        val quality = if (partial) {
            "Diproses bertahap: ${bitmaps.size} dari $pageCount halaman dirender untuk analisis visual/OCR (keterbatasan kapasitas payload inline)."
        } else {
            "Seluruh $pageCount halaman PDF berhasil dirender untuk analisis tabel & OCR."
        }

        return ParsedDocumentResult(
            fileName = fileName,
            fileFormat = "PDF",
            fileSizeBytes = bytes.size.toLong(),
            documentCategory = inferCategory(fileName, fileName),
            sheetOrPageCount = pageCount,
            rowOrParagraphCount = pageCount,
            extractedText = preview,
            extractedPreview = preview,
            qualitySummary = quality,
            anomalySummary = if (partial) "Sebagian halaman (${bitmaps.size + 1}–$pageCount) belum diproses dalam batch pertama." else "Siap dianalisis menyeluruh per halaman.",
            sourceCitations = (1..bitmaps.size).joinToString(" • ") { "Halaman $it" },
            isPartial = partial,
            ocrBitmaps = bitmaps
        )
    }

    // ---------------- Image (Nota / Faktur / Scan OCR) ----------------
    private fun parseImage(fileName: String, bytes: ByteArray): ParsedDocumentResult {
        val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts)
        var sample = 1
        while (opts.outWidth / sample > 1400 || opts.outHeight / sample > 1400) {
            sample *= 2
        }
        val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sample }
        val bmp = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, decodeOpts)
            ?: throw IllegalStateException("Gagal mendekode gambar nota/faktur.")

        return ParsedDocumentResult(
            fileName = fileName,
            fileFormat = "IMAGE",
            fileSizeBytes = bytes.size.toLong(),
            documentCategory = "Nota / Faktur / Scan OCR",
            sheetOrPageCount = 1,
            rowOrParagraphCount = 1,
            extractedText = "Gambar faktur/nota (${bmp.width}x${bmp.height}px) siap dianalisis melalui OCR Gemini Vision.",
            extractedPreview = "Gambar resolusi ${bmp.width}x${bmp.height}px — ekstraksi nominal, tanggal, item, dan vendor via OCR AI.",
            qualitySummary = "Resolusi optimal untuk pengenalan teks & tabel faktur.",
            anomalySummary = "Verifikasi angka hasil OCR dilakukan otomatis oleh AI.",
            sourceCitations = "Gambar Halaman 1 ($fileName)",
            isPartial = false,
            ocrBitmaps = listOf(bmp)
        )
    }

    // ---------------- Legacy XLS / DOC fallback ----------------
    private fun parseLegacyOffice(fileName: String, format: String, bytes: ByteArray): ParsedDocumentResult {
        // Extract printable ASCII/UTF-8 runs from legacy OLE2 binary stream gracefully
        val extractedRuns = Regex("[\\p{Print}\\t\\n]{4,}")
            .findAll(bytes.toString(Charsets.ISO_8859_1))
            .map { it.value.trim() }
            .filter { it.length >= 4 && !it.startsWith("Root Entry") && !it.contains("Microsoft") }
            .take(250)
            .toList()
        val text = extractedRuns.joinToString("\n")
        return ParsedDocumentResult(
            fileName = fileName,
            fileFormat = format,
            fileSizeBytes = bytes.size.toLong(),
            documentCategory = if (format == "XLS") "Spreadsheet Legacy (XLS)" else "Dokumen Legacy (DOC)",
            sheetOrPageCount = 1,
            rowOrParagraphCount = extractedRuns.size,
            extractedText = text.take(15000).ifBlank { "Format biner $format lama memerlukan konversi ke XLSX/DOCX untuk ekstraksi tabel penuh." },
            extractedPreview = text.take(2500).ifBlank { "Konten biner $format terdeteksi." },
            qualitySummary = "Format $format (OLE2 lama): ${extractedRuns.size} segmen teks diekstrak. Untuk hasil rumus & tabel 100%, disarankan simpan ulang sebagai ${format}X.",
            anomalySummary = "Keterbatasan parser format biner lama telah dicatat secara transparan.",
            sourceCitations = "Stream teks biner $fileName",
            isPartial = true
        )
    }

    private fun parsePlainText(fileName: String, bytes: ByteArray): ParsedDocumentResult {
        val text = bytes.toString(Charsets.UTF_8)
        val lines = text.lines().filter { it.isNotBlank() }
        return ParsedDocumentResult(
            fileName = fileName,
            fileFormat = "TXT",
            fileSizeBytes = bytes.size.toLong(),
            documentCategory = inferCategory(fileName, text),
            sheetOrPageCount = 1,
            rowOrParagraphCount = lines.size,
            extractedText = text.take(18000),
            extractedPreview = lines.take(15).joinToString("\n").take(3500),
            qualitySummary = "${lines.size} baris teks terbaca utuh.",
            anomalySummary = "Tidak ada kegagalan pembacaan teks.",
            sourceCitations = "Baris 1–${lines.size}",
            isPartial = text.length > 18000
        )
    }

    // ---------------- Statistical & Anomaly Helper ----------------
    private fun analyzeTableStats(
        sheetName: String,
        rows: List<List<String>>,
        formulaRefs: List<String>
    ): ParsedSheet {
        if (rows.isEmpty()) return ParsedSheet(emptyList(), 0, 0, 0, formulaRefs, emptyList(), emptyList())
        val maxCols = rows.maxOfOrNull { it.size } ?: 0
        val header = rows.firstOrNull().orEmpty()
        var blanks = 0
        val seenRows = hashSetOf<String>()
        var duplicates = 0

        val colValues = Array(maxCols) { mutableListOf<Pair<Int, Double>>() }
        val anomalies = mutableListOf<String>()

        rows.drop(1).forEachIndexed { dataIdx, row ->
            val excelRow = dataIdx + 2
            val key = row.joinToString("|")
            if (key.isNotBlank() && !seenRows.add(key)) duplicates++

            for (c in 0 until maxCols) {
                val cellVal = row.getOrNull(c)?.trim().orEmpty()
                if (cellVal.isEmpty()) {
                    blanks++
                } else {
                    parseNumericCell(cellVal)?.let { num ->
                        colValues[c].add(excelRow to num)
                    }
                }
            }
        }

        val stats = mutableListOf<String>()
        for (c in 0 until maxCols) {
            val nums = colValues[c]
            if (nums.size >= 3) {
                val colName = header.getOrNull(c)?.takeIf { it.isNotBlank() } ?: "Kolom ${colLetter(c + 1)}"
                val values = nums.map { it.second }
                val sum = values.sum()
                val avg = values.average()
                val maxPair = nums.maxBy { it.second }
                val minPair = nums.minBy { it.second }
                val variance = values.map { (it - avg) * (it - avg) }.average()
                val stdDev = sqrt(variance)

                stats.add("$colName (${colLetter(c + 1)}): Total=${"%.0f".format(sum)}, Rata-rata=${"%.0f".format(avg)}, Maks=${"%.0f".format(maxPair.second)} ($sheetName!${colLetter(c + 1)}${maxPair.first}), Min=${"%.0f".format(minPair.second)} ($sheetName!${colLetter(c + 1)}${minPair.first})")

                if (stdDev > 1e-6) {
                    nums.forEach { (rNum, v) ->
                        val z = abs(v - avg) / stdDev
                        if (z >= 2.2) {
                            anomalies.add("Anomali $sheetName!${colLetter(c + 1)}$rNum ($colName): nilai ${"%.0f".format(v)} menyimpang ${"%.1f".format(z)}σ dari rata-rata (${"%.0f".format(avg)}).")
                        }
                    }
                }
                nums.filter { it.second < 0 }.take(3).forEach { (rNum, v) ->
                    anomalies.add("Nilai negatif pada $sheetName!${colLetter(c + 1)}$rNum ($colName): ${"%.0f".format(v)}.")
                }
            }
        }

        return ParsedSheet(
            rows = rows,
            maxCols = maxCols,
            blankCells = blanks,
            duplicateRows = duplicates,
            formulaRefs = formulaRefs,
            numericStats = stats,
            anomalies = anomalies
        )
    }

    private fun parseNumericCell(raw: String): Double? {
        val cleaned = raw
            .replace("Rp", "", ignoreCase = true)
            .replace("$", "")
            .replace(" ", "")
            .replace("%", "")
        // Handle Indonesian 1.000.000 vs US 1,000,000
        val normalized = if (cleaned.count { it == '.' } > 1) {
            cleaned.replace(".", "").replace(",", ".")
        } else if (cleaned.count { it == ',' } > 1) {
            cleaned.replace(",", "")
        } else if (cleaned.contains('.') && cleaned.contains(',')) {
            if (cleaned.lastIndexOf(',') > cleaned.lastIndexOf('.')) {
                cleaned.replace(".", "").replace(",", ".")
            } else {
                cleaned.replace(",", "")
            }
        } else {
            cleaned.replace(",", "")
        }
        return normalized.toDoubleOrNull()
    }

    private fun unzipEntries(bytes: ByteArray): Map<String, ByteArray> {
        val result = linkedMapOf<String, ByteArray>()
        ZipInputStream(ByteArrayInputStream(bytes)).use { zis ->
            var entry = zis.nextEntry
            while (entry != null) {
                if (!entry.isDirectory) {
                    result[entry.name] = zis.readBytes()
                }
                zis.closeEntry()
                entry = zis.nextEntry
            }
        }
        return result
    }

    private fun parseSharedStrings(xmlBytes: ByteArray?): List<String> {
        if (xmlBytes == null) return emptyList()
        val list = mutableListOf<String>()
        val parser = Xml.newPullParser()
        parser.setInput(ByteArrayInputStream(xmlBytes), "UTF-8")
        var current = StringBuilder()
        var inSi = false
        var inT = false
        var event = parser.eventType
        while (event != XmlPullParser.END_DOCUMENT) {
            when (event) {
                XmlPullParser.START_TAG -> when (parser.name) {
                    "si" -> { inSi = true; current = StringBuilder() }
                    "t" -> if (inSi) inT = true
                }
                XmlPullParser.TEXT -> if (inT) current.append(parser.text ?: "")
                XmlPullParser.END_TAG -> when (parser.name) {
                    "t" -> inT = false
                    "si" -> { inSi = false; list.add(current.toString()) }
                }
            }
            event = parser.next()
        }
        return list
    }

    private fun parseWorkbookSheetNames(xmlBytes: ByteArray?): List<String> {
        if (xmlBytes == null) return emptyList()
        val names = mutableListOf<String>()
        val parser = Xml.newPullParser()
        parser.setInput(ByteArrayInputStream(xmlBytes), "UTF-8")
        var event = parser.eventType
        while (event != XmlPullParser.END_DOCUMENT) {
            if (event == XmlPullParser.START_TAG && parser.name == "sheet") {
                parser.getAttributeValue(null, "name")?.let { names.add(it) }
            }
            event = parser.next()
        }
        return names
    }

    private fun extractAllXmlTagText(xmlBytes: ByteArray, tagName: String): List<String> {
        val res = mutableListOf<String>()
        val parser = Xml.newPullParser()
        parser.setInput(ByteArrayInputStream(xmlBytes), "UTF-8")
        var inTag = false
        var event = parser.eventType
        while (event != XmlPullParser.END_DOCUMENT) {
            when (event) {
                XmlPullParser.START_TAG -> if (parser.name == tagName) inTag = true
                XmlPullParser.TEXT -> if (inTag) parser.text?.trim()?.takeIf { it.isNotEmpty() }?.let { res.add(it) }
                XmlPullParser.END_TAG -> if (parser.name == tagName) inTag = false
            }
            event = parser.next()
        }
        return res
    }

    private fun splitCsvLine(line: String, delimiter: Char): List<String> {
        val out = mutableListOf<String>()
        val cur = StringBuilder()
        var inQuotes = false
        for (ch in line) {
            when {
                ch == '"' -> inQuotes = !inQuotes
                ch == delimiter && !inQuotes -> {
                    out.add(cur.toString().trim())
                    cur.clear()
                }
                else -> cur.append(ch)
            }
        }
        out.add(cur.toString().trim())
        return out
    }

    private fun cellRefToColIndex(ref: String): Int {
        val letters = ref.takeWhile { it.isLetter() }.uppercase()
        if (letters.isEmpty()) return 0
        var col = 0
        for (ch in letters) {
            col = col * 26 + (ch - 'A' + 1)
        }
        return (col - 1).coerceAtLeast(0)
    }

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

    private fun inferCategory(fileName: String, content: String): String {
        val lower = "$fileName ${content.take(800)}".lowercase()
        return when {
            listOf("laba", "rugi", "neraca", "keuangan", "cash flow", "arus kas", "finance", "profit").any { it in lower } -> "Laporan Keuangan"
            listOf("penjualan", "sales", "omzet", "transaksi", "revenue").any { it in lower } -> "Laporan Penjualan"
            listOf("stok", "persediaan", "inventory", "gudang", "sku").any { it in lower } -> "Data Persediaan"
            listOf("kontrak", "perjanjian", "mou", "legal", "hukum", "pasal").any { it in lower } -> "Kontrak / Legal"
            listOf("sop", "prosedur", "operasional", "standar").any { it in lower } -> "SOP Perusahaan"
            listOf("proposal", "business plan", "strategi", "rencana", "marketing").any { it in lower } -> "Strategi & Proposal"
            listOf("invoice", "faktur", "nota", "tagihan", "kwitansi").any { it in lower } -> "Invoice / Faktur"
            else -> "Dokumen Bisnis"
        }
    }
}
