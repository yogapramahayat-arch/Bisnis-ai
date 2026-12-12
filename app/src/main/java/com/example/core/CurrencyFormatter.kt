package com.example.core

import java.text.DecimalFormat
import java.text.DecimalFormatSymbols
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs

object CurrencyFormatter {
    private val idLocale = Locale("in", "ID")
    private val idSymbols = DecimalFormatSymbols(idLocale).apply {
        groupingSeparator = '.'
        decimalSeparator = ','
    }
    private val intFormat = DecimalFormat("#,##0", idSymbols)
    private val decFormat = DecimalFormat("#,##0.0", idSymbols)
    private val dec2Format = DecimalFormat("#,##0.00", idSymbols)

    fun symbolFor(currencyCode: String): String = when (currencyCode.uppercase()) {
        "USD" -> "$"
        "SGD" -> "S$"
        "EUR" -> "€"
        else -> "Rp"
    }

    fun exchangeRateFromIdr(currencyCode: String): Double = when (currencyCode.uppercase()) {
        "USD" -> 1.0 / 16_000.0
        "SGD" -> 1.0 / 11_900.0
        "EUR" -> 1.0 / 17_200.0
        else -> 1.0
    }

    fun formatFull(amountIdr: Double, currencyCode: String = "IDR"): String {
        val converted = amountIdr * exchangeRateFromIdr(currencyCode)
        val sign = if (converted < 0) "-" else ""
        val absVal = abs(converted)
        val sym = symbolFor(currencyCode)
        val formatted = if (currencyCode == "IDR") intFormat.format(absVal) else dec2Format.format(absVal)
        return if (currencyCode == "IDR") "$sign$sym $formatted" else "$sign$sym$formatted"
    }

    fun formatCompact(amountIdr: Double, currencyCode: String = "IDR"): String {
        val converted = amountIdr * exchangeRateFromIdr(currencyCode)
        val sign = if (converted < 0) "-" else ""
        val absVal = abs(converted)
        val sym = symbolFor(currencyCode)
        return if (currencyCode == "IDR") {
            when {
                absVal >= 1_000_000_000_000.0 -> "$sign$sym ${decFormat.format(absVal / 1_000_000_000_000.0)} T"
                absVal >= 1_000_000_000.0 -> "$sign$sym ${decFormat.format(absVal / 1_000_000_000.0)} M"
                absVal >= 1_000_000.0 -> "$sign$sym ${decFormat.format(absVal / 1_000_000.0)} jt"
                absVal >= 1_000.0 -> "$sign$sym ${decFormat.format(absVal / 1_000.0)} rb"
                else -> "$sign$sym ${intFormat.format(absVal)}"
            }
        } else {
            when {
                absVal >= 1_000_000_000.0 -> "$sign$sym${decFormat.format(absVal / 1_000_000_000.0)}B"
                absVal >= 1_000_000.0 -> "$sign$sym${decFormat.format(absVal / 1_000_000.0)}M"
                absVal >= 1_000.0 -> "$sign$sym${decFormat.format(absVal / 1_000.0)}K"
                else -> "$sign$sym${dec2Format.format(absVal)}"
            }
        }
    }

    fun formatPercent(value: Double, includeSign: Boolean = false): String {
        if (!value.isFinite()) return "N/A"
        val sign = if (includeSign && value > 0) "+" else ""
        return "$sign${decFormat.format(value)}%"
    }

    fun formatRatio(value: Double, suffix: String = "x"): String {
        if (!value.isFinite()) return "N/A"
        return "${dec2Format.format(value)}$suffix"
    }

    fun formatDate(epochMs: Long): String {
        if (epochMs <= 0L) return "-"
        return SimpleDateFormat("dd MMM yyyy", idLocale).format(Date(epochMs))
    }

    fun formatDateTime(epochMs: Long): String {
        if (epochMs <= 0L) return "-"
        return SimpleDateFormat("dd MMM yyyy, HH:mm", idLocale).format(Date(epochMs))
    }

    fun formatMonthShort(epochMs: Long): String {
        if (epochMs <= 0L) return "-"
        return SimpleDateFormat("MMM yy", idLocale).format(Date(epochMs))
    }

    fun formatFileSize(bytes: Long): String {
        return when {
            bytes >= 1_048_576L -> "${decFormat.format(bytes / 1_048_576.0)} MB"
            bytes >= 1024L -> "${decFormat.format(bytes / 1024.0)} KB"
            else -> "$bytes B"
        }
    }
}
