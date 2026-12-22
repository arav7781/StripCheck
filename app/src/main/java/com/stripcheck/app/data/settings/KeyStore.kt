@file:Suppress("DEPRECATION") // security-crypto is deprecated without a replacement; it still encrypts with the Keystore.

package com.stripcheck.app.data.settings

import android.content.Context
import android.content.SharedPreferences
import androidx.core.content.edit
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import com.stripcheck.app.BuildConfig
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/** The Groq key: the one typed in the app, else the one built in from local.properties. */
class KeyStore(private val context: Context) {
    private val prefs: SharedPreferences? by lazy {
        // A restored or damaged file cannot be decrypted. Start again rather than crash; the user pastes the key once more.
        runCatching(::open).recoverCatching {
            context.deleteSharedPreferences(FILE)
            open()
        }.getOrNull()
    }
    private val state by lazy { MutableStateFlow(read()) }

    val key: StateFlow<String> get() = state
    val hasBuiltInKey get() = BuildConfig.GROQ_API_KEY.isNotBlank()

    fun save(key: String) {
        prefs?.edit { putString(NAME, key.trim()) }
        state.value = key.trim().ifBlank { BuildConfig.GROQ_API_KEY }
    }

    fun clear() {
        prefs?.edit { remove(NAME) }
        state.value = read()
    }

    private fun read() = prefs?.getString(NAME, null)?.takeIf { it.isNotBlank() } ?: BuildConfig.GROQ_API_KEY

    private fun open(): SharedPreferences = EncryptedSharedPreferences.create(
        context, FILE,
        MasterKey.Builder(context).setKeyScheme(MasterKey.KeyScheme.AES256_GCM).build(),
        EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
        EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM,
    )

    private companion object {
        const val FILE = "keys"
        const val NAME = "groq"
    }
}
