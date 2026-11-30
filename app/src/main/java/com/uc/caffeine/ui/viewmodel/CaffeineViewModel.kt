package com.uc.caffeine.ui.viewmodel

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.datastore.preferences.core.MutablePreferences
import com.uc.caffeine.data.AhrGenotype
import com.uc.caffeine.data.AppDateFormat
import com.uc.caffeine.data.HealthConnectManager
import com.uc.caffeine.data.LastNightSleep
import com.uc.caffeine.data.CaffeineDatabase
import com.uc.caffeine.data.Cyp1a2Genotype
import com.uc.caffeine.data.DailyBackupStatus
import com.uc.caffeine.data.HormonalStatus
import com.uc.caffeine.data.NewFeature
import com.uc.caffeine.data.ProfileFactors
import com.uc.caffeine.data.SettingsKeys
import com.uc.caffeine.data.SettingsRepository
import com.uc.caffeine.data.toProfileFactors
import com.uc.caffeine.data.ThemeMode
import com.uc.caffeine.data.UserSettings
import com.uc.caffeine.ui.onboarding.AgeBucket
import com.uc.caffeine.ui.onboarding.LiverDisease
import com.uc.caffeine.ui.onboarding.Medication
import com.uc.caffeine.ui.onboarding.OnboardingAnswers
import com.uc.caffeine.ui.onboarding.OnboardingProfileCalculator
import com.uc.caffeine.ui.onboarding.SmokingHabit
import com.uc.caffeine.ui.onboarding.WeightUnit
import com.uc.caffeine.R
import com.uc.caffeine.monetization.*
import com.uc.caffeine.data.model.ConsumptionEntry
import com.uc.caffeine.util.defaultDurationFor
import com.uc.caffeine.util.coerceReleaseMinutes
import com.uc.caffeine.util.resolveRecentConsumptionDuration
import com.uc.caffeine.data.model.DismissedHealthConnectRecord
import com.uc.caffeine.data.model.DrinkPreset
import com.uc.caffeine.data.model.DrinkUnit
import com.uc.caffeine.data.model.RecentDrink
import com.uc.caffeine.util.CaffeineCalculator
import com.uc.caffeine.util.CaffeineCoach
import com.uc.caffeine.util.CaffeineTolerance
import com.uc.caffeine.util.CoachInput
import com.uc.caffeine.util.CoachRecommendation
import com.uc.caffeine.util.AnalyticsRange
import com.uc.caffeine.util.AnalyticsUiState
import com.uc.caffeine.util.calculateNextBedtimeMillis
import com.uc.caffeine.util.combineDateWithTime
import com.uc.caffeine.util.calculateServingTotalCaffeine
import com.uc.caffeine.util.buildPresetConsumptionEntry
import com.uc.caffeine.data.DrinkCatalogSync
import com.uc.caffeine.util.buildAnalyticsUiState
import com.uc.caffeine.util.CategoryUtils
import com.uc.caffeine.util.ChartData
import com.uc.caffeine.util.ChartDataGenerator
import com.uc.caffeine.util.ConsumptionContributionDetail
import com.uc.caffeine.util.groupConsumptionEntriesByLocalDate
import com.uc.caffeine.util.nextStartOfDayMillis
import com.uc.caffeine.util.resolvedZoneId
import com.uc.caffeine.util.searchDrinks
import com.uc.caffeine.data.ProductLookup
import com.uc.caffeine.data.OpenFoodFacts
import com.uc.caffeine.data.ScannedProduct
import com.uc.caffeine.data.drinkMatchKey
import com.uc.caffeine.util.startOfDayMillis
import com.uc.caffeine.widget.CaffeineWidgetUpdater
import com.patrykandpatrick.vico.compose.cartesian.data.CartesianChartModelProducer
import com.patrykandpatrick.vico.compose.cartesian.data.columnSeries
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt
import java.io.File

private const val HEALTH_CONNECT_IMPORT_WINDOW_MILLIS = 30L * 24 * 60 * 60 * 1000

// Caffeine older than this is pharmacologically negligible; the coach ignores it,
// which also keeps the optimiser's timeline sampling cheap.
private const val COACH_ENTRY_WINDOW_MILLIS = 36L * 60 * 60 * 1000
private const val MILLIS_PER_DAY = 24L * 60 * 60 * 1000

sealed interface AddScreenUiEvent {
    data class DrinkLogged(val drinkName: String) : AddScreenUiEvent
    data class CustomDrinkDeleted(val drinkName: String) : AddScreenUiEvent
}

sealed interface HomeScreenUiEvent {
    data class LogActionCompleted(val message: String) : HomeScreenUiEvent
}

sealed interface MyDataUiState {
    object Idle : MyDataUiState
    object Working : MyDataUiState
    data class Success(val message: String) : MyDataUiState
    data class Error(val message: String) : MyDataUiState
}

enum class CaffeineTrend { RISING, STEADY, FALLING }

internal fun determineCaffeineTrend(
    currentLevel: Double,
    futureLevel: Double,
): CaffeineTrend {
    val delta = futureLevel - currentLevel
    if (delta > 0.01) {
        return CaffeineTrend.RISING
    }
    // Once decaying caffeine drops below 0.5 mg, the circular view rounds to "0 mg" —
    // treat negligible tail decay as steady rather than showing "Falling" at 0 mg.
    if (currentLevel < 0.5) {
        return CaffeineTrend.STEADY
    }
    // Exponential decay with a ~5h half-life drops ~1.15% in 5 minutes (e.g. ~0.08 mg at
    // 7 mg, ~0.006 mg at 0.5 mg), so a small negative threshold is needed to detect decay
    // across the full circular progress range (#56).
    return if (delta < -0.001) {
        CaffeineTrend.FALLING
    } else {
        CaffeineTrend.STEADY
    }
}

/** Settings pages that can be opened from outside Settings. */
enum class SettingsDeepLink { HealthConnect }

class CaffeineViewModel(application: Application) : AndroidViewModel(application) {
    val distributionServices = (application as com.uc.caffeine.CaffeineApplication).distributionServices
    val accessSnapshot = distributionServices.featureAccess.snapshots
    private val _featurePrompt = MutableStateFlow<ProFeature?>(null)
    val featurePrompt = _featurePrompt.asStateFlow()
    fun dismissFeaturePrompt() { _featurePrompt.value = null }
    /** Null while closed; otherwise whether the Plus page opens as the after-setup showcase. */
    private val _plusPage = MutableStateFlow<Boolean?>(null)
    val plusPage = _plusPage.asStateFlow()
    fun openPlus(showcase: Boolean = false) { _plusPage.value = showcase }
    fun closePlus() { _plusPage.value = null }
    fun requestFeature(feature: ProFeature, action: () -> Unit = {}) {
        if (distributionServices.featureAccess.canUse(feature)) action() else _featurePrompt.value = feature
    }

    /** A Settings page another screen asked to open (for example the Coach's "Connect sleep data"). */
    private val _settingsDeepLink = MutableStateFlow<SettingsDeepLink?>(null)
    val settingsDeepLink = _settingsDeepLink.asStateFlow()
    fun openSettingsPage(link: SettingsDeepLink) { _settingsDeepLink.value = link }
    fun consumeSettingsDeepLink() { _settingsDeepLink.value = null }

    private val db        = CaffeineDatabase.getDatabase(application)
    private val presetDao = db.drinkPresetDao()
    private val unitDao   = db.drinkUnitDao()
    private val logDao    = db.consumptionLogDao()
    private val dismissedHcDao = db.dismissedHcRecordDao()
    private val settingsRepo = SettingsRepository(application)
    val healthConnectManager = HealthConnectManager(application)

    private val backupManager = com.uc.caffeine.data.BackupManager(db, settingsRepo, application.filesDir)

