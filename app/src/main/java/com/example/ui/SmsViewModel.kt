package com.example.ui

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.data.AndroidSmsRepository
import com.example.data.TelebirrTransaction
import com.example.data.SmsRepository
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
    val newTransactionsCount: Int = 0,
    val isRefreshing: Boolean = false,
    val autoSyncActive: Boolean = false,
    val contentState: SmsContentState = SmsContentState.Loading
)

@OptIn(FlowPreview::class)
class SmsViewModel(
    private val repository: SmsRepository,
    private val clock: () -> Long = { System.currentTimeMillis() },
    private val defaultDispatcher: CoroutineDispatcher = Dispatchers.Default,
    private val minimumTransactionTimeMillis: Long? = null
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
            val previousTransactions =
                (_uiState.value.contentState as? SmsContentState.Success)?.allTransactions.orEmpty()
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
                val transactions = repository.fetchTransactions().filter { transaction ->
                    minimumTransactionTimeMillis?.let { transaction.timestampMillis >= it } ?: true
                }
                val isInitialLoad = baselineSmsIds == null
                if (isInitialLoad) {
                    baselineSmsIds = transactions.mapTo(mutableSetOf()) { it.smsId }
                    observerSeenSmsIds.addAll(baselineSmsIds.orEmpty())
                } else if (!fromObserver) {
                    observerSeenSmsIds.addAll(transactions.map { it.smsId })
                }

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
                val currentTransactions = transactions.map { transaction ->
                    val previous = previousById[transaction.smsId]
                    transaction.copy(
                        isNew = transaction.smsId in newlyObservedIds || previous?.isNew == true
                    )
                }
                val current = _uiState.value
                val filtered = withContext(defaultDispatcher) {
                    applyFilterAndSort(
                        transactions = currentTransactions,
                        query = current.searchQuery,
                        limit = current.selectedLimit
                    )
                }
                val syncedAt = clock()

                _uiState.update { state ->
                    state.copy(
                        isRefreshing = false,
                        newTransactionsCount = currentTransactions.count { it.isNew },
                        contentState = SmsContentState.Success(
                            allTransactions = currentTransactions,
                            filteredTransactions = filtered,
                            totalTransactions = currentTransactions.size,
                            todayTransactionsCount = countTransactionsToday(currentTransactions, syncedAt),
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
            limit = current.selectedLimit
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
                    limit = currentState.selectedLimit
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
            limit: Int?
        ): List<TelebirrTransaction> {
            val trimmedQuery = query.trim().lowercase()
            val filtered = transactions.filter { transaction ->
                trimmedQuery.isEmpty() || transaction.senderName.lowercase().contains(trimmedQuery)
            }

            val sorted = filtered.sortedByDescending { it.timestampMillis }
            return if (limit == null) sorted else sorted.take(limit)
        }

        fun provideFactory(
            context: Context,
            minimumTransactionTimeMillis: Long? = null
        ): ViewModelProvider.Factory =
            object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T {
                    return SmsViewModel(
                        repository = AndroidSmsRepository(context.applicationContext.contentResolver),
                        minimumTransactionTimeMillis = minimumTransactionTimeMillis
                    ) as T
                }
            }
    }
}
