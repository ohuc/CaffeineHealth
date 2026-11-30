package com.uc.caffeine.data

import android.content.Context
import android.net.Uri
import android.text.format.DateFormat
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.uc.caffeine.util.CaffeineTolerance
import com.uc.caffeine.util.coerceConsumptionDuration
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.time.DayOfWeek
import java.time.LocalTime
import java.time.ZoneId
import java.util.Locale
import java.util.UUID

// Extension property to create DataStore
private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "user_settings")
// Android's backup rules allowlist user_settings only. A restored profile should not enable exports.
private val Context.dailyBackupStore: DataStore<Preferences> by preferencesDataStore(name = "daily_local_backup")
private val dailyBackupFolderChanges = Mutex()

object SettingsKeys {
    val HALF_LIFE_MINUTES = intPreferencesKey("half_life_minutes")
    val SLEEP_THRESHOLD_MG = intPreferencesKey("sleep_threshold_mg")
    val ABSORPTION_RATE_MINUTES = intPreferencesKey("absorption_rate_minutes")
    val SLEEP_TIME_HOUR = intPreferencesKey("sleep_time_hour")
    val SLEEP_TIME_MINUTE = intPreferencesKey("sleep_time_minute")
    val THEME_MODE = stringPreferencesKey("theme_mode")
    val USE_DYNAMIC_COLOR = booleanPreferencesKey("use_dynamic_color")
    val EXPRESSIVE_BLUR = booleanPreferencesKey("expressive_blur")
    val USE_24_HOUR_CLOCK = booleanPreferencesKey("use_24_hour_clock")
    val DATE_FORMAT = stringPreferencesKey("date_format")
    val USE_SYSTEM_TIME_ZONE = booleanPreferencesKey("use_system_time_zone")
    val TIME_ZONE_ID = stringPreferencesKey("time_zone_id")
    val ONBOARDING_COMPLETE = booleanPreferencesKey("onboarding_complete")
    val CYP1A2_GENOTYPE = stringPreferencesKey("cyp1a2_genotype")
    val AHR_GENOTYPE = stringPreferencesKey("ahr_genotype")
    val HORMONAL_STATUS = stringPreferencesKey("hormonal_status")
    val HEALTH_CONNECT_ENABLED = booleanPreferencesKey("health_connect_enabled")
    val HC_SLEEP_ENABLED = booleanPreferencesKey("hc_sleep_enabled")
    val HC_SLEEP_MODE = stringPreferencesKey("hc_sleep_mode")
    val HC_SLEEP_TIME_HOUR = intPreferencesKey("hc_sleep_time_hour")
    val HC_SLEEP_TIME_MINUTE = intPreferencesKey("hc_sleep_time_minute")
    val INACTIVITY_REMINDER_ENABLED = booleanPreferencesKey("inactivity_reminder_enabled")
    val DAILY_REMINDER_TIMES = stringSetPreferencesKey("daily_reminder_times")
    val LAST_APP_OPENED_AT = longPreferencesKey("last_app_opened_at")
    val WHATS_NEW_SEEN = stringSetPreferencesKey("whats_new_seen")
    val HOME_VIEW_MODE = stringPreferencesKey("home_view_mode")
    val STICKY_HOME_CHART = booleanPreferencesKey("sticky_home_chart")
    val COLOR_PALETTE = stringPreferencesKey("color_palette")
    val WEEKLY_SLEEP_ROTA_ENABLED = booleanPreferencesKey("weekly_sleep_rota_enabled")
    val WEEKLY_SLEEP_ROTA = stringSetPreferencesKey("weekly_sleep_rota")
    val CAFFEINE_COACH_ENABLED = booleanPreferencesKey("caffeine_coach_enabled")
    val COACH_TOLERANCE_ENABLED = booleanPreferencesKey("coach_tolerance_enabled")
    val COACH_TOLERANCE_SEED_MG = intPreferencesKey("coach_tolerance_seed_mg")
    val EXPOSURE_FEEDBACK = stringPreferencesKey("exposure_feedback")
    val DISPLAY_MG_PER_KG = booleanPreferencesKey("display_mg_per_kg")
    val ADORA2A_GENOTYPE = stringPreferencesKey("adora2a_genotype")
    val COACH_DAILY_CEILING = intPreferencesKey("coach_daily_ceiling")
    val RECENT_SERVINGS_COUNT = intPreferencesKey("recent_servings_count")
    val AUTOMATION_ENABLED = booleanPreferencesKey("automation_enabled")
    val DEFAULT_DURATION_MINUTES = intPreferencesKey("default_duration_minutes")
    val CATEGORY_DURATION_MINUTES = stringSetPreferencesKey("category_duration_minutes")
    val DRINK_DURATION_MINUTES = stringSetPreferencesKey("drink_duration_minutes")

    // Raw onboarding profile factors
    val PROFILE_AGE_BUCKET = stringPreferencesKey("profile_age_bucket")
    val PROFILE_WEIGHT_VALUE = intPreferencesKey("profile_weight_value")
    val PROFILE_WEIGHT_UNIT = stringPreferencesKey("profile_weight_unit")
    val PROFILE_HAS_INSOMNIA = stringPreferencesKey("profile_has_insomnia")
    val PROFILE_SMOKING_HABIT = stringPreferencesKey("profile_smoking_habit")
    val PROFILE_HEAVY_ALCOHOL = stringPreferencesKey("profile_heavy_alcohol")
    val PROFILE_HEAVY_CAFFEINE = stringPreferencesKey("profile_heavy_caffeine")
    val PROFILE_LIVER_DISEASE = stringPreferencesKey("profile_liver_disease")
    val PROFILE_MEDICATIONS = stringSetPreferencesKey("profile_medications")
}

