package com.stripcheck.app.data.settings

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.store by preferencesDataStore("settings")

data class Settings(
    val onboarded: Boolean = false,
    val haptics: Boolean = true,
    /** Look for new lists once a day. */
    val watch: Boolean = true,
    /** May "Say it back" send words, voice and photo to the AI agents? Null until the user has been asked. */
    val agents: Boolean? = null,
    val demoMode: Boolean = false,
    val demoMedicines: Set<Long> = emptySet(),
    val demoMembers: Set<Long> = emptySet(),
)

/** Settings on this phone. The language is kept by AppCompat, the Groq key by [KeyStore]. */
class SettingsStore(private val context: Context) {
    val settings: Flow<Settings> = context.store.data.map { p ->
        Settings(
            onboarded = p[ONBOARDED] ?: false,
            haptics = p[HAPTICS] ?: true,
            watch = p[WATCH] ?: true,
            agents = p[AGENTS],
            demoMode = p[DEMO] ?: false,
            demoMedicines = p[DEMO_MEDICINES].orEmpty().map(String::toLong).toSet(),
            demoMembers = p[DEMO_MEMBERS].orEmpty().map(String::toLong).toSet(),
        )
    }

    suspend fun current() = settings.first()

    suspend fun setOnboarded(done: Boolean) = put { it[ONBOARDED] = done }

    suspend fun setHaptics(on: Boolean) = put { it[HAPTICS] = on }

    suspend fun setWatch(on: Boolean) = put { it[WATCH] = on }

    suspend fun setAgents(allowed: Boolean?) = put { if (allowed == null) it.remove(AGENTS) else it[AGENTS] = allowed }

    suspend fun setDemo(on: Boolean, medicines: Set<Long>, members: Set<Long>) = put {
        it[DEMO] = on
        it[DEMO_MEDICINES] = medicines.map(Long::toString).toSet()
        it[DEMO_MEMBERS] = members.map(Long::toString).toSet()
    }

    private suspend fun put(change: (androidx.datastore.preferences.core.MutablePreferences) -> Unit) {
        context.store.edit { change(it) }
    }

    private companion object {
        val ONBOARDED = booleanPreferencesKey("onboarded")
        val HAPTICS = booleanPreferencesKey("haptics")
        val WATCH = booleanPreferencesKey("daily_watch")
        val AGENTS = booleanPreferencesKey("ai_agents")
        val DEMO = booleanPreferencesKey("demo_mode")
        val DEMO_MEDICINES = stringSetPreferencesKey("demo_medicines")
        val DEMO_MEMBERS = stringSetPreferencesKey("demo_members")
    }
}
