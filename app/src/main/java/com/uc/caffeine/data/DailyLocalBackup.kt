package com.uc.caffeine.data

import android.content.ContentResolver
import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.os.Environment
import android.provider.MediaStore
import android.provider.MediaStore.MediaColumns
import androidx.work.BackoffPolicy
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.uc.caffeine.util.BackupTooLargeException
import com.uc.caffeine.util.resolvedZoneId
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import java.io.IOException
import java.time.LocalDate
import java.util.UUID
import java.util.concurrent.TimeUnit

internal enum class DailyBackupProblem { TOO_LARGE, STORAGE }

internal data class DailyBackupStatus(
    val enabled: Boolean = false,
    val problem: DailyBackupProblem? = null,
)

internal object DailyLocalBackup {
    private const val WORK_NAME = "caffeinehealth_daily_local_backup"
    const val RETENTION = 7
    val folder = "${Environment.DIRECTORY_DOWNLOADS}/CaffeineHealth Backups/"

    fun updateSchedule(context: Context, enabled: Boolean) {
        val workManager = WorkManager.getInstance(context)
        if (enabled) {
            val request = PeriodicWorkRequestBuilder<DailyLocalBackupWorker>(24, TimeUnit.HOURS)
                .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 30, TimeUnit.MINUTES)
                .build()
            workManager.enqueueUniquePeriodicWork(WORK_NAME, ExistingPeriodicWorkPolicy.KEEP, request)
        } else {
            workManager.cancelUniqueWork(WORK_NAME)
        }
    }
}

class DailyLocalBackupWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result = withContext(Dispatchers.IO) {
        val settings = SettingsRepository(applicationContext)
        if (!settings.dailyBackupStatus.first().enabled) return@withContext Result.success()
        try {
            val savedSettings = settings.settingsFlow.first()
            val day = LocalDate.now(savedSettings.resolvedZoneId())
            val storage = LocalBackupDownloads(applicationContext)
            val existing = storage.completed()
            if (existing.none { automaticBackupDate(it.name) == day }) {
                val db = CaffeineDatabase.getDatabase(applicationContext)
                val backup = BackupManager(db, settings, applicationContext.filesDir)
                val json = backup.createBackup(savedSettings, BackupFormat.TRAINED_MODEL)
                storage.write(day, json)
            }
            storage.prune(storage.completed())
            settings.setDailyBackupProblem(null)
            Result.success()
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: BackupTooLargeException) {
            settings.setDailyBackupProblem(DailyBackupProblem.TOO_LARGE)
            Result.failure()
        } catch (_: Exception) {
            settings.setDailyBackupProblem(DailyBackupProblem.STORAGE)
            Result.retry()
        }
    }
}

private class LocalBackupDownloads(context: Context) {
    private val resolver: ContentResolver = context.contentResolver
    private val collection = MediaStore.Downloads.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
    private val inBackupFolder = "${MediaColumns.RELATIVE_PATH} = ? AND ${MediaColumns.OWNER_PACKAGE_NAME} = ? " +
        "AND ${MediaColumns.IS_PENDING} = 0"
    private val folderArguments = arrayOf(DailyLocalBackup.folder, context.packageName)

    fun completed(): List<AutomaticBackupFile> {
        val columns = arrayOf(MediaColumns._ID, MediaColumns.DISPLAY_NAME, MediaColumns.DATE_ADDED)
        val cursor = resolver.query(collection, columns, inBackupFolder, folderArguments, null)
            ?: throw IOException("Cannot list local backups")
        return cursor.use {
            buildList {
                while (it.moveToNext()) {
                    val name = it.getString(1) ?: continue
                    if (automaticBackupDate(name) != null) {
                        add(AutomaticBackupFile(it.getLong(0), name, it.getLong(2)))
                    }
                }
            }
        }
    }

    suspend fun write(day: LocalDate, json: String) {
        val values = ContentValues().apply {
            put(MediaColumns.DISPLAY_NAME, "caffeinehealth_auto_${day}_${UUID.randomUUID()}.json")
            put(MediaColumns.MIME_TYPE, "application/json")
            put(MediaColumns.RELATIVE_PATH, DailyLocalBackup.folder)
            put(MediaColumns.IS_PENDING, 1)
        }
        currentCoroutineContext().ensureActive()
        val uri = resolver.insert(collection, values) ?: throw IOException("Cannot create local backup")
        var published = false
        try {
            val stream = resolver.openOutputStream(uri) ?: throw IOException("Cannot write local backup")
            stream.bufferedWriter(Charsets.UTF_8).use { it.write(json) }
            currentCoroutineContext().ensureActive()
            val completed = ContentValues().apply { put(MediaColumns.IS_PENDING, 0) }
            if (resolver.update(uri, completed, null, null) != 1) throw IOException("Cannot publish local backup")
            published = true
        } finally {
            if (!published) runCatching { resolver.delete(uri, null, null) }
        }
    }

    suspend fun prune(files: List<AutomaticBackupFile>) {
        for (file in automaticBackupsToDelete(files)) {
            currentCoroutineContext().ensureActive()
            val deleted = resolver.delete(
                ContentUris.withAppendedId(collection, file.id),
                "$inBackupFolder AND ${MediaColumns.DISPLAY_NAME} = ?",
                folderArguments + file.name,
            )
            if (deleted != 1) throw IOException("Cannot remove old local backup")
        }
    }
}

internal data class AutomaticBackupFile(val id: Long, val name: String, val createdAt: Long)

private val automaticBackupPattern =
    Regex("caffeinehealth_auto_(\\d{4}-\\d{2}-\\d{2})_[0-9a-f]{8}(?:-[0-9a-f]{4}){3}-[0-9a-f]{12}\\.json")

internal fun automaticBackupDate(name: String): LocalDate? {
    val date = automaticBackupPattern.matchEntire(name)?.groupValues?.get(1) ?: return null
    return runCatching { LocalDate.parse(date) }.getOrNull()
}

internal fun automaticBackupsToDelete(files: List<AutomaticBackupFile>): List<AutomaticBackupFile> =
    files.filter { automaticBackupDate(it.name) != null }
        .sortedWith(compareByDescending<AutomaticBackupFile> { it.createdAt }.thenByDescending { it.id })
        .drop(DailyLocalBackup.RETENTION)
        .asReversed()