/**
 * Repository for user preferences using DataStore.
 * 
 * Provides persistent storage for caffeine tracking personalization:
 * - Half-life (varies by person: 3-7 hours)
 * - Sleep threshold (how much caffeine is "safe" for sleep)
 * - Absorption rate (how fast caffeine enters bloodstream)
 */
class SettingsRepository(private val context: Context) {

    // Device-local scheduling preferences are deliberately outside imported UserSettings.
    private val dailyBackupEnabled = booleanPreferencesKey("daily_local_backup_enabled")
    private val dailyBackupProblem = stringPreferencesKey("daily_local_backup_problem")
    private val dailyBackupFolderUri = stringPreferencesKey("daily_local_backup_folder_uri")
    private val dailyBackupFolderName = stringPreferencesKey("daily_local_backup_folder_name")
    private val dailyBackupWriterId = stringPreferencesKey("daily_local_backup_writer_id")

    internal val dailyBackupStatus: Flow<DailyBackupStatus> = context.dailyBackupStore.data.map { prefs ->
        DailyBackupStatus(
            enabled = prefs[dailyBackupEnabled] ?: false,
            problem = DailyBackupProblem.entries.firstOrNull { it.name == prefs[dailyBackupProblem] },
            folder = prefs[dailyBackupFolderUri]?.let { uri ->
                DailyBackupFolder(uri, prefs[dailyBackupFolderName].orEmpty(),
                    UUID.fromString(checkNotNull(prefs[dailyBackupWriterId])))
            },
        )
    }

    internal suspend fun setDailyBackupEnabled(enabled: Boolean) {
        context.dailyBackupStore.edit { prefs ->
            prefs[dailyBackupEnabled] = enabled
            prefs.remove(dailyBackupProblem)
        }
    }

    internal suspend fun setDailyBackupProblem(folder: DailyBackupFolder?, problem: DailyBackupProblem?) {
        context.dailyBackupStore.edit { prefs ->
            if (prefs[dailyBackupEnabled] != true || prefs[dailyBackupFolderUri] != folder?.uri) return@edit
            if (problem == null) prefs.remove(dailyBackupProblem)
            else prefs[dailyBackupProblem] = problem.name
        }
    }

    internal suspend fun changeDailyBackupFolder(tree: Uri?) = dailyBackupFolderChanges.withLock {
        val store = context.dailyBackupStore
        val previous = store.data.first()[dailyBackupFolderUri]?.let(Uri::parse)
        val resolver = context.contentResolver
        val hadGrant = tree != null && resolver.persistedUriPermissions.any { it.uri == tree }
        // Keep the saved destination and its persisted grant consistent if the screen is closed.
        withContext(NonCancellable) {
            var acquired = false
            try {
                val name = tree?.let {
                    resolver.takePersistableUriPermission(it, BACKUP_FOLDER_PERMISSION_FLAGS)
                    acquired = true
                    backupFolderName(resolver, it)
                }
                store.edit { prefs ->
                    if (tree != null && name != null) {
                        prefs[dailyBackupFolderUri] = tree.toString()
                        prefs[dailyBackupFolderName] = name
                        if (prefs[dailyBackupWriterId] == null) {
                            prefs[dailyBackupWriterId] = UUID.randomUUID().toString()
                        }
                    } else {
                        prefs.remove(dailyBackupFolderUri)
                        prefs.remove(dailyBackupFolderName)
                    }
                    prefs.remove(dailyBackupProblem)
                }
            } catch (failure: Exception) {
                if (tree != null && acquired && !hadGrant) {
                    runCatching { resolver.releasePersistableUriPermission(tree, BACKUP_FOLDER_PERMISSION_FLAGS) }
                }
                throw failure
            }
            if (previous != null && previous != tree) {
                runCatching { resolver.releasePersistableUriPermission(previous, BACKUP_FOLDER_PERMISSION_FLAGS) }
            }
        }
    }

    val defaultSettings = UserSettings(
        use24HourClock = DateFormat.is24HourFormat(context),
        dateFormat = AppDateFormat.fromLocale(Locale.getDefault()),
        timeZoneId = ZoneId.systemDefault().id,
    )
    
    /**
     * Flow of current user settings.
     * Emits UserSettings with defaults if not yet configured.
     */
    val settingsFlow: Flow<UserSettings> = context.dataStore.data.map { prefs ->
        prefs.toUserSettings(defaultSettings)
    }
    
    /**
     * Update absorption rate setting.
     * @param minutes Time to peak blood concentration (typically 15-60 minutes)
     */
    suspend fun updateAbsorptionRate(minutes: Int) {
        context.dataStore.edit { prefs ->
            prefs[SettingsKeys.ABSORPTION_RATE_MINUTES] = minutes
        }
    }
    
