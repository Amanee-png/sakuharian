package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.FileDownload
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.SettingsBrightness
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.data.BudgetPeriod
import com.example.data.ExpenseCategory
import com.example.data.ExpenseEntry
import com.example.ui.theme.ThemeMode
import com.example.util.DateUtils
import com.example.util.formatPlainDigitsWithDots
import com.example.util.formatRupiah

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun PeriodSetupSheet(
    editingPeriod: BudgetPeriod?,
    isSaving: Boolean,
    onDismiss: () -> Unit,
    onSubmit: (
        title: String,
        initialBudget: Long,
        reservePercent: Int,
        mealsPerDay: Int,
        startEpochDay: Long,
        endEpochDay: Long
    ) -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val today = remember { DateUtils.todayEpochDay() }

    var title by remember(editingPeriod) {
        mutableStateOf(editingPeriod?.title ?: "")
    }
    var budgetDigits by remember(editingPeriod) {
        mutableStateOf(editingPeriod?.initialBudget?.toString() ?: "")
    }
    var reservePercent by remember(editingPeriod) {
        mutableIntStateOf(editingPeriod?.reservePercent ?: 10)
    }
    var mealsPerDay by remember(editingPeriod) {
        mutableIntStateOf(editingPeriod?.mealsPerDay ?: 3)
    }
    var startEpochDay by remember(editingPeriod) {
        mutableLongStateOf(editingPeriod?.startDateEpochDay ?: today)
    }
    var endEpochDay by remember(editingPeriod) {
        mutableLongStateOf(editingPeriod?.endDateEpochDay ?: (today + 29))
    }
    var showStartPicker by remember { mutableStateOf(false) }
    var showEndPicker by remember { mutableStateOf(false) }
    var validationError by remember { mutableStateOf<String?>(null) }

    val parsedBudget = budgetDigits.toLongOrNull() ?: 0L
    val totalDays = (endEpochDay - startEpochDay + 1L).coerceAtLeast(1L)
    val reserveAmount = (parsedBudget * reservePercent) / 100L
    val usableBudget = (parsedBudget - reserveAmount).coerceAtLeast(0L)
    val estDaily = if (totalDays > 0) usableBudget / totalDays else 0L
    val estMeal = if (mealsPerDay > 0) estDaily / mealsPerDay else 0L

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Text(
                text = if (editingPeriod == null) "Setup Periode Anggaran" else "Ubah Pengaturan Periode",
                style = MaterialTheme.typography.headlineSmall,
                color = MaterialTheme.colorScheme.onSurface
            )

            OutlinedTextField(
                value = title,
                onValueChange = { title = it.take(80) },
                label = { Text("Nama Periode (opsional)") },
                placeholder = { Text("Contoh: Anggaran Bulan Ini") },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("period_title_input")
            )

            Column {
                OutlinedTextField(
                    value = formatPlainDigitsWithDots(budgetDigits),
                    onValueChange = { raw ->
                        budgetDigits = raw.filter { it.isDigit() }.take(12)
                        validationError = null
                    },
                    label = { Text("Total Uang Masuk") },
                    prefix = { Text("Rp ") },
                    placeholder = { Text("1.500.000") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("period_budget_input")
                )
                Spacer(modifier = Modifier.height(8.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    listOf(
                        500_000L to "500 rb",
                        1_000_000L to "1 jt",
                        2_000_000L to "2 jt",
                        3_000_000L to "3 jt",
                        5_000_000L to "5 jt"
                    ).forEach { (preset, label) ->
                        Surface(
                            shape = RoundedCornerShape(100.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant,
                            modifier = Modifier
                                .clip(RoundedCornerShape(100.dp))
                                .clickable {
                                    budgetDigits = preset.toString()
                                    validationError = null
                                }
                        ) {
                            Text(
                                text = label,
                                style = MaterialTheme.typography.labelMedium,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                            )
                        }
                    }
                }
            }

            // Date range row
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                DateSelectorButton(
                    label = "Tanggal Mulai",
                    value = DateUtils.formatMediumDate(startEpochDay),
                    onClick = { showStartPicker = true },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("period_start_date_button")
                )
                DateSelectorButton(
                    label = "Tanggal Akhir",
                    value = DateUtils.formatMediumDate(endEpochDay),
                    onClick = { showEndPicker = true },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("period_end_date_button")
                )
            }

            // Quick duration presets
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                listOf(7L to "7 Hari", 14L to "14 Hari", 30L to "30 Hari").forEach { (days, label) ->
                    Surface(
                        shape = RoundedCornerShape(100.dp),
                        color = if (totalDays == days) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant,
                        modifier = Modifier
                            .clip(RoundedCornerShape(100.dp))
                            .clickable {
                                endEpochDay = startEpochDay + days - 1L
                            }
                    ) {
                        Text(
                            text = label,
                            style = MaterialTheme.typography.labelMedium,
                            color = if (totalDays == days) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                        )
                    }
                }
            }

            // Reserve fund %
            Column {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "Dana Cadangan (Opsional)",
                        style = MaterialTheme.typography.titleSmall
                    )
                    Text(
                        text = "$reservePercent% (${formatRupiah(reserveAmount)})",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.secondary
                    )
                }
                Slider(
                    value = reservePercent.toFloat(),
                    onValueChange = { reservePercent = it.toInt().coerceIn(0, 50) },
                    valueRange = 0f..50f,
                    steps = 9
                )
            }

            // Meals per day
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = "Frekuensi Makan per Hari",
                        style = MaterialTheme.typography.titleSmall
                    )
                    Text(
                        text = "Untuk menghitung jatah per kali makan",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(
                        onClick = { if (mealsPerDay > 1) mealsPerDay-- },
                        enabled = mealsPerDay > 1
                    ) {
                        Icon(Icons.Rounded.Remove, contentDescription = "Kurangi frekuensi makan")
                    }
                    Text(
                        text = "${mealsPerDay}x",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 6.dp)
                    )
                    IconButton(
                        onClick = { if (mealsPerDay < 6) mealsPerDay++ },
                        enabled = mealsPerDay < 6
                    ) {
                        Icon(Icons.Rounded.Add, contentDescription = "Tambah frekuensi makan")
                    }
                }
            }

            // Summary preview card
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = "Ringkasan Periode ($totalDays Hari)",
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                    SummaryRow("Anggaran Siap Pakai", formatRupiah(usableBudget))
                    SummaryRow("Estimasi Jatah Harian", formatRupiah(estDaily))
                    SummaryRow("Estimasi Jatah Makan (${mealsPerDay}x)", formatRupiah(estMeal))
                }
            }

            if (validationError != null) {
                Text(
                    text = validationError.orEmpty(),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error
                )
            }

            Button(
                onClick = {
                    when {
                        parsedBudget <= 0L -> validationError = "Masukkan nominal uang masuk lebih dari Rp 0."
                        endEpochDay < startEpochDay -> validationError = "Tanggal akhir tidak boleh sebelum tanggal mulai."
                        else -> {
                            val finalTitle = title.trim().ifBlank {
                                DateUtils.defaultPeriodTitle(startEpochDay, endEpochDay)
                            }
                            onSubmit(
                                finalTitle,
                                parsedBudget,
                                reservePercent,
                                mealsPerDay,
                                startEpochDay,
                                endEpochDay
                            )
                        }
                    }
                },
                enabled = !isSaving,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(54.dp)
                    .testTag("save_period_button")
            ) {
                Text(
                    text = if (isSaving) "Menyimpan..." else if (editingPeriod == null) "Mulai Periode Anggaran" else "Simpan Perubahan",
                    style = MaterialTheme.typography.titleMedium
                )
            }
        }
    }

    if (showStartPicker) {
        SingleDatePickerModal(
            initialEpochDay = startEpochDay,
            onDateSelected = { chosen ->
                startEpochDay = chosen
                if (endEpochDay < chosen) endEpochDay = chosen
                showStartPicker = false
            },
            onDismiss = { showStartPicker = false }
        )
    }

    if (showEndPicker) {
        SingleDatePickerModal(
            initialEpochDay = endEpochDay,
            onDateSelected = { chosen ->
                if (chosen >= startEpochDay) {
                    endEpochDay = chosen
                    validationError = null
                } else {
                    validationError = "Tanggal akhir harus setelah tanggal mulai."
                }
                showEndPicker = false
            },
            onDismiss = { showEndPicker = false }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AddIncomeSheet(
    isSaving: Boolean,
    onDismiss: () -> Unit,
    onSubmit: (amount: Long, note: String, dateEpochDay: Long) -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var amountDigits by remember { mutableStateOf("") }
    var note by remember { mutableStateOf("") }
    var dateEpochDay by remember { mutableLongStateOf(DateUtils.todayEpochDay()) }
    var showDatePicker by remember { mutableStateOf(false) }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Text(
                text = "Tambah Pemasukan Tengah Periode",
                style = MaterialTheme.typography.headlineSmall
            )
            Text(
                text = "Saldo tambahan otomatis memperbesar sisa anggaran dan jatah harianmu.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            OutlinedTextField(
                value = formatPlainDigitsWithDots(amountDigits),
                onValueChange = { raw ->
                    amountDigits = raw.filter { it.isDigit() }.take(12)
                    errorMsg = null
                },
                label = { Text("Nominal Pemasukan") },
                prefix = { Text("Rp ") },
                placeholder = { Text("250.000") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("income_amount_input")
            )

            OutlinedTextField(
                value = note,
                onValueChange = { note = it.take(150) },
                label = { Text("Catatan Singkat") },
                placeholder = { Text("Contoh: Bonus proyek atau kiriman") },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("income_note_input")
            )

            DateSelectorButton(
                label = "Tanggal Pemasukan",
                value = DateUtils.formatMediumDate(dateEpochDay),
                onClick = { showDatePicker = true },
                modifier = Modifier.fillMaxWidth()
            )

            if (errorMsg != null) {
                Text(
                    text = errorMsg.orEmpty(),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error
                )
            }

            Button(
                onClick = {
                    val amt = amountDigits.toLongOrNull() ?: 0L
                    if (amt <= 0L) {
                        errorMsg = "Nominal pemasukan harus lebih dari Rp 0."
                    } else {
                        onSubmit(amt, note.trim().ifBlank { "Pemasukan tambahan" }, dateEpochDay)
                    }
                },
                enabled = !isSaving,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(54.dp)
                    .testTag("save_income_button")
            ) {
                Text(if (isSaving) "Menyimpan..." else "Tambahkan ke Saldo")
            }
        }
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

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EditExpenseSheet(
    expense: ExpenseEntry,
    isSaving: Boolean,
    onDismiss: () -> Unit,
    onSubmit: (amount: Long, note: String, category: ExpenseCategory, dateEpochDay: Long) -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var amountDigits by remember(expense) { mutableStateOf(expense.amount.toString()) }
    var note by remember(expense) { mutableStateOf(expense.note) }
    var category by remember(expense) { mutableStateOf(ExpenseCategory.fromRaw(expense.category)) }
    var dateEpochDay by remember(expense) { mutableLongStateOf(expense.dateEpochDay) }
    var showDatePicker by remember { mutableStateOf(false) }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Text(
                text = "Edit Pengeluaran",
                style = MaterialTheme.typography.headlineSmall
            )

            OutlinedTextField(
                value = formatPlainDigitsWithDots(amountDigits),
                onValueChange = { raw ->
                    amountDigits = raw.filter { it.isDigit() }.take(12)
                    errorMsg = null
                },
                label = { Text("Nominal") },
                prefix = { Text("Rp ") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth()
            )

            OutlinedTextField(
                value = note,
                onValueChange = { note = it.take(150) },
                label = { Text("Catatan") },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth()
            )

            CategoryQuickChipRow(
                selectedCategory = category,
                onSelectCategory = { picked -> category = picked ?: ExpenseCategory.LAINNYA },
                allowDeselect = false
            )

            DateSelectorButton(
                label = "Tanggal",
                value = DateUtils.formatMediumDate(dateEpochDay),
                onClick = { showDatePicker = true },
                modifier = Modifier.fillMaxWidth()
            )

            if (errorMsg != null) {
                Text(
                    text = errorMsg.orEmpty(),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error
                )
            }

            Button(
                onClick = {
                    val amt = amountDigits.toLongOrNull() ?: 0L
                    if (amt <= 0L) {
                        errorMsg = "Nominal harus lebih dari Rp 0."
                    } else {
                        onSubmit(amt, note.trim(), category, dateEpochDay)
                    }
                },
                enabled = !isSaving,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(54.dp)
            ) {
                Text(if (isSaving) "Menyimpan..." else "Simpan Perubahan")
            }
        }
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

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsAndExportSheet(
    userEmail: String?,
    userName: String?,
    themeMode: ThemeMode,
    periods: List<BudgetPeriod>,
    activePeriod: BudgetPeriod?,
    onSelectThemeMode: (ThemeMode) -> Unit,
    onSelectPeriod: (String) -> Unit,
    onCreateNewPeriod: () -> Unit,
    onExportCsv: () -> Unit,
    onSignOut: () -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Text(
                text = "Pengaturan & Akun",
                style = MaterialTheme.typography.headlineSmall
            )

            // Account card
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(42.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.primary),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = (userName?.firstOrNull() ?: userEmail?.firstOrNull() ?: 'S').uppercase(),
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onPrimary
                        )
                    }
                    Spacer(modifier = Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = userName?.ifBlank { "Pengguna SakuHarian" } ?: "Pengguna SakuHarian",
                            style = MaterialTheme.typography.titleSmall
                        )
                        Text(
                            text = userEmail ?: "Tersinkronisasi dengan Google",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            // Theme selector
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "Tema Tampilan",
                    style = MaterialTheme.typography.titleSmall
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    ThemeOptionChip(
                        label = "Sistem",
                        icon = Icons.Rounded.SettingsBrightness,
                        selected = themeMode == ThemeMode.SYSTEM,
                        onClick = { onSelectThemeMode(ThemeMode.SYSTEM) },
                        modifier = Modifier.weight(1f).testTag("theme_system")
                    )
                    ThemeOptionChip(
                        label = "Terang",
                        icon = Icons.Rounded.LightMode,
                        selected = themeMode == ThemeMode.LIGHT,
                        onClick = { onSelectThemeMode(ThemeMode.LIGHT) },
                        modifier = Modifier.weight(1f).testTag("theme_light")
                    )
                    ThemeOptionChip(
                        label = "Gelap",
                        icon = Icons.Rounded.DarkMode,
                        selected = themeMode == ThemeMode.DARK,
                        onClick = { onSelectThemeMode(ThemeMode.DARK) },
                        modifier = Modifier.weight(1f).testTag("theme_dark")
                    )
                }
            }

            // Periods switcher
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Periode Anggaran",
                        style = MaterialTheme.typography.titleSmall
                    )
                    TextButton(onClick = onCreateNewPeriod) {
                        Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Periode Baru")
                    }
                }
                periods.forEach { period ->
                    val isSelected = period.id == activePeriod?.id
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = if (isSelected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .clickable { onSelectPeriod(period.id) }
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = period.title,
                                    style = MaterialTheme.typography.titleSmall,
                                    color = if (isSelected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = "${DateUtils.formatShortDate(period.startDateEpochDay)} – ${DateUtils.formatMediumDate(period.endDateEpochDay)}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = if (isSelected) MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.78f) else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            if (isSelected) {
                                Icon(
                                    imageVector = Icons.Rounded.Check,
                                    contentDescription = "Aktif",
                                    tint = MaterialTheme.colorScheme.onPrimaryContainer
                                )
                            }
                        }
                    }
                }
            }

            HorizontalDivider()

            if (activePeriod != null) {
                OutlinedButton(
                    onClick = onExportCsv,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp)
                        .testTag("export_csv_button")
                ) {
                    Icon(Icons.Rounded.FileDownload, contentDescription = null)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Ekspor Laporan ke CSV")
                }
            }

            Button(
                onClick = onSignOut,
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.errorContainer,
                    contentColor = MaterialTheme.colorScheme.onErrorContainer
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp)
                    .testTag("sign_out_button")
            ) {
                Icon(Icons.AutoMirrored.Rounded.Logout, contentDescription = null)
                Spacer(modifier = Modifier.width(8.dp))
                Text("Keluar dari Akun")
            }
        }
    }
}

@Composable
private fun ThemeOptionChip(
    label: String,
    icon: ImageVector,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant,
        modifier = modifier
            .height(48.dp)
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(16.dp)
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
fun DateSelectorButton(
    label: String,
    value: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
        border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = Icons.Rounded.CalendarMonth,
                contentDescription = label,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(20.dp)
            )
            Spacer(modifier = Modifier.width(10.dp))
            Column {
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = value,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Medium,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
        }
    }
}

@Composable
private fun SummaryRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f)
        )
        Text(
            text = value,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onPrimaryContainer
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SingleDatePickerModal(
    initialEpochDay: Long,
    onDateSelected: (Long) -> Unit,
    onDismiss: () -> Unit
) {
    val state = rememberDatePickerState(
        initialSelectedDateMillis = DateUtils.epochDayToUtcMillis(initialEpochDay)
    )
    DatePickerDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton(
                onClick = {
                    val millis = state.selectedDateMillis
                    if (millis != null) {
                        onDateSelected(DateUtils.millisToEpochDay(millis))
                    } else {
                        onDismiss()
                    }
                }
            ) {
                Text("Pilih")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Batal")
            }
        }
    ) {
        DatePicker(state = state)
    }
}
