package com.example.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Clear
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.data.BudgetPeriod
import com.example.data.ExpenseCategory
import com.example.data.FinancialMetrics
import com.example.ui.components.CategoryQuickChipRow
import com.example.ui.components.DateSelectorButton
import com.example.ui.components.SingleDatePickerModal
import com.example.ui.theme.EmeraldPrimary
import com.example.util.DateUtils
import com.example.util.formatPlainDigitsWithDots
import com.example.util.formatRupiah

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun RecordExpenseScreen(
    activePeriod: BudgetPeriod?,
    metrics: FinancialMetrics,
    isSaving: Boolean,
    onSetupPeriodClick: () -> Unit,
    onSaveExpense: (
        periodId: String,
        amount: Long,
        note: String,
        category: ExpenseCategory,
        dateEpochDay: Long,
        onComplete: () -> Unit
    ) -> Unit
) {
    Box(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        if (activePeriod == null) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 520.dp)
                    .padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                Text(
                    text = "Belum Ada Periode Aktif",
                    style = MaterialTheme.typography.headlineSmall,
                    textAlign = TextAlign.Center
                )
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = "Buat periode anggaran terlebih dahulu sebelum mencatat pengeluaran.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center
                )
                Spacer(modifier = Modifier.height(20.dp))
                Button(
                    onClick = onSetupPeriodClick,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(54.dp)
                ) {
                    Icon(Icons.Rounded.Tune, contentDescription = null)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Setup Periode Sekarang")
                }
            }
            return
        }

        val today = remember { DateUtils.todayEpochDay() }
        var amountDigits by remember { mutableStateOf("") }
        var note by remember { mutableStateOf("") }
        var selectedCategory by remember { mutableStateOf<ExpenseCategory?>(ExpenseCategory.MAKAN) }
        var dateEpochDay by remember { mutableLongStateOf(today) }
        var showDatePicker by remember { mutableStateOf(false) }
        var validationError by remember { mutableStateOf<String?>(null) }

        val parsedAmount = amountDigits.toLongOrNull() ?: 0L
        val isTodaySelected = dateEpochDay == today
        val projectedTodaySpent = if (isTodaySelected) metrics.todaySpent + parsedAmount else metrics.todaySpent
        val willExceedToday = isTodaySelected && parsedAmount > 0L && projectedTodaySpent > metrics.todayAllowanceTarget

        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 600.dp)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Column {
                Text(
                    text = "Catat Pengeluaran",
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "Cepat, singkat, dan langsung memperbarui jatah harianmu.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            // Minimalist amount card
            Card(
                shape = RoundedCornerShape(22.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    OutlinedTextField(
                        value = formatPlainDigitsWithDots(amountDigits),
                        onValueChange = { raw ->
                            amountDigits = raw.filter { it.isDigit() }.take(12)
                            validationError = null
                        },
                        label = { Text("Nominal Pengeluaran") },
                        prefix = {
                            Text(
                                text = "Rp ",
                                style = MaterialTheme.typography.headlineSmall,
                                fontWeight = FontWeight.Bold
                            )
                        },
                        placeholder = { Text("25.000") },
                        trailingIcon = {
                            if (amountDigits.isNotEmpty()) {
                                IconButton(onClick = { amountDigits = "" }) {
                                    Icon(Icons.Rounded.Clear, contentDescription = "Hapus nominal")
                                }
                            }
                        },
                        textStyle = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("expense_amount_input")
                    )

                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        listOf(
                            10_000L to "+10 rb",
                            15_000L to "+15 rb",
                            25_000L to "+25 rb",
                            50_000L to "+50 rb",
                            100_000L to "+100 rb"
                        ).forEach { (delta, label) ->
                            Surface(
                                shape = RoundedCornerShape(100.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(100.dp))
                                    .clickable {
                                        val next = (parsedAmount + delta).coerceAtMost(1_000_000_000_000L)
                                        amountDigits = next.toString()
                                        validationError = null
                                    }
                            ) {
                                Text(
                                    text = label,
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
                                )
                            }
                        }
                    }

                    OutlinedTextField(
                        value = note,
                        onValueChange = { note = it.take(150) },
                        label = { Text("Catatan Singkat") },
                        placeholder = { Text("Contoh: makan siang warteg") },
                        singleLine = true,
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("expense_note_input")
                    )
                }
            }

            // Optional Category Chips
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "Kategori (Opsional)",
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                CategoryQuickChipRow(
                    selectedCategory = selectedCategory,
                    onSelectCategory = { selectedCategory = it },
                    allowDeselect = true
                )
            }

            // Date selector
            DateSelectorButton(
                label = "Tanggal Pengeluaran",
                value = if (dateEpochDay == today) {
                    "Hari Ini • ${DateUtils.formatMediumDate(dateEpochDay)}"
                } else {
                    DateUtils.formatMediumDate(dateEpochDay)
                },
                onClick = { showDatePicker = true },
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("expense_date_button")
            )

            // Impact preview banner
            if (isTodaySelected && parsedAmount > 0L) {
                val remainingTodayAfter = (metrics.todayAllowanceTarget - projectedTodaySpent)
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = if (willExceedToday) {
                        MaterialTheme.colorScheme.errorContainer
                    } else {
                        MaterialTheme.colorScheme.secondaryContainer
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = if (willExceedToday) Icons.Rounded.WarningAmber else Icons.Rounded.CheckCircle,
                            contentDescription = null,
                            tint = if (willExceedToday) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.secondary,
                            modifier = Modifier.size(22.dp)
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Text(
                            text = if (willExceedToday) {
                                "Pengeluaran ini membuat total hari ini (${formatRupiah(projectedTodaySpent)}) melewati jatah harian (${formatRupiah(metrics.todayAllowanceTarget)})."
                            } else {
                                "Sisa batas aman hari ini setelah transaksi: ${formatRupiah(remainingTodayAfter.coerceAtLeast(0L))}."
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = if (willExceedToday) MaterialTheme.colorScheme.onErrorContainer else MaterialTheme.colorScheme.onSecondaryContainer
                        )
                    }
                }
            }

            if (validationError != null) {
                Text(
                    text = validationError.orEmpty(),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error
                )
            }

            Spacer(modifier = Modifier.height(4.dp))

            Button(
                onClick = {
                    if (parsedAmount <= 0L) {
                        validationError = "Masukkan nominal pengeluaran lebih dari Rp 0."
                    } else {
                        val finalCategory = selectedCategory ?: ExpenseCategory.LAINNYA
                        onSaveExpense(
                            activePeriod.id,
                            parsedAmount,
                            note.trim(),
                            finalCategory,
                            dateEpochDay
                        ) {
                            amountDigits = ""
                            note = ""
                            dateEpochDay = DateUtils.todayEpochDay()
                        }
                    }
                },
                enabled = !isSaving,
                shape = RoundedCornerShape(18.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = EmeraldPrimary,
                    contentColor = Color.White
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(58.dp)
                    .testTag("save_expense_button")
            ) {
                Text(
                    text = if (isSaving) "Menyimpan..." else "Simpan Pengeluaran",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
            }

            Spacer(modifier = Modifier.height(12.dp))
        }

        if (showDatePicker) {
            SingleDatePickerModal(
                initialEpochDay = dateEpochDay,
                onDateSelected = {
                    dateEpochDay = it
                    showDatePicker = false
                },
                onDismiss = { showDatePicker = false }
            )
        }
    }
}
