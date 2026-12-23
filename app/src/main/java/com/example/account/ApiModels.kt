package com.example.account

data class ApiEnvelope<T>(
    val success: Boolean,
    val message: String? = null,
    val data: T? = null,
    val error: ApiError? = null
)

data class ApiError(
    val code: String? = null,
    val message: String? = null
)

data class RegisterRequest(
    val full_name: String,
    val phone_number: String,
    val password: String,
    val confirm_password: String,
    val accepted_terms: Boolean
)

data class LoginRequest(
    val phone_number: String,
    val password: String
)

data class AuthData(
    val token: String,
    val user: UserProfile
)

sealed interface LoginResult {
    data class Authenticated(val auth: AuthData) : LoginResult
    data object PasswordChangeRequired : LoginResult
}

data class UserProfile(
    val id: Int,
    val full_name: String,
    val phone_number: String,
    val account_status: String,
    val created_at_millis: Long = 0L
)

data class SubscriptionStatusData(
    val status: String,
    val subscription: SubscriptionInfo? = null,
    val created_at_millis: Long = 0L
)

data class SubscriptionInfo(
    val id: Int,
    val plan_name: String,
    val start_date: String,
    val expiry_date: String,
    val status: String,
    val expiry_at_millis: Long = 0L,
    val duration: Int = 0,
    val price: String = ""
)

data class PlanData(
    val id: Int,
    val plan_name: String,
    val duration: Int,
    val price: String,
    val description: String?,
    val is_active: Boolean
)

data class PackageRequestStatus(
    val id: Int,
    val plan_name: String,
    val duration: Int,
    val price: String,
    val status: String,
    val created_at: String
)

data class AvailablePlansData(
    val plans: List<PlanData>
)

data class CreatePaymentRequest(
    val plan_id: Int
)

data class CreatePaymentData(
    val order_reference: String,
    val amount: String,
    val payment_method: String,
    val payment_status: String,
    val mock: Boolean,
    val action_url: String? = null,
    val action_method: String? = null
)

data class VerifyPaymentRequest(
    val order_reference: String
)

data class PaymentStatusData(
    val payment_status: String,
    val subscription_status: String? = null
)
