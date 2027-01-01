package com.example.data

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import com.example.domain.Role
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * Encrypts the signed-in session (including refresh token) and active role
 * using a hardware-backed (when available) AES-256-GCM key in Android Keystore.
 * Never writes plaintext tokens to disk.
 */
class EncryptedSessionStore(context: Context) {

    private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun load(): UserSession? {
        val token = decrypt(prefs.getString(KEY_ACCESS_TOKEN, null)) ?: return null
        val userId = decrypt(prefs.getString(KEY_USER_ID, null)) ?: return null
        val email = decrypt(prefs.getString(KEY_EMAIL, null)) ?: "Signed-in user"
        val refreshToken = prefs.getString(KEY_REFRESH_TOKEN, null)?.let { decryptOptional(it) }.orEmpty()
        return if (token.isNotEmpty()) UserSession(token, userId, email, refreshToken) else null
    }

    fun save(session: UserSession) {
        val encToken = encrypt(session.accessToken)
        val encUserId = encrypt(session.userId)
        val encEmail = encrypt(session.email)
        val encRefresh = if (session.refreshToken.isNotEmpty()) encrypt(session.refreshToken) else null
        if (encToken == null || encUserId == null || encEmail == null) return
        prefs.edit().apply {
            putString(KEY_ACCESS_TOKEN, encToken)
            putString(KEY_USER_ID, encUserId)
            putString(KEY_EMAIL, encEmail)
            if (encRefresh != null) {
                putString(KEY_REFRESH_TOKEN, encRefresh)
            } else {
                remove(KEY_REFRESH_TOKEN)
            }
        }.apply()
    }

    fun saveActiveRole(role: Role?) {
        if (role == null) {
            prefs.edit().remove(KEY_ACTIVE_ROLE).apply()
        } else {
            prefs.edit().putString(KEY_ACTIVE_ROLE, role.name).apply()
        }
    }

    fun loadActiveRole(): Role? = try {
        prefs.getString(KEY_ACTIVE_ROLE, null)?.let { Role.valueOf(it) }
    } catch (_: IllegalArgumentException) {
        null
    }

    fun clear() {
        prefs.edit().clear().apply()
    }

    private fun getOrCreateKey(): SecretKey {
        val keyStore = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
        val existing = keyStore.getKey(KEY_ALIAS, null) as? SecretKey
        if (existing != null) return existing

        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE)
        val spec = KeyGenParameterSpec.Builder(
            KEY_ALIAS,
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT,
        )
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256)
            .setRandomizedEncryptionRequired(true)
            .build()
        generator.init(spec)
        return generator.generateKey()
    }

    private fun encrypt(plaintext: String): String? {
        return try {
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.ENCRYPT_MODE, getOrCreateKey())
            val iv = Base64.encodeToString(cipher.iv, Base64.NO_WRAP)
            val data = Base64.encodeToString(
                cipher.doFinal(plaintext.toByteArray(Charsets.UTF_8)),
                Base64.NO_WRAP,
            )
            "$iv:$data"
        } catch (_: Exception) {
            null
        }
    }

    private fun decrypt(encoded: String?): String? {
        if (encoded.isNullOrEmpty()) return null
        return try {
            val parts = encoded.split(":", limit = 2)
            if (parts.size != 2) {
                clear()
                return null
            }
            val iv = Base64.decode(parts[0], Base64.NO_WRAP)
            val ciphertext = Base64.decode(parts[1], Base64.NO_WRAP)
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.DECRYPT_MODE, getOrCreateKey(), GCMParameterSpec(GCM_TAG_BITS, iv))
            String(cipher.doFinal(ciphertext), Charsets.UTF_8)
        } catch (_: Exception) {
            clear()
            null
        }
    }

    private fun decryptOptional(encoded: String): String? = try {
        val parts = encoded.split(":", limit = 2)
        if (parts.size != 2) null else {
            val iv = Base64.decode(parts[0], Base64.NO_WRAP)
            val ciphertext = Base64.decode(parts[1], Base64.NO_WRAP)
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.DECRYPT_MODE, getOrCreateKey(), GCMParameterSpec(GCM_TAG_BITS, iv))
            String(cipher.doFinal(ciphertext), Charsets.UTF_8)
        }
    } catch (_: Exception) {
        null
    }

    private companion object {
        const val ANDROID_KEYSTORE = "AndroidKeyStore"
        const val KEY_ALIAS = "stampmate_session_key_v1"
        const val TRANSFORMATION = "AES/GCM/NoPadding"
        const val GCM_TAG_BITS = 128
        const val PREFS_NAME = "stampmate_session_enc"
        const val KEY_ACCESS_TOKEN = "access_token"
        const val KEY_REFRESH_TOKEN = "refresh_token"
        const val KEY_USER_ID = "user_id"
        const val KEY_EMAIL = "email"
        const val KEY_ACTIVE_ROLE = "active_role"
    }
}
