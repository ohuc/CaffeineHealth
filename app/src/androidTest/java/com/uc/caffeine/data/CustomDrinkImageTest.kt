package com.uc.caffeine.data

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.uc.caffeine.data.model.ConsumptionEntry
import com.uc.caffeine.data.model.DrinkPreset
import com.uc.caffeine.data.model.DrinkUnit
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class CustomDrinkImageTest {
    @Test
    fun imageChangesUpdateOnlyMatchingHistoricalRowsAndFutureLogs() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = Room.inMemoryDatabaseBuilder(context, CaffeineDatabase::class.java).build()
        try {
            val preset = DrinkPreset(itemId = "custom-1", name = "Coffee", isCustom = true, imageName = "old.jpg")
            val saved = preset.copy(id = db.drinkPresetDao().insertAndGetId(preset).toInt())
            val unit = DrinkUnit(drinkId = saved.id, unitKey = "cup", caffeineMg = 80.0, milliliters = null, grams = null, isDefault = true)
            db.drinkUnitDao().insert(unit)
            val old = ConsumptionEntry(drinkName = "Earlier name", caffeineMg = 120, emoji = "☕",
                presetItemId = preset.itemId, quantity = 1.5, unitKey = "cup", unitCaffeineMg = 80.0,
                imageName = "old.jpg", startedAtMillis = 1000, durationMinutes = 15)
            val logDao = db.consumptionLogDao()
            val oldId = logDao.logDrink(old).toInt()
            val unrelated = old.copy(drinkName = "Coffee", presetItemId = "custom-2", startedAtMillis = 2000)
            val unrelatedId = logDao.logDrink(unrelated).toInt()
            val legacy = old.copy(presetItemId = "", startedAtMillis = 3000)
            val legacyId = logDao.logDrink(legacy).toInt()

            db.updateCustomDrinkAndHistory(saved.copy(name = "Renamed", imageName = "new.jpg"), unit)
            var logs = logDao.getAllEntriesOnce().associateBy { it.id }
            assertEquals(old.copy(id = oldId, imageName = "new.jpg"), logs[oldId])
            assertEquals(unrelated.copy(id = unrelatedId), logs[unrelatedId])
            assertEquals(legacy.copy(id = legacyId), logs[legacyId])
            assertEquals("new.jpg", db.drinkPresetDao().getPresetByItemId(preset.itemId)?.imageName)
            val newId = db.logWithCurrentCustomImage(old.copy(startedAtMillis = 4000)).toInt()
            assertEquals("new.jpg", logDao.getAllEntriesOnce().single { it.id == newId }.imageName)

            // Image removal is also retroactive, including newly logged rows.
            db.updateCustomDrinkAndHistory(saved.copy(imageName = ""), unit)
            logs = logDao.getAllEntriesOnce().associateBy { it.id }
            assertEquals(old.copy(id = oldId, imageName = ""), logs[oldId])
            assertEquals("", logs[newId]?.imageName)
            assertEquals(unrelated.copy(id = unrelatedId), logs[unrelatedId])
            assertEquals(legacy.copy(id = legacyId), logs[legacyId])
        } finally {
            db.close()
        }
    }
}
