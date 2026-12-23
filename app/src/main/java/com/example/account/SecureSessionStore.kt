package com.example.account

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import org.json.JSONObject
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

class SecureSessionStore(context: Context) {
    private val preferences = context.getSharedPreferences("secure_account_session", Context.MODE_PRIVATE)
    private val keyStore = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }

    fun saveToken(token: String?) {
        if (token == null) {
            preferences.edit().remove(TOKEN_KEY).apply()
        } else {
            preferences.edit().putString(TOKEN_KEY, encrypt(token)).apply()
        }
    }

    fun readToken(): String? {
        val encrypted = preferences.getString(TOKEN_KEY, null) ?: return null
        return runCatching { decrypt(encrypted) }.getOrNull()
    }

    fun saveProfile(profile: UserProfile?) {
        if (profile == null) {
            preferences.edit().remove(PROFILE_KEY).apply()
            return
        }
        val json = JSONObject().apply {
            put("id", profile.id)
            put("full_name", profile.full_name)
            put("phone_number", profile.phone_number)
            put("account_status", profile.account_status)
            put("created_at_millis", profile.created_at_millis)
        }
        preferences.edit().putString(PROFILE_KEY, encrypt(json.toString())).apply()
    }

    fun readProfile(): UserProfile? = preferences.getString(PROFILE_KEY, null)?.let { encrypted ->
        runCatching {
            JSONObject(decrypt(encrypted)).let { json ->
                UserProfile(
                    id = json.optInt("id"),
                    full_name = json.optString("full_name"),
                    phone_number = json.optString("phone_number"),
                    account_status = json.optString("account_status"),
                    created_at_millis = json.optLong("created_at_millis")
                )
            }
        }.getOrNull()
    }

    fun saveSubscription(subscription: SubscriptionInfo?) {
        if (subscription == null) {
            preferences.edit().remove(SUBSCRIPTION_KEY).apply()
            return
        }
        val json = JSONObject().apply {
            put("id", subscription.id)
            put("plan_name", subscription.plan_name)
            put("start_date", subscription.start_date)
            put("expiry_date", subscription.expiry_date)
            put("status", subscription.status)
            put("expiry_at_millis", subscription.expiry_at_millis)
            put("duration", subscription.duration)
            put("price", subscription.price)
        }
        preferences.edit().putString(SUBSCRIPTION_KEY, encrypt(json.toString())).apply()
    }

    fun readSubscription(): SubscriptionInfo? = preferences.getString(SUBSCRIPTION_KEY, null)?.let { encrypted ->
        runCatching {
            JSONObject(decrypt(encrypted)).let { json ->
                SubscriptionInfo(
                    id = json.optInt("id"),
                    plan_name = json.optString("plan_name"),
                    start_date = json.optString("start_date"),
                    expiry_date = json.optString("expiry_date"),
                    status = json.optString("status"),
                    expiry_at_millis = json.optLong("expiry_at_millis"),
                    duration = json.optInt("duration"),
                    price = json.optString("price")
                )
            }
        }.getOrNull()
    }

    fun saveSubscriptionStatus(status: String?) {
        if (status == null) {
            preferences.edit().remove(SUBSCRIPTION_STATUS_KEY).apply()
        } else {
            preferences.edit().putString(SUBSCRIPTION_STATUS_KEY, encrypt(status)).apply()
        }
    }

    fun readSubscriptionStatus(): String? = preferences.getString(SUBSCRIPTION_STATUS_KEY, null)?.let { encrypted ->
        runCatching { decrypt(encrypted) }.getOrNull()
    }

    fun clear() {
        preferences.edit().clear().apply()
    }

    private fun getOrCreateKey(): SecretKey {
        val existing = keyStore.getEntry(KEY_ALIAS, null) as? KeyStore.SecretKeyEntry
        if (existing != null) return existing.secretKey

        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        generator.init(
            KeyGenParameterSpec.Builder(KEY_ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .build()
        )
        return generator.generateKey()
    }

    private fun encrypt(value: String): String {
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, getOrCreateKey())
        val payload = cipher.doFinal(value.toByteArray(Charsets.UTF_8))
        val iv = cipher.iv
        val combined = ByteArray(4 + iv.size + payload.size)
        java.nio.ByteBuffer.wrap(combined).putInt(iv.size).put(iv).put(payload)
        return Base64.encodeToString(combined, Base64.NO_WRAP)
    }

    private fun decrypt(value: String): String {
        val combined = Base64.decode(value, Base64.NO_WRAP)
        val ivLength = java.nio.ByteBuffer.wrap(combined).int
        val iv = combined.copyOfRange(4, 4 + ivLength)
        val payload = combined.copyOfRange(4 + ivLength, combined.size)
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.DECRYPT_MODE, getOrCreateKey(), GCMParameterSpec(GCM_TAG_LENGTH, iv))
        return cipher.runCatching { doFinal(payload).toString(Charsets.UTF_8) }.getOrThrow()
    }

    companion object {
        private const val KEY_ALIAS = "telebirr_account_session_key"
        private const val TOKEN_KEY = "encrypted_auth_token"
        private const val PROFILE_KEY = "encrypted_cached_profile"
        private const val SUBSCRIPTION_KEY = "encrypted_cached_subscription"
        private const val SUBSCRIPTION_STATUS_KEY = "encrypted_cached_subscription_status"
        private const val TRANSFORMATION = "AES/GCM/NoPadding"
        private const val GCM_TAG_LENGTH = 128
    }
}