    /**
     * Update sleep time setting.
     * @param hour Hour in 24-hour format (0-23)
     * @param minute Minute (0-59)
     */
    suspend fun updateSleepTime(hour: Int, minute: Int) {
        context.dataStore.edit { prefs ->
            prefs[SettingsKeys.SLEEP_TIME_HOUR] = hour
            prefs[SettingsKeys.SLEEP_TIME_MINUTE] = minute
        }
    }

    suspend fun updateThemeMode(themeMode: ThemeMode) {
        context.dataStore.edit { prefs ->
            prefs[SettingsKeys.THEME_MODE] = themeMode.name
        }
    }

    suspend fun updateDynamicColor(enabled: Boolean) {
        context.dataStore.edit { prefs ->
            prefs[SettingsKeys.USE_DYNAMIC_COLOR] = enabled
        }
    }

    suspend fun updateExpressiveBlur(enabled: Boolean) {
        context.dataStore.edit { prefs ->
            prefs[SettingsKeys.EXPRESSIVE_BLUR] = enabled
        }
    }

    suspend fun updateHomeViewMode(mode: HomeViewMode) {
        context.dataStore.edit { prefs ->
            prefs[SettingsKeys.HOME_VIEW_MODE] = mode.name
        }
    }

    suspend fun updateStickyHomeChart(enabled: Boolean) {
        context.dataStore.edit { prefs ->
            prefs[SettingsKeys.STICKY_HOME_CHART] = enabled
        }
    }

    suspend fun updateColorPalette(palette: AppColorPalette) {
        context.dataStore.edit { prefs ->
            prefs[SettingsKeys.COLOR_PALETTE] = palette.name
        }
    }

    suspend fun updateUse24HourClock(enabled: Boolean) {
        context.dataStore.edit { prefs ->
            prefs[SettingsKeys.USE_24_HOUR_CLOCK] = enabled
        }
    }

    suspend fun updateDateFormat(dateFormat: AppDateFormat) {
        context.dataStore.edit { prefs ->
            prefs[SettingsKeys.DATE_FORMAT] = dateFormat.name
        }
    }

    suspend fun updateUseSystemTimeZone(enabled: Boolean) {
        context.dataStore.edit { prefs ->
            prefs[SettingsKeys.USE_SYSTEM_TIME_ZONE] = enabled
        }
    }

    suspend fun updateTimeZoneId(timeZoneId: String) {
        context.dataStore.edit { prefs ->
            // Picking a manual zone implies the user wants to stop matching the system.
            prefs[SettingsKeys.TIME_ZONE_ID] = timeZoneId
            prefs[SettingsKeys.USE_SYSTEM_TIME_ZONE] = false
        }
    }

    suspend fun updateCyp1a2Genotype(genotype: Cyp1a2Genotype) {
        context.dataStore.edit { prefs ->
            prefs[SettingsKeys.CYP1A2_GENOTYPE] = genotype.name
        }
    }

    suspend fun updateAhrGenotype(genotype: AhrGenotype) {
        context.dataStore.edit { prefs ->
            prefs[SettingsKeys.AHR_GENOTYPE] = genotype.name
        }
    }

    suspend fun updateHormonalStatus(status: HormonalStatus) {
        context.dataStore.edit { prefs ->
            prefs[SettingsKeys.HORMONAL_STATUS] = status.name
        }
    }

    suspend fun updateProfileFactor(block: MutablePreferences.() -> Unit) {
        context.dataStore.edit { prefs ->
            prefs.block()
        }
    }

    suspend fun completeOnboarding(
        profile: DerivedOnboardingProfile,
        factors: ProfileFactors? = null,
        exposureDraft: OnboardingExposureDraft = OnboardingExposureDraft(),
    ) {
        require(exposureDraft.isValid())
        context.dataStore.edit { prefs ->
            val existing = prefs.toUserSettings(defaultSettings)
            val resolved = exposureDraft.resolve(profile, existing, factors)
            prefs.writeOnboardingCompletion(profile.copy(
                halfLifeMinutes = resolved.halfLifeMinutes, sleepThresholdMg = resolved.sleepThresholdMg))
            exposureDraft.synchronizedFactors(resolved.profileFactors, resolved.hormonalStatus)?.let { prefs.writeProfileFactors(it) }
            if (factors == null && exposureDraft.hormonal != null) {
                val synced = exposureDraft.synchronizedFactors(existing.profileFactors, resolved.hormonalStatus)
                if (synced != null) prefs[SettingsKeys.PROFILE_MEDICATIONS] = synced.medications
            }
            prefs.writeOnboardingExposure(resolved)
            // Everything is new to someone who just installed, so there's nothing to catch up on.
            prefs[SettingsKeys.WHATS_NEW_SEEN] = allNewFeatureNames()
        }
    }

    suspend fun markOnboardingComplete() {
        context.dataStore.edit { prefs ->
            prefs[SettingsKeys.ONBOARDING_COMPLETE] = true
        }
    }

    suspend fun updateHealthConnectEnabled(enabled: Boolean) {
        context.dataStore.edit { prefs ->
            prefs[SettingsKeys.HEALTH_CONNECT_ENABLED] = enabled
        }
    }

    suspend fun updateHcSleepEnabled(enabled: Boolean) {
        context.dataStore.edit { prefs ->
            prefs[SettingsKeys.HC_SLEEP_ENABLED] = enabled
        }
    }

