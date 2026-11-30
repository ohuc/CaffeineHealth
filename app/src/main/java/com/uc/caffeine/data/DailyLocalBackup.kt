package com.uc.caffeine.data

import android.content.ContentResolver
import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.net.Uri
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

internal enum class DailyBackupProblem { TOO_LARGE, STORAGE, FOLDER }

internal data class DailyBackupFolder(val uri: String, val name: String, val writerId: UUID)

internal data class DailyBackupStatus(
    val enabled: Boolean = false,
    val problem: DailyBackupProblem? = null,
    val folder: DailyBackupFolder? = null,
)

internal object DailyLocalBackup {
    private const val WORK_NAME = "caffeinehealth_daily_local_backup"
    const val RETENTION = 7
    val folder = "${Environment.DIRECTORY_DOWNLOADS}/CaffeineHealth Backups/"

    fun updateSchedule(context: Context, enabled: Boolean, restart: Boolean = false) {
        val workManager = WorkManager.getInstance(context)
        if (enabled) {
            val request = PeriodicWorkRequestBuilder<DailyLocalBackupWorker>(24, TimeUnit.HOURS)
                .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 30, TimeUnit.MINUTES)
                .build()
            val policy = if (restart) ExistingPeriodicWorkPolicy.CANCEL_AND_REENQUEUE else ExistingPeriodicWorkPolicy.KEEP
            workManager.enqueueUniquePeriodicWork(WORK_NAME, policy, request)
        } else {
            workManager.cancelUniqueWork(WORK_NAME)
        }
    }
}

class DailyLocalBackupWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result = withContext(Dispatchers.IO) {
        val settings = SettingsRepository(applicationContext)
        val status = settings.dailyBackupStatus.first()
        if (!status.enabled) return@withContext Result.success()
        val folder = status.folder
        try {
            val savedSettings = settings.settingsFlow.first()
            val day = LocalDate.now(savedSettings.resolvedZoneId())
            val storage = if (folder == null) LocalBackupDownloads(applicationContext) else {
                SelectedBackupFolder(applicationContext.contentResolver, Uri.parse(folder.uri), folder.writerId)
            }
            val existing = storage.completed()
            if (existing.none { it.date == day }) {
                val db = CaffeineDatabase.getDatabase(applicationContext)
                val backup = BackupManager(db, settings, applicationContext.filesDir)
                val json = backup.createBackup(savedSettings, BackupFormat.TRAINED_MODEL)
                if (!settings.isCurrentDailyBackup(folder)) return@withContext Result.success()
                storage.write(day, json)
            }
            if (settings.isCurrentDailyBackup(folder)) {
                for (file in automaticBackupsToDelete(storage.completed())) {
                    currentCoroutineContext().ensureActive()
                    storage.remove(file)
                }
            }
            settings.setDailyBackupProblem(folder, null)
            Result.success()
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: BackupTooLargeException) {
            settings.setDailyBackupProblem(folder, DailyBackupProblem.TOO_LARGE)
            Result.failure()
        } catch (_: Exception) {
            settings.setDailyBackupProblem(folder, if (folder == null) DailyBackupProblem.STORAGE else DailyBackupProblem.FOLDER)
            Result.retry()
        }
    }
}

private suspend fun SettingsRepository.isCurrentDailyBackup(folder: DailyBackupFolder?): Boolean {
    val current = dailyBackupStatus.first()
    return current.enabled && current.folder?.uri == folder?.uri
}

internal interface LocalBackupStorage {
    fun completed(): List<AutomaticBackupFile>
    suspend fun write(day: LocalDate, json: String)
    fun remove(file: AutomaticBackupFile)
}

private class LocalBackupDownloads(context: Context) : LocalBackupStorage {
    private val resolver: ContentResolver = context.contentResolver
    private val collection = MediaStore.Downloads.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
    private val inBackupFolder = "${MediaColumns.RELATIVE_PATH} = ? AND ${MediaColumns.OWNER_PACKAGE_NAME} = ? " +
        "AND ${MediaColumns.IS_PENDING} = 0"
    private val folderArguments = arrayOf(DailyLocalBackup.folder, context.packageName)

    override fun completed(): List<AutomaticBackupFile> {
        val columns = arrayOf(MediaColumns._ID, MediaColumns.DISPLAY_NAME, MediaColumns.DATE_ADDED)
        val cursor = resolver.query(collection, columns, inBackupFolder, folderArguments, null)
            ?: throw IOException("Cannot list local backups")
        return cursor.use {
            buildList {
                while (it.moveToNext()) {
                    val name = it.getString(1) ?: continue
                    if (automaticBackupDate(name) != null) {
                        add(AutomaticBackupFile(it.getLong(0).toString().padStart(20, '0'), name, it.getLong(2)))
                    }
                }
            }
        }
    }

    override suspend fun write(day: LocalDate, json: String) {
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

    override fun remove(file: AutomaticBackupFile) {
        val deleted = resolver.delete(
            ContentUris.withAppendedId(collection, file.id.toLong()),
            "$inBackupFolder AND ${MediaColumns.DISPLAY_NAME} = ?",
            folderArguments + file.name,
        )
        if (deleted != 1) throw IOException("Cannot remove old local backup")
    }
}

internal data class AutomaticBackupFile(
    val id: String,
    val name: String,
    val createdAt: Long,
    val date: LocalDate? = automaticBackupDate(name),
)

private val automaticBackupPattern =
    Regex("caffeinehealth_auto_(\\d{4}-\\d{2}-\\d{2})_[0-9a-f]{8}(?:-[0-9a-f]{4}){3}-[0-9a-f]{12}\\.json")

internal fun automaticBackupDate(name: String): LocalDate? {
    val date = automaticBackupPattern.matchEntire(name)?.groupValues?.get(1) ?: return null
    return runCatching { LocalDate.parse(date) }.getOrNull()
}

internal fun automaticBackupsToDelete(files: List<AutomaticBackupFile>): List<AutomaticBackupFile> =
    files.filter { it.date != null }
        .sortedWith(compareByDescending<AutomaticBackupFile> { it.createdAt }.thenByDescending { it.id })
        .drop(DailyLocalBackup.RETENTION)
        .asReversed()
