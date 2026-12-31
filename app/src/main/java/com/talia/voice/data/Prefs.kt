package com.talia.voice.data

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.dataStore by preferencesDataStore(name = "talia_prefs")

/** User preferences, backed by Jetpack DataStore. */
class Prefs(private val context: Context) {

    private object Keys {
        val THEME = intPreferencesKey("theme")          // 0 system, 1 dark, 2 light
        val LANG_PREF = stringPreferencesKey("lang")    // "auto" or a language code like "fa"
        val FAST_DECODE = booleanPreferencesKey("fast_decode")
        val KEEP_AUDIO = booleanPreferencesKey("keep_audio")
    }

    val theme: Flow<Int> = context.dataStore.data.map { it[Keys.THEME] ?: 0 }
    val langPref: Flow<String> = context.dataStore.data.map { it[Keys.LANG_PREF] ?: "auto" }
    val fastDecode: Flow<Boolean> = context.dataStore.data.map { it[Keys.FAST_DECODE] ?: false }
    val keepAudio: Flow<Boolean> = context.dataStore.data.map { it[Keys.KEEP_AUDIO] ?: true }

    suspend fun setTheme(v: Int) = context.dataStore.edit { it[Keys.THEME] = v }
    suspend fun setLangPref(v: String) = context.dataStore.edit { it[Keys.LANG_PREF] = v }
    suspend fun setFastDecode(v: Boolean) = context.dataStore.edit { it[Keys.FAST_DECODE] = v }
    suspend fun setKeepAudio(v: Boolean) = context.dataStore.edit { it[Keys.KEEP_AUDIO] = v }
}