    suspend fun updateHcSleepMode(mode: HcSleepMode) {
        context.dataStore.edit { prefs ->
            prefs[SettingsKeys.HC_SLEEP_MODE] = mode.name
        }
    }

    suspend fun saveHcSleepTime(hour: Int, minute: Int) {
        context.dataStore.edit { prefs ->
            prefs[SettingsKeys.HC_SLEEP_TIME_HOUR] = hour
            prefs[SettingsKeys.HC_SLEEP_TIME_MINUTE] = minute
        }
    }

    suspend fun clearHcSleepTime() {
        context.dataStore.edit { prefs ->
            prefs.remove(SettingsKeys.HC_SLEEP_TIME_HOUR)
            prefs.remove(SettingsKeys.HC_SLEEP_TIME_MINUTE)
        }
    }

    suspend fun updateInactivityReminderEnabled(enabled: Boolean) {
        context.dataStore.edit { prefs ->
            prefs[SettingsKeys.INACTIVITY_REMINDER_ENABLED] = enabled
        }
    }

    suspend fun updateDailyReminderTimes(times: Set<String>) {
        context.dataStore.edit { prefs ->
            prefs[SettingsKeys.DAILY_REMINDER_TIMES] = times
        }
    }

    suspend fun markWhatsNewSeen() {
        context.dataStore.edit { prefs ->
            prefs[SettingsKeys.WHATS_NEW_SEEN] = allNewFeatureNames()
        }
    }

    suspend fun updateWeeklySleepRotaEnabled(enabled: Boolean) {
        context.dataStore.edit { prefs ->
            prefs[SettingsKeys.WEEKLY_SLEEP_ROTA_ENABLED] = enabled
        }
    }

    suspend fun setWeeklySleepRotaEntry(day: DayOfWeek, time: LocalTime) {
        context.dataStore.edit { prefs ->
            val current = (prefs[SettingsKeys.WEEKLY_SLEEP_ROTA] ?: emptySet()).toMutableSet()
            current.removeAll { it.startsWith("${day.name}=") }
            current.add("${day.name}=%02d:%02d".format(time.hour, time.minute))
            prefs[SettingsKeys.WEEKLY_SLEEP_ROTA] = current
        }
    }

    suspend fun clearWeeklySleepRotaEntry(day: DayOfWeek) {
        context.dataStore.edit { prefs ->
            val current = (prefs[SettingsKeys.WEEKLY_SLEEP_ROTA] ?: emptySet()).toMutableSet()
            current.removeAll { it.startsWith("${day.name}=") }
            prefs[SettingsKeys.WEEKLY_SLEEP_ROTA] = current
        }
    }

    suspend fun updateCaffeineCoachEnabled(enabled: Boolean) {
        context.dataStore.edit { prefs ->
            prefs[SettingsKeys.CAFFEINE_COACH_ENABLED] = enabled
        }
    }

    suspend fun updateCoachToleranceEnabled(enabled: Boolean) {
        context.dataStore.edit { prefs ->
            prefs[SettingsKeys.COACH_TOLERANCE_ENABLED] = enabled
        }
    }

    suspend fun updateCoachToleranceSeedMg(mg: Int) {
        context.dataStore.edit { prefs ->
            prefs[SettingsKeys.COACH_TOLERANCE_SEED_MG] = mg.coerceIn(0, CaffeineTolerance.MAX_SEED_MG_PER_DAY)
        }
    }

    suspend fun recordExposureFeedback(feedback: com.uc.caffeine.util.ExposureFeedback) {
        if (feedback.strength !in -1..1 || feedback.timeMillis <= 0) return
        context.dataStore.edit { prefs ->
            val existing = com.uc.caffeine.util.ExposureFeedback.decode(prefs[SettingsKeys.EXPOSURE_FEEDBACK].orEmpty())
            prefs[SettingsKeys.EXPOSURE_FEEDBACK] = com.uc.caffeine.util.ExposureFeedback.encode(com.uc.caffeine.util.ExposureFeedback.append(existing, feedback))
        }
    }

    suspend fun clearExposureFeedback() {
        context.dataStore.edit { it.remove(SettingsKeys.EXPOSURE_FEEDBACK) }
    }

    suspend fun updateDisplayMgPerKg(enabled: Boolean) {
        context.dataStore.edit { it[SettingsKeys.DISPLAY_MG_PER_KG] = enabled }
    }
    suspend fun updateAdora2aGenotype(value: String) {
        context.dataStore.edit { it[SettingsKeys.ADORA2A_GENOTYPE] = value.takeIf { it in setOf("CC", "CT", "TT") } ?: "NOT_SET" }
    }
    suspend fun updateCoachDailyCeiling(mg: Int) {
        context.dataStore.edit { it[SettingsKeys.COACH_DAILY_CEILING] = mg.coerceIn(0, 400) }
    }

    suspend fun updateRecentServingsCount(count: Int) {
        context.dataStore.edit { prefs ->
            prefs[SettingsKeys.RECENT_SERVINGS_COUNT] = count.coerceIn(0, MAX_RECENT_SERVINGS)
        }
    }

    suspend fun updateAutomationEnabled(enabled: Boolean) {
        context.dataStore.edit { prefs ->
            prefs[SettingsKeys.AUTOMATION_ENABLED] = enabled
        }
    }

