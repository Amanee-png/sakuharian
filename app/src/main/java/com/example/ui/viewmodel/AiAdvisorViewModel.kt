package com.example.ui.viewmodel

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.AiAdviceResult
import com.example.data.BudgetPeriod
import com.example.data.ExpenseCategory
import com.example.data.ExpenseEntry
import com.example.data.FinancialMetrics
import com.example.data.PredictionStatus
import com.example.util.DateUtils
import com.example.util.formatRupiah
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeout
import org.json.JSONObject

sealed interface AiAdviceUiState {
    data object Idle : AiAdviceUiState
    data object Loading : AiAdviceUiState
    data class Success(val advice: AiAdviceResult) : AiAdviceUiState
    data class Error(val message: String) : AiAdviceUiState
}

class AiAdvisorViewModel : ViewModel() {

    private val adviceSchema = Schema.obj(
        properties = mapOf(
            "dailyAndMealLimit" to Schema.string(
                description = "Saran batas pengeluaran per hari dan per kali makan dalam Rupiah yang singkat dan praktis."
            ),
            "overspendingCategory" to Schema.string(
                description = "Analisis kategori yang paling boros atau paling mendominasi pengeluaran saat ini."
            ),
            "savingTips" to Schema.array(
                items = Schema.string(),
                description = "3 tips menghemat yang konkret dan relevan dengan catatan transaksi pengguna."
            ),
            "periodPrediction" to Schema.string(
                description = "Prediksi singkat apakah sisa uang cukup sampai akhir periode berdasarkan laju belanja."
            ),
            "predictionStatus" to Schema.enumeration(
                values = listOf("AMAN", "WASPADA", "BERISIKO"),
                description = "Status prediksi kecukupan saldo hingga akhir periode."
            )
        )
    )

    private val sharedSystemInstruction = content {
        text(
            "Kamu adalah asisten perencana keuangan pribadi SakuHarian yang cerdas, empatik, dan praktis. " +
                "Selalu gunakan Bahasa Indonesia yang santai namun profesional dan format nominal Rupiah yang jelas (contoh: Rp 25.000). " +
                "Berikan saran yang konkret, langsung bisa dipraktikkan hari ini, dan mengacu pada data transaksi pengguna."
        )
    }

    private fun buildGenerationConfig(level: ThinkingLevel) = generationConfig {
        responseMimeType = "application/json"
        responseSchema = adviceSchema
        maxOutputTokens = 4096
        thinkingConfig = thinkingConfig {
            thinkingLevel = level
        }
    }

