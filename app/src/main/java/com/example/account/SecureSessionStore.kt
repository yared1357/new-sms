package com.example.account

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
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
        private const val TRANSFORMATION = "AES/GCM/NoPadding"
        private const val GCM_TAG_LENGTH = 128
    }
}
