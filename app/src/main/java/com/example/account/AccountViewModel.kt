package com.example.account

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.BuildConfig
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

sealed interface AccountScreen {
    data object Loading : AccountScreen
    data object Welcome : AccountScreen
    data object Login : AccountScreen
    data object Register : AccountScreen
    data object ChangePassword : AccountScreen
    data object Plans : AccountScreen
    data object Expired : AccountScreen
    data object Suspended : AccountScreen
    data object Authorized : AccountScreen
    data object Profile : AccountScreen
}

data class AccountUiState(
    val screen: AccountScreen = AccountScreen.Loading,
    val message: String? = null,
    val profile: UserProfile? = null,
    val plans: List<PlanData> = emptyList(),
    val pendingPayment: CreatePaymentData? = null,
    val accountCreatedAtMillis: Long? = null,
    val resetPhoneNumber: String? = null,
    val temporaryPassword: String? = null,
    val isLoading: Boolean = false
)

class AccountViewModel(private val repository: AccountRepository) : ViewModel() {
    private val _uiState = MutableStateFlow(AccountUiState())
    val uiState: StateFlow<AccountUiState> = _uiState.asStateFlow()

    init {
        if (repository.savedToken().isNullOrBlank()) {
            _uiState.update { it.copy(screen = AccountScreen.Register) }
        } else {
            refreshSession()
        }
    }

    fun showWelcome() {
        _uiState.update { it.copy(screen = AccountScreen.Welcome, message = null) }
    }

    fun showLogin() {
        _uiState.update { it.copy(screen = AccountScreen.Login, message = null) }
    }

    fun showRegister() {
        _uiState.update { it.copy(screen = AccountScreen.Register, message = null) }
    }

    fun showProfile() {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, message = null) }
            when (val result = repository.profile()) {
                is AccountResult.Success -> _uiState.update {
                    it.copy(isLoading = false, profile = result.value, screen = AccountScreen.Profile)
                }
                is AccountResult.Failure -> _uiState.update {
                    it.copy(isLoading = false, message = result.message)
                }
            }
        }
    }

    fun register(request: RegisterRequest) {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, message = null) }
            when (val result = repository.register(request)) {
                is AccountResult.Success -> {
                    _uiState.update { it.copy(isLoading = false, profile = result.value.user) }
                    loadPlans()
                }
                is AccountResult.Failure -> _uiState.update {
                    it.copy(isLoading = false, message = result.message)
                }
            }
        }
    }

    fun login(phoneNumber: String, password: String) {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, message = null) }
            when (val result = repository.login(LoginRequest(phoneNumber, password))) {
                is AccountResult.Success -> {
                    when (val login = result.value) {
                        is LoginResult.Authenticated -> {
                            _uiState.update { it.copy(isLoading = false, profile = login.auth.user) }
                            refreshSession()
                        }
                        LoginResult.PasswordChangeRequired -> _uiState.update {
                            it.copy(
                                isLoading = false,
                                screen = AccountScreen.ChangePassword,
                                resetPhoneNumber = phoneNumber.trim(),
                                temporaryPassword = password,
                                message = null
                            )
                        }
                    }
                }
                is AccountResult.Failure -> _uiState.update {
                    it.copy(isLoading = false, message = result.message)
                }
            }
        }
    }

    fun changeTemporaryPassword(newPassword: String, confirmPassword: String) {
        val current = _uiState.value
        val phone = current.resetPhoneNumber
        val temporaryPassword = current.temporaryPassword
        if (phone.isNullOrBlank() || temporaryPassword.isNullOrBlank()) {
            _uiState.update {
                it.copy(
                    screen = AccountScreen.Login,
                    message = "Your reset session expired. Sign in again with your temporary password."
                )
            }
            return
        }

        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, message = null) }
            when (val result = repository.resetPassword(phone, temporaryPassword, newPassword, confirmPassword)) {
                is AccountResult.Success -> {
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            profile = result.value.user,
                            resetPhoneNumber = null,
                            temporaryPassword = null
                        )
                    }
                    refreshSession()
                }
                is AccountResult.Failure -> _uiState.update {
                    it.copy(isLoading = false, message = result.message)
                }
            }
        }
    }

    fun refreshSession() {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, message = null) }
            when (val result = repository.subscriptionStatus()) {
                is AccountResult.Success -> applySubscriptionStatus(result.value)
                is AccountResult.Failure -> {
                    if (_uiState.value.profile == null) {
                        _uiState.update {
                            it.copy(isLoading = false, message = result.message, screen = AccountScreen.Login)
                        }
                    } else {
                        loadPlans()
                    }
                }
            }
        }
    }

    fun loadPlans() {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, message = null) }
            when (val result = repository.availablePlans()) {
                is AccountResult.Success -> _uiState.update {
                    it.copy(isLoading = false, plans = result.value, screen = AccountScreen.Plans)
                }
                is AccountResult.Failure -> _uiState.update {
                    it.copy(isLoading = false, message = result.message)
                }
            }
        }
    }

    fun createPayment(planId: Int) {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, message = null) }
            when (val result = repository.createPayment(planId)) {
                is AccountResult.Success -> _uiState.update {
                    it.copy(isLoading = false, pendingPayment = result.value, message = if (result.value.mock) "Mock payment created. No real charge will occur." else null)
                }
                is AccountResult.Failure -> _uiState.update {
                    it.copy(isLoading = false, message = result.message)
                }
            }
        }
    }

    fun verifyPayment(orderReference: String) {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, message = null) }
            when (val result = repository.verifyPayment(orderReference)) {
                is AccountResult.Success -> {
                    if (result.value.payment_status.equals("successful", ignoreCase = true)) {
                        refreshSession()
                    } else {
                        _uiState.update {
                            it.copy(isLoading = false, message = "Payment is not confirmed yet.")
                        }
                    }
                }
                is AccountResult.Failure -> _uiState.update {
                    it.copy(isLoading = false, message = result.message)
                }
            }
        }
    }

    fun logout() {
        viewModelScope.launch {
            repository.logout()
            _uiState.value = AccountUiState(screen = AccountScreen.Register)
        }
    }

    private fun applySubscriptionStatus(statusData: SubscriptionStatusData) {
        val status = statusData.status.lowercase()
        when (status) {
            "active" -> _uiState.update {
                it.copy(
                    isLoading = false,
                    message = null,
                    screen = AccountScreen.Authorized,
                    accountCreatedAtMillis = statusData.created_at_millis.takeIf { createdAt -> createdAt > 0L }
                        ?: it.profile?.created_at_millis?.takeIf { createdAt -> createdAt > 0L }
                )
            }
            "suspended", "denied" -> _uiState.update {
                it.copy(
                    isLoading = false,
                    message = "Your subscription is suspended.",
                    screen = AccountScreen.Suspended,
                    accountCreatedAtMillis = statusData.created_at_millis.takeIf { createdAt -> createdAt > 0L }
                        ?: it.profile?.created_at_millis?.takeIf { createdAt -> createdAt > 0L }
                )
            }
            else -> _uiState.update {
                it.copy(
                    isLoading = false,
                    message = "Your subscription is expired or inactive.",
                    screen = AccountScreen.Expired,
                    accountCreatedAtMillis = statusData.created_at_millis.takeIf { createdAt -> createdAt > 0L }
                        ?: it.profile?.created_at_millis?.takeIf { createdAt -> createdAt > 0L }
                )
            }
        }
    }

    companion object {
        fun provideFactory(repository: AccountRepository): ViewModelProvider.Factory =
            object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T {
                    return AccountViewModel(repository) as T
                }
            }
    }
}
