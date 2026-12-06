package com.example.util

import com.example.data.BudgetPeriod
import com.example.data.ExpenseCategory
import com.example.data.ExpenseEntry
import com.example.data.FinancialMetrics
import com.example.data.IncomeTopUp
import java.text.NumberFormat
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import kotlin.math.abs

private val INDONESIAN_LOCALE = Locale.Builder().setLanguage("id").setRegion("ID").build()
private const val MILLIS_PER_DAY = 86_400_000L

fun formatRupiah(amount: Long, includeSign: Boolean = false): String {
    val formatter = NumberFormat.getIntegerInstance(INDONESIAN_LOCALE)
    val absFormatted = formatter.format(abs(amount))
    return when {
        amount < 0 -> "-Rp $absFormatted"
        includeSign && amount > 0 -> "+Rp $absFormatted"
        else -> "Rp $absFormatted"
    }
}

fun formatRupiahCompact(amount: Long): String {
    val absVal = abs(amount)
    val prefix = if (amount < 0) "-" else ""
    return when {
        absVal >= 1_000_000_000L -> {
            val valStr = String.format(INDONESIAN_LOCALE, "%.1f", absVal / 1_000_000_000.0).removeSuffix(",0")
            "${prefix}Rp $valStr M"
        }
        absVal >= 1_000_000L -> {
            val valStr = String.format(INDONESIAN_LOCALE, "%.1f", absVal / 1_000_000.0).removeSuffix(",0")
            "${prefix}Rp $valStr jt"
        }
        absVal >= 1_000L -> {
            val valStr = String.format(INDONESIAN_LOCALE, "%.0f", absVal / 1_000.0)
            "${prefix}Rp $valStr rb"
        }
        else -> "${prefix}Rp $absVal"
    }
}

fun formatPlainDigitsWithDots(digitsOnly: String): String {
    val clean = digitsOnly.filter { it.isDigit() }.take(12)
    if (clean.isEmpty()) return ""
    val number = clean.toLongOrNull() ?: return ""
    return NumberFormat.getIntegerInstance(INDONESIAN_LOCALE).format(number)
}

object DateUtils {
    fun todayEpochDay(): Long {
        val cal = Calendar.getInstance()
        return calendarToEpochDay(cal)
    }

    fun millisToEpochDay(utcMillisFromPicker: Long): Long {
        // Material3 DatePicker returns UTC midnight millis for the selected calendar date.
        val utcCal = Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply {
            timeInMillis = utcMillisFromPicker
        }
        return ymdToEpochDay(
            utcCal.get(Calendar.YEAR),
            utcCal.get(Calendar.MONTH) + 1,
            utcCal.get(Calendar.DAY_OF_MONTH)
        )
    }

    fun epochDayToUtcMillis(epochDay: Long): Long {
        val (y, m, d) = epochDayToYmd(epochDay)
        val utcCal = Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply {
            clear()
            set(y, m - 1, d, 0, 0, 0)
        }
        return utcCal.timeInMillis
    }

    fun calendarToEpochDay(cal: Calendar): Long {
        return ymdToEpochDay(
            cal.get(Calendar.YEAR),
            cal.get(Calendar.MONTH) + 1,
            cal.get(Calendar.DAY_OF_MONTH)
        )
    }

    // Civil-from-days / days-from-civil (Howard Hinnant algorithm) — API-independent and exact.
    fun ymdToEpochDay(year: Int, month: Int, day: Int): Long {
        val y = year - if (month <= 2) 1 else 0
        val era = (if (y >= 0) y else y - 399) / 400
        val yoe = y - era * 400
        val mPrime = month + if (month > 2) -3 else 9
        val doy = (153 * mPrime + 2) / 5 + day - 1
        val doe = yoe * 365 + yoe / 4 - yoe / 100 + doy
        return era * 146097L + doe - 719468L
    }

    fun epochDayToYmd(epochDay: Long): Triple<Int, Int, Int> {
        val z = epochDay + 719468L
        val era = (if (z >= 0) z else z - 146096L) / 146097L
        val doe = (z - era * 146097L).toInt()
        val yoe = (doe - doe / 1460 + doe / 36524 - doe / 146096) / 365
        val y = yoe + era.toInt() * 400
        val doy = doe - (365 * yoe + yoe / 4 - yoe / 100)
        val mp = (5 * doy + 2) / 153
        val d = doy - (153 * mp + 2) / 5 + 1
        val m = mp + if (mp < 10) 3 else -9
        val finalYear = y + if (m <= 2) 1 else 0
        return Triple(finalYear, m, d)
    }

