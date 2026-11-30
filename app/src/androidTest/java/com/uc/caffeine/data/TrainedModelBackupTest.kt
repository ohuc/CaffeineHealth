package com.uc.caffeine.data

import android.content.Context
import android.graphics.Bitmap
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.uc.caffeine.data.model.ConsumptionEntry
import com.uc.caffeine.data.model.DrinkPreset
import com.uc.caffeine.util.ExposureFeedback
import com.uc.caffeine.util.TrainedModelArchive
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import kotlin.io.path.createTempDirectory

@RunWith(AndroidJUnit4::class)
class TrainedModelBackupTest {
    @Test fun v2RestoresCustomImagesForPresetsAndHistoryToTheReceivingDevice() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val source = Room.inMemoryDatabaseBuilder(context, CaffeineDatabase::class.java).build()
        val target = Room.inMemoryDatabaseBuilder(context, CaffeineDatabase::class.java).build()
        val repo = SettingsRepository(InstrumentationRegistry.getInstrumentation().context)
        val settings = repo.settingsFlow.first()
        val sandbox = createTempDirectory(context.cacheDir.toPath(), "image-backup").toFile()
        try {
            val sourceDir = File(sandbox, "source")
            val targetDir = File(sandbox, "target")
            val photos = File(sourceDir, CUSTOM_DRINK_IMAGE_DIRECTORY).apply { mkdirs() }
            val image = File(photos, "test.png")
            val bitmap = Bitmap.createBitmap(2, 2, Bitmap.Config.ARGB_8888)
            image.outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
            bitmap.recycle()
            val original = image.readBytes()
            source.drinkPresetDao().insertAndGetId(
                DrinkPreset(itemId = "custom-photo", name = "Custom photo", isCustom = true, imageName = image.path),
            )
            source.consumptionLogDao().logDrink(
                ConsumptionEntry(drinkName = "Custom photo", caffeineMg = 80, emoji = "",
                    presetItemId = "custom-photo", imageName = image.path, startedAtMillis = 1000),
            )
            val exporter = BackupManager(source, repo, sourceDir)
            assertFalse(JSONObject(exporter.createBackup(settings)).has("customDrinkImages"))
            val archive = exporter.createBackup(settings, BackupFormat.TRAINED_MODEL)
            assertEquals(1, JSONObject(archive).getJSONObject("customDrinkImages").length())
            assertTrue(image.delete())
            val importer = BackupManager(target, repo, targetDir)
            importer.restoreBackup(archive, ImportMode.REPLACE)
            val restored = target.drinkPresetDao().getCustomPresets().single().imageName
            assertEquals(restored, target.consumptionLogDao().getAllEntriesOnce().single().imageName)
            assertEquals(File(targetDir, CUSTOM_DRINK_IMAGE_DIRECTORY).canonicalFile, File(restored).canonicalFile.parentFile)
            assertArrayEquals(original, File(restored).readBytes())

            val malformed = JSONObject(archive)
            malformed.getJSONObject("customDrinkImages").put(image.path, "AA==")
            assertTrue(runCatching { importer.restoreBackup(malformed.toString(), ImportMode.REPLACE) }.isFailure)
            assertEquals(restored, target.drinkPresetDao().getCustomPresets().single().imageName)
            importer.restoreBackup(archive, ImportMode.MERGE)
            assertEquals(restored, target.drinkPresetDao().getCustomPresets().single().imageName)
            importer.restoreBackup(archive, ImportMode.REPLACE)
            assertEquals(restored, target.drinkPresetDao().getCustomPresets().single().imageName)
            assertEquals(1, File(targetDir, CUSTOM_DRINK_IMAGE_DIRECTORY).listFiles()?.size)
        } finally {
            repo.importSettings(settings)
            source.close()
            target.close()
            sandbox.deleteRecursively()
        }
    }

    @Test fun legacyAndModelArchivesRoundTripAndTamperedModelIsRejectedBeforeReplace() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = Room.inMemoryDatabaseBuilder(context, CaffeineDatabase::class.java).build()
        // Use the test APK context for settings, not the user's persistent profile.
        val repo = SettingsRepository(InstrumentationRegistry.getInstrumentation().context)
        val originalSettings = repo.settingsFlow.first()
        try {
            val now = System.currentTimeMillis()
            val hour = 3_600_000L
            val entry = ConsumptionEntry(drinkName = "Coffee", caffeineMg = 80, emoji = "", startedAtMillis = now - 7*hour)
            db.consumptionLogDao().logDrink(entry)
            db.consumptionLogDao().logDrink(entry)
            val feedback = listOf(ExposureFeedback(now - 6*hour, -1, legacy = false),
                ExposureFeedback(now - 3*hour, 1, legacy = false))
            val settings = UserSettings(useSystemTimeZone = false, timeZoneId = "UTC",
                coachToleranceEnabled = true, exposureFeedback = ExposureFeedback.encode(feedback))
            val manager = BackupManager(db, repo, context.filesDir)
            val legacy = JSONObject(manager.createBackup(settings))
            assertEquals(1, legacy.getInt("version"))
            assertFalse(legacy.has("trainedModel"))
            val json = manager.createBackup(settings, BackupFormat.TRAINED_MODEL)
            val v2 = JSONObject(json)
            assertEquals(2, v2.getInt("version"))
            val model = v2.getJSONObject("trainedModel")
            assertEquals(2, model.getInt("observationCount"))
            assertEquals(9, model.getJSONObject("state").getJSONObject("effect").getJSONArray("readout").length())

            db.consumptionLogDao().logDrink(entry.copy(drinkName = "Local-only entry"))
            val tampered = JSONObject(json)
            tampered.getJSONObject("trainedModel").getJSONObject("state").getJSONObject("effect")
                .getJSONArray("readout").put(0, 999.0)
            assertTrue(runCatching { manager.restoreBackup(tampered.toString(), ImportMode.REPLACE) }.isFailure)
            assertEquals(3, db.consumptionLogDao().getAllEntriesOnce().size)

            manager.restoreBackup(json, ImportMode.REPLACE)
            val restored = repo.settingsFlow.first()
            assertEquals(feedback, ExposureFeedback.decode(restored.exposureFeedback))
            assertEquals(2, db.consumptionLogDao().getAllEntriesOnce().size)
            assertTrue(modelMatches(TrainedModelArchive.capture(db.consumptionLogDao().getAllEntriesOnce(),
                restored, model.getLong("asOfMillis")), model))
            manager.restoreBackup(json, ImportMode.MERGE)
            assertEquals(2, db.consumptionLogDao().getAllEntriesOnce().size)
            assertEquals(feedback, ExposureFeedback.decode(repo.settingsFlow.first().exposureFeedback))
            manager.restoreBackup(legacy.toString(), ImportMode.REPLACE)
            assertEquals(2, db.consumptionLogDao().getAllEntriesOnce().size)
            assertEquals(feedback, ExposureFeedback.decode(repo.settingsFlow.first().exposureFeedback))
        } finally {
            repo.importSettings(originalSettings)
            db.close()
        }
    }
}
