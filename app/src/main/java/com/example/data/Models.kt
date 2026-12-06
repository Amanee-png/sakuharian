package com.example.data

import androidx.annotation.Keep
import androidx.compose.ui.graphics.Color
import com.example.ui.theme.CategoryDataColor
import com.example.ui.theme.CategoryFoodColor
import com.example.ui.theme.CategoryOtherColor
import com.example.ui.theme.CategorySnackColor
import com.example.ui.theme.CategoryTransportColor
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

enum class ExpenseCategory(
    val label: String,
    val color: Color
) {
    MAKAN("Makan", CategoryFoodColor),
    TRANSPORT("Transport", CategoryTransportColor),
    PULSA_DATA("Pulsa/Data", CategoryDataColor),
    JAJAN("Jajan", CategorySnackColor),
    LAINNYA("Lainnya", CategoryOtherColor);

    companion object {
        fun fromRaw(raw: String): ExpenseCategory =
            entries.firstOrNull { it.name == raw } ?: LAINNYA
    }
}

@Keep
@IgnoreExtraProperties
data class BudgetPeriod(
    @DocumentId val id: String = "",
    val userId: String = "",
    val title: String = "",
    val initialBudget: Long = 0L,
    val additionalIncome: Long = 0L,
    val reservePercent: Int = 0,
    val mealsPerDay: Int = 3,
    val startDateEpochDay: Long = 0L,
    val endDateEpochDay: Long = 0L,
    val active: Boolean = true,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class ExpenseEntry(
    @DocumentId val id: String = "",
    val userId: String = "",
    val periodId: String = "",
    val amount: Long = 0L,
    val note: String = "",
    val category: String = ExpenseCategory.MAKAN.name,
    val dateEpochDay: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class IncomeTopUp(
    @DocumentId val id: String = "",
    val userId: String = "",
    val periodId: String = "",
    val amount: Long = 0L,
    val note: String = "",
    val dateEpochDay: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null
)

enum class TodayStatus(val label: String) {
    HEMAT("Hemat"),
    HAMPIR_HABIS("Hampir Habis"),
    BOROS("Boros")
}

data class DailySpendPoint(
    val epochDay: Long,
    val label: String,
    val spent: Long,
    val allowance: Long,
    val isToday: Boolean
)

data class CategoryBreakdownItem(
    val category: ExpenseCategory,
    val amount: Long,
    val percentage: Float,
    val count: Int
)

data class DailyExpenseGroup(
    val epochDay: Long,
    val headerLabel: String,
    val totalAmount: Long,
    val expenses: List<ExpenseEntry>
)

data class FinancialMetrics(
    val totalIncome: Long = 0L,
    val reserveAmount: Long = 0L,
    val usableBudget: Long = 0L,
    val totalSpent: Long = 0L,
    val remainingBalance: Long = 0L,
    val usageProgress: Float = 0f,
    val totalDays: Int = 1,
    val remainingDays: Int = 1,
    val periodEnded: Boolean = false,
    val periodNotStarted: Boolean = false,
    val todayAllowanceTarget: Long = 0L,
    val dynamicDailyAllowance: Long = 0L,
    val perMealAllowance: Long = 0L,
    val todaySpent: Long = 0L,
    val todayUsageRatio: Float = 0f,
    val todayStatus: TodayStatus = TodayStatus.HEMAT,
    val todayOverBudget: Boolean = false,
    val todayOverAmount: Long = 0L,
    val savingStreakDays: Int = 0,
    val averageDailySpend: Long = 0L,
    val dailySeries: List<DailySpendPoint> = emptyList(),
    val categoryBreakdown: List<CategoryBreakdownItem> = emptyList(),
    val groupedExpenses: List<DailyExpenseGroup> = emptyList()
)

enum class PredictionStatus {
    AMAN,
    WASPADA,
    BERISIKO;

    companion object {
        fun fromRaw(raw: String): PredictionStatus =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: WASPADA
    }
}

data class AiAdviceResult(
    val dailyAndMealLimit: String,
    val overspendingCategory: String,
    val savingTips: List<String>,
    val periodPrediction: String,
    val predictionStatus: PredictionStatus,
    val generatedAtMillis: Long = System.currentTimeMillis()
)

sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data class Error(val message: String) : UiState<Nothing>
}
