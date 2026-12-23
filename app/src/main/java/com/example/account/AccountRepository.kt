package com.example.account

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

sealed interface AccountResult<out T> {
    data class Success<T>(val value: T) : AccountResult<T>
    data class Failure(val message: String) : AccountResult<Nothing>
}

class AccountRepository(
    context: Context,
    private val baseUrl: String,
    private val sessionStore: SecureSessionStore = SecureSessionStore(context)
) {
    fun savedToken(): String? = sessionStore.readToken()
    fun cachedProfile(): UserProfile? = sessionStore.readProfile()
    fun cachedSubscription(): SubscriptionInfo? = sessionStore.readSubscription()
    fun cacheSubscription(subscription: SubscriptionInfo?) = sessionStore.saveSubscription(subscription)
    fun cachedSubscriptionStatus(): String? = sessionStore.readSubscriptionStatus()
    fun cacheSubscriptionStatus(status: String?) = sessionStore.saveSubscriptionStatus(status)

    suspend fun register(request: RegisterRequest): AccountResult<AuthData> {
        val validation = validateRegistration(request)
        if (validation != null) return AccountResult.Failure(validation)
        val body = JSONObject().apply {
            put("full_name", request.full_name.trim())
            put("phone_number", request.phone_number.trim())
            put("password", request.password)
            put("confirm_password", request.confirm_password)
            put("accepted_terms", request.accepted_terms)
        }
        return parseAuth(send("POST", "api/register.php", body))
    }

    suspend fun login(request: LoginRequest): AccountResult<LoginResult> {
        if (request.phone_number.trim().isEmpty() || request.password.isEmpty()) {
            return AccountResult.Failure("Phone number and password are required.")
        }
        val body = JSONObject().apply {
            put("phone_number", request.phone_number.trim())
            put("password", request.password)
        }
        val response = send("POST", "api/login.php", body)
        if (response.optBoolean("success", false) &&
            response.optJSONObject("data")?.optBoolean("password_change_required", false) == true
        ) {
            return AccountResult.Success(LoginResult.PasswordChangeRequired)
        }

        return when (val auth = parseAuth(response)) {
            is AccountResult.Success -> AccountResult.Success(LoginResult.Authenticated(auth.value))
            is AccountResult.Failure -> auth
        }
    }

    suspend fun resetPassword(
        phoneNumber: String,
        temporaryPassword: String,
        newPassword: String,
        confirmPassword: String
    ): AccountResult<AuthData> {
        if (newPassword.length < 4) return AccountResult.Failure("Password must contain at least 4 characters.")
        if (newPassword != confirmPassword) return AccountResult.Failure("Passwords do not match.")

        val body = JSONObject().apply {
            put("phone_number", phoneNumber.trim())
            put("temporary_password", temporaryPassword)
            put("new_password", newPassword)
            put("confirm_password", confirmPassword)
        }
        return parseAuth(send("POST", "api/reset-password.php", body))
    }

    suspend fun logout(): AccountResult<Unit> {
        val result = runCatching { send("POST", "api/logout.php", null) }.fold(
            onSuccess = { response ->
                if (response.optBoolean("success", false)) AccountResult.Success(Unit)
                else AccountResult.Failure(response.optString("message", "Logout failed."))
            },
            onFailure = { AccountResult.Success(Unit) }
        )
        sessionStore.clear()
        return result
    }

    suspend fun profile(): AccountResult<UserProfile> {
        val response = send("GET", "api/user-profile.php", null)
        val data = response.optJSONObject("data")
            ?: return AccountResult.Failure(response.optString("message", "Unable to load profile."))
        val profile = parseUser(data)
        sessionStore.saveProfile(profile)
        return AccountResult.Success(profile)
    }

    suspend fun subscriptionStatus(): AccountResult<SubscriptionStatusData> {
        val response = send("GET", "api/subscription-status.php", null)
        val data = response.optJSONObject("data")
            ?: return AccountResult.Failure(response.optString("message", "Unable to load subscription status."))
        val subscriptionJson = data.optJSONObject("subscription")
        val subscription = if (subscriptionJson == null) null else SubscriptionInfo(
            id = subscriptionJson.optInt("id"),
            plan_name = subscriptionJson.optString("plan_name"),
            start_date = subscriptionJson.optString("start_date"),
            expiry_date = subscriptionJson.optString("expiry_date"),
            status = subscriptionJson.optString("status"),
            expiry_at_millis = subscriptionJson.optLong("expiry_at_millis"),
            duration = subscriptionJson.optInt("duration"),
            price = subscriptionJson.optString("price")
        )
        return AccountResult.Success(
            SubscriptionStatusData(
                status = data.optString("status"),
                subscription = subscription,
                created_at_millis = data.optLong("created_at_millis")
            )
        )
    }

    suspend fun availablePlans(): AccountResult<List<PlanData>> {
        val response = send("GET", "api/available-plans.php", null)
        val data = response.optJSONObject("data")
            ?: return AccountResult.Failure(response.optString("message", "Unable to load subscription plans."))
        val array = data.optJSONArray("plans") ?: JSONArray()
        val plans = (0 until array.length()).mapNotNull { index ->
            val item = array.optJSONObject(index) ?: return@mapNotNull null
            PlanData(
                id = item.optInt("id"),
                plan_name = item.optString("plan_name"),
                duration = item.optInt("duration"),
                price = item.optString("price"),
                description = item.optString("description", "").ifBlank { null },
                is_active = item.optBoolean("is_active", true)
            )
        }
        return AccountResult.Success(plans)
    }

    suspend fun requestPackage(planId: Int): AccountResult<Unit> {
        val response = send("POST", "api/package-request.php", JSONObject().put("plan_id", planId))
        return if (response.optBoolean("success", false)) {
            AccountResult.Success(Unit)
        } else {
            AccountResult.Failure(response.optString("message", "Unable to send package request."))
        }
    }

    suspend fun latestPackageRequest(): AccountResult<PackageRequestStatus?> {
        val response = send("GET", "api/package-request-status.php", null)
        val data = response.optJSONObject("data")
            ?: return AccountResult.Failure(response.optString("message", "Unable to load package request status."))
        val request = data.optJSONObject("request") ?: return AccountResult.Success(null)
        return AccountResult.Success(
            PackageRequestStatus(
                id = request.optInt("id"),
                plan_name = request.optString("plan_name"),
                duration = request.optInt("duration"),
                price = request.optString("price"),
                status = request.optString("status"),
                created_at = request.optString("created_at")
            )
        )
    }

    suspend fun createPayment(planId: Int): AccountResult<CreatePaymentData> {
        val response = send("POST", "api/create-payment.php", JSONObject().put("plan_id", planId))
        val data = response.optJSONObject("data")
            ?: return AccountResult.Failure(response.optString("message", "Unable to create payment."))
        return AccountResult.Success(CreatePaymentData(
            order_reference = data.optString("order_reference"),
            amount = data.optString("amount"),
            payment_method = data.optString("payment_method"),
            payment_status = data.optString("payment_status"),
            mock = data.optBoolean("mock", false),
            action_url = data.optString("action_url", "").ifBlank { null },
            action_method = data.optString("action_method", "").ifBlank { null }
        ))
    }

    suspend fun verifyPayment(orderReference: String): AccountResult<PaymentStatusData> {
        val response = send("POST", "api/verify-payment.php", JSONObject().put("order_reference", orderReference))
        val data = response.optJSONObject("data")
            ?: return AccountResult.Failure(response.optString("message", "Unable to verify payment."))
        return AccountResult.Success(PaymentStatusData(
            payment_status = data.optString("payment_status"),
            subscription_status = data.optString("subscription_status", "").ifBlank { null }
        ))
    }

    private fun parseAuth(response: JSONObject): AccountResult<AuthData> {
        if (!response.optBoolean("success", false)) {
            return AccountResult.Failure(response.optString("message", "Request failed."))
        }
        val data = response.optJSONObject("data")
            ?: return AccountResult.Failure("Invalid server response.")
        val token = data.optString("token")
        val userJson = data.optJSONObject("user")
            ?: return AccountResult.Failure("Invalid user response.")
        if (token.isBlank()) return AccountResult.Failure("Server did not return an authentication token.")
        val user = parseUser(userJson)
        sessionStore.saveToken(token)
        sessionStore.saveProfile(user)
        return AccountResult.Success(AuthData(token, user))
    }

    private fun parseUser(json: JSONObject): UserProfile = UserProfile(
        id = json.optInt("id"),
        full_name = json.optString("full_name"),
        phone_number = json.optString("phone_number"),
        account_status = json.optString("account_status"),
        created_at_millis = json.optLong("created_at_millis")
    )

    private suspend fun send(method: String, path: String, body: JSONObject?): JSONObject = withContext(Dispatchers.IO) {
        val normalizedBase = if (baseUrl.endsWith("/")) baseUrl else "$baseUrl/"
        val connection = URL(normalizedBase + path).openConnection() as HttpURLConnection
        try {
            connection.requestMethod = method
            connection.connectTimeout = 20_000
            connection.readTimeout = 20_000
            connection.setRequestProperty("Accept", "application/json")
            sessionStore.readToken()?.let { connection.setRequestProperty("Authorization", "Bearer $it") }
            if (body != null) {
                connection.doOutput = true
                connection.setRequestProperty("Content-Type", "application/json")
                connection.outputStream.use { it.write(body.toString().toByteArray(Charsets.UTF_8)) }
            }
            val code = connection.responseCode
            val stream = if (code in 200..299) connection.inputStream else connection.errorStream
            val text = stream?.bufferedReader()?.use { it.readText() }?.ifBlank { "{}" } ?: "{}"
            try {
                JSONObject(text)
            } catch (_: Exception) {
                JSONObject().apply {
                    put("success", false)
                    put("message", "The server returned invalid JSON (HTTP $code).")
                }
            }
        } catch (_: java.net.UnknownHostException) {
            JSONObject().apply {
                put("success", false)
                put("message", "Cannot reach the server. Check the API URL and network connection.")
            }
        } catch (_: java.net.SocketTimeoutException) {
            JSONObject().apply {
                put("success", false)
                put("message", "The server did not respond in time.")
            }
        } catch (error: Exception) {
            JSONObject().apply {
                put("success", false)
                put("message", error.localizedMessage ?: "Unexpected request failure.")
            }
        } finally {
            connection.disconnect()
        }
    }

    private fun validateRegistration(request: RegisterRequest): String? {
        if (request.full_name.trim().isEmpty()) return "Full name is required."
        if (request.phone_number.trim().isEmpty()) return "Phone number is required."
        if (!Regex("^\\+?[0-9]{9,15}$").matches(request.phone_number.trim())) {
            return "Enter a valid phone number."
        }
        if (request.password.length < 4) return "Password must contain at least 4 characters."
        if (request.password != request.confirm_password) return "Passwords do not match."
        if (!request.accepted_terms) return "You must accept the Terms and Conditions."
        return null
    }
}
