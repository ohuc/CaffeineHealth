package com.uc.caffeine.data

import android.content.ContentResolver
import android.content.Intent
import android.net.Uri
import android.provider.DocumentsContract
import android.provider.DocumentsContract.Document
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import java.io.IOException
import java.time.LocalDate
import java.util.UUID

internal const val BACKUP_FOLDER_PERMISSION_FLAGS =
    Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION

internal fun backupFolderName(resolver: ContentResolver, tree: Uri): String {
    val columns = arrayOf(Document.COLUMN_DISPLAY_NAME, Document.COLUMN_FLAGS, Document.COLUMN_MIME_TYPE)
    val name = resolver.query(backupFolderDocument(tree), columns, null, null, null)?.use { cursor ->
        if (!cursor.moveToFirst() || cursor.getString(2) != Document.MIME_TYPE_DIR ||
            cursor.getInt(1) and Document.FLAG_DIR_SUPPORTS_CREATE == 0
        ) null else cursor.getString(0)
    }
    return name?.takeIf { it.isNotBlank() } ?: throw IOException("Select a writable folder")
}

private fun backupFolderDocument(tree: Uri): Uri {
    require(tree.scheme == ContentResolver.SCHEME_CONTENT && DocumentsContract.isTreeUri(tree))
    return DocumentsContract.buildDocumentUriUsingTree(tree, DocumentsContract.getTreeDocumentId(tree))
}

internal class SelectedBackupFolder(
    private val resolver: ContentResolver,
    private val tree: Uri,
    private val writerId: UUID,
) : LocalBackupStorage {
    private val folder = backupFolderDocument(tree)

    override fun completed(): List<AutomaticBackupFile> {
        val children = DocumentsContract.buildChildDocumentsUriUsingTree(tree, DocumentsContract.getTreeDocumentId(tree))
        val cursor = resolver.query(
            children,
            arrayOf(Document.COLUMN_DOCUMENT_ID, Document.COLUMN_DISPLAY_NAME, Document.COLUMN_MIME_TYPE),
            null,
            null,
            null,
        ) ?: throw IOException("Cannot list selected backup folder")
        return cursor.use {
            if (it.extras.getBoolean(DocumentsContract.EXTRA_LOADING)) throw IOException("Backup folder is still loading")
            buildList {
                while (it.moveToNext()) {
                    val id = it.getString(0) ?: continue
                    val name = it.getString(1) ?: continue
                    if (it.getString(2) == Document.MIME_TYPE_DIR) continue
                    selectedAutomaticBackup(id, name, writerId)?.let(::add)
                }
            }
        }
    }

    override suspend fun write(day: LocalDate, json: String) {
        val name = selectedAutomaticBackupName(writerId, day, System.currentTimeMillis(), UUID.randomUUID())
        currentCoroutineContext().ensureActive()
        var document = DocumentsContract.createDocument(resolver, folder, "application/octet-stream", "$name.pending")
            ?: throw IOException("Cannot create backup in selected folder")
        var published = false
        try {
            val stream = resolver.openOutputStream(document) ?: throw IOException("Cannot write local backup")
            stream.bufferedWriter(Charsets.UTF_8).use { it.write(json) }
            currentCoroutineContext().ensureActive()
            document = DocumentsContract.renameDocument(resolver, document, name)
                ?: throw IOException("Selected folder does not support completing backup files")
            if (completed().none { it.id == DocumentsContract.getDocumentId(document) && it.name == name }) {
                throw IOException("Backup folder changed the completed file name")
            }
            published = true
        } finally {
            if (!published) runCatching { DocumentsContract.deleteDocument(resolver, document) }
        }
    }

    override fun remove(file: AutomaticBackupFile) {
        // Avoid removing a document the user moved or renamed after listing the folder.
        if (file !in completed()) return
        val uri = DocumentsContract.buildDocumentUriUsingTree(tree, file.id)
        if (!DocumentsContract.deleteDocument(resolver, uri)) throw IOException("Cannot remove old local backup")
    }
}

internal fun selectedAutomaticBackupName(writerId: UUID, day: LocalDate, time: Long, fileId: UUID): String =
    "caffeinehealth_auto_${writerId}_${day}_${time}_${fileId}.json"

internal fun selectedAutomaticBackup(id: String, name: String, writerId: UUID): AutomaticBackupFile? {
    val prefix = "caffeinehealth_auto_${writerId}_"
    if (!name.startsWith(prefix)) return null
    val parts = name.removePrefix(prefix).split('_', limit = 3)
    if (parts.size != 3) return null
    val day = automaticBackupDate("caffeinehealth_auto_${parts[0]}_${parts[2]}") ?: return null
    val time = parts[1].toLongOrNull()?.takeIf { it > 0 } ?: return null
    return AutomaticBackupFile(id, name, time, day)
}