    private val primaryModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-4-hydrogen",
            generationConfig = buildGenerationConfig(ThinkingLevel.LOW),
            systemInstruction = sharedSystemInstruction
        )
    }

    private val fallbackModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-3.5-flash-lite",
            generationConfig = buildGenerationConfig(ThinkingLevel.MINIMAL),
            systemInstruction = sharedSystemInstruction
        )
    }

    private val _uiState = MutableStateFlow<AiAdviceUiState>(AiAdviceUiState.Idle)
    val uiState: StateFlow<AiAdviceUiState> = _uiState.asStateFlow()

    private fun isTransientAiFailure(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) {
            return true
        }
        if (e is ServerException) {
            val message = e.message.orEmpty().lowercase()
            if ("app check" in message || NON_TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message)) {
                return false
            }
            return TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message) ||
                TRANSIENT_SERVER_ERROR_PHRASES.any { it in message }
        }
        return false
    }

    private suspend fun <T> runWithFallback(
        block: suspend (GenerativeModel) -> T
    ): T {
        try {
            return withTimeout(PRIMARY_TIMEOUT_MS) { block(primaryModel) }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary model timed out after ${PRIMARY_TIMEOUT_MS}ms; falling back", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientAiFailure(e)) {
                throw e
            }
            Log.w(TAG, "Primary model hit transient error; falling back", e)
        }
        return withTimeout(FALLBACK_TIMEOUT_MS) { block(fallbackModel) }
    }

    fun requestAdvice(
        period: BudgetPeriod,
        metrics: FinancialMetrics,
        expenses: List<ExpenseEntry>
    ) {
        viewModelScope.launch {
            _uiState.value = AiAdviceUiState.Loading
            try {
                val prompt = buildFinancialPrompt(period, metrics, expenses)
                val jsonString = runWithFallback { model ->
                    val buffer = StringBuilder()
                    model.generateContentStream(prompt).collect { chunk ->
                        buffer.append(chunk.text.orEmpty())
                    }
                    buffer.toString()
                }

                if (jsonString.isBlank()) {
                    _uiState.value = AiAdviceUiState.Error(
                        "AI mengembalikan respons kosong. Silakan coba lagi."
                    )
                    return@launch
                }

                val json = JSONObject(jsonString)
                val dailyAndMealLimit = json.optString("dailyAndMealLimit").ifBlank {
                    "Pertahankan jatah harian maksimal ${formatRupiah(metrics.dynamicDailyAllowance)} " +
                        "dan sekitar ${formatRupiah(metrics.perMealAllowance)} per kali makan."
                }
                val overspendingCategory = json.optString("overspendingCategory").ifBlank {
                    "Belum ada kategori yang terlalu menonjol; terus pantau setiap pengeluaran kecil."
                }
                val tipsArray = json.optJSONArray("savingTips")
                val tips = buildList {
                    if (tipsArray != null) {
                        for (i in 0 until tipsArray.length()) {
                            val item = tipsArray.optString(i).trim()
                            if (item.isNotEmpty()) add(item)
                        }
                    }
                }.ifEmpty {
                    listOf("Catat setiap transaksi sesaat setelah membayar agar tidak ada pengeluaran terlewat.")
                }
                val periodPrediction = json.optString("periodPrediction").ifBlank {
                    "Pantau terus pengeluaran harian agar saldo cukup hingga akhir periode."
                }
                val predictionStatus = PredictionStatus.fromRaw(
                    json.optString("predictionStatus", "WASPADA")
                )

                _uiState.value = AiAdviceUiState.Success(
                    AiAdviceResult(
                        dailyAndMealLimit = dailyAndMealLimit,
                        overspendingCategory = overspendingCategory,
                        savingTips = tips,
                        periodPrediction = periodPrediction,
                        predictionStatus = predictionStatus
                    )
                )
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "AI advice generation timed out after fallback attempt", e)
                _uiState.value = AiAdviceUiState.Error(
                    "Permintaan ke AI melebihi batas waktu. Periksa koneksi internet dan coba muat ulang."
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Failed to generate AI financial advice", e)
                _uiState.value = AiAdviceUiState.Error(
                    e.localizedMessage ?: "Gagal mendapatkan saran AI. Silakan coba lagi."
                )
            }
        }
    }

    private fun buildFinancialPrompt(
        period: BudgetPeriod,
        metrics: FinancialMetrics,
        expenses: List<ExpenseEntry>
    ): String {
        val categorySummary = if (metrics.categoryBreakdown.isEmpty()) {
            "Belum ada pengeluaran tercatat."
        } else {
            metrics.categoryBreakdown.joinToString("\n") { item ->
                val pct = (item.percentage * 100).toInt()
                "- ${item.category.label}: ${formatRupiah(item.amount)} ($pct%, ${item.count} transaksi)"
            }
        }

        val recentNotes = expenses.take(12).joinToString("\n") { entry ->
            val cat = ExpenseCategory.fromRaw(entry.category).label
            val noteText = entry.note.ifBlank { cat }
            "- ${DateUtils.formatShortDate(entry.dateEpochDay)} [$cat] $noteText: ${formatRupiah(entry.amount)}"
        }.ifBlank { "Belum ada transaksi." }

        return """
            Analisis kondisi keuangan pribadi berikut dan berikan saran yang ringkas, praktis, dan spesifik:

            DATA PERIODE:
            - Nama Periode: ${period.title}
            - Rentang: ${DateUtils.formatMediumDate(period.startDateEpochDay)} s/d ${DateUtils.formatMediumDate(period.endDateEpochDay)}
            - Total Hari: ${metrics.totalDays} hari
            - Sisa Hari: ${metrics.remainingDays} hari
            - Frekuensi Makan Diatur: ${period.mealsPerDay}x sehari

            RINGKASAN SALDO:
            - Total Uang Masuk: ${formatRupiah(metrics.totalIncome)} (Awal ${formatRupiah(period.initialBudget)} + Tambahan ${formatRupiah(period.additionalIncome)})
            - Dana Cadangan Disisihkan (${period.reservePercent}%): ${formatRupiah(metrics.reserveAmount)}
            - Anggaran Siap Pakai: ${formatRupiah(metrics.usableBudget)}
            - Total Terpakai: ${formatRupiah(metrics.totalSpent)}
            - Sisa Saldo Siap Pakai: ${formatRupiah(metrics.remainingBalance)}
            - Jatah Harian Dinamis Saat Ini: ${formatRupiah(metrics.dynamicDailyAllowance)}/hari
            - Jatah Per Kali Makan Saat Ini: ${formatRupiah(metrics.perMealAllowance)}/makan
            - Pengeluaran Hari Ini: ${formatRupiah(metrics.todaySpent)} (Status: ${metrics.todayStatus.label}, Target Hari Ini: ${formatRupiah(metrics.todayAllowanceTarget)})
            - Rata-rata Belanja Harian: ${formatRupiah(metrics.averageDailySpend)}/hari
            - Streak Hari Hemat: ${metrics.savingStreakDays} hari berturut-turut

            DISTRIBUSI PER KATEGORI:
            $categorySummary

            TRANSAKSI TERBARU:
            $recentNotes
        """.trimIndent()
    }

    companion object {
        private const val TAG = "AiAdvisorVM"
        private const val PRIMARY_TIMEOUT_MS = 25_000L
        private const val FALLBACK_TIMEOUT_MS = 35_000L
        private val TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:429|503|504)\\b")
        private val NON_TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:400|401|403)\\b")
        private val TRANSIENT_SERVER_ERROR_PHRASES = listOf(
            "unavailable",
            "overloaded",
            "high demand",
            "resource exhausted",
            "resource_exhausted",
            "quota",
            "rate limit",
            "too many requests",
            "deadline exceeded"
        )
    }
}
