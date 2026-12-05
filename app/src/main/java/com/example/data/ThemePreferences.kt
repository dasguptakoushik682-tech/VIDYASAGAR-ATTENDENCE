package com.example.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.model.ThemeMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.themeDataStore: DataStore<Preferences> by
  preferencesDataStore(name = "vidyasagar_theme_prefs")

class ThemePreferences(private val context: Context) {
  private val themeKey = stringPreferencesKey("theme_mode")
  private val suppressAutoSignInKey = booleanPreferencesKey("suppress_auto_sign_in")

  val themeModeFlow: Flow<ThemeMode> =
    context.themeDataStore.data.map { prefs ->
      ThemeMode.fromRaw(prefs[themeKey])
    }

  val suppressAutoSignInFlow: Flow<Boolean> =
    context.themeDataStore.data.map { prefs ->
      prefs[suppressAutoSignInKey] ?: false
    }

  suspend fun saveLocalTheme(mode: ThemeMode) {
    context.themeDataStore.edit { prefs ->
      prefs[themeKey] = mode.name
    }
  }

  suspend fun setSuppressAutoSignIn(suppress: Boolean) {
    context.themeDataStore.edit { prefs ->
      prefs[suppressAutoSignInKey] = suppress
    }
  }

  suspend fun resetAllForFactoryReset() {
    context.themeDataStore.edit { prefs ->
      prefs.clear()
      prefs[themeKey] = ThemeMode.SYSTEM.name
      prefs[suppressAutoSignInKey] = true
    }
  }
}
