package com.cinemasub.livetranslate.data

import android.content.Context
import android.content.SharedPreferences
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import com.cinemasub.livetranslate.model.AppSettings
import com.cinemasub.livetranslate.model.AsrMode
import com.cinemasub.livetranslate.model.SmartTranslationProvider
import com.cinemasub.livetranslate.model.SubtitleColorPreset
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first

private val Context.settingsDataStore: DataStore<Preferences> by preferencesDataStore(name = "cinemasub_settings")

class SettingsRepository(private val context: Context) {

    private val encryptedPrefs: SharedPreferences = createEncryptedPrefs(context)
    private val secretsFlow = MutableStateFlow(readSecrets())

    private object Keys {
        val ASR_MODE = stringPreferencesKey("asr_mode")
        val AUTO_DETECT = booleanPreferencesKey("auto_detect")
        val SELECTED_LANG = stringPreferencesKey("selected_lang")
        val SMART_PROVIDER = stringPreferencesKey("smart_provider")
        val SMART_MODEL = stringPreferencesKey("smart_model")
        val SMART_BASE_URL = stringPreferencesKey("smart_base_url")
        val SMART_HINT = stringPreferencesKey("smart_hint")

        val FONT_SIZE = floatPreferencesKey("font_size_sp")
        val BG_OPACITY = floatPreferencesKey("bg_opacity")
        val VERT_POS = floatPreferencesKey("vertical_pos_fraction")
        val SHOW_ORIGINAL = booleanPreferencesKey("show_original")
        val MAX_LINES = intPreferencesKey("max_lines")
        val SUB_COLOR = longPreferencesKey("subtitle_color_argb")
        val TEXT_SHADOW = booleanPreferencesKey("text_shadow_enabled")
        val AUTO_CLEAR_SEC = floatPreferencesKey("auto_clear_sec")
        val TOUCH_LOCKED = booleanPreferencesKey("touch_through_locked")
        val SHOW_BUBBLE = booleanPreferencesKey("show_quick_bubble")
    }

    private data class SecretPair(
        val deepgramKey: String,
        val smartKey: String
    )

    val settingsFlow: Flow<AppSettings> = combine(
        context.settingsDataStore.data,
        secretsFlow
    ) { prefs, secrets ->
        AppSettings(
            asrMode = prefs[Keys.ASR_MODE]?.let { runCatching { AsrMode.valueOf(it) }.getOrNull() }
                ?: AsrMode.OFFLINE_VOSK,
            autoDetectLanguage = prefs[Keys.AUTO_DETECT] ?: false,
            selectedLanguageCode = prefs[Keys.SELECTED_LANG] ?: "en",
            smartTranslationProvider = prefs[Keys.SMART_PROVIDER]?.let {
                runCatching { SmartTranslationProvider.valueOf(it) }.getOrNull()
            } ?: SmartTranslationProvider.NONE,
            smartTranslationModel = prefs[Keys.SMART_MODEL] ?: "gemini-2.0-flash",
            smartTranslationBaseUrl = prefs[Keys.SMART_BASE_URL] ?: "https://api.openai.com/v1",
            smartTranslationSystemHint = prefs[Keys.SMART_HINT] ?: "ترجمة حوار أفلام ومسلسلات",
            fontSizeSp = prefs[Keys.FONT_SIZE] ?: 20f,
            backgroundOpacity = prefs[Keys.BG_OPACITY] ?: 0.68f,
            verticalPositionFraction = prefs[Keys.VERT_POS] ?: 0.12f,
            showOriginalText = prefs[Keys.SHOW_ORIGINAL] ?: false,
            maxLines = (prefs[Keys.MAX_LINES] ?: 2).coerceIn(1, 2),
            subtitleColorArgb = prefs[Keys.SUB_COLOR] ?: SubtitleColorPreset.WHITE.argb,
            textShadowEnabled = prefs[Keys.TEXT_SHADOW] ?: true,
            autoClearSeconds = prefs[Keys.AUTO_CLEAR_SEC] ?: 4.5f,
            touchThroughLocked = prefs[Keys.TOUCH_LOCKED] ?: false,
            showQuickBubble = prefs[Keys.SHOW_BUBBLE] ?: true,
            deepgramApiKey = secrets.deepgramKey,
            smartTranslationApiKey = secrets.smartKey
        )
    }

    suspend fun getCurrentSettings(): AppSettings = settingsFlow.first()

    suspend fun update(transform: (AppSettings) -> AppSettings) {
        val current = getCurrentSettings()
        val updated = transform(current)
        context.settingsDataStore.edit { prefs ->
            prefs[Keys.ASR_MODE] = updated.asrMode.name
            prefs[Keys.AUTO_DETECT] = updated.autoDetectLanguage
            prefs[Keys.SELECTED_LANG] = updated.selectedLanguageCode
            prefs[Keys.SMART_PROVIDER] = updated.smartTranslationProvider.name
            prefs[Keys.SMART_MODEL] = updated.smartTranslationModel.trim()
            prefs[Keys.SMART_BASE_URL] = updated.smartTranslationBaseUrl.trim()
            prefs[Keys.SMART_HINT] = updated.smartTranslationSystemHint.trim()
            prefs[Keys.FONT_SIZE] = updated.fontSizeSp.coerceIn(14f, 34f)
            prefs[Keys.BG_OPACITY] = updated.backgroundOpacity.coerceIn(0f, 0.95f)
            prefs[Keys.VERT_POS] = updated.verticalPositionFraction.coerceIn(0.03f, 0.85f)
            prefs[Keys.SHOW_ORIGINAL] = updated.showOriginalText
            prefs[Keys.MAX_LINES] = updated.maxLines.coerceIn(1, 2)
            prefs[Keys.SUB_COLOR] = updated.subtitleColorArgb
            prefs[Keys.TEXT_SHADOW] = updated.textShadowEnabled
            prefs[Keys.AUTO_CLEAR_SEC] = updated.autoClearSeconds.coerceIn(2f, 10f)
            prefs[Keys.TOUCH_LOCKED] = updated.touchThroughLocked
            prefs[Keys.SHOW_BUBBLE] = updated.showQuickBubble
        }
        if (updated.deepgramApiKey != current.deepgramApiKey ||
            updated.smartTranslationApiKey != current.smartTranslationApiKey
        ) {
            encryptedPrefs.edit()
                .putString("deepgram_api_key", updated.deepgramApiKey.trim())
                .putString("smart_translation_api_key", updated.smartTranslationApiKey.trim())
                .apply()
            secretsFlow.value = SecretPair(
                updated.deepgramApiKey.trim(),
                updated.smartTranslationApiKey.trim()
            )
        }
    }

    private fun readSecrets(): SecretPair = SecretPair(
        deepgramKey = encryptedPrefs.getString("deepgram_api_key", "") ?: "",
        smartKey = encryptedPrefs.getString("smart_translation_api_key", "") ?: ""
    )

    private fun createEncryptedPrefs(context: Context): SharedPreferences {
        return try {
            val masterKey = MasterKey.Builder(context)
                .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
                .build()
            EncryptedSharedPreferences.create(
                context,
                "cinemasub_secrets",
                masterKey,
                EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
                EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM
            )
        } catch (_: Exception) {
            // Reset corrupted keystore preferences cleanly instead of crashing at startup
            context.deleteSharedPreferences("cinemasub_secrets")
            val masterKey = MasterKey.Builder(context)
                .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
                .build()
            EncryptedSharedPreferences.create(
                context,
                "cinemasub_secrets",
                masterKey,
                EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
                EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM
            )
        }
    }
}