    private fun epochDayToLocalDate(epochDay: Long): Date {
        val (y, m, d) = epochDayToYmd(epochDay)
        val cal = Calendar.getInstance().apply {
            clear()
            set(y, m - 1, d, 12, 0, 0)
        }
        return cal.time
    }

    fun formatShortDate(epochDay: Long): String {
        val sdf = SimpleDateFormat("d MMM", INDONESIAN_LOCALE)
        return sdf.format(epochDayToLocalDate(epochDay))
    }

    fun formatMediumDate(epochDay: Long): String {
        val sdf = SimpleDateFormat("d MMM yyyy", INDONESIAN_LOCALE)
        return sdf.format(epochDayToLocalDate(epochDay))
    }

    fun formatDayHeader(epochDay: Long): String {
        val today = todayEpochDay()
        return when (epochDay) {
            today -> "Hari Ini • ${formatMediumDate(epochDay)}"
            today - 1 -> "Kemarin • ${formatMediumDate(epochDay)}"
            else -> {
                val sdf = SimpleDateFormat("EEEE, d MMM yyyy", INDONESIAN_LOCALE)
                sdf.format(epochDayToLocalDate(epochDay))
            }
        }
    }

    fun formatIsoDate(epochDay: Long): String {
        val (y, m, d) = epochDayToYmd(epochDay)
        return String.format(Locale.US, "%04d-%02d-%02d", y, m, d)
    }

    fun defaultPeriodTitle(startEpochDay: Long, endEpochDay: Long): String {
        val startStr = formatShortDate(startEpochDay)
        val endStr = formatMediumDate(endEpochDay)
        return "Periode $startStr – $endStr"
    }
}

fun buildCsvReport(
    period: BudgetPeriod,
    metrics: FinancialMetrics,
    expenses: List<ExpenseEntry>,
    incomes: List<IncomeTopUp>
): String {
    val sb = StringBuilder()
    fun escapeCsv(value: String): String {
        val escaped = value.replace("\"", "\"\"")
        return "\"$escaped\""
    }

    sb.appendLine("Laporan Keuangan SakuHarian")
    sb.appendLine("Periode,${escapeCsv(period.title)}")
    sb.appendLine("Rentang Tanggal,${DateUtils.formatIsoDate(period.startDateEpochDay)} s/d ${DateUtils.formatIsoDate(period.endDateEpochDay)}")
    sb.appendLine("Total Uang Masuk (Rp),${metrics.totalIncome}")
    sb.appendLine("Dana Cadangan (${period.reservePercent}%) (Rp),${metrics.reserveAmount}")
    sb.appendLine("Anggaran Siap Pakai (Rp),${metrics.usableBudget}")
    sb.appendLine("Total Pengeluaran (Rp),${metrics.totalSpent}")
    sb.appendLine("Sisa Saldo Tersedia (Rp),${metrics.remainingBalance}")
    sb.appendLine("Sisa Hari,${metrics.remainingDays}")
    sb.appendLine("Jatah Harian Dinamis (Rp),${metrics.dynamicDailyAllowance}")
    sb.appendLine("Jatah Per Kali Makan (${period.mealsPerDay}x/hari) (Rp),${metrics.perMealAllowance}")
    sb.appendLine()
    sb.appendLine("Tanggal,Jenis,Kategori,Catatan,Nominal (Rp)")

    val sortedExpenses = expenses.sortedByDescending { it.dateEpochDay }
    for (expense in sortedExpenses) {
        val catLabel = ExpenseCategory.fromRaw(expense.category).label
        sb.appendLine(
            listOf(
                DateUtils.formatIsoDate(expense.dateEpochDay),
                "Pengeluaran",
                escapeCsv(catLabel),
                escapeCsv(expense.note.ifBlank { "-" }),
                expense.amount.toString()
            ).joinToString(",")
        )
    }

    val sortedIncomes = incomes.sortedByDescending { it.dateEpochDay }
    for (income in sortedIncomes) {
        sb.appendLine(
            listOf(
                DateUtils.formatIsoDate(income.dateEpochDay),
                "Pemasukan Tambahan",
                "Pemasukan",
                escapeCsv(income.note.ifBlank { "Pemasukan tambahan" }),
                income.amount.toString()
            ).joinToString(",")
        )
    }

    return sb.toString()
}