    private val _myDataState = MutableStateFlow<MyDataUiState>(MyDataUiState.Idle)
    val myDataState: StateFlow<MyDataUiState> = _myDataState.asStateFlow()
    internal val dailyBackupStatus = settingsRepo.dailyBackupStatus
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), DailyBackupStatus())

    internal fun updateDailyBackupEnabled(enabled: Boolean) {
        viewModelScope.launch { settingsRepo.setDailyBackupEnabled(enabled) }
    }

    internal fun changeDailyBackupFolder(tree: Uri?) {
        viewModelScope.launch(Dispatchers.IO) {
            try {
                settingsRepo.changeDailyBackupFolder(tree)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                onExportError(getApplication<Application>().getString(R.string.daily_local_backup_folder_error))
            }
        }
    }
    // A backup can be much larger than the saved-instance-state Bundle. Keep the pending
    // import in the ViewModel while the owner chooses merge/replace across window changes.
    private val _pendingImportJson = MutableStateFlow<String?>(null)
    val pendingImportJson: StateFlow<String?> = _pendingImportJson.asStateFlow()

    // User settings flow
    val savedUserSettings = settingsRepo.settingsFlow.stateIn(
        scope = viewModelScope,
        started = SharingStarted.Eagerly,
        initialValue = settingsRepo.defaultSettings
    )

    private val allConsumptionEntries = logDao.getAllEntries()
    val userSettings = combine(savedUserSettings, accessSnapshot, allConsumptionEntries) { settings, _, entries ->
        com.uc.caffeine.util.HalfLifeModelSelection.resolve(settings.withEffectiveAccess(distributionServices.featureAccess), entries, System.currentTimeMillis())
    }.flowOn(Dispatchers.Default).stateIn(viewModelScope, SharingStarted.Eagerly, settingsRepo.defaultSettings.withEffectiveAccess(distributionServices.featureAccess))

    val isUserSettingsLoaded: StateFlow<Boolean> = settingsRepo.settingsFlow
        .map { true }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.Eagerly,
            initialValue = false
        )

    val showWhatsNew: StateFlow<Boolean> = settingsRepo.settingsFlow
        .map { it.isOnboardingComplete && !it.whatsNewSeen.containsAll(NewFeature.entries) }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.Eagerly,
            initialValue = false
        )

    fun markWhatsNewSeen() {
        viewModelScope.launch { settingsRepo.markWhatsNewSeen() }
    }

    // Fast ticker — 1-second interval for the live caffeine counter.
    // WhileSubscribed stops it when the app is backgrounded.
    private val liveTickerFlow = flow {
        while (true) {
            emit(System.currentTimeMillis())
            delay(1_000L)
        }
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = System.currentTimeMillis()
    )
    val liveCurrentTimeMillis: StateFlow<Long> = liveTickerFlow

    // Slow ticker — 60-second interval for chart data & bedtime prediction.
    // Regenerating the full 24-hour curve every second was causing massive GC churn.
    private val chartTickerFlow = flow {
        while (true) {
            emit(System.currentTimeMillis())
            delay(60_000L)
        }
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = System.currentTimeMillis()
    )

    // Selected category filter (null = "All", shows all categories)
    private val _selectedCategoryFilter = MutableStateFlow<String?>(null)
    val selectedCategoryFilter: StateFlow<String?> = _selectedCategoryFilter.asStateFlow()

    // Search query filter
    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()
    private val _analyticsRange = MutableStateFlow(AnalyticsRange.LAST_30_DAYS)
    val analyticsRange: StateFlow<AnalyticsRange> = _analyticsRange.asStateFlow()
    private val _customRangeStart = MutableStateFlow<java.time.LocalDate?>(null)
    private val _customRangeEnd = MutableStateFlow<java.time.LocalDate?>(null)
    private val addScreenEventsChannel = Channel<AddScreenUiEvent>(capacity = Channel.BUFFERED)
    val addScreenEvents: Flow<AddScreenUiEvent> = addScreenEventsChannel.receiveAsFlow()
    private val homeScreenEventsChannel = Channel<HomeScreenUiEvent>(capacity = Channel.BUFFERED)
    val homeScreenEvents: Flow<HomeScreenUiEvent> = homeScreenEventsChannel.receiveAsFlow()

    private val allDrinkPresets = presetDao.getAllPresets()
    val allEntriesSnapshot = allConsumptionEntries.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val isDrinkCatalogLoading: StateFlow<Boolean> = allDrinkPresets
        .map { false }
        .onStart { emit(true) }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = true
        )

    val isConsumptionEntriesLoading: StateFlow<Boolean> = allConsumptionEntries
        .map { false }
        .onStart { emit(true) }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = true
        )

    val hasExistingConsumptionHistory: StateFlow<Boolean> = allConsumptionEntries
        .map { entries -> entries.isNotEmpty() }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = false
        )

    // Full drink catalog — used by the Add screen
    val drinkPresets: StateFlow<List<DrinkPreset>> = allDrinkPresets
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = emptyList()
        )

    // Today's caffeine total — the big number
    val todayTotalMg: StateFlow<Int> = combine(
        allConsumptionEntries,
        userSettings,
        chartTickerFlow
    ) { entries, settings, currentTime ->
        val zoneId = settings.resolvedZoneId()
        val startOfDay = startOfDayMillis(currentTime, zoneId)
        val startOfNextDay = nextStartOfDayMillis(currentTime, zoneId)
        entries.asSequence()
            .filter { entry -> entry.startedAtMillis in startOfDay until startOfNextDay }
            .sumOf { entry -> entry.caffeineMg }
    }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = 0
        )

    // Today's raw entries — used by the Add screen to project caffeine level at bedtime
    val todayEntries: StateFlow<List<ConsumptionEntry>> = combine(
        allConsumptionEntries,
        userSettings,
        chartTickerFlow
    ) { entries, settings, currentTime ->
        val zoneId = settings.resolvedZoneId()
        val startOfDay = startOfDayMillis(currentTime, zoneId)
        val startOfNextDay = nextStartOfDayMillis(currentTime, zoneId)
        entries.filter { entry -> entry.startedAtMillis in startOfDay until startOfNextDay }
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = emptyList()
    )

    // The most recently logged serving combos — used by quick add on AddScreen.
    // How many is a user setting; 0 hides the section entirely.
    @OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
    val recentDrinks: StateFlow<List<RecentDrink>> = userSettings
        .map { it.recentServingsCount }
        .distinctUntilChanged()
        .flatMapLatest { count ->
            if (count <= 0) flowOf(emptyList()) else logDao.getRecentlyUsedDrinks(count)
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = emptyList()
        )

    // Grouped drink catalog by category — used by the Add screen for categorized display
    val groupedDrinkPresets: StateFlow<Map<String, List<DrinkPreset>>> =
        combine(
            drinkPresets,
            selectedCategoryFilter,
            searchQuery
        ) { drinks, filter, query ->
            val categoryFiltered = if (filter != null) {
                val lowercaseKey = CategoryUtils.getAllCategories()
                    .entries.find { it.value == filter }?.key ?: filter.lowercase()
                drinks.filter { it.category.lowercase() == lowercaseKey }
            } else {
                drinks
            }

            searchDrinks(categoryFiltered, query)
                .groupBy { it.category.lowercase() }
                .mapKeys { (category, _) -> CategoryUtils.getCategoryDisplayName(category) }
                .toSortedMap(compareBy { displayName ->
                    val lowercaseKey = CategoryUtils.getAllCategories()
                        .entries.find { it.value == displayName }?.key ?: ""
                    CategoryUtils.getCategoryOrder().indexOf(lowercaseKey)
                })
        }
            .flowOn(Dispatchers.Default)
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(5_000),
                initialValue = emptyMap()
            )

    // Full historical consumption timeline for the Home screen.
    val groupedConsumptionEntries: StateFlow<Map<LocalDate, List<ConsumptionEntry>>> = combine(
        allConsumptionEntries,
        userSettings
    ) { entries, settings ->
        groupConsumptionEntriesByLocalDate(entries, settings)
    }
        .flowOn(Dispatchers.Default)
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = emptyMap()
        )

    // Current active caffeine level with real-time decay
    val currentCaffeineLevel: StateFlow<Double> = combine(
        allConsumptionEntries,
        liveTickerFlow,
        userSettings
    ) { allEntries, currentTime, settings ->
        CaffeineCalculator.calculateCurrentLevel(
            entries = allEntries,
            currentTimeMillis = currentTime,
            halfLifeMinutes = settings.effectiveHalfLifeMinutes
        )
    }.flowOn(Dispatchers.Default)
    .stateIn(
        scope = viewModelScope,
        started = SharingStarted.Eagerly,
        initialValue = 0.0
    )

    /**
     * Predicts caffeine level at user's next bedtime.
     * Returns: Pair<caffeineLevelAtBedtime, timeUntilBedtime>
     */
    val caffeineAtBedtime: StateFlow<Pair<Double, Long>> = combine(
        allConsumptionEntries,
        userSettings,
        chartTickerFlow
    ) { allEntries, settings, _ ->
        val now = System.currentTimeMillis()
        val bedtime = calculateNextBedtimeMillis(now, settings)
        val caffeineLevel = CaffeineCalculator.calculateCurrentLevel(
            entries = allEntries,
            currentTimeMillis = bedtime,  // Calculate AT bedtime, not now
            halfLifeMinutes = settings.effectiveHalfLifeMinutes
        )
        
        Pair(caffeineLevel, bedtime)
    }.flowOn(Dispatchers.Default)
    .stateIn(
        scope = viewModelScope,
        started = SharingStarted.Eagerly,
        initialValue = Pair(0.0, System.currentTimeMillis())
    )

    // Last night's sleep from Health Connect, refreshed on app open and HC-sleep toggle.
    // In-memory only (derived/cached) — drives the personalized coach recommendation.
    private val _lastNightSleep = MutableStateFlow<LastNightSleep?>(null)

    /**
     * The Caffeine Coach's "minimum effective, optimally-timed" suggestion, or null when
     * the feature is disabled. Personalized with Health Connect sleep data when available.
     */
    val coachRecommendation: StateFlow<CoachRecommendation?> = combine(
        allConsumptionEntries,
        userSettings,
        chartTickerFlow,
        _lastNightSleep,
        accessSnapshot,
    ) { entries, settings, now, lastNight, _ ->
        if (!settings.caffeineCoachEnabled) return@combine null
        distributionServices.featureAccess.withFeature(ProFeature.Coach) {
            if (settings.coachToleranceEnabled || settings.hasPkContext) {
                val review = com.uc.caffeine.util.ExposureReview.forecast(entries, settings, now,
                    calculateNextBedtimeMillis(now, settings))
                CoachRecommendation.Hold(com.uc.caffeine.util.CoachReason.EXPOSURE_REVIEW,
                    lastNight != null, 0, review)
            } else CaffeineCoach.recommend(buildCoachInput(entries, settings, now, lastNight))
        }
    }.flowOn(Dispatchers.Default)
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = null,
        )

    /** Current exposure-adaptation estimate in mg, or null while tolerance is off. */
    val coachToleranceMg: StateFlow<Int?> = combine(
        allConsumptionEntries,
        userSettings,
        chartTickerFlow,
        accessSnapshot,
    ) { entries, settings, now, _ ->
        if (!settings.coachToleranceEnabled || !distributionServices.featureAccess.canUse(ProFeature.Coach)) return@combine null
        com.uc.caffeine.util.AdaptiveSleepReference.timeline(entries, settings, now, now, now)
            ?.at(now)?.referenceMg?.roundToInt()
    }.flowOn(Dispatchers.Default)
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = null,
        )

    private fun buildCoachInput(
        entries: List<ConsumptionEntry>,
        settings: UserSettings,
        nowMillis: Long,
        lastNight: LastNightSleep?,
    ): CoachInput {
        val zoneId = settings.resolvedZoneId()
        val recentEntries = entries.filter {
            it.startedAtMillis >= nowMillis - COACH_ENTRY_WINDOW_MILLIS
        }
        return CoachInput(
            nowMillis = nowMillis,
            entries = recentEntries,
            halfLifeMinutes = settings.effectiveHalfLifeMinutes,
            absorptionRateMinutes = settings.absorptionRateMinutes,
            sleepThresholdMg = com.uc.caffeine.util.AdaptiveSleepReference.at(entries,
                settings.copy(coachToleranceEnabled = settings.coachToleranceEnabled && distributionServices.featureAccess.canUse(ProFeature.Coach)),
                calculateNextBedtimeMillis(nowMillis, settings), nowMillis).toInt(),
            bedtimeMillis = calculateNextBedtimeMillis(nowMillis, settings),
            wakeMillis = lastNight?.wakeMillis ?: estimatedWakeMillis(nowMillis, settings, zoneId),
            lastNightSleepMinutes = lastNight?.asleepMinutes,
            zoneId = zoneId,
            // Tolerance needs weeks of history, not just the coach's recent window.
            toleranceMgPerDay = if (settings.coachToleranceEnabled) {
                CaffeineTolerance.toleranceMgPerDay(entries, nowMillis, zoneId, settings.coachToleranceSeedMg)
            } else {
                0.0
            },
        )
    }

    // Fallback wake time when no wearable sleep data: derive the wake-of-day from the
    // typical bedtime + sleep need, then take the most recent past occurrence.
    private fun estimatedWakeMillis(
        nowMillis: Long,
        settings: UserSettings,
        zoneId: java.time.ZoneId,
    ): Long {
        val dayOfWeek = Instant.ofEpochMilli(nowMillis).atZone(zoneId).dayOfWeek
        val bedtime = settings.effectiveSleepTimeFor(dayOfWeek)
        val wakeMinuteOfDay =
            (bedtime.hour * 60 + bedtime.minute + CaffeineCoach.DEFAULT_SLEEP_NEED_MINUTES) % (24 * 60)
        val wake = combineDateWithTime(nowMillis, wakeMinuteOfDay / 60, wakeMinuteOfDay % 60, settings)
        return if (wake > nowMillis) wake - MILLIS_PER_DAY else wake
    }

    // Time until peak absorption - shows when caffeine is still being absorbed
    val timeUntilPeak: StateFlow<Long?> = combine(
        allConsumptionEntries,
        liveTickerFlow,
        userSettings,
    ) { allEntries, _, settings ->
        if (allEntries.isEmpty()) return@combine null
        val now = System.currentTimeMillis()
        val peakTime = allEntries
            .asSequence()
            // An entry's peak can't lie past its search window, so entries whose window has
            // closed can't peak in the future â€” skip the per-minute scan for the whole history.
            .filter { entry -> CaffeineCalculator.peakSearchEndMillis(entry) > now }
            .map { entry ->
                CaffeineCalculator.calculatePeakTime(
                    entry = entry,
                    halfLifeMinutes = settings.effectiveHalfLifeMinutes,
                )
            }
            .filter { candidatePeakTime -> candidatePeakTime > now }
            .minOrNull()
            ?: return@combine null
        if (peakTime > now) peakTime else null
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.Eagerly,
        initialValue = null
    )

    // Both levels come from the same tick: combining with currentCaffeineLevel (itself driven by
    // liveTickerFlow) would emit twice per second and could pair a level with a newer timestamp.
    val caffeineTrend: StateFlow<CaffeineTrend> = combine(
        allConsumptionEntries,
        liveTickerFlow,
        userSettings,
    ) { allEntries, currentTime, settings ->
        val currentLevel = CaffeineCalculator.calculateCurrentLevel(
            entries = allEntries,
            currentTimeMillis = currentTime,
            halfLifeMinutes = settings.effectiveHalfLifeMinutes,
        )
        val futureLevel = CaffeineCalculator.calculateCurrentLevel(
            entries = allEntries,
            currentTimeMillis = currentTime + 5 * 60 * 1000L,
            halfLifeMinutes = settings.effectiveHalfLifeMinutes,
        )
        determineCaffeineTrend(
            currentLevel = currentLevel,
            futureLevel = futureLevel,
        )
    }.flowOn(Dispatchers.Default)
    .stateIn(
        scope = viewModelScope,
        started = SharingStarted.Eagerly,
        initialValue = CaffeineTrend.STEADY,
    )

    // Reactive all-history caffeine curve data for charting
    val chartData: StateFlow<ChartData> = combine(
        allConsumptionEntries,
        chartTickerFlow,
        userSettings,
        accessSnapshot,
    ) { entries, currentTime, settings, _ ->
        ChartDataGenerator.generateChartData(
            entries = entries,
            settings = settings,
            currentTime = currentTime,
            includeTolerance = distributionServices.featureAccess.canUse(ProFeature.Coach),
        )
    }.flowOn(Dispatchers.Default)
    .stateIn(
        scope = viewModelScope,
        started = SharingStarted.Eagerly,
        initialValue = ChartDataGenerator.generateChartData(
            entries = emptyList(),
            settings = settingsRepo.defaultSettings,
            currentTime = System.currentTimeMillis()
        )
    )

    val analyticsUiState: StateFlow<AnalyticsUiState> = combine(
        allConsumptionEntries,
        drinkPresets,
        userSettings,
        analyticsRange,
        chartTickerFlow,
        _customRangeStart,
        _customRangeEnd,
        accessSnapshot,
    ) { values ->
        @Suppress("UNCHECKED_CAST")
        buildAnalyticsUiState(
            entries = values[0] as List<ConsumptionEntry>,
            presets = values[1] as List<DrinkPreset>,
            settings = values[2] as UserSettings,
            selectedRange = effectiveAnalyticsRange(values[3] as AnalyticsRange, distributionServices.featureAccess),
            nowMillis = values[4] as Long,
            customStartDate = values[5] as? java.time.LocalDate,
            customEndDate = values[6] as? java.time.LocalDate,
            includeExtendedHistory = distributionServices.featureAccess.canUse(ProFeature.ExtendedAnalytics),
            includeTolerance = distributionServices.featureAccess.canUse(ProFeature.Coach),
        )
    }.flowOn(Dispatchers.Default)
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.Eagerly,
            initialValue = buildAnalyticsUiState(
                entries = emptyList(),
                presets = emptyList(),
                settings = settingsRepo.defaultSettings,
                selectedRange = AnalyticsRange.LAST_30_DAYS,
                nowMillis = System.currentTimeMillis(),
            ),
        )

    // ── Vico ModelProducer ─────────────────────────────────────────────────
    // Per Vico docs: "Store it in a place with sufficient persistence, such
    // as a view model." The producer shouldn't be replaced — updates happen
    // via runTransaction which already runs off the main thread.
    val chartModelProducer = CartesianChartModelProducer()
    val analyticsBedtimeChartModelProducer = CartesianChartModelProducer()
    val analyticsTimeOfDayChartModelProducer = CartesianChartModelProducer()

    init {
        // NOTE: chartModelProducer is updated inside CaffeineChart's
        // LaunchedEffect, co-located with the axis/range setup, to avoid
        // desync between model data and chart configuration.

        // One-time merge of newly-added catalog items/units (e.g. Moka, chocolate "g")
        // into databases that were seeded before they existed. No-op for fresh installs.
        viewModelScope.launch(Dispatchers.IO) {
            DrinkCatalogSync.syncIfNeeded(getApplication(), presetDao, unitDao)
        }

        // Widgets draw the palette, bedtime and sleep threshold from settings, so redraw them when
        // those change rather than at the next periodic refresh. drop(1) skips the initial load;
        // collectLatest + delay coalesces bursts like onboarding writing many keys at once.
        viewModelScope.launch {
            settingsRepo.settingsFlow
                .distinctUntilChanged()
                .drop(1)
                .collectLatest {
                    delay(500)
                    CaffeineWidgetUpdater.update(getApplication())
                }
        }

        viewModelScope.launch {
            accessSnapshot.map { it.source }.distinctUntilChanged().drop(1).collect {
                if (distributionServices.featureAccess.canUse(ProFeature.HealthConnect)) {
                    if (savedUserSettings.value.hcSleepEnabled) refreshHcSleepData()
                    if (savedUserSettings.value.healthConnectEnabled) importForeignCaffeine()
                } else _lastNightSleep.value = null
            }
        }

        viewModelScope.launch {
            analyticsUiState.collect { state ->
                if (!state.hasData) return@collect

                analyticsBedtimeChartModelProducer.runTransaction {
                    columnSeries {
                        series(state.bedtimeValues)
                    }
                }
                analyticsTimeOfDayChartModelProducer.runTransaction {
                    columnSeries {
                        series(state.timeOfDayHourlyValues)
                    }
                }
            }
        }
    }

    fun logDrink(preset: DrinkPreset) {
        viewModelScope.launch {
            val defaultUnit = unitDao.getDefaultUnit(preset.id)
                ?: fallbackUnitForPreset(preset)
            val entry = buildPresetConsumptionEntry(
                preset = preset,
                quantity = 1.0,
                unit = defaultUnit,
                startedAtMillis = System.currentTimeMillis(),
                durationMinutes = userSettings.value.defaultDurationFor(preset),
            )
            val newId = db.logWithCurrentCustomImage(entry)
            triggerWidgetRefresh()
            val settings = userSettings.value
            if (settings.healthConnectEnabled) {
                val zoneId = settings.resolvedZoneId()
                val volumeMl = defaultUnit.milliliters
                runCatching { healthConnectManager.writeEntry(entry.copy(id = newId.toInt()), zoneId, volumeMl) }
            }
        }
    }

    fun logDrinkFromAddScreen(
        preset: DrinkPreset,
        quantity: Double,
        unit: DrinkUnit,
        startedAtMillis: Long,
        durationMinutes: Int,
        drinkName: String = preset.name,
    ) {
        viewModelScope.launch {
            val entry = buildPresetConsumptionEntry(
                preset = preset,
                quantity = quantity,
                unit = unit,
                startedAtMillis = startedAtMillis,
                durationMinutes = durationMinutes,
                drinkName = drinkName,
            )
            val newId = db.logWithCurrentCustomImage(entry)
            triggerWidgetRefresh()
            addScreenEventsChannel.send(AddScreenUiEvent.DrinkLogged(drinkName))
            val settings = userSettings.value
            if (settings.healthConnectEnabled) {
                val zoneId = settings.resolvedZoneId()
                val volumeMl = unit.milliliters?.let { it * quantity }
                runCatching { healthConnectManager.writeEntry(entry.copy(id = newId.toInt()), zoneId, volumeMl) }
            }
        }
    }

    // Log from a RecentDrink (tapped from AddScreen quick add)
    fun logRecentDrink(recent: RecentDrink) {
        viewModelScope.launch {
            val settings = userSettings.value
            val preset = getPresetForItemId(recent.presetItemId)
            val resolvedDurationMinutes = resolveRecentConsumptionDuration(
                loggedDurationMinutes = recent.durationMinutes,
                preset = preset,
                settings = settings,
            )
            val entry = ConsumptionEntry(
                drinkName  = recent.drinkName,
                caffeineMg = recent.caffeineMg,
                emoji      = recent.emoji,
                presetItemId = recent.presetItemId,
                quantity = recent.quantity,
                unitKey = recent.unitKey,
                unitCaffeineMg = recent.unitCaffeineMg,
                imageName  = recent.imageName,
                absorptionRate = recent.absorptionRate,
                startedAtMillis = System.currentTimeMillis(),
                durationMinutes = resolvedDurationMinutes,
            )
            val newId = db.logWithCurrentCustomImage(entry)
            triggerWidgetRefresh()
            addScreenEventsChannel.send(AddScreenUiEvent.DrinkLogged(recent.drinkName))
            if (settings.healthConnectEnabled) {
                val zoneId = settings.resolvedZoneId()
                runCatching { healthConnectManager.writeEntry(entry.copy(id = newId.toInt()), zoneId) }
            }
        }
    }

    /**
     * One-tap log for the Caffeine Coach's suggested dose — a plain custom entry
     * (no preset) using the app's default absorption profile, timestamped now.
     */
    fun logCoachDose(doseMg: Int, entryName: String) {
        if (!distributionServices.featureAccess.canUse(ProFeature.Coach)) return
        viewModelScope.launch {
            val entry = ConsumptionEntry(
                drinkName = entryName,
                caffeineMg = doseMg,
                emoji = "⚡",
            )
            val newId = logDao.logDrink(entry)
            triggerWidgetRefresh()
            homeScreenEventsChannel.send(
                HomeScreenUiEvent.LogActionCompleted("Logged ${doseMg}mg from Coach")
            )
            val settings = userSettings.value
            if (settings.healthConnectEnabled) {
                val zoneId = settings.resolvedZoneId()
                runCatching { healthConnectManager.writeEntry(entry.copy(id = newId.toInt()), zoneId) }
            }
        }
    }

    fun getContributionDetail(
        entry: ConsumptionEntry,
        currentTimeMillis: Long = System.currentTimeMillis()
    ): ConsumptionContributionDetail {
        return ChartDataGenerator.generateContributionDetail(
            entry = entry,
            settings = userSettings.value.let { it.copy(coachToleranceEnabled = it.coachToleranceEnabled && distributionServices.featureAccess.canUse(ProFeature.Coach)) },
            currentTime = currentTimeMillis,
            allEntries = allEntriesSnapshot.value,
        )
    }

    fun updateLoggedEntry(
        entry: ConsumptionEntry,
        quantity: Double,
        unit: DrinkUnit,
        startedAtMillis: Long,
        durationMinutes: Int,
    ) {
        viewModelScope.launch {
            val newCaffeineMg = calculateServingTotalCaffeine(quantity, unit.caffeineMg)
            val coercedDuration = durationMinutes.coerceAtLeast(1)
            logDao.updateEntryById(
                entryId = entry.id,
                caffeineMg = newCaffeineMg,
                quantity = quantity,
                unitKey = unit.unitKey,
                unitCaffeineMg = unit.caffeineMg,
                startedAtMillis = startedAtMillis,
                durationMinutes = coercedDuration,
            )
            triggerWidgetRefresh()
            homeScreenEventsChannel.send(
                HomeScreenUiEvent.LogActionCompleted("Updated ${entry.drinkName}")
            )
            val settings = userSettings.value
            if (settings.healthConnectEnabled) {
                val updatedEntry = entry.copy(
                    caffeineMg = newCaffeineMg,
                    quantity = quantity,
                    unitKey = unit.unitKey,
                    unitCaffeineMg = unit.caffeineMg,
                    startedAtMillis = startedAtMillis,
                    durationMinutes = coercedDuration,
                )
                val zoneId = settings.resolvedZoneId()
                val volumeMl = unit.milliliters?.let { it * quantity }
                runCatching { healthConnectManager.writeEntry(updatedEntry, zoneId, volumeMl) }
            }
        }
    }

    fun duplicateLoggedEntry(entry: ConsumptionEntry) {
        viewModelScope.launch {
            val duplicate = entry.copy(
                id = 0,
                startedAtMillis = System.currentTimeMillis(),
                healthConnectRecordId = null,
            )
            val newId = db.logWithCurrentCustomImage(duplicate)
            triggerWidgetRefresh()
            homeScreenEventsChannel.send(
                HomeScreenUiEvent.LogActionCompleted("Logged ${entry.drinkName} again")
            )
            val settings = userSettings.value
            if (settings.healthConnectEnabled) {
                val zoneId = settings.resolvedZoneId()
                runCatching { healthConnectManager.writeEntry(duplicate.copy(id = newId.toInt()), zoneId) }
            }
        }
    }

    private fun triggerWidgetRefresh() {
        viewModelScope.launch {
            CaffeineWidgetUpdater.update(getApplication<Application>())
        }
    }

    fun deleteLoggedEntry(entry: ConsumptionEntry) {
        viewModelScope.launch {
            tombstoneImportedRecords(listOf(entry))
            logDao.deleteEntryById(entry.id)
            triggerWidgetRefresh()
            homeScreenEventsChannel.send(
                HomeScreenUiEvent.LogActionCompleted("Deleted ${entry.drinkName}")
            )
            val settings = userSettings.value
            if (savedUserSettings.value.healthConnectEnabled) {
                runCatching { healthConnectManager.deleteEntry(entry) }
            }
        }
    }

    fun resetToday() {
        viewModelScope.launch {
            val settings = userSettings.value
            val startOfDay = startOfDayMillis(
                currentTimeMillis = System.currentTimeMillis(),
                zoneId = settings.resolvedZoneId()
            )
            val todayEntriesToDelete = logDao.getTodayEntriesOnce(startOfDay)
            tombstoneImportedRecords(todayEntriesToDelete)
            logDao.clearToday(startOfDay)
            triggerWidgetRefresh()
            if (savedUserSettings.value.healthConnectEnabled) {
                runCatching { healthConnectManager.deleteEntries(todayEntriesToDelete) }
            }
        }
    }

    // Function to update filter
    fun selectCategoryFilter(category: String?) {
        _selectedCategoryFilter.value = category
    }

    fun updateSearchQuery(query: String) {
        _searchQuery.value = query
    }

    fun setAnalyticsRange(range: AnalyticsRange) {
        if (range.requiresPlus() && !distributionServices.featureAccess.canUse(ProFeature.ExtendedAnalytics)) {
            requestFeature(ProFeature.ExtendedAnalytics)
            return
        }
        _analyticsRange.value = range
    }

    fun setCustomRange(start: java.time.LocalDate, end: java.time.LocalDate) {
        if (!distributionServices.featureAccess.canUse(ProFeature.ExtendedAnalytics)) { requestFeature(ProFeature.ExtendedAnalytics); return }
        _customRangeStart.value = start
        _customRangeEnd.value = end
        _analyticsRange.value = AnalyticsRange.CUSTOM
    }

    // Helper function to get all available categories
    fun getAvailableCategories(): List<String> {
        return CategoryUtils.getCategoryDisplayNamesOrdered()
    }

    // Settings update functions
    fun updateSleepTime(hour: Int, minute: Int) {
        viewModelScope.launch {
            settingsRepo.updateSleepTime(hour, minute)
        }
    }

    fun updateWeeklySleepRotaEnabled(enabled: Boolean) {
        viewModelScope.launch { settingsRepo.updateWeeklySleepRotaEnabled(enabled) }
    }

    fun setWeeklySleepRotaEntry(day: java.time.DayOfWeek, time: LocalTime) {
        viewModelScope.launch { settingsRepo.setWeeklySleepRotaEntry(day, time) }
    }

    fun clearWeeklySleepRotaEntry(day: java.time.DayOfWeek) {
        viewModelScope.launch { settingsRepo.clearWeeklySleepRotaEntry(day) }
    }

    fun updateThemeMode(themeMode: ThemeMode) {
        viewModelScope.launch {
            settingsRepo.updateThemeMode(themeMode)
        }
    }

    fun updateDynamicColor(enabled: Boolean) {
        viewModelScope.launch {
            settingsRepo.updateDynamicColor(enabled)
        }
    }

    fun updateExpressiveBlur(enabled: Boolean) {
        if (enabled && !distributionServices.featureAccess.canUse(ProFeature.AdvancedAppearance)) { requestFeature(ProFeature.AdvancedAppearance); return }
        viewModelScope.launch {
            settingsRepo.updateExpressiveBlur(enabled)
        }
    }

    fun updateHomeViewMode(mode: com.uc.caffeine.data.HomeViewMode) {
        viewModelScope.launch {
            settingsRepo.updateHomeViewMode(mode)
        }
    }

    fun updateStickyHomeChart(enabled: Boolean) {
        viewModelScope.launch {
            settingsRepo.updateStickyHomeChart(enabled)
        }
    }

    fun updateColorPalette(palette: com.uc.caffeine.data.AppColorPalette) {
        if (palette != com.uc.caffeine.data.AppColorPalette.DYNAMIC && !distributionServices.featureAccess.canUse(ProFeature.AdvancedAppearance)) { requestFeature(ProFeature.AdvancedAppearance); return }
        viewModelScope.launch {
            settingsRepo.updateColorPalette(palette)
        }
    }

    fun updateUse24HourClock(enabled: Boolean) {
        viewModelScope.launch {
            settingsRepo.updateUse24HourClock(enabled)
        }
    }

    fun updateDateFormat(dateFormat: AppDateFormat) {
        viewModelScope.launch {
            settingsRepo.updateDateFormat(dateFormat)
        }
    }

    fun updateCyp1a2Genotype(genotype: Cyp1a2Genotype) {
        viewModelScope.launch {
            settingsRepo.updateCyp1a2Genotype(genotype)
        }
    }

    fun updateAhrGenotype(genotype: AhrGenotype) {
        viewModelScope.launch {
            settingsRepo.updateAhrGenotype(genotype)
        }
    }

    fun updateHormonalStatus(status: HormonalStatus) {
        viewModelScope.launch {
            settingsRepo.updateProfileFactor {
                this[SettingsKeys.HORMONAL_STATUS] = status.name
                // Sync: if setting OC, add to medications; if clearing OC, remove from medications
                val currentMeds = (this[SettingsKeys.PROFILE_MEDICATIONS] ?: emptySet()).toMutableSet()
                if (status == HormonalStatus.ORAL_CONTRACEPTIVES) {
                    currentMeds.remove(Medication.None.name)
                    currentMeds.add(Medication.OralContraceptives.name)
                } else {
                    currentMeds.remove(Medication.OralContraceptives.name)
                }
                if (currentMeds.isNotEmpty()) {
                    this[SettingsKeys.PROFILE_MEDICATIONS] = currentMeds
                }
            }
        }
    }

    fun updateUseSystemTimeZone(enabled: Boolean) {
        viewModelScope.launch {
            settingsRepo.updateUseSystemTimeZone(enabled)
        }
    }

    fun updateTimeZoneId(timeZoneId: String) {
        viewModelScope.launch {
            settingsRepo.updateTimeZoneId(timeZoneId)
        }
    }

    fun updateHealthConnectEnabled(enabled: Boolean) {
        if (enabled && !distributionServices.featureAccess.canUse(ProFeature.HealthConnect)) { requestFeature(ProFeature.HealthConnect); return }
        viewModelScope.launch {
            settingsRepo.updateHealthConnectEnabled(enabled)
            if (enabled) {
                val settings = userSettings.value
                val zoneId = settings.resolvedZoneId()
                val entries = logDao.getAllEntriesOnce()
                runCatching { healthConnectManager.syncAll(entries, zoneId) }
                importForeignCaffeine()
            }
        }
    }

    fun updateHcSleepEnabled(enabled: Boolean) {
        if (enabled && !distributionServices.featureAccess.canUse(ProFeature.HealthConnect)) { requestFeature(ProFeature.HealthConnect); return }
        viewModelScope.launch {
            settingsRepo.updateHcSleepEnabled(enabled)
            if (enabled) refreshHcSleepData() else _lastNightSleep.value = null
        }
    }

    fun updateRecentServingsCount(count: Int) {
        viewModelScope.launch {
            settingsRepo.updateRecentServingsCount(count)
        }
    }

    fun updateAutomationEnabled(enabled: Boolean) {
        if (enabled && !distributionServices.featureAccess.canUse(ProFeature.Automation)) { requestFeature(ProFeature.Automation); return }
        viewModelScope.launch {
            settingsRepo.updateAutomationEnabled(enabled)
        }
    }

    fun updateDefaultDurationMinutes(minutes: Int) {
        viewModelScope.launch {
            settingsRepo.updateDefaultDurationMinutes(minutes)
        }
    }

    fun setCategoryDurationMinutes(categoryKey: String, minutes: Int?) {
        viewModelScope.launch {
            settingsRepo.setCategoryDurationMinutes(categoryKey, minutes)
        }
    }

    fun setDrinkDurationMinutes(itemId: String, minutes: Int?) {
        viewModelScope.launch {
            settingsRepo.setDrinkDurationMinutes(itemId, minutes)
        }
    }

    fun updateCaffeineCoachEnabled(enabled: Boolean) {
        if (enabled && !distributionServices.featureAccess.canUse(ProFeature.Coach)) { requestFeature(ProFeature.Coach); return }
        viewModelScope.launch {
            settingsRepo.updateCaffeineCoachEnabled(enabled)
        }
    }

    fun recordExposureFeedback(feedback: com.uc.caffeine.util.ExposureFeedback) {
        if (!distributionServices.featureAccess.canUse(ProFeature.Coach)) return
        viewModelScope.launch {
            // Explicit feedback save only. Match an authorized sleep session to the user's reported bedtime.
            val settings = userSettings.value
            val session = if (feedback.sleepStartMillis > 0 && feedback.sleepDurationMinutes < 0 &&
                settings.healthConnectEnabled && settings.hcSleepEnabled) runCatching {
                healthConnectManager.readLastNightSleep(settings.resolvedZoneId())
            }.getOrNull() else null
            val matched = session?.takeIf { kotlin.math.abs(it.bedtimeMillis - feedback.sleepStartMillis) <= 2 * 3_600_000L &&
                it.wakeMillis <= feedback.timeMillis && it.asleepMinutes in 0..1440 &&
                it.asleepMinutes * 60_000L <= feedback.timeMillis - feedback.sleepStartMillis }
            settingsRepo.recordExposureFeedback(if (matched != null) feedback.copy(sleepDurationMinutes = matched.asleepMinutes,
                sleepDurationFromHealthConnect = true) else feedback)
        }
    }

    fun clearExposureFeedback() {
        viewModelScope.launch { settingsRepo.clearExposureFeedback() }
    }

    fun updateDisplayMgPerKg(enabled: Boolean) { viewModelScope.launch { settingsRepo.updateDisplayMgPerKg(enabled) } }
    fun updateAdora2aGenotype(value: String) { viewModelScope.launch { settingsRepo.updateAdora2aGenotype(value) } }
    fun updateCoachDailyCeiling(mg: Int) {
        viewModelScope.launch { settingsRepo.updateCoachDailyCeiling(mg) }
    }

    fun updateCoachToleranceEnabled(enabled: Boolean) {
        viewModelScope.launch {
            settingsRepo.updateCoachToleranceEnabled(enabled)
        }
    }

    fun updateCoachToleranceSeedMg(mg: Int) {
        viewModelScope.launch {
            settingsRepo.updateCoachToleranceSeedMg(mg)
        }
    }

    fun updateHcSleepMode(mode: com.uc.caffeine.data.HcSleepMode) {
        viewModelScope.launch {
            settingsRepo.updateHcSleepMode(mode)
            if (userSettings.value.hcSleepEnabled) refreshHcSleepData()
        }
    }

    fun updateInactivityReminderEnabled(enabled: Boolean) {
        viewModelScope.launch {
            settingsRepo.updateInactivityReminderEnabled(enabled)
            val app = getApplication<Application>()
            if (enabled) {
                com.uc.caffeine.util.notifications.NotificationScheduler.scheduleInactivityReminder(app)
            } else {
                com.uc.caffeine.util.notifications.NotificationScheduler.cancelInactivityReminder(app)
            }
        }
    }

    fun updateDailyReminderTimes(newTimes: Set<String>) {
        viewModelScope.launch {
            val oldTimes = userSettings.value.dailyReminderTimes
            settingsRepo.updateDailyReminderTimes(newTimes)
            com.uc.caffeine.util.notifications.NotificationScheduler.syncDailyReminders(getApplication(), oldTimes, newTimes)
        }
    }

    fun onAppOpened() {
        distributionServices.store.refresh()
        distributionServices.journey.recordAppOpen()
        viewModelScope.launch {
            settingsRepo.recordAppOpened()
            val settings = settingsRepo.settingsFlow.first()
            com.uc.caffeine.util.notifications.NotificationScheduler.scheduleAllFromSettings(getApplication(), settings)
            if (settings.hcSleepEnabled) refreshHcSleepData()
            if (settings.healthConnectEnabled) importForeignCaffeine()
        }
    }

    fun rescheduleReminders() {
        com.uc.caffeine.util.notifications.NotificationScheduler.scheduleAllFromSettings(getApplication(), userSettings.value)
    }

    // Marks deleted imported entries so the next import doesn't resurrect them
    private suspend fun tombstoneImportedRecords(entries: List<ConsumptionEntry>) {
        val recordIds = entries.mapNotNull { it.healthConnectRecordId }
        if (recordIds.isEmpty()) return
        val now = System.currentTimeMillis()
        dismissedHcDao.insertAll(recordIds.map { DismissedHealthConnectRecord(it, now) })
    }

    private suspend fun importForeignCaffeine() {
        if (!distributionServices.featureAccess.canUse(ProFeature.HealthConnect)) return
        if (!userSettings.value.healthConnectEnabled) return
        val now = System.currentTimeMillis()
        val sinceMillis = now - HEALTH_CONNECT_IMPORT_WINDOW_MILLIS
        dismissedHcDao.pruneOlderThan(now - 2 * HEALTH_CONNECT_IMPORT_WINDOW_MILLIS)
        val existingIds = (logDao.getImportedHealthConnectRecordIds() + dismissedHcDao.getAllIds()).toSet()
        val imported = runCatching {
            healthConnectManager.readForeignCaffeineRecords(sinceMillis, existingIds)
        }.getOrDefault(emptyList())
        if (imported.isEmpty()) return
        val importedName = getApplication<android.app.Application>()
            .getString(R.string.health_connect_imported_drink_name)
        imported.forEach { record ->
            logDao.logDrink(
                ConsumptionEntry(
                    drinkName = importedName,
                    caffeineMg = record.caffeineMg,
                    emoji = "☕",
                    unitCaffeineMg = record.caffeineMg.toDouble(),
                    startedAtMillis = record.startedAtMillis,
                    durationMinutes = record.durationMinutes,
                    healthConnectRecordId = record.healthConnectRecordId,
                )
            )
        }
        triggerWidgetRefresh()
    }

    private suspend fun refreshHcSleepData() {
        if (!distributionServices.featureAccess.canUse(ProFeature.HealthConnect)) { _lastNightSleep.value = null; return }
        val settings = userSettings.value
        val zoneId = settings.resolvedZoneId()
        // If the user revoked READ_SLEEP in Health Connect, drop the cached bedtime so the
        // weekly rota / typical bedtime fallback takes over instead of a stale HC value.
        if (runCatching { healthConnectManager.isSleepPermissionRevoked() }.getOrDefault(false)) {
            settingsRepo.clearHcSleepTime()
            _lastNightSleep.value = null
            return
        }
        // Cache last night's full sleep (duration + wake) for the coach's sleep-debt math.
        _lastNightSleep.value = runCatching {
            healthConnectManager.readLastNightSleep(zoneId)
        }.getOrNull()
        val bedtime = runCatching {
            healthConnectManager.readSleepBedtime(settings.hcSleepMode, zoneId)
        }.getOrNull() ?: return
        settingsRepo.saveHcSleepTime(bedtime.hour, bedtime.minute)
    }

    // Profile factor update functions — each saves the raw value and recomputes the derived profile.
    fun updateProfileAgeBucket(ageBucket: AgeBucket?) {
        updateProfileFactorAndRecompute {
            if (ageBucket != null) {
                this[SettingsKeys.PROFILE_AGE_BUCKET] = ageBucket.name
            }
        }
    }

    fun updateProfileWeight(value: Int) {
        updateProfileFactorAndRecompute {
            this[SettingsKeys.PROFILE_WEIGHT_VALUE] = value
        }
    }

    fun updateProfileWeightUnit(unit: WeightUnit) {
        val current = userSettings.value.profileFactors
        val convertedWeight = unit.convertFrom(current.weightValue, runCatching {
            WeightUnit.valueOf(current.weightUnit)
        }.getOrDefault(WeightUnit.Kilograms))
        updateProfileFactorAndRecompute {
            this[SettingsKeys.PROFILE_WEIGHT_UNIT] = unit.name
            this[SettingsKeys.PROFILE_WEIGHT_VALUE] = convertedWeight
        }
    }

    fun updateProfileInsomnia(hasInsomnia: Boolean) {
        updateProfileFactorAndRecompute {
            this[SettingsKeys.PROFILE_HAS_INSOMNIA] = hasInsomnia.toString()
        }
    }

    fun updateProfileSmokingHabit(smokingHabit: SmokingHabit) {
        updateProfileFactorAndRecompute {
            this[SettingsKeys.PROFILE_SMOKING_HABIT] = smokingHabit.name
        }
    }

    fun updateProfileHeavyAlcohol(heavyAlcohol: Boolean) {
        updateProfileFactorAndRecompute {
            this[SettingsKeys.PROFILE_HEAVY_ALCOHOL] = heavyAlcohol.toString()
        }
    }

    fun updateProfileHeavyCaffeine(heavyCaffeine: Boolean) {
        updateProfileFactorAndRecompute {
            this[SettingsKeys.PROFILE_HEAVY_CAFFEINE] = heavyCaffeine.toString()
        }
    }

    fun updateProfileLiverDisease(liverDisease: LiverDisease) {
        updateProfileFactorAndRecompute {
            this[SettingsKeys.PROFILE_LIVER_DISEASE] = liverDisease.name
        }
    }

    fun toggleProfileMedication(medication: Medication) {
        val current = userSettings.value.profileFactors.medications.mapNotNull {
            runCatching { Medication.valueOf(it) }.getOrNull()
        }.toMutableSet()

        when (medication) {
            Medication.None -> {
                if (current == setOf(Medication.None)) current.clear()
                else { current.clear(); current.add(Medication.None) }
            }
            else -> {
                current.remove(Medication.None)
                if (current.contains(medication)) current.remove(medication)
                else current.add(medication)
            }
        }

        val medicationNames = current.map { it.name }.toSet()
        updateProfileFactorAndRecompute {
            this[SettingsKeys.PROFILE_MEDICATIONS] = medicationNames
            // Sync OC medication ↔ hormonal status
            if (medicationNames.contains("OralContraceptives")) {
                this[SettingsKeys.HORMONAL_STATUS] = HormonalStatus.ORAL_CONTRACEPTIVES.name
            } else if (this[SettingsKeys.HORMONAL_STATUS] == HormonalStatus.ORAL_CONTRACEPTIVES.name) {
                this[SettingsKeys.HORMONAL_STATUS] = HormonalStatus.NONE.name
            }
        }
    }

    private fun updateProfileFactorAndRecompute(
        block: MutablePreferences.() -> Unit,
    ) {
        viewModelScope.launch {
            settingsRepo.updateProfileFactor {
                block()
                // Predictions are derived from observations, never reset by questionnaire coefficients.
            }
        }
    }

    private fun buildOnboardingAnswers(
        factors: ProfileFactors,
        settings: UserSettings,
    ): OnboardingAnswers? {
        val ageBucket = factors.ageBucket?.let {
            runCatching { AgeBucket.valueOf(it) }.getOrNull()
        } ?: return null
        val weightUnit = runCatching { WeightUnit.valueOf(factors.weightUnit) }
            .getOrDefault(WeightUnit.Kilograms)
        val smokingHabit = factors.smokingHabit?.let {
            runCatching { SmokingHabit.valueOf(it) }.getOrNull()
        } ?: return null
        val liverDisease = factors.liverDisease?.let {
            runCatching { LiverDisease.valueOf(it) }.getOrNull()
        } ?: return null
        val medications = factors.medications.mapNotNull {
            runCatching { Medication.valueOf(it) }.getOrNull()
        }.toSet()
        if (medications.isEmpty()) return null

        return OnboardingAnswers(
            ageBucket = ageBucket,
            weightValue = factors.weightValue,
            weightUnit = weightUnit,
            sleepTime = LocalTime.of(settings.sleepTimeHour, settings.sleepTimeMinute),
            hasInsomnia = factors.hasInsomnia ?: return null,
            smokingHabit = smokingHabit,
            heavyAlcohol = factors.heavyAlcohol ?: return null,
            heavyCaffeine = factors.heavyCaffeine ?: return null,
            liverDisease = liverDisease,
            medications = medications,
        )
    }

    suspend fun getUnitsForDrink(drinkId: Int): List<DrinkUnit> {
        return unitDao.getUnitsForDrink(drinkId)
    }

    suspend fun getPresetForItemId(presetItemId: String): DrinkPreset? {
        if (presetItemId.isBlank()) return null
        return presetDao.getPresetByItemId(presetItemId)
    }

    suspend fun getUnitsForPresetItemId(presetItemId: String): List<DrinkUnit> {
        if (presetItemId.isBlank()) return emptyList()
        return unitDao.getUnitsForPresetItemId(presetItemId)
    }

    suspend fun copyCustomDrinkImage(uri: Uri): String? {
        return withContext(Dispatchers.IO) {
            try {
                val dir = File(getApplication<Application>().filesDir, com.uc.caffeine.data.CUSTOM_DRINK_IMAGE_DIRECTORY)
                dir.mkdirs()
                val file = File(dir, "${System.currentTimeMillis()}.jpg")
                getApplication<Application>().contentResolver.openInputStream(uri)?.use { input ->
                    file.outputStream().use { output -> input.copyTo(output) }
                }
                file.absolutePath
            } catch (e: Exception) {
                null
            }
        }
    }

    suspend fun findDrinkByBarcode(barcode: String): DrinkPreset? = presetDao.getPresetByBarcode(barcode)

    suspend fun lookUpProductOnline(barcode: String): ProductLookup = OpenFoodFacts.lookUp(barcode)

    /**
     * The drink already in the app that a looked-up product is, going by name, so scanning a
     * catalog drink opens it rather than a new custom drink. A user's own drink wins.
     */
    suspend fun findDrinkForProduct(product: ScannedProduct): DrinkPreset? {
        val key = drinkMatchKey(product.name).ifEmpty { return null }
        return allDrinkPresets.first()
            .filter { drinkMatchKey(it.name) == key }
            .maxWithOrNull(compareBy<DrinkPreset>({ it.isCustom }, { it.relevance }))
    }

    /** Remembers a scanned barcode on the drink it was logged as, so the next scan stays offline. */
    fun linkBarcode(presetId: Int, barcode: String) {
        viewModelScope.launch { presetDao.setBarcode(presetId, barcode) }
    }

    fun saveCustomDrink(
        name: String,
        emoji: String,
        imageUri: String,
        category: String,
        unitKey: String,
        caffeineMg: Double,
        barcode: String? = null,
        releaseMinutes: Int? = null,
    ) {
        viewModelScope.launch {
            val preset = DrinkPreset(
                itemId = "custom-${System.currentTimeMillis()}",
                name = name,
                emoji = emoji,
                imageName = imageUri,
                category = category,
                defaultUnit = unitKey,
                defaultCaffeineMg = caffeineMg.toInt(),
                isCustom = true,
                relevance = 10000,
                barcode = barcode,
                releaseMinutes = releaseMinutes?.let(::coerceReleaseMinutes),
            )
            val presetId = presetDao.insertAndGetId(preset).toInt()
            unitDao.insert(
                DrinkUnit(
                    drinkId = presetId,
                    unitKey = unitKey,
                    caffeineMg = caffeineMg,
                    milliliters = null,
                    grams = null,
                    isDefault = true,
                )
            )
        }
    }

    fun updateCustomDrink(
        preset: DrinkPreset,
        name: String,
        emoji: String,
        imageUri: String,
        category: String,
        unitKey: String,
        caffeineMg: Double,
        releaseMinutes: Int?,
    ) {
        if (!preset.isCustom) return
        viewModelScope.launch {
            val updated = preset.copy(
                name = name,
                emoji = emoji,
                imageName = imageUri,
                category = category,
                defaultUnit = unitKey,
                defaultCaffeineMg = caffeineMg.toInt(),
                releaseMinutes = releaseMinutes?.let(::coerceReleaseMinutes),
            )
            db.updateCustomDrinkAndHistory(
                updated,
                DrinkUnit(
                    drinkId = preset.id,
                    unitKey = unitKey,
                    caffeineMg = caffeineMg,
                    milliliters = null,
                    grams = null,
                    isDefault = true,
                )
            )
            if (
                updated.releaseMinutes != null &&
                preset.itemId.isNotBlank() &&
                preset.itemId in userSettings.value.drinkDurationMinutes
            ) {
                settingsRepo.setDrinkDurationMinutes(preset.itemId, null)
            }
            triggerWidgetRefresh()
        }
    }

    private data class DeletedCustomDrink(
        val preset: DrinkPreset,
        val units: List<DrinkUnit>,
        val savedDurationMinutes: Int?,
    )

    // The last custom drink deleted, kept so the snackbar's Undo can put it back exactly as it was.
    private var recentlyDeletedCustomDrink: DeletedCustomDrink? = null

    /**
     * Removes a user's own drink from the list. Logged entries keep their own copy of the name,
     * caffeine and image, so history is untouched.
     */
    fun deleteCustomDrink(preset: DrinkPreset) {
        if (!preset.isCustom) return
        viewModelScope.launch {
            val units = unitDao.getUnitsForDrink(preset.id)
            val savedDurationMinutes = preset.itemId
                .takeIf { it.isNotBlank() }
                ?.let { userSettings.value.drinkDurationMinutes[it] }
            recentlyDeletedCustomDrink = DeletedCustomDrink(
                preset = preset,
                units = units,
                savedDurationMinutes = savedDurationMinutes,
            )
            unitDao.deleteUnitsForDrink(preset.id)
            presetDao.deleteCustomPreset(preset.id)
            if (savedDurationMinutes != null) {
                settingsRepo.setDrinkDurationMinutes(preset.itemId, null)
            }
            addScreenEventsChannel.send(AddScreenUiEvent.CustomDrinkDeleted(preset.name))
        }
    }

    fun undoDeleteCustomDrink() {
        val deleted = recentlyDeletedCustomDrink ?: return
        recentlyDeletedCustomDrink = null
        viewModelScope.launch {
            val presetId = presetDao.insertAndGetId(deleted.preset).toInt()
            val restoredUnits = deleted.units.map { it.copy(id = 0, drinkId = presetId) }
                .ifEmpty { listOf(fallbackUnitForPreset(deleted.preset.copy(id = presetId))) }
            unitDao.insertAll(restoredUnits)
            if (deleted.savedDurationMinutes != null && deleted.preset.itemId.isNotBlank()) {
                settingsRepo.setDrinkDurationMinutes(deleted.preset.itemId, deleted.savedDurationMinutes)
            }
        }
    }

    private fun fallbackUnitForPreset(preset: DrinkPreset): DrinkUnit {
        return DrinkUnit(
            drinkId = preset.id,
            unitKey = preset.defaultUnit,
            caffeineMg = preset.defaultCaffeineMg.toDouble(),
            milliliters = null,
            grams = null,
            isDefault = true,
        )
    }

    suspend fun createBackupJson(format: com.uc.caffeine.data.BackupFormat = com.uc.caffeine.data.BackupFormat.LEGACY): String = withContext(Dispatchers.IO) {
        backupManager.createBackup(settingsRepo.settingsFlow.first(), format)
    }

    fun prepareBackupImport(json: String) {
        _pendingImportJson.value = json
    }

    fun dismissBackupImport() {
        _pendingImportJson.value = null
    }

    fun importPendingBackup(mode: com.uc.caffeine.data.ImportMode) {
        val json = _pendingImportJson.value ?: return
        _pendingImportJson.value = null
        importBackup(json, mode)
    }

    fun importBackup(json: String, mode: com.uc.caffeine.data.ImportMode) {
        viewModelScope.launch(Dispatchers.IO) {
            _myDataState.value = MyDataUiState.Working
            try {
                backupManager.restoreBackup(json, mode)
                _myDataState.value = MyDataUiState.Success("Data imported successfully")
            } catch (e: IllegalArgumentException) {
                _myDataState.value = MyDataUiState.Error(e.message ?: "Invalid backup file")
            } catch (e: Exception) {
                _myDataState.value = MyDataUiState.Error("Import failed: ${e.message ?: "Unknown error"}")
            }
        }
    }

    /**
     * Restore from an edition's cloud backup during first-run setup: replaces the fresh install's data.
     * Runs in the ViewModel's scope because importing the settings finishes setup, which disposes the
     * setup screen (and its scope) before the custom drinks are written.
     */
    suspend fun restoreBackupDuringSetup(json: String): Boolean = viewModelScope.async(Dispatchers.IO) {
        runCatching { backupManager.restoreBackup(json, com.uc.caffeine.data.ImportMode.REPLACE) }.isSuccess
    }.await()

    fun onExportSuccess() {
        _myDataState.value = MyDataUiState.Success("Backup saved")
    }

    fun onExportError(message: String) {
        _myDataState.value = MyDataUiState.Error(message)
    }

    fun clearMyDataState() {
        _myDataState.value = MyDataUiState.Idle
    }
}
