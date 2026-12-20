package com.myexpenz.app.ui.state

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.myexpenz.app.MyExpenzApp
import com.myexpenz.app.data.prefs.AppPreferences
import com.myexpenz.app.domain.model.BudgetProgress
import com.myexpenz.app.domain.model.BudgetRule
import com.myexpenz.app.domain.model.ExpenseCategory
import com.myexpenz.app.domain.model.MoneyTransaction
import com.myexpenz.app.domain.model.PaymentSource
import com.myexpenz.app.domain.model.PaymentSourceStatus
import com.myexpenz.app.domain.model.PermissionState
import com.myexpenz.app.domain.model.SourceAvailabilityState
import com.myexpenz.app.domain.model.TrackingSnapshot
import com.myexpenz.app.domain.model.TransactionDirection
import com.myexpenz.app.domain.model.TransactionStatus
import com.myexpenz.app.domain.util.AnalyticsCalculator
import com.myexpenz.app.domain.util.CsvExporter
import com.myexpenz.app.domain.util.FinancialSummary
import com.myexpenz.app.service.NotificationPermissionHelper
import com.myexpenz.app.ui.theme.ThemePreference
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId

data class MainUiState(
    val isReady: Boolean = false,
    val preferences: AppPreferences = AppPreferences(),
    val tracking: TrackingSnapshot = TrackingSnapshot(
        permissionState = PermissionState.NOT_REQUESTED,
        isSystemAccessGranted = false,
        isPausedByUser = false,
        lastDetectedAtMillis = null,
        totalAutoDetected = 0,
        sources = emptyList(),
    ),
    val transactions: List<MoneyTransaction> = emptyList(),
    val summary: FinancialSummary = AnalyticsCalculator.compute(emptyList()),
    val budgetProgressList: List<BudgetProgress> = emptyList(),
    val pendingSyncCount: Int = 0,
    val isBackendConfigured: Boolean = false,
    val lastExportCsv: String? = null,
)

class MainViewModel(application: Application) : AndroidViewModel(application) {

    private val app = application as MyExpenzApp
    private val repository = app.expenseRepository
    private val prefs = app.trackingPreferences

    private val systemAccessGranted = MutableStateFlow(
        NotificationPermissionHelper.isNotificationAccessGranted(application)
    )
    private val exportedCsv = MutableStateFlow<String?>(null)

    init {
        viewModelScope.launch {
            repository.ensureDefaultSources()
            refreshPermissionStatus()
        }
    }

