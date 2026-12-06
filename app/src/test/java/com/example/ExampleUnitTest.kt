package com.example

import com.example.data.BudgetPeriod
import com.example.data.ExpenseCategory
import com.example.data.ExpenseEntry
import com.example.data.TodayStatus
import com.example.ui.viewmodel.FinanceViewModel
import com.example.util.DateUtils
import com.example.util.formatRupiah
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ExampleUnitTest {

    @Test
    fun formatRupiah_formatsIndonesianThousands() {
        assertEquals("Rp 25.000", formatRupiah(25_000L))
        assertEquals("-Rp 15.000", formatRupiah(-15_000L))
        assertEquals("+Rp 100.000", formatRupiah(100_000L, includeSign = true))
    }

    @Test
    fun dateUtils_roundTripsYmdAndEpochDay() {
        val epoch = DateUtils.ymdToEpochDay(2026, 12, 6)
        val (y, m, d) = DateUtils.epochDayToYmd(epoch)
        assertEquals(2026, y)
        assertEquals(12, m)
        assertEquals(6, d)
    }

    @Test
    fun computeFinancialMetrics_calculatesDynamicAllowanceReserveAndStreak() {
        val start = DateUtils.ymdToEpochDay(2026, 12, 1)
        val end = DateUtils.ymdToEpochDay(2026, 12, 10) // 10 days
        val today = DateUtils.ymdToEpochDay(2026, 12, 3) // day 3, 8 days left

        val period = BudgetPeriod(
            id = "p1",
            userId = "u1",
            title = "Desember",
            initialBudget = 1_000_000L,
            additionalIncome = 0L,
            reservePercent = 10, // usable = 900.000
            mealsPerDay = 3,
            startDateEpochDay = start,
            endDateEpochDay = end,
            active = true
        )

        val expenses = listOf(
            ExpenseEntry(id = "e1", periodId = "p1", amount = 50_000L, category = ExpenseCategory.MAKAN.name, dateEpochDay = start),
            ExpenseEntry(id = "e2", periodId = "p1", amount = 50_000L, category = ExpenseCategory.TRANSPORT.name, dateEpochDay = start + 1),
            ExpenseEntry(id = "e3", periodId = "p1", amount = 40_000L, category = ExpenseCategory.MAKAN.name, dateEpochDay = today)
        )

        val metrics = FinanceViewModel.computeFinancialMetrics(period, expenses, today)

        assertEquals(900_000L, metrics.usableBudget)
        assertEquals(100_000L, metrics.reserveAmount)
        assertEquals(140_000L, metrics.totalSpent)
        assertEquals(760_000L, metrics.remainingBalance)
        assertEquals(8, metrics.remainingDays)
        assertEquals(100_000L, metrics.todayAllowanceTarget) // (900k - 100k) / 8
        assertEquals(95_000L, metrics.dynamicDailyAllowance) // 760k / 8
        assertEquals(TodayStatus.HEMAT, metrics.todayStatus)
        assertFalse(metrics.todayOverBudget)
        assertEquals(3, metrics.savingStreakDays)
    }

    @Test
    fun computeFinancialMetrics_flagsOverBudgetAndResetsStreak() {
        val start = DateUtils.ymdToEpochDay(2026, 12, 1)
        val end = DateUtils.ymdToEpochDay(2026, 12, 5) // 5 days
        val today = DateUtils.ymdToEpochDay(2026, 12, 2) // 4 days left

        val period = BudgetPeriod(
            id = "p1",
            userId = "u1",
            title = "Minggu 1",
            initialBudget = 500_000L,
            additionalIncome = 0L,
            reservePercent = 0,
            mealsPerDay = 3,
            startDateEpochDay = start,
            endDateEpochDay = end,
            active = true
        )

        val expenses = listOf(
            ExpenseEntry(id = "e1", periodId = "p1", amount = 50_000L, category = ExpenseCategory.MAKAN.name, dateEpochDay = start),
            // Start of day 2: (500k - 50k)/4 = 112.500. Spend 150.000 -> BOROS!
            ExpenseEntry(id = "e2", periodId = "p1", amount = 150_000L, category = ExpenseCategory.JAJAN.name, dateEpochDay = today)
        )

        val metrics = FinanceViewModel.computeFinancialMetrics(period, expenses, today)
        assertTrue(metrics.todayOverBudget)
        assertEquals(TodayStatus.BOROS, metrics.todayStatus)
        assertEquals(37_500L, metrics.todayOverAmount)
        assertEquals(0, metrics.savingStreakDays)
    }
}
