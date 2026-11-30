package com.uc.caffeine.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDate
import java.util.UUID

class DailyLocalBackupTest {
    private fun file(id: Long, date: String = "2026-11-30", createdAt: Long = id) =
        AutomaticBackupFile(
            id.toString().padStart(20, '0'),
            "caffeinehealth_auto_${date}_00000000-0000-0000-0000-000000000000.json",
            createdAt,
        )

    @Test fun recognizesOnlyCompleteAutomaticBackupNames() {
        assertEquals(LocalDate.of(2026, 11, 30), automaticBackupDate(file(1).name))
        assertNull(automaticBackupDate(file(2, "2026-02-30").name))
        assertNull(automaticBackupDate("caffeine_backup_model_v2_2026-11-30.json"))
        assertNull(automaticBackupDate(file(3).name + ".pending"))
    }

    @Test fun rotatesOldestAutomaticBackupsAndLeavesManualExportsAlone() {
        val backups = (1L..9L).map { file(it, createdAt = 20L - it) }
        val manual = AutomaticBackupFile("10", "my-backup.json", 50)
        assertEquals(listOf(9L, 8L), automaticBackupsToDelete(backups.reversed() + manual).map { it.id.toLong() })
        assertEquals(emptyList<AutomaticBackupFile>(), automaticBackupsToDelete(backups.take(7)))
    }

    @Test fun resolvesTimestampTiesDeterministically() {
        val backups = (1L..8L).map { file(it, createdAt = 1) }
        assertEquals(listOf(1L), automaticBackupsToDelete(backups.reversed()).map { it.id.toLong() })
    }

    @Test fun selectedFolderRecognizesOnlyCompletedBackupsFromThisInstallation() {
        val writerId = UUID(0, 1)
        val day = LocalDate.of(2026, 11, 30)
        val name = selectedAutomaticBackupName(writerId, day, 120, UUID(0, 3))
        assertEquals(AutomaticBackupFile("doc", name, 120, day), selectedAutomaticBackup("doc", name, writerId))
        assertNull(selectedAutomaticBackup("doc", name, UUID(0, 2)))
        assertNull(selectedAutomaticBackup("doc", "$name.pending", writerId))
        assertNull(selectedAutomaticBackup("doc", file(1).name, writerId))
        assertNull(selectedAutomaticBackup("doc", "caffeine_backup_model_v2_2026-11-30.json", writerId))
    }

    @Test fun selectedFolderUsesFileCreationTimeForSevenFileRetention() {
        val writerId = UUID(0, 1)
        val day = LocalDate.of(2026, 11, 30)
        val backups = (1L..9L).map { id ->
            val name = selectedAutomaticBackupName(writerId, day.minusDays(id), id, UUID(0, id))
            requireNotNull(selectedAutomaticBackup("doc-$id", name, writerId))
        }
        assertEquals(listOf("doc-1", "doc-2"), automaticBackupsToDelete(backups.reversed()).map { it.id })
    }
}
