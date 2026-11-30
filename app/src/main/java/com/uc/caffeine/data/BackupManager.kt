package com.uc.caffeine.data

import androidx.room.withTransaction
import com.uc.caffeine.data.model.ConsumptionEntry
import com.uc.caffeine.data.model.DEFAULT_CONSUMPTION_DURATION_MINUTES
import com.uc.caffeine.data.model.DrinkPreset
import com.uc.caffeine.data.model.DrinkUnit
import com.uc.caffeine.util.coerceReleaseMinutes
import com.uc.caffeine.util.TrainedModelArchive
import com.uc.caffeine.util.BackupTooLargeException
import com.uc.caffeine.util.MAX_BACKUP_BYTES
import java.io.File
import java.time.ZoneId
import kotlin.math.abs
import org.json.JSONArray
import org.json.JSONObject
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalTime

enum class ImportMode { MERGE, REPLACE }
enum class BackupFormat(val version: Int) { LEGACY(1), TRAINED_MODEL(2) }

class BackupManager(
    private val database: CaffeineDatabase,
    private val settingsRepo: SettingsRepository,
    filesDir: File,
) {
    private val logDao = database.consumptionLogDao()
    private val presetDao = database.drinkPresetDao()
    private val unitDao = database.drinkUnitDao()
    private val imageArchive = CustomDrinkImageArchive(filesDir)

    suspend fun createBackup(settings: UserSettings, format: BackupFormat = BackupFormat.LEGACY): String {
        val (entries, customs) = database.withTransaction {
            logDao.getAllEntriesOnce() to presetDao.getCustomPresets().map { preset ->
                preset to unitDao.getUnitsForDrink(preset.id)
            }
        }

        val root = JSONObject()
        val now = Instant.now()
        root.put("version", format.version)
        root.put("exportedAt", now.toString())

        val logArray = JSONArray()
        for (entry in entries) {
            logArray.put(JSONObject().apply {
                put("drinkName", entry.drinkName)
                put("caffeineMg", entry.caffeineMg)
                put("emoji", entry.emoji)
                put("presetItemId", entry.presetItemId)
                put("quantity", entry.quantity)
                put("unitKey", entry.unitKey)
                put("unitCaffeineMg", entry.unitCaffeineMg)
                put("imageName", entry.imageName)
                put("absorptionRate", entry.absorptionRate)
                put("startedAtMillis", entry.startedAtMillis)
                put("durationMinutes", entry.durationMinutes)
                entry.healthConnectRecordId?.let { put("healthConnectRecordId", it) }
            })
        }
        root.put("consumptionLog", logArray)

        val settingsObj = JSONObject().apply {
            put("halfLifeMinutes", settings.halfLifeMinutes)
            put("sleepThresholdMg", settings.sleepThresholdMg)
            put("absorptionRateMinutes", settings.absorptionRateMinutes)
            put("sleepTimeHour", settings.sleepTimeHour)
            put("sleepTimeMinute", settings.sleepTimeMinute)
            put("themeMode", settings.themeMode.name)
            put("useDynamicColor", settings.useDynamicColor)
            put("expressiveBlur", settings.expressiveBlur)
            put("stickyHomeChart", settings.stickyHomeChart)
            put("use24HourClock", settings.use24HourClock)
            put("dateFormat", settings.dateFormat.name)
            put("useSystemTimeZone", settings.useSystemTimeZone)
            put("timeZoneId", settings.timeZoneId)
            put("cyp1a2Genotype", settings.cyp1a2Genotype.name)
            put("ahrGenotype", settings.ahrGenotype.name)
            put("hormonalStatus", settings.hormonalStatus.name)
            val pf = settings.profileFactors
            pf.ageBucket?.let { put("profileAgeBucket", it) }
            put("profileWeightValue", pf.weightValue)
            put("profileWeightUnit", pf.weightUnit)
            pf.hasInsomnia?.let { put("profileHasInsomnia", it) }
            pf.smokingHabit?.let { put("profileSmokingHabit", it) }
            pf.heavyAlcohol?.let { put("profileHeavyAlcohol", it) }
            pf.heavyCaffeine?.let { put("profileHeavyCaffeine", it) }
            pf.liverDisease?.let { put("profileLiverDisease", it) }
            put("profileMedications", JSONArray(pf.medications.toList()))
            put("hcSleepMode", settings.hcSleepMode.name)
            put("caffeineCoachEnabled", settings.caffeineCoachEnabled)
            put("coachToleranceEnabled", settings.coachToleranceEnabled)
            put("coachToleranceSeedMg", settings.coachToleranceSeedMg)
            put("exposureFeedback", settings.exposureFeedback)
            put("coachDailyCeilingMg", settings.coachDailyCeilingMg)
            put("displayMgPerKg", settings.displayMgPerKg)
            put("adora2aGenotype", settings.adora2aGenotype)
            put("recentServingsCount", settings.recentServingsCount)
            put("defaultDurationMinutes", settings.defaultDurationMinutes)
            put("categoryDurationMinutes", JSONObject(settings.categoryDurationMinutes.toMap()))
            put("drinkDurationMinutes", JSONObject(settings.drinkDurationMinutes.toMap()))
            put("weeklySleepRotaEnabled", settings.weeklySleepRotaEnabled)
            put("weeklySleepRota", JSONObject().apply {
                settings.weeklySleepRota.forEach { (day, time) ->
                    put(day.name, "%02d:%02d".format(time.hour, time.minute))
                }
            })
        }
        root.put("settings", settingsObj)

        val customArray = JSONArray()
        for ((preset, units) in customs) {
            val presetObj = JSONObject().apply {
                put("itemId", preset.itemId)
                put("name", preset.name)
                put("brand", preset.brand)
                put("description", preset.description ?: JSONObject.NULL)
                put("category", preset.category)
                put("imageName", preset.imageName)
                put("emoji", preset.emoji)
                put("absorptionRate", preset.absorptionRate)
                put("relevance", preset.relevance)
                put("defaultUnit", preset.defaultUnit)
                put("defaultCaffeineMg", preset.defaultCaffeineMg)
                preset.barcode?.let { put("barcode", it) }
                preset.releaseMinutes?.let { put("releaseMinutes", it) }
                val unitsArray = JSONArray()
                for (unit in units) {
                    unitsArray.put(JSONObject().apply {
                        put("unitKey", unit.unitKey)
                        put("caffeineMg", unit.caffeineMg)
                        put("milliliters", unit.milliliters ?: JSONObject.NULL)
                        put("grams", unit.grams ?: JSONObject.NULL)
                        put("isDefault", unit.isDefault)
                    })
                }
                put("units", unitsArray)
            }
            customArray.put(presetObj)
        }
        root.put("customDrinks", customArray)

        if (format == BackupFormat.TRAINED_MODEL) {
            root.put("trainedModel", modelJson(TrainedModelArchive.capture(entries, settings, now.toEpochMilli())))
            val images = imageArchive.capture(imageReferences(entries, customs))
            if (images.length() > 0) root.put("customDrinkImages", images)
        }
        return root.toString(2).also {
            if (format == BackupFormat.TRAINED_MODEL && it.toByteArray(Charsets.UTF_8).size > MAX_BACKUP_BYTES) {
                throw BackupTooLargeException()
            }
        }
    }

    suspend fun restoreBackup(json: String, mode: ImportMode) {
        val root = JSONObject(json)
        val version = root.optInt("version", 0)
        require(version == 1 || version == 2) { "Unsupported backup version: $version" }
        val entries = parseEntries(root)
        val settingsObj = root.optJSONObject("settings")
        val imported = settingsObj?.let(::parseSettings)
        val customs = parseCustomDrinks(root)
        if (version == 2) {
            require(imported != null && root.optJSONArray("consumptionLog") != null && root.optJSONArray("customDrinks") != null) { "Incomplete model backup" }
            // Validate before deleting or changing any local records. The saved zone is used for
            // replay, even when the receiving device currently has a different system zone.
            val checkpoint = root.getJSONObject("trainedModel")
            require(checkpoint.getString("algorithm") == TrainedModelArchive.ALGORITHM) { "Unsupported model algorithm" }
            val at = checkpoint.getLong("asOfMillis")
            require(at > 0 && at <= System.currentTimeMillis() + 24 * 3_600_000L) { "Invalid model checkpoint time" }
            val zone = ZoneId.of(checkpoint.getString("zoneId"))
            val expected = TrainedModelArchive.capture(entries,
                imported.copy(useSystemTimeZone = false, timeZoneId = zone.id), at)
            require(modelMatches(expected, checkpoint)) { "Model checkpoint does not match backup observations" }
        }

        val images = if (version == 2 && root.has("customDrinkImages")) {
            imageArchive.parse(root.getJSONObject("customDrinkImages"), imageReferences(entries, customs))
        } else null
        // If cancellation reaches the caller while Room is committing, the new paths may
        // already be in use. Only remove files when the transaction body failed.
        var finishedWrites = false
        try {
            database.withTransaction {
                if (mode == ImportMode.REPLACE) {
                    logDao.deleteAll()
                    presetDao.deleteCustomPresets()
                }
                val existing = if (mode == ImportMode.MERGE) logDao.getAllEntriesOnce() else emptyList()
                fun key(entry: ConsumptionEntry) = entry.startedAtMillis to entry.drinkName
                val remaining = existing.groupingBy(::key).eachCount().toMutableMap()
                for (entry in entries) {
                    val count = remaining[key(entry)] ?: 0
                    if (count > 0) {
                        // Legacy merge keeps its existing behavior. Model backups preserve the
                        // multiplicity of same-time drinks without duplicating edited local rows.
                        if (version == 2) remaining[key(entry)] = count - 1
                        continue
                    }
                    logDao.logDrink(entry.copy(imageName = images?.resolve(entry.imageName) ?: entry.imageName))
                }
                val existingCustomIds = if (mode == ImportMode.MERGE) {
                    presetDao.getCustomPresets().map { it.itemId }.toSet()
                } else emptySet()
                for ((preset, units) in customs) {
                    if (preset.itemId in existingCustomIds) continue
                    val restored = preset.copy(imageName = images?.resolve(preset.imageName) ?: preset.imageName)
                    val drinkId = presetDao.insertAndGetId(restored).toInt()
                    for (unit in units) unitDao.insert(unit.copy(drinkId = drinkId))
                }
                finishedWrites = true
            }
        } finally {
            if (!finishedWrites) images?.discard()
        }
        if (imported != null) {
            settingsRepo.importSettings(imported, mergeExposureFeedback = mode == ImportMode.MERGE,
                hasDailyCeiling = settingsObj.has("coachDailyCeilingMg"),
                hasDisplayUnit = settingsObj.has("displayMgPerKg"), hasAdora2a = settingsObj.has("adora2aGenotype"))
        }
        // Predictions are rebuilt by deterministic replay from the restored history. In merge
        // mode this deliberately learns from both histories instead of overwriting local weights.
    }

    private fun imageReferences(
        entries: List<ConsumptionEntry>,
        customs: List<Pair<DrinkPreset, List<DrinkUnit>>>,
    ): Set<String> = buildSet {
        customs.forEach { (preset, _) -> add(preset.imageName) }
        entries.forEach { entry -> add(entry.imageName) }
    }

    private fun parseEntries(root: JSONObject): List<ConsumptionEntry> {
        val logArray = root.optJSONArray("consumptionLog") ?: JSONArray()
        return (0 until logArray.length()).map { i ->
            val obj = logArray.getJSONObject(i)
            ConsumptionEntry(
                    drinkName = obj.getString("drinkName"),
                    caffeineMg = obj.getInt("caffeineMg"),
                    emoji = obj.optString("emoji", "☕"),
                    presetItemId = obj.optString("presetItemId", ""),
                    quantity = obj.optDouble("quantity", 1.0),
                    unitKey = obj.optString("unitKey", ""),
                    unitCaffeineMg = obj.optDouble("unitCaffeineMg", 0.0),
                    imageName = obj.optString("imageName", ""),
                    absorptionRate = obj.optInt("absorptionRate", 45),
                    startedAtMillis = obj.getLong("startedAtMillis"),
                    durationMinutes = obj.optInt("durationMinutes", 10),
                    healthConnectRecordId = obj.optString("healthConnectRecordId").takeIf { it.isNotEmpty() },
                )
        }
    }

    private fun parseSettings(settingsObj: JSONObject): UserSettings {
        val pf = ProfileFactors(
            ageBucket = settingsObj.optString("profileAgeBucket").takeIf { it.isNotEmpty() },
            weightValue = settingsObj.optInt("profileWeightValue", 60),
            weightUnit = settingsObj.optString("profileWeightUnit", "Kilograms"),
            hasInsomnia = if (settingsObj.has("profileHasInsomnia")) settingsObj.getBoolean("profileHasInsomnia") else null,
            smokingHabit = settingsObj.optString("profileSmokingHabit").takeIf { it.isNotEmpty() },
            heavyAlcohol = if (settingsObj.has("profileHeavyAlcohol")) settingsObj.getBoolean("profileHeavyAlcohol") else null,
            heavyCaffeine = if (settingsObj.has("profileHeavyCaffeine")) settingsObj.getBoolean("profileHeavyCaffeine") else null,
            liverDisease = settingsObj.optString("profileLiverDisease").takeIf { it.isNotEmpty() },
            medications = settingsObj.optJSONArray("profileMedications")?.let { arr ->
                (0 until arr.length()).map { arr.getString(it) }.toSet()
            } ?: emptySet(),
        )
        return UserSettings(
            halfLifeMinutes = settingsObj.optInt("halfLifeMinutes", 300),
            sleepThresholdMg = settingsObj.optInt("sleepThresholdMg", 60),
            absorptionRateMinutes = settingsObj.optInt("absorptionRateMinutes", 45),
            sleepTimeHour = settingsObj.optInt("sleepTimeHour", 23),
            sleepTimeMinute = settingsObj.optInt("sleepTimeMinute", 0),
            themeMode = ThemeMode.fromStorage(settingsObj.optString("themeMode")),
            useDynamicColor = settingsObj.optBoolean("useDynamicColor", true),
            expressiveBlur = settingsObj.optBoolean("expressiveBlur", true),
            stickyHomeChart = settingsObj.optBoolean("stickyHomeChart", false),
            use24HourClock = settingsObj.optBoolean("use24HourClock", false),
            dateFormat = AppDateFormat.fromStorage(settingsObj.optString("dateFormat")),
            useSystemTimeZone = settingsObj.optBoolean("useSystemTimeZone", true),
            timeZoneId = settingsObj.optString("timeZoneId").ifEmpty { java.time.ZoneId.systemDefault().id },
            cyp1a2Genotype = Cyp1a2Genotype.fromStorage(settingsObj.optString("cyp1a2Genotype")),
            ahrGenotype = AhrGenotype.fromStorage(settingsObj.optString("ahrGenotype")),
            hormonalStatus = HormonalStatus.fromStorage(settingsObj.optString("hormonalStatus")),
            hcSleepMode = HcSleepMode.fromStorage(settingsObj.optString("hcSleepMode")),
            profileFactors = pf,
            caffeineCoachEnabled = settingsObj.optBoolean("caffeineCoachEnabled", true),
            coachToleranceEnabled = settingsObj.optBoolean("coachToleranceEnabled", false),
            coachToleranceSeedMg = settingsObj.optInt("coachToleranceSeedMg", 0),
            exposureFeedback = settingsObj.optString("exposureFeedback", ""),
            displayMgPerKg = settingsObj.optBoolean("displayMgPerKg", false),
            adora2aGenotype = settingsObj.optString("adora2aGenotype", "NOT_SET"),
            coachDailyCeilingMg = settingsObj.optInt("coachDailyCeilingMg", 400).coerceIn(0, 400),
            recentServingsCount = settingsObj.optInt("recentServingsCount", DEFAULT_RECENT_SERVINGS),
            defaultDurationMinutes = settingsObj.optInt(
                "defaultDurationMinutes",
                DEFAULT_CONSUMPTION_DURATION_MINUTES,
            ),
            categoryDurationMinutes = settingsObj.optJSONObject("categoryDurationMinutes").toDurationMap(),
            drinkDurationMinutes = settingsObj.optJSONObject("drinkDurationMinutes").toDurationMap(),
            weeklySleepRotaEnabled = settingsObj.optBoolean("weeklySleepRotaEnabled", false),
            weeklySleepRota = settingsObj.optJSONObject("weeklySleepRota")?.let { obj ->
                buildMap {
                    obj.keys().forEach { key ->
                        val day = runCatching { DayOfWeek.valueOf(key) }.getOrNull() ?: return@forEach
                        val parts = obj.optString(key).split(":", limit = 2)
                        val hour = parts.getOrNull(0)?.toIntOrNull()?.takeIf { it in 0..23 } ?: return@forEach
                        val minute = parts.getOrNull(1)?.toIntOrNull()?.takeIf { it in 0..59 } ?: return@forEach
                        put(day, LocalTime.of(hour, minute))
                    }
                }
            } ?: emptyMap(),
        )
    }

    private fun parseCustomDrinks(root: JSONObject): List<Pair<DrinkPreset, List<DrinkUnit>>> {
        val customArray = root.optJSONArray("customDrinks") ?: JSONArray()
        return (0 until customArray.length()).map { i ->
            val obj = customArray.getJSONObject(i)
            val itemId = obj.optString("itemId", "")
            val preset = DrinkPreset(
                itemId = itemId,
                name = obj.getString("name"),
                brand = obj.optString("brand", ""),
                description = if (obj.isNull("description")) null else obj.optString("description"),
                category = obj.optString("category", "Coffee"),
                imageName = obj.optString("imageName", ""),
                emoji = obj.optString("emoji", "☕"),
                absorptionRate = obj.optInt("absorptionRate", 45),
                relevance = obj.optInt("relevance", 0),
                defaultUnit = obj.optString("defaultUnit", "cup"),
                defaultCaffeineMg = obj.optInt("defaultCaffeineMg", 0),
                isCustom = true,
                barcode = obj.optString("barcode").ifBlank { null },
                releaseMinutes = obj.optInt("releaseMinutes", 0).takeIf { it > 0 }
                    ?.let(::coerceReleaseMinutes),
            )
            val unitsArray = obj.optJSONArray("units") ?: JSONArray()
            val units = (0 until unitsArray.length()).map { j ->
                val u = unitsArray.getJSONObject(j)
                DrinkUnit(
                        drinkId = 0,
                        unitKey = u.getString("unitKey"),
                        caffeineMg = u.getDouble("caffeineMg"),
                        milliliters = if (u.isNull("milliliters")) null else u.optDouble("milliliters"),
                        grams = if (u.isNull("grams")) null else u.optDouble("grams"),
                        isDefault = u.optBoolean("isDefault", false),
                )
            }
            preset to units
        }
    }
}

