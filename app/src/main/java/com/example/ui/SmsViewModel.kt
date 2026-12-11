package com.example.ui

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.data.AndroidSmsRepository
import com.example.data.TelebirrTransaction
import com.example.data.SmsRepository
import com.example.data.SortColumn
import com.example.data.SortDirection
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Calendar

sealed interface SmsContentState {
    data object Loading : SmsContentState
    data class Success(
        val allTransactions: List<TelebirrTransaction>,
        val filteredTransactions: List<TelebirrTransaction>,
        val totalTransactions: Int,
        val todayTransactionsCount: Int,
        val lastSyncedMillis: Long
    ) : SmsContentState

    data class Error(val message: String) : SmsContentState
}

data class SmsUiState(
    val hasSmsPermission: Boolean = false,
    val hasPromptedPermission: Boolean = false,
    val shouldShowRationale: Boolean = false,
    val searchQuery: String = "",
    val selectedLimit: Int? = null,
    val sortColumn: SortColumn = SortColumn.DATE,
    val sortDirection: SortDirection = SortDirection.DESC,
    val newTransactionsCount: Int = 0,
    val isRefreshing: Boolean = false,
    val autoSyncActive: Boolean = false,
    val contentState: SmsContentState = SmsContentState.Loading
)

@OptIn(FlowPreview::class)
class SmsViewModel(
    private val repository: SmsRepository,
    private val clock: () -> Long = { System.currentTimeMillis() },
    private val defaultDispatcher: CoroutineDispatcher = Dispatchers.Default
) : ViewModel() {

    private val _uiState = MutableStateFlow(SmsUiState())
    val uiState: StateFlow<SmsUiState> = _uiState.asStateFlow()

    private var observerJob: Job? = null
    private var fetchJob: Job? = null
    private var baselineSmsIds: Set<Long>? = null
    private val observerSeenSmsIds = mutableSetOf<Long>()

    fun onPermissionEvaluated(
        granted: Boolean,
        shouldShowRationale: Boolean,
        fromPermissionDialog: Boolean
    ) {
        val wasGranted = _uiState.value.hasSmsPermission
        _uiState.update { state ->
            state.copy(
                hasSmsPermission = granted,
                shouldShowRationale = shouldShowRationale,
                hasPromptedPermission = state.hasPromptedPermission || fromPermissionDialog
            )
        }

        if (granted) {
            startObservingChanges()
            if (!wasGranted || _uiState.value.contentState !is SmsContentState.Success) {
                refreshMessages(showLoadingSpinner = true)
            } else {
                refreshMessages(showLoadingSpinner = false)
            }
        } else {
            stopObservingChanges()
        }
    }

    fun refreshMessages(showLoadingSpinner: Boolean = false) {
        refreshMessages(showLoadingSpinner, fromObserver = false)
    }

    private fun refreshMessages(showLoadingSpinner: Boolean, fromObserver: Boolean) {
        if (!_uiState.value.hasSmsPermission) return

        fetchJob?.cancel()
        fetchJob = viewModelScope.launch {
            _uiState.update { state ->
                state.copy(
                    isRefreshing = !showLoadingSpinner && state.contentState is SmsContentState.Success,
                    contentState = if (showLoadingSpinner || state.contentState !is SmsContentState.Success) {
                        SmsContentState.Loading
                    } else {
                        state.contentState
                    }
                )
            }

            try {
                val transactions = repository.fetchTransactions()
                val isInitialLoad = baselineSmsIds == null
                if (isInitialLoad) {
                    baselineSmsIds = transactions.mapTo(mutableSetOf()) { it.smsId }
                    observerSeenSmsIds.addAll(baselineSmsIds.orEmpty())
                } else if (!fromObserver) {
                    observerSeenSmsIds.addAll(transactions.map { it.smsId })
                }

                val existingState = _uiState.value.contentState as? SmsContentState.Success
                val previousTransactions = existingState?.allTransactions.orEmpty()
                val previousById = previousTransactions.associateBy { it.smsId }
                val newlyObservedIds = if (!isInitialLoad && fromObserver) {
                    transactions.asSequence()
                        .map { it.smsId }
                        .filter { it !in baselineSmsIds.orEmpty() }
                        .filter(observerSeenSmsIds::add)
                        .toSet()
                } else {
                    emptySet()
                }
                val mergedById = linkedMapOf<Long, TelebirrTransaction>()
                transactions.forEach { transaction ->
                    val previous = previousById[transaction.smsId]
                    mergedById[transaction.smsId] = transaction.copy(
                        isNew = transaction.smsId in newlyObservedIds || previous?.isNew == true
                    )
                }
                previousTransactions.forEach { transaction ->
                    mergedById.putIfAbsent(transaction.smsId, transaction)
                }
                val mergedTransactions = mergedById.values.toList()
                val current = _uiState.value
                val filtered = withContext(defaultDispatcher) {
                    applyFilterAndSort(
                        transactions = mergedTransactions,
                        query = current.searchQuery,
                        limit = current.selectedLimit,
                        sortColumn = current.sortColumn,
                        sortDirection = current.sortDirection
                    )
                }
                val syncedAt = clock()

                _uiState.update { state ->
                    state.copy(
                        isRefreshing = false,
                        newTransactionsCount = state.newTransactionsCount + newlyObservedIds.size,
                        contentState = SmsContentState.Success(
                            allTransactions = mergedTransactions,
                            filteredTransactions = filtered,
                            totalTransactions = mergedTransactions.size,
                            todayTransactionsCount = countTransactionsToday(mergedTransactions, syncedAt),
                            lastSyncedMillis = syncedAt
                        )
                    )
                }
            } catch (sec: SecurityException) {
                stopObservingChanges()
                _uiState.update { state ->
                    state.copy(
                        hasSmsPermission = false,
                        isRefreshing = false,
                        contentState = SmsContentState.Error(
                            sec.localizedMessage ?: "SMS read permission was revoked."
                        )
                    )
                }
            } catch (e: Exception) {
                _uiState.update { state ->
                    state.copy(
                        isRefreshing = false,
                        contentState = SmsContentState.Error(
                            e.localizedMessage ?: "Unable to read SMS messages from device."
                        )
                    )
                }
            }
        }
    }

    fun onSearchQueryChanged(query: String) {
        _uiState.update { it.copy(searchQuery = query) }
        recomputeFilteredRows()
    }

    fun onSortColumnClicked(column: SortColumn) {
        _uiState.update { state ->
            val nextDirection = if (state.sortColumn == column) {
                state.sortDirection.toggled()
            } else {
                if (column == SortColumn.DATE) SortDirection.DESC else SortDirection.ASC
            }
            state.copy(
                sortColumn = column,
                sortDirection = nextDirection
            )
        }
        recomputeFilteredRows()
    }

    fun onLimitSelected(limit: Int?) {
        if (_uiState.value.selectedLimit == limit) return
        _uiState.update { it.copy(selectedLimit = limit) }
        refreshMessages(showLoadingSpinner = true)
    }

    fun resetNewTransactions() {
        val success = _uiState.value.contentState as? SmsContentState.Success ?: return
        val transactions = success.allTransactions.map { it.copy(isNew = false) }
        observerSeenSmsIds.addAll(transactions.map { it.smsId })
        val current = _uiState.value
        val filtered = applyFilterAndSort(
            transactions = transactions,
            query = current.searchQuery,
            limit = current.selectedLimit,
            sortColumn = current.sortColumn,
            sortDirection = current.sortDirection
        )
        _uiState.update { state ->
            state.copy(
                newTransactionsCount = 0,
                contentState = success.copy(
                    allTransactions = transactions,
                    filteredTransactions = filtered
                )
            )
        }
    }

    private fun startObservingChanges() {
        if (observerJob?.isActive == true) return
        _uiState.update { it.copy(autoSyncActive = true) }
        observerJob = viewModelScope.launch {
            repository.observeSmsChanges()
                .debounce(350L)
                .collect {
                    if (_uiState.value.hasSmsPermission) {
                        refreshMessages(showLoadingSpinner = false, fromObserver = true)
                    }
                }
        }
    }

    private fun stopObservingChanges() {
        observerJob?.cancel()
        observerJob = null
        _uiState.update { it.copy(autoSyncActive = false) }
    }

    private fun recomputeFilteredRows() {
        val currentState = _uiState.value
        val success = currentState.contentState as? SmsContentState.Success ?: return
        viewModelScope.launch {
            val filtered = withContext(defaultDispatcher) {
                applyFilterAndSort(
                    transactions = success.allTransactions,
                    query = currentState.searchQuery,
                    limit = currentState.selectedLimit,
                    sortColumn = currentState.sortColumn,
                    sortDirection = currentState.sortDirection
                )
            }
            _uiState.update { state ->
                val latestSuccess = state.contentState as? SmsContentState.Success ?: return@update state
                state.copy(
                    contentState = latestSuccess.copy(filteredTransactions = filtered)
                )
            }
        }
    }

    override fun onCleared() {
        super.onCleared()
        stopObservingChanges()
    }

    companion object {
        private val otpKeywordRegex = Regex(
            "\\b(otp|code|pin|passcode|verification|verify|token|auth)\\b",
            RegexOption.IGNORE_CASE
        )
        private val codeDigitsRegex = Regex("\\b(\\d{4,8})\\b")

        fun extractVerificationCode(body: String): String? {
            if (!otpKeywordRegex.containsMatchIn(body)) return null
            return codeDigitsRegex.find(body)?.groupValues?.getOrNull(1)
        }

        fun countTransactionsToday(
            transactions: List<TelebirrTransaction>,
            nowMillis: Long
        ): Int {
            val startOfToday = Calendar.getInstance().apply {
                timeInMillis = nowMillis
                set(Calendar.HOUR_OF_DAY, 0)
                set(Calendar.MINUTE, 0)
                set(Calendar.SECOND, 0)
                set(Calendar.MILLISECOND, 0)
            }
            val startMillis = startOfToday.timeInMillis
            val startOfTomorrowMillis = (startOfToday.clone() as Calendar).apply {
                add(Calendar.DAY_OF_YEAR, 1)
            }.timeInMillis

            return transactions.count { transaction ->
                transaction.timestampMillis >= startMillis &&
                    transaction.timestampMillis < startOfTomorrowMillis
            }
        }

        fun applyFilterAndSort(
            transactions: List<TelebirrTransaction>,
            query: String,
            limit: Int?,
            sortColumn: SortColumn,
            sortDirection: SortDirection
        ): List<TelebirrTransaction> {
            val trimmedQuery = query.trim().lowercase()
            val filtered = transactions.filter { transaction ->
                trimmedQuery.isEmpty() || transaction.senderName.lowercase().contains(trimmedQuery)
            }

            val comparator: Comparator<TelebirrTransaction> = when (sortColumn) {
                SortColumn.INDEX -> compareBy { it.smsId }
                SortColumn.SENDER -> compareBy<TelebirrTransaction> { it.senderName.lowercase() }
                    .thenByDescending { it.timestampMillis }
                SortColumn.AMOUNT -> compareBy<TelebirrTransaction> { it.amountMinorUnits }
                    .thenByDescending { it.timestampMillis }
                SortColumn.DATE -> compareBy { it.timestampMillis }
                SortColumn.TIME -> compareBy { it.timestampMillis }
                SortColumn.STATUS -> compareBy<TelebirrTransaction> { it.isNew }
                    .thenByDescending { it.timestampMillis }
            }

            val sorted = if (sortDirection == SortDirection.ASC) {
                filtered.sortedWith(comparator)
            } else {
                filtered.sortedWith(comparator.reversed())
            }
            return if (limit == null) sorted else sorted.take(limit)
        }

        fun provideFactory(context: Context): ViewModelProvider.Factory =
            object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T {
                    return SmsViewModel(
                        repository = AndroidSmsRepository(context.applicationContext.contentResolver)
                    ) as T
                }
            }
    }
}
