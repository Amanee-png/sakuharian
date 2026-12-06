package com.example.ui.screens

import android.app.Application
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ReceiptLong
import androidx.compose.material.icons.automirrored.rounded.ReceiptLong
import androidx.compose.material.icons.outlined.AddCircleOutline
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.rounded.AddCircle
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.credentials.CredentialManager
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.R
import com.example.data.BudgetPeriod
import com.example.data.ExpenseEntry
import com.example.data.FinanceRepository
import com.example.data.UiState
import com.example.data.signOutUser
import com.example.ui.components.AddIncomeSheet
import com.example.ui.components.EditExpenseSheet
import com.example.ui.components.PeriodSetupSheet
import com.example.ui.components.SettingsAndExportSheet
import com.example.ui.theme.ThemeMode
import com.example.ui.viewmodel.AiAdvisorViewModel
import com.example.ui.viewmodel.FinanceDashboardState
import com.example.ui.viewmodel.FinanceViewModel
import com.example.util.DateUtils
import com.example.util.buildCsvReport
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.firestore.FirebaseFirestore

enum class AppTab(
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val testTag: String
) {
    BERANDA("Beranda", Icons.Rounded.Home, Icons.Outlined.Home, "nav_beranda"),
    CATAT("Catat", Icons.Rounded.AddCircle, Icons.Outlined.AddCircleOutline, "nav_catat"),
    RIWAYAT("Riwayat", Icons.AutoMirrored.Rounded.ReceiptLong, Icons.AutoMirrored.Outlined.ReceiptLong, "nav_riwayat"),
    SARAN_AI("Saran AI", Icons.Rounded.AutoAwesome, Icons.Outlined.AutoAwesome, "nav_saran_ai")
}

