package com.manhazem.amrai

import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import java.io.File
import java.io.FileOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/**
 * Saves files where he can find them: the phone's Downloads folder, in a folder called «AMR Ai».
 * Uses MediaStore on Android 10+ (no permission needed, visible in any file manager) and the
 * legacy public folder below that.
 */
class FileSaver(private val context: Context) {

    companion object {
        const val FOLDER = "AMR Ai"
    }

    fun saveText(name: String, text: String): Result<Uri> = try {
        write(name, "text/plain", text.toByteArray(Charsets.UTF_8))
    } catch (e: Exception) {
        Result.failure(Exception("مش قادر أحفظ الملف: " + (e.message ?: "مشكلة")))
    }

    fun saveZip(name: String, files: List<Pair<String, String>>): Result<Uri> = try {
        val tmp = File(context.cacheDir, name)
        ZipOutputStream(FileOutputStream(tmp)).use { zip ->
            for ((fileName, content) in files) {
                zip.putNextEntry(ZipEntry(fileName))
                zip.write(content.toByteArray(Charsets.UTF_8))
                zip.closeEntry()
            }
        }
        val bytes = tmp.readBytes()
        tmp.delete()
        write(name, "application/zip", bytes)
    } catch (e: Exception) {
        Result.failure(Exception("مش قادر أعمل الزيب: " + (e.message ?: "مشكلة")))
    }

    private fun write(name: String, mime: String, bytes: ByteArray): Result<Uri> {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val values = ContentValues().apply {
                put(MediaStore.Downloads.DISPLAY_NAME, name)
                put(MediaStore.Downloads.MIME_TYPE, mime)
                put(MediaStore.Downloads.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS + "/" + FOLDER)
                put(MediaStore.Downloads.IS_PENDING, 1)
            }
            val resolver = context.contentResolver
            val uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
                ?: return Result.failure(Exception("مش قادر أعمل الملف"))
            resolver.openOutputStream(uri)?.use { it.write(bytes) }
                ?: return Result.failure(Exception("مش قادر أكتب الملف"))
            values.clear()
            values.put(MediaStore.Downloads.IS_PENDING, 0)
            resolver.update(uri, values, null, null)
            return Result.success(uri)
        }
        @Suppress("DEPRECATION")
        val dir = File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS), FOLDER)
        if (!dir.exists()) dir.mkdirs()
        val out = File(dir, name)
        out.writeBytes(bytes)
        return Result.success(Uri.fromFile(out))
    }
}