    suspend fun updateDefaultDurationMinutes(minutes: Int) {
        context.dataStore.edit { prefs ->
            prefs[SettingsKeys.DEFAULT_DURATION_MINUTES] = coerceConsumptionDuration(minutes)
        }
    }

    /** Sets (or with null, clears) the default "time to finish" for one category. */
    suspend fun setCategoryDurationMinutes(categoryKey: String, minutes: Int?) {
        editDurationMap(SettingsKeys.CATEGORY_DURATION_MINUTES, categoryKey, minutes)
    }

    /** Sets (or with null, clears) the default "time to finish" for one drink, by item ID. */
    suspend fun setDrinkDurationMinutes(itemId: String, minutes: Int?) {
        if (itemId.isBlank()) return
        editDurationMap(SettingsKeys.DRINK_DURATION_MINUTES, itemId, minutes)
    }

    private suspend fun editDurationMap(
        key: Preferences.Key<Set<String>>,
        mapKey: String,
        minutes: Int?,
    ) {
        context.dataStore.edit { prefs ->
            val current = decodeDurationMap(prefs[key]).toMutableMap()
            if (minutes == null) current.remove(mapKey) else current[mapKey] = minutes
            prefs[key] = encodeDurationMap(current)
        }
    }

    suspend fun recordAppOpened() {
        context.dataStore.edit { prefs ->
            prefs[SettingsKeys.LAST_APP_OPENED_AT] = System.currentTimeMillis()
        }
    }

    suspend fun getLastAppOpenedAt(): Long {
        return context.dataStore.data.map { prefs ->
            prefs[SettingsKeys.LAST_APP_OPENED_AT] ?: 0L
        }.first()
    }

    suspend fun importSettings(settings: UserSettings, mergeExposureFeedback: Boolean = false,
        hasDailyCeiling: Boolean = true, hasDisplayUnit: Boolean = true, hasAdora2a: Boolean = true) {
        context.dataStore.edit { prefs ->
            prefs[SettingsKeys.HALF_LIFE_MINUTES] = settings.halfLifeMinutes
            prefs[SettingsKeys.SLEEP_THRESHOLD_MG] = settings.sleepThresholdMg
            if (!mergeExposureFeedback || hasDisplayUnit) prefs[SettingsKeys.DISPLAY_MG_PER_KG] = settings.displayMgPerKg
            if (!mergeExposureFeedback || hasAdora2a) prefs[SettingsKeys.ADORA2A_GENOTYPE] = settings.adora2aGenotype
            prefs[SettingsKeys.ABSORPTION_RATE_MINUTES] = settings.absorptionRateMinutes
            prefs[SettingsKeys.SLEEP_TIME_HOUR] = settings.sleepTimeHour
            prefs[SettingsKeys.SLEEP_TIME_MINUTE] = settings.sleepTimeMinute
            prefs[SettingsKeys.THEME_MODE] = settings.themeMode.name
            prefs[SettingsKeys.HOME_VIEW_MODE] = settings.homeViewMode.name
            prefs[SettingsKeys.STICKY_HOME_CHART] = settings.stickyHomeChart
            prefs[SettingsKeys.COLOR_PALETTE] = settings.colorPalette.name
            prefs[SettingsKeys.USE_DYNAMIC_COLOR] = settings.useDynamicColor
            prefs[SettingsKeys.EXPRESSIVE_BLUR] = settings.expressiveBlur
            prefs[SettingsKeys.USE_24_HOUR_CLOCK] = settings.use24HourClock
            prefs[SettingsKeys.DATE_FORMAT] = settings.dateFormat.name
            prefs[SettingsKeys.USE_SYSTEM_TIME_ZONE] = settings.useSystemTimeZone
            prefs[SettingsKeys.TIME_ZONE_ID] = settings.timeZoneId
            prefs[SettingsKeys.CYP1A2_GENOTYPE] = settings.cyp1a2Genotype.name
            prefs[SettingsKeys.AHR_GENOTYPE] = settings.ahrGenotype.name
            prefs[SettingsKeys.HORMONAL_STATUS] = settings.hormonalStatus.name
            prefs[SettingsKeys.ONBOARDING_COMPLETE] = true
            val pf = settings.profileFactors
            // A replacement backup must not inherit stale profile modifiers from this device.
            if (!mergeExposureFeedback) {
                prefs.remove(SettingsKeys.PROFILE_AGE_BUCKET)
                prefs.remove(SettingsKeys.PROFILE_HAS_INSOMNIA)
                prefs.remove(SettingsKeys.PROFILE_SMOKING_HABIT)
                prefs.remove(SettingsKeys.PROFILE_HEAVY_ALCOHOL)
                prefs.remove(SettingsKeys.PROFILE_HEAVY_CAFFEINE)
                prefs.remove(SettingsKeys.PROFILE_LIVER_DISEASE)
                prefs.remove(SettingsKeys.PROFILE_MEDICATIONS)
            }
            pf.ageBucket?.let { prefs[SettingsKeys.PROFILE_AGE_BUCKET] = it }
            prefs[SettingsKeys.PROFILE_WEIGHT_VALUE] = pf.weightValue
            prefs[SettingsKeys.PROFILE_WEIGHT_UNIT] = pf.weightUnit
            pf.hasInsomnia?.let { prefs[SettingsKeys.PROFILE_HAS_INSOMNIA] = it.toString() }
            pf.smokingHabit?.let { prefs[SettingsKeys.PROFILE_SMOKING_HABIT] = it }
            pf.heavyAlcohol?.let { prefs[SettingsKeys.PROFILE_HEAVY_ALCOHOL] = it.toString() }
            pf.heavyCaffeine?.let { prefs[SettingsKeys.PROFILE_HEAVY_CAFFEINE] = it.toString() }
            pf.liverDisease?.let { prefs[SettingsKeys.PROFILE_LIVER_DISEASE] = it }
            if (pf.medications.isNotEmpty()) {
                prefs[SettingsKeys.PROFILE_MEDICATIONS] = pf.medications
            }
            prefs[SettingsKeys.WEEKLY_SLEEP_ROTA_ENABLED] = settings.weeklySleepRotaEnabled
            prefs[SettingsKeys.WEEKLY_SLEEP_ROTA] = encodeWeeklySleepRota(settings.weeklySleepRota)
            prefs[SettingsKeys.CAFFEINE_COACH_ENABLED] = settings.caffeineCoachEnabled
            prefs[SettingsKeys.COACH_TOLERANCE_ENABLED] = settings.coachToleranceEnabled
            prefs[SettingsKeys.COACH_TOLERANCE_SEED_MG] =
                settings.coachToleranceSeedMg.coerceIn(0, CaffeineTolerance.MAX_SEED_MG_PER_DAY)
            val importedFeedback = com.uc.caffeine.util.ExposureFeedback.decode(settings.exposureFeedback)
            val previousFeedback = if (mergeExposureFeedback) com.uc.caffeine.util.ExposureFeedback.decode(
                prefs[SettingsKeys.EXPOSURE_FEEDBACK].orEmpty()) else emptyList()
            prefs[SettingsKeys.EXPOSURE_FEEDBACK] = com.uc.caffeine.util.ExposureFeedback.encode(com.uc.caffeine.util.ExposureFeedback.merge(previousFeedback, importedFeedback))
            if (!mergeExposureFeedback || hasDailyCeiling) {
                prefs[SettingsKeys.COACH_DAILY_CEILING] = settings.coachDailyCeilingMg.coerceIn(0, 400)
            }
            prefs[SettingsKeys.RECENT_SERVINGS_COUNT] = settings.recentServingsCount.coerceIn(0, MAX_RECENT_SERVINGS)
            prefs[SettingsKeys.DEFAULT_DURATION_MINUTES] = coerceConsumptionDuration(settings.defaultDurationMinutes)
            prefs[SettingsKeys.CATEGORY_DURATION_MINUTES] = encodeDurationMap(settings.categoryDurationMinutes)
            prefs[SettingsKeys.DRINK_DURATION_MINUTES] = encodeDurationMap(settings.drinkDurationMinutes)
            // Automation opt-in is not imported: letting other apps write to the log is a
            // per-device trust decision, like the Health Connect grants below.
            // HC enabled flags and cached sleep time are deliberately not imported —
            // they're bound to this device's Health Connect permission grants.
            prefs[SettingsKeys.HC_SLEEP_MODE] = settings.hcSleepMode.name
        }
    }
}

