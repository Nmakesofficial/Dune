package com.example.data

import android.content.Context
import androidx.core.os.ConfigurationCompat
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.model.AccountProfile
import com.example.model.AdsPreferences
import com.example.model.AppLanguage
import com.example.model.AppThemeMode
import com.example.model.ArabicFontStyle
import com.example.model.EnglishFontStyle
import com.example.model.DunePreferences
import com.example.model.ParentalControlsConfig
import com.example.model.SafetyLevel
import com.example.model.SubscriptionPlan
import com.example.model.TrainingDataPrefs
import com.example.model.UsageStats
import com.example.model.VoicePace
import com.example.model.VoicePreset
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

// Internal on-disk filename for the app preferences.
private val Context.duneDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "dune_preferences"
)

private const val RULES_DELIMITER = "\u001F"

class PreferencesRepository(private val context: Context) {

    companion object {
        /** Maps a BCP-47 / ISO language tag to [AppLanguage.ARABIC] or [AppLanguage.ENGLISH]. */
        fun resolveDefaultAppLanguage(languageCode: String?): AppLanguage {
            val normalized = languageCode.orEmpty().trim().lowercase(Locale.ROOT)
            return if (normalized == "ar" || normalized.startsWith("ar-") || normalized.startsWith("ar_")) {
                AppLanguage.ARABIC
            } else {
                AppLanguage.ENGLISH
            }
        }

        /** Reads the phone's current default language (Arabic -> AR, English or anything else -> EN). */
        fun resolveDeviceDefaultLanguage(context: Context? = null): AppLanguage {
            val systemLang = context?.let {
                runCatching {
                    ConfigurationCompat.getLocales(it.resources.configuration).get(0)?.language
                }.getOrNull()
            } ?: Locale.getDefault().language
            return resolveDefaultAppLanguage(systemLang)
        }
    }

    private object Keys {
        val AUTO_READ_VOICE = booleanPreferencesKey("auto_read_voice")
        val AUTO_SEND_DICTATION = booleanPreferencesKey("auto_send_dictation")
        val DONT_SHARE_VOICE = booleanPreferencesKey("dont_share_voice")
        val VOICE_PRESET = stringPreferencesKey("voice_preset")
        val VOICE_PACE = stringPreferencesKey("voice_pace")
        val SYSTEM_VOICE_NAME = stringPreferencesKey("system_voice_name")
        val VOICE_LANGUAGE_AUTO = booleanPreferencesKey("voice_language_auto")
        val VOICE_LANGUAGE = stringPreferencesKey("voice_language")
        val DICTATION_LANGUAGE_AUTO = booleanPreferencesKey("dictation_language_auto")
        val DICTATION_LANGUAGE = stringPreferencesKey("dictation_language")
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val LANGUAGE = stringPreferencesKey("app_language")
        val ENGLISH_FONT = stringPreferencesKey("english_font")
        val ARABIC_FONT = stringPreferencesKey("arabic_font")
        val FONT_SCALE = floatPreferencesKey("font_scale")
        val PLAN = stringPreferencesKey("subscription_plan")

        // Parental security
        val PARENTAL_ENABLED = booleanPreferencesKey("parental_enabled")
        val PARENTAL_PIN = stringPreferencesKey("parental_pin")
        val PARENTAL_SAFETY = stringPreferencesKey("parental_safety")
        val PARENTAL_RULES = stringPreferencesKey("parental_rules")
        val PARENTAL_NOTES = booleanPreferencesKey("parental_send_notes")
        val PARENTAL_EMAIL = stringPreferencesKey("parental_email")

        // Training data
        val SHARE_TEXT = booleanPreferencesKey("train_share_text")
        val SHARE_VOICE = booleanPreferencesKey("train_share_voice")
        val SHARE_CODE = booleanPreferencesKey("train_share_code")
        val SHARE_FILES = booleanPreferencesKey("train_share_files")
        val SHARE_SHOPPING = booleanPreferencesKey("train_share_shopping")

        // Analytics (opt-in, default off)
        val ANALYTICS_CONSENT = booleanPreferencesKey("analytics_consent")

        // Ads
        val PERSONALIZED_ADS = booleanPreferencesKey("ads_personalized")
        val SPONSORED_OFFERS = booleanPreferencesKey("ads_sponsored")