@Composable
fun MainShell(
    currentUser: FirebaseUser,
    themeMode: ThemeMode,
    onSelectThemeMode: (ThemeMode) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }

    val financeViewModel: FinanceViewModel = viewModel(
        key = currentUser.uid,
        factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[APPLICATION_KEY])
                val dbId = app.getString(R.string.firestore_database_id)
                val db = FirebaseFirestore.getInstance(dbId)
                FinanceViewModel(
                    repository = FinanceRepository(db),
                    currentUserId = currentUser.uid
                )
            }
        }
    )

    val aiViewModel: AiAdvisorViewModel = viewModel(
        key = "ai_${currentUser.uid}",
        factory = viewModelFactory {
            initializer { AiAdvisorViewModel() }
        }
    )

    val uiState by financeViewModel.uiState.collectAsStateWithLifecycle()
    val isMutating by financeViewModel.isMutating.collectAsStateWithLifecycle()
    val snackbarMessage by financeViewModel.snackbarMessage.collectAsStateWithLifecycle()
    val filterCategory by financeViewModel.historyFilterCategory.collectAsStateWithLifecycle()
    val searchQuery by financeViewModel.historySearchQuery.collectAsStateWithLifecycle()
    val aiState by aiViewModel.uiState.collectAsStateWithLifecycle()

    val snackbarHostState = remember { SnackbarHostState() }
    var currentTab by remember { mutableStateOf(AppTab.BERANDA) }

    var showPeriodSheet by remember { mutableStateOf(false) }
    var editingPeriod by remember { mutableStateOf<BudgetPeriod?>(null) }
    var showAddIncomeSheet by remember { mutableStateOf(false) }
    var editingExpense by remember { mutableStateOf<ExpenseEntry?>(null) }
    var showSettingsSheet by remember { mutableStateOf(false) }

    val dashboardData = (uiState as? UiState.Success<FinanceDashboardState>)?.data
    val activePeriod = dashboardData?.activePeriod

    val csvLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("text/csv")
    ) { uri ->
        if (uri != null && activePeriod != null) {
            try {
                val csv = buildCsvReport(
                    period = activePeriod,
                    metrics = dashboardData.metrics,
                    expenses = dashboardData.expenses,
                    incomes = dashboardData.incomes
                )
                context.contentResolver.openOutputStream(uri)?.use { stream ->
                    stream.write(byteArrayOf(0xEF.toByte(), 0xBB.toByte(), 0xBF.toByte()))
                    stream.write(csv.toByteArray(Charsets.UTF_8))
                }
                financeViewModel.showMessage("Laporan CSV berhasil diekspor")
            } catch (e: Exception) {
                Toast.makeText(
                    context,
                    e.localizedMessage ?: "Gagal mengekspor CSV",
                    Toast.LENGTH_SHORT
                ).show()
            }
        }
    }

    LaunchedEffect(snackbarMessage) {
        val msg = snackbarMessage
        if (msg != null) {
            snackbarHostState.showSnackbar(msg)
            financeViewModel.clearSnackbar()
        }
    }

    BackHandler(enabled = currentTab != AppTab.BERANDA) {
        currentTab = AppTab.BERANDA
    }

    Scaffold(
        contentWindowInsets = WindowInsets.safeDrawing,
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
        bottomBar = {
            NavigationBar(
                windowInsets = WindowInsets.navigationBars,
                containerColor = MaterialTheme.colorScheme.surface
            ) {
                AppTab.entries.forEach { tab ->
                    val selected = currentTab == tab
                    NavigationBarItem(
                        selected = selected,
                        onClick = { currentTab = tab },
                        icon = {
                            Icon(
                                imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                contentDescription = tab.label
                            )
                        },
                        label = { Text(tab.label) },
                        modifier = Modifier.testTag(tab.testTag)
                    )
                }
            }
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            Crossfade(
                targetState = currentTab,
                animationSpec = tween(durationMillis = 220),
                label = "tab_crossfade"
            ) { tab ->
                when (tab) {
                    AppTab.BERANDA -> {
                        DashboardScreen(
                            state = uiState,
                            onSetupNewPeriod = {
                                editingPeriod = null
                                showPeriodSheet = true
                            },
                            onEditActivePeriod = {
                                editingPeriod = activePeriod
                                showPeriodSheet = true
                            },
                            onAddIncomeClick = { showAddIncomeSheet = true },
                            onOpenSettings = { showSettingsSheet = true },
                            onQuickRecordExpense = { currentTab = AppTab.CATAT }
                        )
                    }

                    AppTab.CATAT -> {
                        RecordExpenseScreen(
                            activePeriod = activePeriod,
                            metrics = dashboardData?.metrics ?: com.example.data.FinancialMetrics(),
                            isSaving = isMutating,
                            onSetupPeriodClick = {
                                editingPeriod = null
                                showPeriodSheet = true
                            },
                            onSaveExpense = { periodId, amount, note, category, dateEpochDay, onComplete ->
                                financeViewModel.addExpense(
                                    periodId = periodId,
                                    amount = amount,
                                    note = note,
                                    category = category,
                                    dateEpochDay = dateEpochDay
                                ) {
                                    onComplete()
                                    currentTab = AppTab.BERANDA
                                }
                            }
                        )
                    }

                    AppTab.RIWAYAT -> {
                        HistoryScreen(
                            activePeriod = activePeriod,
                            metrics = dashboardData?.metrics ?: com.example.data.FinancialMetrics(),
                            incomes = dashboardData?.incomes.orEmpty(),
                            filterCategory = filterCategory,
                            searchQuery = searchQuery,
                            onFilterCategoryChange = financeViewModel::setHistoryFilterCategory,
                            onSearchQueryChange = financeViewModel::setHistorySearchQuery,
                            onEditExpense = { editingExpense = it },
                            onDeleteExpense = financeViewModel::deleteExpense,
                            onDeleteIncome = financeViewModel::deleteIncomeTopUp
                        )
                    }

                    AppTab.SARAN_AI -> {
                        AiAdvisorScreen(
                            activePeriod = activePeriod,
                            metrics = dashboardData?.metrics ?: com.example.data.FinancialMetrics(),
                            expenses = dashboardData?.expenses.orEmpty(),
                            aiState = aiState,
                            onRequestAdvice = aiViewModel::requestAdvice,
                            onSetupPeriodClick = {
                                editingPeriod = null
                                showPeriodSheet = true
                            }
                        )
                    }
                }
            }
        }
    }

    if (showPeriodSheet) {
        PeriodSetupSheet(
            editingPeriod = editingPeriod,
            isSaving = isMutating,
            onDismiss = { showPeriodSheet = false },
            onSubmit = { title, initialBudget, reservePercent, mealsPerDay, startEpochDay, endEpochDay ->
                val target = editingPeriod
                if (target == null) {
                    val existingIds = dashboardData?.periods?.map { it.id }.orEmpty()
                    financeViewModel.createPeriod(
                        title = title,
                        initialBudget = initialBudget,
                        reservePercent = reservePercent,
                        mealsPerDay = mealsPerDay,
                        startDateEpochDay = startEpochDay,
                        endDateEpochDay = endEpochDay,
                        existingPeriodIds = existingIds
                    ) {
                        showPeriodSheet = false
                    }
                } else {
                    financeViewModel.updatePeriod(
                        periodId = target.id,
                        title = title,
                        initialBudget = initialBudget,
                        reservePercent = reservePercent,
                        mealsPerDay = mealsPerDay,
                        startDateEpochDay = startEpochDay,
                        endDateEpochDay = endEpochDay
                    ) {
                        showPeriodSheet = false
                    }
                }
            }
        )
    }

    if (showAddIncomeSheet && activePeriod != null) {
        AddIncomeSheet(
            isSaving = isMutating,
            onDismiss = { showAddIncomeSheet = false },
            onSubmit = { amount, note, dateEpochDay ->
                financeViewModel.addIncomeTopUp(
                    periodId = activePeriod.id,
                    amount = amount,
                    note = note,
                    dateEpochDay = dateEpochDay
                ) {
                    showAddIncomeSheet = false
                }
            }
        )
    }

    editingExpense?.let { expenseTarget ->
        if (activePeriod != null) {
            EditExpenseSheet(
                expense = expenseTarget,
                isSaving = isMutating,
                onDismiss = { editingExpense = null },
                onSubmit = { amount, note, category, dateEpochDay ->
                    financeViewModel.updateExpense(
                        periodId = activePeriod.id,
                        expenseId = expenseTarget.id,
                        amount = amount,
                        note = note,
                        category = category,
                        dateEpochDay = dateEpochDay
                    ) {
                        editingExpense = null
                    }
                }
            )
        }
    }

    if (showSettingsSheet) {
        SettingsAndExportSheet(
            userEmail = currentUser.email,
            userName = currentUser.displayName,
            themeMode = themeMode,
            periods = dashboardData?.periods.orEmpty(),
            activePeriod = activePeriod,
            onSelectThemeMode = onSelectThemeMode,
            onSelectPeriod = { chosenId ->
                val allIds = dashboardData?.periods?.map { it.id }.orEmpty()
                financeViewModel.selectPeriod(chosenId, allIds)
                showSettingsSheet = false
            },
            onCreateNewPeriod = {
                showSettingsSheet = false
                editingPeriod = null
                showPeriodSheet = true
            },
            onExportCsv = {
                showSettingsSheet = false
                val fileName = "sakuharian_${DateUtils.formatIsoDate(DateUtils.todayEpochDay())}.csv"
                csvLauncher.launch(fileName)
            },
            onSignOut = {
                showSettingsSheet = false
                signOutUser(
                    credentialManager = credentialManager,
                    scope = scope
                )
            },
            onDismiss = { showSettingsSheet = false }
        )
    }
}
