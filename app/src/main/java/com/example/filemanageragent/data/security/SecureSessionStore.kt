package com.example.filemanageragent.data.security

import android.annotation.SuppressLint
import android.content.Context
import android.os.Build
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import com.example.filemanageragent.data.remote.AuthTokensDto
import com.example.filemanageragent.data.remote.PrincipalType
import com.google.gson.Gson
import java.security.KeyStore
import java.util.UUID
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class StoredSession(
    val tokenType: String,
    val accessToken: String,
    val accessTokenExpiresAtMillis: Long,
    val refreshToken: String,
    val refreshTokenExpiresAtMillis: Long,
    val principalType: PrincipalType,
    val principalId: Long? = null,
    val displayName: String,
    val usesServerAiKey: Boolean,
)

// Authentication writes are deliberately synchronous: callers must never observe a session or
// completed logout before the encrypted credential change is durable on disk.
@SuppressLint("ApplySharedPref")
class SecureSessionStore(context: Context) {
    private val preferences = context.getSharedPreferences(PREFERENCES_NAME, Context.MODE_PRIVATE)
    private val gson = Gson()
    private val mutableSession = MutableStateFlow(read())

    val sessionFlow: StateFlow<StoredSession?> = mutableSession.asStateFlow()
    val installationId: String = preferences.getString(KEY_INSTALLATION_ID, null)
        ?: UUID.randomUUID().toString().also {
            preferences.edit().putString(KEY_INSTALLATION_ID, it).commit()
        }
    val deviceName: String = listOf(Build.MANUFACTURER, Build.MODEL)
        .filter { it.isNotBlank() }
        .joinToString(" ")
        .ifBlank { "Android" }

    @Synchronized
    fun save(tokens: AuthTokensDto): StoredSession {
        val now = System.currentTimeMillis()
        val session = StoredSession(
            tokenType = tokens.tokenType,
            accessToken = tokens.accessToken,
            accessTokenExpiresAtMillis = now + tokens.accessTokenExpiresIn * 1_000L,
            refreshToken = tokens.refreshToken,
            refreshTokenExpiresAtMillis = now + tokens.refreshTokenExpiresIn * 1_000L,
            principalType = tokens.principalType,
            principalId = tokens.principalId,
            displayName = tokens.displayName,
            usesServerAiKey = tokens.usesServerAiKey,
        )
        val cipher = Cipher.getInstance(TRANSFORMATION).apply {
            init(Cipher.ENCRYPT_MODE, getOrCreateKey())
        }
        val encrypted = cipher.doFinal(gson.toJson(session).toByteArray(Charsets.UTF_8))
        preferences.edit()
            .putString(KEY_CIPHERTEXT, Base64.encodeToString(encrypted, Base64.NO_WRAP))
            .putString(KEY_IV, Base64.encodeToString(cipher.iv, Base64.NO_WRAP))
            .commit()
        mutableSession.value = session
        return session
    }

    @Synchronized
    fun read(): StoredSession? {
        val encrypted = preferences.getString(KEY_CIPHERTEXT, null) ?: return null
        val iv = preferences.getString(KEY_IV, null) ?: return null
        return runCatching {
            val cipher = Cipher.getInstance(TRANSFORMATION).apply {
                init(
                    Cipher.DECRYPT_MODE,
                    getOrCreateKey(),
                    GCMParameterSpec(128, Base64.decode(iv, Base64.NO_WRAP)),
                )
            }
            val json = cipher.doFinal(Base64.decode(encrypted, Base64.NO_WRAP))
                .toString(Charsets.UTF_8)
            gson.fromJson(json, StoredSession::class.java)
        }.getOrElse {
            preferences.edit().remove(KEY_CIPHERTEXT).remove(KEY_IV).commit()
            null
        }
    }

    fun accessToken(): String? = read()?.accessToken

    @Synchronized
    fun clear() {
        preferences.edit().remove(KEY_CIPHERTEXT).remove(KEY_IV).commit()
        mutableSession.value = null
    }

    private fun getOrCreateKey(): SecretKey {
        val keyStore = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (keyStore.getKey(KEY_ALIAS, null) as? SecretKey)?.let { return it }
        return KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore").run {
            init(
                KeyGenParameterSpec.Builder(
                    KEY_ALIAS,
                    KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT,
                )
                    .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                    .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                    .build()
            )
            generateKey()
        }
    }

    private companion object {
        const val PREFERENCES_NAME = "secure_backend_session"
        const val KEY_ALIAS = "filemate_backend_session_key"
        const val KEY_CIPHERTEXT = "session_ciphertext"
        const val KEY_IV = "session_iv"
        const val KEY_INSTALLATION_ID = "installation_id"
        const val TRANSFORMATION = "AES/GCM/NoPadding"
    }
}