        // Account
        val DISPLAY_NAME = stringPreferencesKey("account_display_name")
        val EMAIL = stringPreferencesKey("account_email")
        val PHOTO_URL = stringPreferencesKey("account_photo_url")
        val LAST_NAME_CHANGE_MS = longPreferencesKey("account_last_name_change_ms")

        // Usage counters (reset daily)
        val USAGE_DATE = stringPreferencesKey("usage_date")
        val USAGE_MESSAGES = intPreferencesKey("usage_messages")
        val USAGE_RESEARCH = intPreferencesKey("usage_research")
        val USAGE_DEV_BUILDS = intPreferencesKey("usage_dev_builds")
        val USAGE_VOICE_MIN = intPreferencesKey("usage_voice_min")
        val USAGE_IMAGES = intPreferencesKey("usage_images")
        val USAGE_STREAK = intPreferencesKey("usage_streak")

        // Connected seller store
        val STORE_NAME = stringPreferencesKey("store_name")
        val STORE_PLATFORM = stringPreferencesKey("store_platform")
        val STORE_URL = stringPreferencesKey("store_url")
    }

    private fun todayKey(): String =
        SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())

    val preferencesFlow: Flow<DunePreferences> = context.duneDataStore.data
        .catch { emit(emptyPreferences()) }
        .map { prefs ->
            val parsedTheme = AppThemeMode.entries.firstOrNull { it.name == prefs[Keys.THEME_MODE] }
                ?: AppThemeMode.PURE_WHITE
            val deviceDefaultLang = resolveDeviceDefaultLanguage(context)
            val parsedLang = AppLanguage.entries.firstOrNull { it.name == prefs[Keys.LANGUAGE] }
                ?: deviceDefaultLang
            val parsedVoiceLang = AppLanguage.entries.firstOrNull { it.name == prefs[Keys.VOICE_LANGUAGE] }
                ?: parsedLang
            val parsedVoiceLangAuto = prefs[Keys.VOICE_LANGUAGE_AUTO] ?: true
            val parsedDictationLang = AppLanguage.entries.firstOrNull { it.name == prefs[Keys.DICTATION_LANGUAGE] }
                ?: parsedLang
            val parsedDictationLangAuto = prefs[Keys.DICTATION_LANGUAGE_AUTO] ?: true
            val parsedEnFont = EnglishFontStyle.entries.firstOrNull { it.name == prefs[Keys.ENGLISH_FONT] }
                ?: EnglishFontStyle.DEFAULT
            val parsedArFont = ArabicFontStyle.entries.firstOrNull { it.name == prefs[Keys.ARABIC_FONT] }
                ?: ArabicFontStyle.DEFAULT
            val parsedVoicePreset = VoicePreset.entries.firstOrNull { it.name == prefs[Keys.VOICE_PRESET] }
                ?: VoicePreset.WARM
            val parsedVoicePace = VoicePace.entries.firstOrNull { it.name == prefs[Keys.VOICE_PACE] }
                ?: VoicePace.NORMAL
            val parsedPlan = SubscriptionPlan.entries.firstOrNull { it.name == prefs[Keys.PLAN] }
                ?: SubscriptionPlan.FREE
            val parsedSafety = SafetyLevel.entries.firstOrNull { it.name == prefs[Keys.PARENTAL_SAFETY] }
                ?: SafetyLevel.BALANCED

            val defaultRules = ParentalControlsConfig().bindingRules
            val rawRules = prefs[Keys.PARENTAL_RULES]
            val parsedRules = if (rawRules == null) {
                defaultRules
            } else if (rawRules.isEmpty()) {
                emptyList()
            } else {
                rawRules.split(RULES_DELIMITER).filter { it.isNotBlank() }
            }

            val dontShareVoice = prefs[Keys.DONT_SHARE_VOICE] ?: true
            val isSameDay = prefs[Keys.USAGE_DATE] == todayKey()

            DunePreferences(
                autoReadVoiceReplies = prefs[Keys.AUTO_READ_VOICE] ?: true,
                autoSendDictation = prefs[Keys.AUTO_SEND_DICTATION] ?: false,
                dontShareVoiceConversations = dontShareVoice,
                voicePreset = parsedVoicePreset,
                voicePace = parsedVoicePace,
                selectedSystemVoiceName = prefs[Keys.SYSTEM_VOICE_NAME].orEmpty(),
                voiceLanguageAuto = parsedVoiceLangAuto,
                voiceLanguage = parsedVoiceLang,
                dictationLanguageAuto = parsedDictationLangAuto,
                dictationLanguage = parsedDictationLang,
                themeMode = parsedTheme,
                language = parsedLang,
                englishFont = parsedEnFont,
                arabicFont = parsedArFont,
                fontScale = (prefs[Keys.FONT_SCALE] ?: 1f).coerceIn(0.85f, 1.3f),
                plan = parsedPlan,
                parental = ParentalControlsConfig(
                    enabled = prefs[Keys.PARENTAL_ENABLED] ?: false,
                    safetyLevel = parsedSafety,
                    bindingRules = parsedRules,
                    sendParentNotes = prefs[Keys.PARENTAL_NOTES] ?: false,
                    parentEmail = prefs[Keys.PARENTAL_EMAIL].orEmpty()
                ),
                trainingData = TrainingDataPrefs(
                    shareTextChats = prefs[Keys.SHARE_TEXT] ?: false,
                    shareVoiceChats = if (dontShareVoice) false else (prefs[Keys.SHARE_VOICE] ?: false),
                    shareCodeSnippets = prefs[Keys.SHARE_CODE] ?: false,
                    shareUploadedFiles = prefs[Keys.SHARE_FILES] ?: false,
                    shareShoppingSignals = prefs[Keys.SHARE_SHOPPING] ?: false
                ),
                ads = AdsPreferences(
                    personalizedAds = prefs[Keys.PERSONALIZED_ADS] ?: false,
                    sponsoredOffers = prefs[Keys.SPONSORED_OFFERS] ?: true
                ),
                account = AccountProfile(
                    displayName = prefs[Keys.DISPLAY_NAME]?.takeIf { it.isNotBlank() } ?: "Local Guest",
                    email = prefs[Keys.EMAIL]?.takeIf { it.isNotBlank() }.orEmpty(),
                    photoUrl = AccountProfile.normalizePhotoUrl(prefs[Keys.PHOTO_URL]),
                    lastNameChangedMillis = prefs[Keys.LAST_NAME_CHANGE_MS] ?: 0L
                ),
                usage = UsageStats(
                    messagesToday = if (isSameDay) (prefs[Keys.USAGE_MESSAGES] ?: 0) else 0,
                    researchToday = if (isSameDay) (prefs[Keys.USAGE_RESEARCH] ?: 0) else 0,
                    devBuildsToday = if (isSameDay) (prefs[Keys.USAGE_DEV_BUILDS] ?: 0) else 0,
                    voiceMinutesToday = if (isSameDay) (prefs[Keys.USAGE_VOICE_MIN] ?: 0) else 0,
                    imagesToday = if (isSameDay) (prefs[Keys.USAGE_IMAGES] ?: 0) else 0,
                    streakDays = (prefs[Keys.USAGE_STREAK] ?: 1).coerceAtLeast(1)
                ),
                connectedStoreName = prefs[Keys.STORE_NAME].orEmpty(),
                connectedStorePlatform = prefs[Keys.STORE_PLATFORM]?.takeIf { it.isNotBlank() } ?: "Shopify",
                connectedStoreUrl = prefs[Keys.STORE_URL].orEmpty(),
                analyticsConsent = prefs[Keys.ANALYTICS_CONSENT] ?: false
            )
        }

    suspend fun setAutoReadVoiceReplies(enabled: Boolean) {
        context.duneDataStore.edit { it[Keys.AUTO_READ_VOICE] = enabled }
    }

    suspend fun setAutoSendDictation(enabled: Boolean) {
        context.duneDataStore.edit { it[Keys.AUTO_SEND_DICTATION] = enabled }
    }

    suspend fun setDontShareVoiceConversations(enabled: Boolean) {
        context.duneDataStore.edit {
            it[Keys.DONT_SHARE_VOICE] = enabled
            if (enabled) it[Keys.SHARE_VOICE] = false
        }
    }

    suspend fun setVoicePreset(preset: VoicePreset) {
        context.duneDataStore.edit { it[Keys.VOICE_PRESET] = preset.name }
    }

    suspend fun setVoicePace(pace: VoicePace) {
        context.duneDataStore.edit { it[Keys.VOICE_PACE] = pace.name }
    }

    suspend fun setSystemVoiceName(name: String) {
        context.duneDataStore.edit { it[Keys.SYSTEM_VOICE_NAME] = name }
    }

    suspend fun setVoiceLanguageAuto(enabled: Boolean) {
        context.duneDataStore.edit { it[Keys.VOICE_LANGUAGE_AUTO] = enabled }
    }

    suspend fun setVoiceLanguage(language: AppLanguage) {
        context.duneDataStore.edit {
            it[Keys.VOICE_LANGUAGE_AUTO] = false
            it[Keys.VOICE_LANGUAGE] = language.name
        }
    }

    suspend fun setDictationLanguageAuto(enabled: Boolean) {
        context.duneDataStore.edit { it[Keys.DICTATION_LANGUAGE_AUTO] = enabled }
    }

    suspend fun setDictationLanguage(language: AppLanguage) {
        context.duneDataStore.edit {
            it[Keys.DICTATION_LANGUAGE_AUTO] = false
            it[Keys.DICTATION_LANGUAGE] = language.name
        }
    }

    suspend fun setThemeMode(mode: AppThemeMode) {
        context.duneDataStore.edit { it[Keys.THEME_MODE] = mode.name }
    }

    suspend fun setLanguage(language: AppLanguage) {
        context.duneDataStore.edit {
            it[Keys.LANGUAGE] = language.name
            it[Keys.VOICE_LANGUAGE] = language.name
        }
    }

    suspend fun setEnglishFont(style: EnglishFontStyle) {
        context.duneDataStore.edit { it[Keys.ENGLISH_FONT] = style.name }
    }

    suspend fun setFontScale(scale: Float) {
        context.duneDataStore.edit { it[Keys.FONT_SCALE] = scale.coerceIn(0.85f, 1.3f) }
    }

    suspend fun setArabicFont(style: ArabicFontStyle) {
        context.duneDataStore.edit { it[Keys.ARABIC_FONT] = style.name }
    }

    suspend fun setSubscriptionPlan(plan: SubscriptionPlan) {
        context.duneDataStore.edit { it[Keys.PLAN] = plan.name }
    }

    suspend fun updateParental(config: ParentalControlsConfig) {
        context.duneDataStore.edit {
            it[Keys.PARENTAL_ENABLED] = config.enabled
            it.remove(Keys.PARENTAL_PIN)
            it[Keys.PARENTAL_SAFETY] = config.safetyLevel.name
            it[Keys.PARENTAL_RULES] = config.bindingRules.joinToString(RULES_DELIMITER)
            it[Keys.PARENTAL_NOTES] = config.sendParentNotes
            it[Keys.PARENTAL_EMAIL] = config.parentEmail
        }
    }

    suspend fun updateTrainingData(training: TrainingDataPrefs) {
        context.duneDataStore.edit {
            it[Keys.SHARE_TEXT] = training.shareTextChats
            it[Keys.SHARE_VOICE] = training.shareVoiceChats
            it[Keys.DONT_SHARE_VOICE] = !training.shareVoiceChats
            it[Keys.SHARE_CODE] = training.shareCodeSnippets
            it[Keys.SHARE_FILES] = training.shareUploadedFiles
            it[Keys.SHARE_SHOPPING] = training.shareShoppingSignals
        }
    }

    suspend fun setAnalyticsConsent(enabled: Boolean) {
        context.duneDataStore.edit { it[Keys.ANALYTICS_CONSENT] = enabled }
    }

    suspend fun updateAds(ads: AdsPreferences) {
        context.duneDataStore.edit {
            it[Keys.PERSONALIZED_ADS] = ads.personalizedAds
            it[Keys.SPONSORED_OFFERS] = ads.sponsoredOffers
        }
    }

    suspend fun updateDisplayName(newName: String, changedAtMillis: Long) {
        context.duneDataStore.edit {
            it[Keys.DISPLAY_NAME] = newName.trim()
            it[Keys.LAST_NAME_CHANGE_MS] = changedAtMillis
        }
    }

    suspend fun updateEmail(newEmail: String) {
        context.duneDataStore.edit { it[Keys.EMAIL] = newEmail.trim() }
    }

    /** Mirrors the Firebase Auth user; a different account never inherits the previous profile. */
    suspend fun syncAccount(email: String, displayName: String, photoUrl: String? = null) {
        context.duneDataStore.edit { prefs ->
            val cleanEmail = email.trim()
            val cleanName = displayName.trim()
            val normalizedPhoto = AccountProfile.normalizePhotoUrl(photoUrl)
            val accountChanged = !prefs[Keys.EMAIL].equals(cleanEmail, ignoreCase = true)
            prefs[Keys.EMAIL] = cleanEmail
            if (cleanName.isNotEmpty() && (accountChanged || prefs[Keys.DISPLAY_NAME].isNullOrBlank())) {
                prefs[Keys.DISPLAY_NAME] = cleanName
                if (accountChanged) prefs[Keys.LAST_NAME_CHANGE_MS] = 0L
            }
            if (normalizedPhoto.isNotEmpty()) {
                prefs[Keys.PHOTO_URL] = normalizedPhoto
            } else if (accountChanged) {
                prefs.remove(Keys.PHOTO_URL)
            }
        }
    }

    suspend fun clearAccountPhoto() {
        context.duneDataStore.edit { it.remove(Keys.PHOTO_URL) }
    }

    suspend fun updateConnectedStore(name: String, platform: String, url: String) {
        context.duneDataStore.edit {
            it[Keys.STORE_NAME] = name.trim()
            it[Keys.STORE_PLATFORM] = platform.trim()
            it[Keys.STORE_URL] = url.trim()
        }
    }

    suspend fun incrementUsage(
        messages: Int = 0,
        research: Int = 0,
        devBuilds: Int = 0,
        voiceMinutes: Int = 0,
        images: Int = 0
    ) {
        val today = todayKey()
        context.duneDataStore.edit { prefs ->
            val prevDate = prefs[Keys.USAGE_DATE]
            if (prevDate != today) {
                prefs[Keys.USAGE_DATE] = today
                prefs[Keys.USAGE_MESSAGES] = messages
                prefs[Keys.USAGE_RESEARCH] = research
                prefs[Keys.USAGE_DEV_BUILDS] = devBuilds
                prefs[Keys.USAGE_VOICE_MIN] = voiceMinutes
                prefs[Keys.USAGE_IMAGES] = images
                val prevStreak = prefs[Keys.USAGE_STREAK] ?: 0
                prefs[Keys.USAGE_STREAK] = if (prevDate != null) prevStreak + 1 else 1
            } else {
                if (messages > 0) prefs[Keys.USAGE_MESSAGES] = (prefs[Keys.USAGE_MESSAGES] ?: 0) + messages
                if (research > 0) prefs[Keys.USAGE_RESEARCH] = (prefs[Keys.USAGE_RESEARCH] ?: 0) + research
                if (devBuilds > 0) prefs[Keys.USAGE_DEV_BUILDS] = (prefs[Keys.USAGE_DEV_BUILDS] ?: 0) + devBuilds
                if (voiceMinutes > 0) prefs[Keys.USAGE_VOICE_MIN] = (prefs[Keys.USAGE_VOICE_MIN] ?: 0) + voiceMinutes
                if (images > 0) prefs[Keys.USAGE_IMAGES] = (prefs[Keys.USAGE_IMAGES] ?: 0) + images
            }
        }
    }

    suspend fun loadRateLimitTimestamps(userKey: String): List<Long> {
        val sanitizedKey = userKey.trim().ifEmpty { "local_guest" }.take(64)
        val prefKey = stringPreferencesKey("gemini_rate_timestamps_$sanitizedKey")
        val prefs = context.duneDataStore.data
            .catch { emit(emptyPreferences()) }
            .first()
        val raw = prefs[prefKey].orEmpty()
        return if (raw.isBlank()) {
            emptyList()
        } else {
            raw.split(',').mapNotNull { it.toLongOrNull() }
        }
    }

    suspend fun saveRateLimitTimestamps(userKey: String, timestamps: List<Long>) {
        val sanitizedKey = userKey.trim().ifEmpty { "local_guest" }.take(64)
        val prefKey = stringPreferencesKey("gemini_rate_timestamps_$sanitizedKey")
        context.duneDataStore.edit { prefs ->
            if (timestamps.isEmpty()) {
                prefs.remove(prefKey)
            } else {
                prefs[prefKey] = timestamps.joinToString(",")
            }
        }
    }

    suspend fun clearAllUserData() {
        context.duneDataStore.edit { prefs ->
            prefs.clear()
        }
    }
}