    val uiState: StateFlow<MainUiState> = combine(
        prefs.preferencesFlow,
        systemAccessGranted,
        repository.transactionsFlow,
        repository.budgetsFlow,
        repository.sourceConfigsFlow,
        repository.pendingOutboxCountFlow,
        exportedCsv,
    ) { values ->
        @Suppress("UNCHECKED_CAST")
        val appPrefs = values[0] as AppPreferences
        val isGranted = values[1] as Boolean
        @Suppress("UNCHECKED_CAST")
        val transactions = values[2] as List<MoneyTransaction>
        @Suppress("UNCHECKED_CAST")
        val budgets = values[3] as List<BudgetRule>
        @Suppress("UNCHECKED_CAST")
        val configs = values[4] as List<com.myexpenz.app.data.local.SourceConfigEntity>
        val pendingSync = values[5] as Int
        val csv = values[6] as String?

        val resolvedPermState = NotificationPermissionHelper.resolvePermissionState(
            isSystemGranted = isGranted,
            isPausedByUser = appPrefs.isTrackingPaused,
            previousState = appPrefs.storedPermissionState,
        )

        val configByPackage = configs.associateBy { it.packageName }
        val sourceStatuses = PaymentSource.entries.map { source ->
            val cfg = configByPackage[source.packageName]
            val enabled = cfg?.enabledByUser ?: source.enabledByDefault
            val count = cfg?.detectedCount ?: 0
            val lastAt = cfg?.lastDetectedAtMillis
            val availability = when {
                !isGranted -> SourceAvailabilityState.PERMISSION_UNAVAILABLE
                appPrefs.isTrackingPaused -> SourceAvailabilityState.TEMPORARILY_UNAVAILABLE
                !enabled -> SourceAvailabilityState.AVAILABLE
                count == 0 -> SourceAvailabilityState.NOT_DETECTED_YET
                else -> SourceAvailabilityState.ENABLED
            }
            PaymentSourceStatus(
                source = source,
                enabledByUser = enabled,
                availability = availability,
                detectedCount = count,
                lastDetectedAtMillis = lastAt,
            )
        }

        val tracking = TrackingSnapshot(
            permissionState = resolvedPermState,
            isSystemAccessGranted = isGranted,
            isPausedByUser = appPrefs.isTrackingPaused,
            lastDetectedAtMillis = sourceStatuses.mapNotNull { it.lastDetectedAtMillis }.maxOrNull(),
            totalAutoDetected = transactions.count { it.isNotificationDerived },
            sources = sourceStatuses,
        )

        val summary = AnalyticsCalculator.compute(transactions)
        val currentMonthKey = YearMonth.from(LocalDate.now()).toString()
        val zone = ZoneId.systemDefault()

        val budgetProgress = budgets
            .filter { it.monthKey == currentMonthKey }
            .map { rule ->
                val spent = transactions
                    .filter { tx ->
                        val ym = YearMonth.from(Instant.ofEpochMilli(tx.occurredAtMillis).atZone(zone).toLocalDate())
                        ym.toString() == rule.monthKey &&
                            tx.direction == TransactionDirection.DEBIT &&
                            tx.status != TransactionStatus.FAILED &&
                            tx.status != TransactionStatus.REVERSED &&
                            (rule.category == null || tx.category == rule.category)
                    }
                    .sumOf { it.amountMinor }
                BudgetProgress(rule = rule, spentMinor = spent)
            }

        MainUiState(
            isReady = true,
            preferences = appPrefs,
            tracking = tracking,
            transactions = transactions,
            summary = summary,
            budgetProgressList = budgetProgress,
            pendingSyncCount = pendingSync,
            isBackendConfigured = false,
            lastExportCsv = csv,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = MainUiState(),
    )

    fun refreshPermissionStatus() {
        val granted = NotificationPermissionHelper.isNotificationAccessGranted(app)
        systemAccessGranted.value = granted
        viewModelScope.launch {
            val snap = prefs.getSnapshot()
            val resolved = NotificationPermissionHelper.resolvePermissionState(
                isSystemGranted = granted,
                isPausedByUser = snap.isTrackingPaused,
                previousState = snap.storedPermissionState,
            )
            if (resolved != snap.storedPermissionState) {
                prefs.setPermissionState(resolved)
            }
        }
    }

    fun onPermissionExplanationShown() {
        viewModelScope.launch {
            val snap = prefs.getSnapshot()
            if (snap.storedPermissionState == PermissionState.NOT_REQUESTED) {
                prefs.setPermissionState(PermissionState.EXPLANATION_SHOWN)
            }
        }
    }

    fun openNotificationSettings() {
        viewModelScope.launch {
            prefs.setPermissionState(PermissionState.SETTINGS_OPENED)
        }
        NotificationPermissionHelper.openNotificationListenerSettings(app)
    }

    fun completeOnboarding() {
        viewModelScope.launch {
            prefs.setOnboardingCompleted(true)
        }
    }

    fun setTrackingPaused(paused: Boolean) {
        viewModelScope.launch {
            prefs.setTrackingPaused(paused)
            refreshPermissionStatus()
        }
    }

    fun setSourceEnabled(source: PaymentSource, enabled: Boolean) {
        viewModelScope.launch {
            repository.setSourceEnabled(source, enabled)
        }
    }

    fun updateTransactionCategory(transactionId: String, category: ExpenseCategory) {
        viewModelScope.launch {
            repository.updateTransactionCategory(transactionId, category)
        }
    }

    fun deleteTransaction(transactionId: String) {
        viewModelScope.launch {
            repository.deleteTransaction(transactionId)
        }
    }

    fun saveBudget(category: ExpenseCategory?, limitMinor: Long) {
        viewModelScope.launch {
            val monthKey = YearMonth.from(LocalDate.now()).toString()
            repository.upsertBudget(category, limitMinor, monthKey)
        }
    }

    fun deleteBudget(id: String) {
        viewModelScope.launch {
            repository.deleteBudget(id)
        }
    }

    fun setThemePreference(preference: ThemePreference) {
        viewModelScope.launch {
            prefs.setThemePreference(preference)
        }
    }

    fun setCurrency(currency: String) {
        viewModelScope.launch {
            prefs.setCurrency(currency)
        }
    }

    fun prepareCsvExport() {
        viewModelScope.launch {
            val all = repository.getAllTransactionsSnapshot()
            exportedCsv.value = CsvExporter.export(all)
        }
    }

    fun clearCsvExportBuffer() {
        exportedCsv.value = null
    }

    fun deleteAllLocalData() {
        viewModelScope.launch {
            repository.clearAllLocalData()
        }
    }
}