internal fun Preferences.toUserSettings(defaultSettings: UserSettings): UserSettings {
    val hasLegacyProfilePrefs = this.hasLegacyProfilePrefs()

    return UserSettings(
        halfLifeMinutes = this[SettingsKeys.HALF_LIFE_MINUTES] ?: defaultSettings.halfLifeMinutes,
        sleepThresholdMg = this[SettingsKeys.SLEEP_THRESHOLD_MG] ?: defaultSettings.sleepThresholdMg,
        absorptionRateMinutes = this[SettingsKeys.ABSORPTION_RATE_MINUTES] ?: defaultSettings.absorptionRateMinutes,
        sleepTimeHour = this[SettingsKeys.SLEEP_TIME_HOUR] ?: defaultSettings.sleepTimeHour,
        sleepTimeMinute = this[SettingsKeys.SLEEP_TIME_MINUTE] ?: defaultSettings.sleepTimeMinute,
        themeMode = ThemeMode.fromStorage(this[SettingsKeys.THEME_MODE]),
        useDynamicColor = this[SettingsKeys.USE_DYNAMIC_COLOR] ?: defaultSettings.useDynamicColor,
        expressiveBlur = this[SettingsKeys.EXPRESSIVE_BLUR] ?: defaultSettings.expressiveBlur,
        use24HourClock = this[SettingsKeys.USE_24_HOUR_CLOCK] ?: defaultSettings.use24HourClock,
        dateFormat = AppDateFormat.fromStorage(this[SettingsKeys.DATE_FORMAT]),
        // Absent for users upgrading from before this option existed → default to matching
        // the system zone, which fixes the "app zone froze while travelling" report.
        useSystemTimeZone = this[SettingsKeys.USE_SYSTEM_TIME_ZONE] ?: defaultSettings.useSystemTimeZone,
        timeZoneId = this[SettingsKeys.TIME_ZONE_ID] ?: defaultSettings.timeZoneId,
        isOnboardingComplete = this[SettingsKeys.ONBOARDING_COMPLETE] ?: hasLegacyProfilePrefs,
        profileFactors = this.toProfileFactors(),
        cyp1a2Genotype = Cyp1a2Genotype.fromStorage(this[SettingsKeys.CYP1A2_GENOTYPE]),
        ahrGenotype = AhrGenotype.fromStorage(this[SettingsKeys.AHR_GENOTYPE]),
        hormonalStatus = HormonalStatus.fromStorage(this[SettingsKeys.HORMONAL_STATUS]),
        healthConnectEnabled = this[SettingsKeys.HEALTH_CONNECT_ENABLED] ?: false,
        hcSleepEnabled = this[SettingsKeys.HC_SLEEP_ENABLED] ?: false,
        hcSleepMode = HcSleepMode.fromStorage(this[SettingsKeys.HC_SLEEP_MODE]),
        hcSleepTimeHour = this[SettingsKeys.HC_SLEEP_TIME_HOUR],
        hcSleepTimeMinute = this[SettingsKeys.HC_SLEEP_TIME_MINUTE],
        inactivityReminderEnabled = this[SettingsKeys.INACTIVITY_REMINDER_ENABLED] ?: true,
        dailyReminderTimes = this[SettingsKeys.DAILY_REMINDER_TIMES] ?: setOf("11:00", "14:00"),
        whatsNewSeen = decodeNewFeatures(this[SettingsKeys.WHATS_NEW_SEEN]),
        homeViewMode = HomeViewMode.fromStorage(this[SettingsKeys.HOME_VIEW_MODE]),
        stickyHomeChart = this[SettingsKeys.STICKY_HOME_CHART] ?: defaultSettings.stickyHomeChart,
        colorPalette = this[SettingsKeys.COLOR_PALETTE]?.let { AppColorPalette.fromStorage(it) }
            ?: if (this[SettingsKeys.USE_DYNAMIC_COLOR] != false) AppColorPalette.DYNAMIC
               else AppColorPalette.ESPRESSO,
        weeklySleepRotaEnabled = this[SettingsKeys.WEEKLY_SLEEP_ROTA_ENABLED] ?: false,
        weeklySleepRota = decodeWeeklySleepRota(this[SettingsKeys.WEEKLY_SLEEP_ROTA]),
        caffeineCoachEnabled = this[SettingsKeys.CAFFEINE_COACH_ENABLED] ?: defaultSettings.caffeineCoachEnabled,
        coachToleranceEnabled = this[SettingsKeys.COACH_TOLERANCE_ENABLED] ?: defaultSettings.coachToleranceEnabled,
        coachToleranceSeedMg = (this[SettingsKeys.COACH_TOLERANCE_SEED_MG] ?: defaultSettings.coachToleranceSeedMg)
            .coerceIn(0, CaffeineTolerance.MAX_SEED_MG_PER_DAY),
        exposureFeedback = this[SettingsKeys.EXPOSURE_FEEDBACK].orEmpty(),
        displayMgPerKg = this[SettingsKeys.DISPLAY_MG_PER_KG] ?: false,
        adora2aGenotype = this[SettingsKeys.ADORA2A_GENOTYPE]?.takeIf { it in setOf("CC", "CT", "TT") } ?: "NOT_SET",
        coachDailyCeilingMg = (this[SettingsKeys.COACH_DAILY_CEILING] ?: 400).coerceIn(0, 400),
        recentServingsCount = (this[SettingsKeys.RECENT_SERVINGS_COUNT] ?: defaultSettings.recentServingsCount)
            .coerceIn(0, MAX_RECENT_SERVINGS),
        automationEnabled = this[SettingsKeys.AUTOMATION_ENABLED] ?: false,
        defaultDurationMinutes = coerceConsumptionDuration(
            this[SettingsKeys.DEFAULT_DURATION_MINUTES] ?: defaultSettings.defaultDurationMinutes,
        ),
        categoryDurationMinutes = decodeDurationMap(this[SettingsKeys.CATEGORY_DURATION_MINUTES]),
        drinkDurationMinutes = decodeDurationMap(this[SettingsKeys.DRINK_DURATION_MINUTES]),
    )
}

