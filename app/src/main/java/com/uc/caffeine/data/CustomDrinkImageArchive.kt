package com.uc.caffeine.data

import android.graphics.BitmapFactory
import com.uc.caffeine.util.BackupTooLargeException
import com.uc.caffeine.util.MAX_BACKUP_BYTES
import com.uc.caffeine.util.readBackupBytes
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.security.MessageDigest
import java.util.Base64

internal const val CUSTOM_DRINK_IMAGE_DIRECTORY = "custom_drinks"

internal class CustomDrinkImageArchive(filesDir: File) {
    private val directory = File(filesDir, CUSTOM_DRINK_IMAGE_DIRECTORY)

    fun capture(references: Set<String>): JSONObject {
        val images = JSONObject()
        val canonicalDirectory = directory.canonicalFile
        var remainingBytes = MAX_BACKUP_BYTES
        for (reference in references) {
            val path = File(reference)
            if (!path.isAbsolute || path.parentFile?.canonicalFile != canonicalDirectory) continue
            val file = path.canonicalFile
            if (file.parentFile != canonicalDirectory || !file.isFile || file.length() == 0L) continue
            val maxBytes = remainingBytes / 4 * 3
            if (maxBytes == 0 || file.length() > maxBytes) throw BackupTooLargeException()
            val bytes = file.inputStream().use { readBackupBytes(it, maxBytes) }
            if (!isImage(bytes)) continue
            val encoded = Base64.getEncoder().encodeToString(bytes)
            images.put(reference, encoded)
            remainingBytes -= encoded.length
        }
        return images
    }

    fun parse(images: JSONObject, references: Set<String>): Restore {
        val contents = decodeArchivedImages(images, references)
        require(contents.values.all(::isImage)) { "Invalid custom drink image in backup" }
        return Restore(contents)
    }

    inner class Restore(private val contents: Map<String, ByteArray>) {
        private val written = mutableMapOf<String, File>()
        private val created = mutableSetOf<File>()

        fun resolve(reference: String): String {
            val image = contents[reference] ?: return reference
            return written.getOrPut(reference) {
                if (!directory.isDirectory && !directory.mkdirs() && !directory.isDirectory) {
                    throw IOException("Cannot create custom drink image directory")
                }
                val digest = MessageDigest.getInstance("SHA-256").digest(image)
                    .joinToString("") { "%02x".format(it) }
                val file = File(directory, "restored-$digest.jpg")
                if (file.isFile) return@getOrPut file
                val pending = File.createTempFile("restore-", ".tmp", directory)
                try {
                    pending.writeBytes(image)
                    if (!pending.renameTo(file)) throw IOException("Cannot save custom drink image")
                    created.add(file)
                    file
                } finally {
                    pending.delete()
                }
            }.absolutePath
        }

        fun discard() {
            created.forEach { it.delete() }
        }
    }
}

internal fun decodeArchivedImages(images: JSONObject, references: Set<String>): Map<String, ByteArray> {
    var remainingBytes = MAX_BACKUP_BYTES
    return buildMap {
        for (reference in images.keys()) {
            require(reference.isNotBlank() && reference in references) { "Unreferenced custom drink image in backup" }
            val encoded = images.getString(reference)
            if (encoded.length > remainingBytes) throw BackupTooLargeException()
            remainingBytes -= encoded.length
            val bytes = Base64.getDecoder().decode(encoded)
            require(bytes.isNotEmpty()) { "Empty custom drink image in backup" }
            put(reference, bytes)
        }
    }
}

private fun isImage(bytes: ByteArray): Boolean {
    val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options)
    return options.outWidth > 0 && options.outHeight > 0
}
