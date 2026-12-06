package com.example.ui.viewmodel

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.BudgetPeriod
import com.example.data.CategoryBreakdownItem
import com.example.data.DailyExpenseGroup
import com.example.data.DailySpendPoint
import com.example.data.ExpenseCategory
import com.example.data.ExpenseEntry
import com.example.data.FinanceRepository
import com.example.data.FinancialMetrics
import com.example.data.IncomeTopUp
import com.example.data.TodayStatus
import com.example.data.UiState
import com.example.util.DateUtils
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class FinanceDashboardState(
    val periods: List<BudgetPeriod> = emptyList(),
    val activePeriod: BudgetPeriod? = null,
    val expenses: List<ExpenseEntry> = emptyList(),
    val incomes: List<IncomeTopUp> = emptyList(),
    val metrics: FinancialMetrics = FinancialMetrics()
)

class FinanceViewModel(
    private val repository: FinanceRepository,
    private val currentUserId: String
) : ViewModel() {

    private val _selectedPeriodId = MutableStateFlow<String?>(null)
    private val _isMutating = MutableStateFlow(false)
    val isMutating: StateFlow<Boolean> = _isMutating.asStateFlow()

    private val _snackbarMessage = MutableStateFlow<String?>(null)
    val snackbarMessage: StateFlow<String?> = _snackbarMessage.asStateFlow()

    private val _historyFilterCategory = MutableStateFlow<ExpenseCategory?>(null)
    val historyFilterCategory: StateFlow<ExpenseCategory?> = _historyFilterCategory.asStateFlow()

    private val _historySearchQuery = MutableStateFlow("")
    val historySearchQuery: StateFlow<String> = _historySearchQuery.asStateFlow()

    private val periodsFlow = repository.observePeriods(currentUserId)

    @OptIn(ExperimentalCoroutinesApi::class)
    val uiState: StateFlow<UiState<FinanceDashboardState>> = combine(
        periodsFlow,
        _selectedPeriodId
    ) { periods, selectedId ->
        val active = periods.firstOrNull { it.id == selectedId }
            ?: periods.firstOrNull { it.active }
            ?: periods.firstOrNull()
        periods to active
    }.flatMapLatest { (periods, active) ->
        if (active == null || active.id.isBlank()) {
            flowOf<UiState<FinanceDashboardState>>(
                UiState.Success(FinanceDashboardState(periods = periods))
            )
        } else {
            combine(
                repository.observeExpenses(currentUserId, active.id),
                repository.observeIncomes(currentUserId, active.id)
            ) { expenses, incomes ->
                val metrics = computeFinancialMetrics(
                    period = active,
                    expenses = expenses,
                    todayEpochDay = DateUtils.todayEpochDay()
                )
                UiState.Success(
                    FinanceDashboardState(
                        periods = periods,
                        activePeriod = active,
                        expenses = expenses,
                        incomes = incomes,
                        metrics = metrics
                    )
                ) as UiState<FinanceDashboardState>
            }
        }
    }.catch { error ->
        val firestoreError = generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
        if (firestoreError == null && error is CancellationException) throw error
        val rootError = firestoreError ?: error
        Log.w(TAG, "Error observing finance data", rootError)
        emit(UiState.Error(rootError.localizedMessage ?: "Gagal memuat data keuangan."))
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000L),
        initialValue = UiState.Loading
    )

    fun selectPeriod(periodId: String, allPeriodIds: List<String>) {
        _selectedPeriodId.value = periodId
        viewModelScope.launch {
            repository.setActivePeriod(periodId, allPeriodIds)
        }
    }

    fun setHistoryFilterCategory(category: ExpenseCategory?) {
        _historyFilterCategory.value = category
    }

    fun setHistorySearchQuery(query: String) {
        _historySearchQuery.value = query
    }

    fun clearSnackbar() {
        _snackbarMessage.value = null
    }

    fun showMessage(message: String) {
        _snackbarMessage.value = message
    }

    fun createPeriod(
        title: String,
        initialBudget: Long,
        reservePercent: Int,
        mealsPerDay: Int,
        startDateEpochDay: Long,
        endDateEpochDay: Long,
        existingPeriodIds: List<String>,
        onSuccess: () -> Unit = {}
    ) {
        viewModelScope.launch {
            _isMutating.value = true
            val result = repository.createPeriod(
                title = title,
                initialBudget = initialBudget,
                reservePercent = reservePercent,
                mealsPerDay = mealsPerDay,
                startDateEpochDay = startDateEpochDay,
                endDateEpochDay = endDateEpochDay,
                existingActivePeriodIds = existingPeriodIds
            )
            _isMutating.value = false
            result.fold(
                onSuccess = { newId ->
                    _selectedPeriodId.value = newId
                    _snackbarMessage.value = "Periode anggaran berhasil dibuat"
                    onSuccess()
                },
                onFailure = { err ->
                    _snackbarMessage.value = err.localizedMessage ?: "Gagal menyimpan periode."
                }
            )
        }
    }

    fun updatePeriod(
        periodId: String,
        title: String,
        initialBudget: Long,
        reservePercent: Int,
        mealsPerDay: Int,
        startDateEpochDay: Long,
        endDateEpochDay: Long,
        onSuccess: () -> Unit = {}
    ) {
        viewModelScope.launch {
            _isMutating.value = true
            val result = repository.updatePeriod(
                periodId = periodId,
                title = title,
                initialBudget = initialBudget,
                reservePercent = reservePercent,
                mealsPerDay = mealsPerDay,
                startDateEpochDay = startDateEpochDay,
                endDateEpochDay = endDateEpochDay
            )
            _isMutating.value = false
            result.fold(
                onSuccess = {
                    _snackbarMessage.value = "Pengaturan periode diperbarui"
                    onSuccess()
                },
                onFailure = { err ->
                    _snackbarMessage.value = err.localizedMessage ?: "Gagal memperbarui periode."
                }
            )
        }
    }

    fun addExpense(
        periodId: String,
        amount: Long,
        note: String,
        category: ExpenseCategory,
        dateEpochDay: Long,
        onSuccess: () -> Unit = {}
    ) {
        viewModelScope.launch {
            _isMutating.value = true
            val result = repository.addExpense(
                periodId = periodId,
                amount = amount,
                note = note,
                category = category,
                dateEpochDay = dateEpochDay
            )
            _isMutating.value = false
            result.fold(
                onSuccess = {
                    _snackbarMessage.value = "Pengeluaran berhasil dicatat"
                    onSuccess()
                },
                onFailure = { err ->
                    _snackbarMessage.value = err.localizedMessage ?: "Gagal mencatat pengeluaran."
                }
            )
        }
    }

    fun updateExpense(
        periodId: String,
        expenseId: String,
        amount: Long,
        note: String,
        category: ExpenseCategory,
        dateEpochDay: Long,
        onSuccess: () -> Unit = {}
    ) {
        viewModelScope.launch {
            _isMutating.value = true
            val result = repository.updateExpense(
                periodId = periodId,
                expenseId = expenseId,
                amount = amount,
                note = note,
                category = category,
                dateEpochDay = dateEpochDay
            )
            _isMutating.value = false
            result.fold(
                onSuccess = {
                    _snackbarMessage.value = "Catatan pengeluaran diperbarui"
                    onSuccess()
                },
                onFailure = { err ->
                    _snackbarMessage.value = err.localizedMessage ?: "Gagal memperbarui pengeluaran."
                }
            )
        }
    }

    fun deleteExpense(periodId: String, expenseId: String) {
        viewModelScope.launch {
            _isMutating.value = true
            val result = repository.deleteExpense(periodId, expenseId)
            _isMutating.value = false
            result.fold(
                onSuccess = {
                    _snackbarMessage.value = "Pengeluaran dihapus"
                },
                onFailure = { err ->
                    _snackbarMessage.value = err.localizedMessage ?: "Gagal menghapus pengeluaran."
                }
            )
        }
    }

    fun addIncomeTopUp(
        periodId: String,
        amount: Long,
        note: String,
        dateEpochDay: Long,
        onSuccess: () -> Unit = {}
    ) {
        viewModelScope.launch {
            _isMutating.value = true
            val result = repository.addIncomeTopUp(
                periodId = periodId,
                amount = amount,
                note = note,
                dateEpochDay = dateEpochDay
            )
            _isMutating.value = false
            result.fold(
                onSuccess = {
                    _snackbarMessage.value = "Pemasukan tambahan berhasil ditambahkan"
                    onSuccess()
                },
                onFailure = { err ->
                    _snackbarMessage.value = err.localizedMessage ?: "Gagal menambah pemasukan."
                }
            )
        }
    }

    fun deleteIncomeTopUp(periodId: String, incomeId: String, amount: Long) {
        viewModelScope.launch {
            _isMutating.value = true
            val result = repository.deleteIncomeTopUp(periodId, incomeId, amount)
            _isMutating.value = false
            result.fold(
                onSuccess = {
                    _snackbarMessage.value = "Pemasukan tambahan dihapus"
                },
                onFailure = { err ->
                    _snackbarMessage.value = err.localizedMessage ?: "Gagal menghapus pemasukan."
                }
            )
        }
    }

    companion object {
        private const val TAG = "FinanceVM"

        fun computeFinancialMetrics(
            period: BudgetPeriod,
            expenses: List<ExpenseEntry>,
            todayEpochDay: Long
        ): FinancialMetrics {
            val totalIncome = period.initialBudget + period.additionalIncome
            val reserveAmount = (totalIncome * period.reservePercent) / 100L
            val usableBudget = (totalIncome - reserveAmount).coerceAtLeast(0L)
            val totalSpent = expenses.sumOf { it.amount }
            val remainingBalance = usableBudget - totalSpent
            val usageProgress = if (usableBudget > 0L) {
                (totalSpent.toFloat() / usableBudget.toFloat()).coerceIn(0f, 1.5f)
            } else 0f

            val totalDays = (period.endDateEpochDay - period.startDateEpochDay + 1L)
                .coerceAtLeast(1L).toInt()
            val periodEnded = todayEpochDay > period.endDateEpochDay
            val periodNotStarted = todayEpochDay < period.startDateEpochDay
            val remainingDays = when {
                periodNotStarted -> totalDays
                periodEnded -> 1
                else -> (period.endDateEpochDay - todayEpochDay + 1L).coerceAtLeast(1L).toInt()
            }

            val expensesByDay = expenses.groupBy { it.dateEpochDay }
                .mapValues { (_, list) -> list.sumOf { it.amount } }

            val spentBeforeToday = expenses
                .filter { it.dateEpochDay < todayEpochDay }
                .sumOf { it.amount }
            val todaySpent = expensesByDay[todayEpochDay] ?: 0L

            val balanceAtStartOfToday = (usableBudget - spentBeforeToday).coerceAtLeast(0L)
            val todayAllowanceTarget = if (remainingDays > 0) balanceAtStartOfToday / remainingDays else 0L
            val dynamicDailyAllowance = if (remainingBalance > 0L && remainingDays > 0) {
                remainingBalance / remainingDays
            } else 0L

            val mealsPerDay = period.mealsPerDay.coerceIn(1, 6)
            val perMealAllowance = dynamicDailyAllowance / mealsPerDay

            val todayUsageRatio = when {
                todayAllowanceTarget > 0L -> todaySpent.toFloat() / todayAllowanceTarget.toFloat()
                todaySpent > 0L -> 2f
                else -> 0f
            }

            val todayOverBudget = todaySpent > 0L && todaySpent > todayAllowanceTarget
            val todayOverAmount = if (todayOverBudget) (todaySpent - todayAllowanceTarget).coerceAtLeast(0L) else 0L

            val todayStatus = when {
                todayOverBudget -> TodayStatus.BOROS
                todayUsageRatio >= 0.75f -> TodayStatus.HAMPIR_HABIS
                else -> TodayStatus.HEMAT
            }

            // Compute saving streak & daily chart points from startDateEpochDay up to min(today, endDate)
            val effectiveEndChartDay = minOf(
                period.endDateEpochDay,
                maxOf(todayEpochDay, period.startDateEpochDay)
            )
            var streak = 0
            var runningSpentBeforeDay = expenses
                .filter { it.dateEpochDay < period.startDateEpochDay }
                .sumOf { it.amount }

            val allDailyPoints = mutableListOf<DailySpendPoint>()
            var dayCursor = period.startDateEpochDay
            while (dayCursor <= effectiveEndChartDay) {
                val daysLeftFromCursor = (period.endDateEpochDay - dayCursor + 1L).coerceAtLeast(1L)
                val dayLimit = ((usableBudget - runningSpentBeforeDay).coerceAtLeast(0L)) / daysLeftFromCursor
                val daySpent = expensesByDay[dayCursor] ?: 0L

                if (daySpent <= dayLimit) {
                    streak++
                } else {
                    streak = 0
                }

                allDailyPoints.add(
                    DailySpendPoint(
                        epochDay = dayCursor,
                        label = DateUtils.formatShortDate(dayCursor),
                        spent = daySpent,
                        allowance = dayLimit,
                        isToday = dayCursor == todayEpochDay
                    )
                )
                runningSpentBeforeDay += daySpent
                dayCursor++
            }

            val chartSeries = if (allDailyPoints.size > 10) {
                allDailyPoints.takeLast(10)
            } else {
                allDailyPoints
            }

            val activeDaysElapsed = when {
                periodNotStarted -> 1
                periodEnded -> totalDays
                else -> (todayEpochDay - period.startDateEpochDay + 1L).coerceAtLeast(1L).toInt()
            }
            val averageDailySpend = totalSpent / activeDaysElapsed

            val categoryBreakdown = ExpenseCategory.entries.mapNotNull { cat ->
                val catExpenses = expenses.filter { ExpenseCategory.fromRaw(it.category) == cat }
                if (catExpenses.isEmpty()) null
                else {
                    val sum = catExpenses.sumOf { it.amount }
                    CategoryBreakdownItem(
                        category = cat,
                        amount = sum,
                        percentage = if (totalSpent > 0L) sum.toFloat() / totalSpent.toFloat() else 0f,
                        count = catExpenses.size
                    )
                }
            }.sortedByDescending { it.amount }

            val groupedExpenses = expenses
                .groupBy { it.dateEpochDay }
                .entries
                .sortedByDescending { it.key }
                .map { (day, dayItems) ->
                    DailyExpenseGroup(
                        epochDay = day,
                        headerLabel = DateUtils.formatDayHeader(day),
                        totalAmount = dayItems.sumOf { it.amount },
                        expenses = dayItems.sortedByDescending { it.createdAt?.seconds ?: 0L }
                    )
                }

            return FinancialMetrics(
                totalIncome = totalIncome,
                reserveAmount = reserveAmount,
                usableBudget = usableBudget,
                totalSpent = totalSpent,
                remainingBalance = remainingBalance,
                usageProgress = usageProgress,
                totalDays = totalDays,
                remainingDays = remainingDays,
                periodEnded = periodEnded,
                periodNotStarted = periodNotStarted,
                todayAllowanceTarget = todayAllowanceTarget,
                dynamicDailyAllowance = dynamicDailyAllowance,
                perMealAllowance = perMealAllowance,
                todaySpent = todaySpent,
                todayUsageRatio = todayUsageRatio,
                todayStatus = todayStatus,
                todayOverBudget = todayOverBudget,
                todayOverAmount = todayOverAmount,
                savingStreakDays = streak,
                averageDailySpend = averageDailySpend,
                dailySeries = chartSeries,
                categoryBreakdown = categoryBreakdown,
                groupedExpenses = groupedExpenses
            )
        }
    }
}