/** Stored as "key=minutes" strings; the key is split off at the last '=' so it may contain one. */
internal fun encodeDurationMap(map: Map<String, Int>): Set<String> =
    map.entries.map { (key, minutes) -> "$key=${coerceConsumptionDuration(minutes)}" }.toSet()

internal fun decodeDurationMap(raw: Set<String>?): Map<String, Int> {
    if (raw.isNullOrEmpty()) return emptyMap()
    return raw.mapNotNull { entry ->
        val key = entry.substringBeforeLast('=', missingDelimiterValue = "").takeIf { it.isNotBlank() }
            ?: return@mapNotNull null
        val minutes = entry.substringAfterLast('=').toIntOrNull() ?: return@mapNotNull null
        key to coerceConsumptionDuration(minutes)
    }.toMap()
}

internal fun encodeWeeklySleepRota(rota: Map<DayOfWeek, LocalTime>): Set<String> =
    rota.entries.map { (day, time) -> "${day.name}=%02d:%02d".format(time.hour, time.minute) }.toSet()

internal fun decodeWeeklySleepRota(raw: Set<String>?): Map<DayOfWeek, LocalTime> {
    if (raw.isNullOrEmpty()) return emptyMap()
    return raw.mapNotNull { entry ->
        val parts = entry.split("=", limit = 2).takeIf { it.size == 2 } ?: return@mapNotNull null
        val day = runCatching { DayOfWeek.valueOf(parts[0]) }.getOrNull() ?: return@mapNotNull null
        val timeParts = parts[1].split(":", limit = 2).takeIf { it.size == 2 } ?: return@mapNotNull null
        val hour = timeParts[0].toIntOrNull()?.takeIf { it in 0..23 } ?: return@mapNotNull null
        val minute = timeParts[1].toIntOrNull()?.takeIf { it in 0..59 } ?: return@mapNotNull null
        day to LocalTime.of(hour, minute)
    }.toMap()
}

