package com.manhazem.amrai

import android.content.Context
import java.io.File
import java.io.FileOutputStream
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URL

/**
 * The on-device model file: downloaded once, kept on the phone, then used with the network off.
 */
class LocalModel(private val context: Context) {

    companion object {
        const val FILE_NAME = "gemma3-1b-it-int4.task"
        const val URL =
            "https://huggingface.co/litert-community/Gemma3-1B-IT/resolve/main/gemma3-1b-it-int4.task"
        /** Real size is ~555 MB; anything much smaller than this is a broken download. */
        const val MIN_VALID_BYTES = 400_000_000L
        const val APPROX_MB = 555
    }

    val file: File get() = File(context.filesDir, FILE_NAME)

    fun isReady(): Boolean = file.exists() && file.length() >= MIN_VALID_BYTES

    fun sizeMb(): Int = if (file.exists()) (file.length() / (1024 * 1024)).toInt() else 0

    fun delete(): Boolean = file.delete()

    /**
     * Downloads with resume: if a partial file is there, it asks for the rest.
     * [onProgress] gets (percent, bytesSoFar); percent is -1 when the server sends no length.
     */
    fun download(onProgress: (Int, Long) -> Unit): Result<Unit> {
        var conn: HttpURLConnection? = null
        return try {
            val dest = file
            val have = if (dest.exists()) dest.length() else 0L
            conn = (URL(URL).openConnection() as HttpURLConnection).apply {
                connectTimeout = 20000
                readTimeout = 30000
                instanceFollowRedirects = true
                if (have > 0) setRequestProperty("Range", "bytes=$have-")
            }
            val code = conn.responseCode
            if (code !in 200..299) {
                return Result.failure(Exception("السيرفر رجّع $code"))
            }
            val append = have > 0 && code == HttpURLConnection.HTTP_PARTIAL
            val total = conn.contentLengthLong.let { if (it > 0) it + (if (append) have else 0) else -1L }
            val input: InputStream = conn.inputStream
            FileOutputStream(dest, append).use { out ->
                val buf = ByteArray(64 * 1024)
                var done = if (append) have else 0L
                var lastPct = -2
                while (true) {
                    val n = input.read(buf)
                    if (n <= 0) break
                    out.write(buf, 0, n)
                    done += n
                    val pct = if (total > 0) ((done * 100) / total).toInt() else -1
                    if (pct != lastPct) {
                        lastPct = pct
                        onProgress(pct, done)
                    }
                }
                out.flush()
            }
            input.close()
            if (!isReady()) {
                Result.failure(Exception("الملف نزل ناقص. جرّب تاني."))
            } else {
                onProgress(100, file.length())
                Result.success(Unit)
            }
        } catch (e: Exception) {
            Result.failure(Exception("النزيل وقف: " + (e.message ?: "مشكلة في النت")))
        } finally {
            conn?.disconnect()
        }
    }
}
