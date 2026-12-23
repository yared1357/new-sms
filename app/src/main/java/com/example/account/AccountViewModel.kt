package com.example.account

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.BuildConfig
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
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
    val packageRequestResult: String? = null,
    val packageRequestSucceeded: Boolean = false,
    val submittedPackage: PlanData? = null,
    val latestPackageRequest: PackageRequestStatus? = null,
    val isRefreshingPackageStatus: Boolean = false,
    val subscription: SubscriptionInfo? = null,
    val subscriptionStatus: String? = null,
    val pendingPayment: CreatePaymentData? = null,
    val accountCreatedAtMillis: Long? = null,
    val resetPhoneNumber: String? = null,
    val temporaryPassword: String? = null,
    val isLoading: Boolean = false
)

class AccountViewModel(private val repository: AccountRepository) : ViewModel() {
    private val _uiState = MutableStateFlow(AccountUiState())
    val uiState: StateFlow<AccountUiState> = _uiState.asStateFlow()
    private var localExpiryJob: Job? = null

    init {
        if (repository.savedToken().isNullOrBlank()) {
            _uiState.update { it.copy(screen = AccountScreen.Register) }
        } else {
            val cachedProfile = repository.cachedProfile()
            val cachedSubscription = repository.cachedSubscription()
            val cachedStatus = repository.cachedSubscriptionStatus()
            val cachedExpiry = cachedSubscription?.expiry_at_millis ?: 0L
            val cachedScreen = when {
                cachedStatus == "none" -> AccountScreen.Authorized
                cachedStatus == "active" && cachedExpiry > System.currentTimeMillis() -> AccountScreen.Authorized
                cachedStatus == "active" || cachedStatus == "expired" -> AccountScreen.Expired
                cachedStatus == "suspended" || cachedStatus == "denied" -> AccountScreen.Suspended
                else -> AccountScreen.Loading
            }
            _uiState.update {
                it.copy(
                    profile = cachedProfile,
                    subscription = cachedSubscription,
                    subscriptionStatus = cachedStatus,
                    screen = if (cachedScreen == AccountScreen.Loading && cachedProfile != null) {
                        AccountScreen.Authorized
                    } else {
                        cachedScreen
                    }
                )
            }
            scheduleLocalExpiry(cachedSubscription)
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
        val cachedProfile = _uiState.value.profile ?: repository.cachedProfile()
        if (cachedProfile != null) {
            _uiState.update {
                it.copy(
                    isLoading = false,
                    message = null,
                    profile = cachedProfile,
                    screen = AccountScreen.Profile
                )
            }
            return
        }

        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, message = null) }
            when (val result = repository.profile()) {
                is AccountResult.Success -> _uiState.update {
                    it.copy(isLoading = false, profile = result.value, screen = AccountScreen.Profile)
                }
                is AccountResult.Failure -> _uiState.update {
                    val cachedProfile = it.profile ?: repository.cachedProfile()
                    if (cachedProfile != null) {
                        it.copy(isLoading = false, message = null, profile = cachedProfile, screen = AccountScreen.Profile)
                    } else {
                        it.copy(isLoading = false, message = result.message)
                    }
                }
            }
        }
    }

    fun closeProfile() {
        val current = _uiState.value
        val status = current.subscriptionStatus?.lowercase()
        val subscription = current.subscription
        val expiryAtMillis = subscription?.expiry_at_millis ?: 0L
        val destination = when {
            status == "suspended" || status == "denied" -> AccountScreen.Suspended
            status == "none" -> AccountScreen.Authorized
            status == "active" && expiryAtMillis > System.currentTimeMillis() -> AccountScreen.Authorized
            status == "active" || status == "expired" -> AccountScreen.Expired
            else -> AccountScreen.Authorized
        }

        _uiState.update {
            it.copy(
                isLoading = false,
                screen = destination,
                message = when (destination) {
                    AccountScreen.Suspended -> "Your subscription is suspended."
                    AccountScreen.Expired -> "Your subscription is expired or inactive."
                    else -> null
                }
            )
        }
    }

    fun register(request: RegisterRequest) {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, message = null) }
            when (val result = repository.register(request)) {
                is AccountResult.Success -> {
                    _uiState.update { it.copy(isLoading = false, profile = result.value.user) }
                    refreshSession()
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
                    val current = _uiState.value
                    val cachedProfile = current.profile ?: repository.cachedProfile()
                    val cachedSubscription = current.subscription ?: repository.cachedSubscription()
                    val cachedStatus = current.subscriptionStatus ?: repository.cachedSubscriptionStatus()
                    val cachedExpiry = cachedSubscription?.expiry_at_millis ?: 0L
                    val offlineScreen = when {
                        cachedStatus == "none" -> AccountScreen.Authorized
                        cachedStatus == "active" && cachedExpiry > System.currentTimeMillis() -> AccountScreen.Authorized
                        cachedStatus == "suspended" || cachedStatus == "denied" -> AccountScreen.Suspended
                        cachedStatus == "expired" || (cachedStatus == "active" && cachedExpiry > 0L) -> AccountScreen.Expired
                        else -> AccountScreen.Login
                    }
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            message = if (offlineScreen == AccountScreen.Login) result.message else null,
                            profile = cachedProfile,
                            subscription = cachedSubscription,
                            subscriptionStatus = cachedStatus,
                            screen = offlineScreen
                        )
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

    fun loadPackageOptions() {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, message = null) }
            when (val result = repository.availablePlans()) {
                is AccountResult.Success -> _uiState.update {
                    it.copy(isLoading = false, plans = result.value)
                }
                is AccountResult.Failure -> _uiState.update {
                    it.copy(isLoading = false, message = result.message)
                }
            }
        }
    }

    fun requestPackage(plan: PlanData) {
        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isLoading = true,
                    packageRequestResult = null,
                    packageRequestSucceeded = false,
                    submittedPackage = null
                )
            }
            when (val result = repository.requestPackage(plan.id)) {
                is AccountResult.Success -> {
                    val statusResult = repository.latestPackageRequest()
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            packageRequestResult = "Package request sent. Send the payment using Telebirr, then wait for admin approval.",
                            packageRequestSucceeded = true,
                            submittedPackage = plan,
                            latestPackageRequest = (statusResult as? AccountResult.Success)?.value ?: it.latestPackageRequest
                        )
                    }
                }
                is AccountResult.Failure -> _uiState.update {
                    it.copy(isLoading = false, packageRequestResult = result.message)
                }
            }
        }
    }

    fun loadLatestPackageRequest() {
        viewModelScope.launch {
            _uiState.update { it.copy(isRefreshingPackageStatus = true) }
            when (val result = repository.latestPackageRequest()) {
                is AccountResult.Success -> {
                    _uiState.update {
                        it.copy(isRefreshingPackageStatus = false, latestPackageRequest = result.value)
                    }
                    if (result.value?.status.equals("approved", ignoreCase = true)) refreshSession()
                }
                is AccountResult.Failure -> _uiState.update {
                    it.copy(isRefreshingPackageStatus = false)
                }
            }
        }
    }

    fun clearPackageRequestResult() {
        _uiState.update {
            it.copy(packageRequestResult = null, packageRequestSucceeded = false, submittedPackage = null)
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
            localExpiryJob?.cancel()
            repository.logout()
            _uiState.value = AccountUiState(screen = AccountScreen.Register)
        }
    }

    private fun applySubscriptionStatus(statusData: SubscriptionStatusData) {
        val status = statusData.status.lowercase()
        repository.cacheSubscription(statusData.subscription)
        repository.cacheSubscriptionStatus(status)
        if (status != "active") scheduleLocalExpiry(null)
        when (status) {
            "none" -> _uiState.update {
                it.copy(
                    isLoading = false,
                    message = null,
                    screen = AccountScreen.Authorized,
                    subscription = null,
                    subscriptionStatus = status,
                    accountCreatedAtMillis = statusData.created_at_millis.takeIf { createdAt -> createdAt > 0L }
                        ?: it.profile?.created_at_millis?.takeIf { createdAt -> createdAt > 0L }
                )
            }
            "active" -> _uiState.update {
                it.copy(
                    isLoading = false,
                    message = null,
                    screen = AccountScreen.Authorized,
                    subscription = statusData.subscription,
                    subscriptionStatus = status,
                    accountCreatedAtMillis = statusData.created_at_millis.takeIf { createdAt -> createdAt > 0L }
                        ?: it.profile?.created_at_millis?.takeIf { createdAt -> createdAt > 0L }
                )
            }
            "suspended", "denied" -> _uiState.update {
                it.copy(
                    isLoading = false,
                    message = "Your subscription is suspended.",
                    screen = AccountScreen.Suspended,
                    subscription = statusData.subscription,
                    subscriptionStatus = status,
                    accountCreatedAtMillis = statusData.created_at_millis.takeIf { createdAt -> createdAt > 0L }
                        ?: it.profile?.created_at_millis?.takeIf { createdAt -> createdAt > 0L }
                )
            }
            else -> _uiState.update {
                it.copy(
                    isLoading = false,
                    message = "Your subscription is expired or inactive.",
                    screen = AccountScreen.Expired,
                    subscription = statusData.subscription,
                    subscriptionStatus = status,
                    accountCreatedAtMillis = statusData.created_at_millis.takeIf { createdAt -> createdAt > 0L }
                        ?: it.profile?.created_at_millis?.takeIf { createdAt -> createdAt > 0L }
                )
            }
        }
        if (status == "active") scheduleLocalExpiry(statusData.subscription)
    }

    private fun scheduleLocalExpiry(subscription: SubscriptionInfo?) {
        localExpiryJob?.cancel()
        val expiryAtMillis = subscription?.expiry_at_millis ?: return
        if (!subscription.status.equals("active", ignoreCase = true) || expiryAtMillis <= 0L) return

        localExpiryJob = viewModelScope.launch {
            while (true) {
                val remainingMillis = expiryAtMillis - System.currentTimeMillis()
                if (remainingMillis <= 0L) break
                delay(minOf(remainingMillis, 60_000L))
            }

            repository.cacheSubscription(subscription.copy(status = "expired"))
            repository.cacheSubscriptionStatus("expired")
            _uiState.update { current ->
                if (current.subscription?.id != subscription.id) {
                    current
                } else {
                    current.copy(
                        isLoading = false,
                        message = "Your subscription has expired.",
                        subscription = subscription.copy(status = "expired"),
                        subscriptionStatus = "expired",
                        screen = if (current.screen == AccountScreen.Authorized) AccountScreen.Expired else current.screen
                    )
                }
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