fun Preferences.toProfileFactors(): ProfileFactors {
    return ProfileFactors(
        ageBucket = this[SettingsKeys.PROFILE_AGE_BUCKET],
        weightValue = this[SettingsKeys.PROFILE_WEIGHT_VALUE] ?: 60,
        weightUnit = this[SettingsKeys.PROFILE_WEIGHT_UNIT] ?: "Kilograms",
        hasInsomnia = this[SettingsKeys.PROFILE_HAS_INSOMNIA]?.toBooleanStrictOrNull(),
        smokingHabit = this[SettingsKeys.PROFILE_SMOKING_HABIT],
        heavyAlcohol = this[SettingsKeys.PROFILE_HEAVY_ALCOHOL]?.toBooleanStrictOrNull(),
        heavyCaffeine = this[SettingsKeys.PROFILE_HEAVY_CAFFEINE]?.toBooleanStrictOrNull(),
        liverDisease = this[SettingsKeys.PROFILE_LIVER_DISEASE],
        medications = this[SettingsKeys.PROFILE_MEDICATIONS] ?: emptySet(),
    )
}

internal fun MutablePreferences.writeProfileFactors(factors: ProfileFactors) {
    factors.ageBucket?.let { this[SettingsKeys.PROFILE_AGE_BUCKET] = it }
    this[SettingsKeys.PROFILE_WEIGHT_VALUE] = factors.weightValue
    this[SettingsKeys.PROFILE_WEIGHT_UNIT] = factors.weightUnit
    factors.hasInsomnia?.let { this[SettingsKeys.PROFILE_HAS_INSOMNIA] = it.toString() }
    factors.smokingHabit?.let { this[SettingsKeys.PROFILE_SMOKING_HABIT] = it }
    factors.heavyAlcohol?.let { this[SettingsKeys.PROFILE_HEAVY_ALCOHOL] = it.toString() }
    factors.heavyCaffeine?.let { this[SettingsKeys.PROFILE_HEAVY_CAFFEINE] = it.toString() }
    factors.liverDisease?.let { this[SettingsKeys.PROFILE_LIVER_DISEASE] = it }
    if (factors.medications.isNotEmpty()) {
        this[SettingsKeys.PROFILE_MEDICATIONS] = factors.medications
    }

    // When OC is in the medication set, also set hormonal status
    if (factors.medications.contains("OralContraceptives")) {
        this[SettingsKeys.HORMONAL_STATUS] = HormonalStatus.ORAL_CONTRACEPTIVES.name
    }
}

internal fun MutablePreferences.writeOnboardingCompletion(profile: DerivedOnboardingProfile) {
    this[SettingsKeys.HALF_LIFE_MINUTES] = profile.halfLifeMinutes
    this[SettingsKeys.SLEEP_THRESHOLD_MG] = profile.sleepThresholdMg
    this[SettingsKeys.SLEEP_TIME_HOUR] = profile.sleepTimeHour
    this[SettingsKeys.SLEEP_TIME_MINUTE] = profile.sleepTimeMinute
    this[SettingsKeys.ONBOARDING_COMPLETE] = true
}

/** Existing keys only: onboarding introduces no new serialized settings. */
internal fun MutablePreferences.writeOnboardingExposure(settings: UserSettings) {
    this[SettingsKeys.COACH_TOLERANCE_ENABLED] = settings.coachToleranceEnabled
    this[SettingsKeys.COACH_TOLERANCE_SEED_MG] = settings.coachToleranceSeedMg
    this[SettingsKeys.DISPLAY_MG_PER_KG] = settings.displayMgPerKg
    this[SettingsKeys.ADORA2A_GENOTYPE] = settings.adora2aGenotype
    this[SettingsKeys.COACH_DAILY_CEILING] = settings.coachDailyCeilingMg
    this[SettingsKeys.CYP1A2_GENOTYPE] = settings.cyp1a2Genotype.name
    this[SettingsKeys.AHR_GENOTYPE] = settings.ahrGenotype.name
    this[SettingsKeys.HORMONAL_STATUS] = settings.hormonalStatus.name
}

private fun allNewFeatureNames(): Set<String> = NewFeature.entries.mapTo(mutableSetOf()) { it.name }

// Names from earlier releases no longer match an entry and are skipped.
private fun decodeNewFeatures(names: Set<String>?): Set<NewFeature> =
    names.orEmpty().mapNotNullTo(mutableSetOf()) { name -> NewFeature.entries.firstOrNull { it.name == name } }

internal fun Preferences.hasLegacyProfilePrefs(): Boolean {
    return this[SettingsKeys.HALF_LIFE_MINUTES] != null ||
        this[SettingsKeys.SLEEP_THRESHOLD_MG] != null ||
        this[SettingsKeys.SLEEP_TIME_HOUR] != null ||
        this[SettingsKeys.SLEEP_TIME_MINUTE] != null
}