private fun JSONObject?.toDurationMap(): Map<String, Int> {
    if (this == null) return emptyMap()
    return buildMap {
        keys().forEach { key ->
            val minutes = optInt(key, -1).takeIf { it > 0 } ?: return@forEach
            put(key, minutes)
        }
    }
}

/** JSON objects have no meaningful key order. All checkpoint fields must match the replay. */
private fun modelJson(value: Any): Any = when (value) {
    is Map<*, *> -> JSONObject().apply { value.forEach { (k, v) -> put(k as String, modelJson(requireNotNull(v))) } }
    is List<*> -> JSONArray().apply { value.forEach { put(modelJson(requireNotNull(it))) } }
    else -> value
}

internal fun modelMatches(expected: Any, actual: Any?): Boolean = when (expected) {
    is Map<*, *> -> actual is JSONObject && actual.length() == expected.size && expected.all { (key, value) ->
        value != null && modelMatches(value, actual.opt(key as String))
    }
    is List<*> -> actual is JSONArray && actual.length() == expected.size && expected.indices.all { i ->
        expected[i]?.let { modelMatches(it, actual.opt(i)) } ?: false
    }
    is Double -> actual is Number && actual.toDouble().isFinite() && abs(expected - actual.toDouble()) <= 1e-9 * maxOf(1.0, abs(expected))
    is Number -> actual is Number && actual.toLong() == expected.toLong() && actual.toDouble() == expected.toDouble()
    else -> expected == actual
}
