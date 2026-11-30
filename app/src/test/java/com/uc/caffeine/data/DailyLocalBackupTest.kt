package com.uc.caffeine.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDate

class DailyLocalBackupTest {
    private fun file(id: Long, date: String = "2026-11-30", createdAt: Long = id) =
        AutomaticBackupFile(id, "caffeinehealth_auto_${date}_00000000-0000-0000-0000-000000000000.json", createdAt)

    @Test fun recognizesOnlyCompleteAutomaticBackupNames() {
        assertEquals(LocalDate.of(2026, 11, 30), automaticBackupDate(file(1).name))
        assertNull(automaticBackupDate(file(2, "2026-02-30").name))
        assertNull(automaticBackupDate("caffeine_backup_model_v2_2026-11-30.json"))
        assertNull(automaticBackupDate(file(3).name + ".pending"))
    }

    @Test fun rotatesOldestAutomaticBackupsAndLeavesManualExportsAlone() {
        val backups = (1L..9L).map { file(it, createdAt = 20L - it) }
        val manual = AutomaticBackupFile(10, "my-backup.json", 50)
        assertEquals(listOf(9L, 8L), automaticBackupsToDelete(backups.reversed() + manual).map { it.id })
        assertEquals(emptyList<AutomaticBackupFile>(), automaticBackupsToDelete(backups.take(7)))
    }

    @Test fun resolvesTimestampTiesDeterministically() {
        val backups = (1L..8L).map { file(it, createdAt = 1) }
        assertEquals(listOf(1L), automaticBackupsToDelete(backups.reversed()).map { it.id })
    }
}
