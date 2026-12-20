package com.manhazem.amrai

import android.content.Context
import java.io.File
import java.io.FileOutputStream
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URL

/**
 * The on-device model file: downloaded once, kept on the phone, then used with the network off.
 *
 * Two sources, tried in order:
 *  1. The owner's own Drive, where the model sits as 22 pieces (Drive links open on his network,
 *     Hugging Face often does not). The pieces are fetched one after another and appended.
 *  2. Hugging Face as one file, if Drive fails.
 * Both serve the same bytes, so a half-finished download from one source can be finished by the other.
 */
class LocalModel(private val context: Context) {

    companion object {
        const val FILE_NAME = "gemma3-1b-it-int4.task"
        const val TOTAL_BYTES = 554_661_243L
        /** Anything much smaller than this is a broken download, not a model. */
        const val MIN_VALID_BYTES = 400_000_000L

        /** The real file, byte for byte. Size alone cannot tell a corrupted transfer from a good one. */
        const val SHA256 = "e3d981c01aeaaac69a84ffa0d4be13281b3176731063f1bea1c9fe6887bd9dee"
        const val APPROX_MB = 555
        const val PART_BYTES = 26_000_000L

        /** The model on the owner's Drive, split into pieces because Drive uploads cap at ~25 MB. */
        val DRIVE_PARTS = listOf(
            "1lzVIw0TSTJSRZSAFQ_FpMcDHUi41Fryl",
            "1PM82im2epGF2YyJSsU8cHcqmWJWhPzp_",
            "1-p9mN_oe2tbeiVrdE81CwyAaANpkmNcm",
            "1ajcJ8q5ZdgqP0nF7I8lzRUJZm9VKy6Vu",
            "1V1-PnOe8Ffna8SC0uFnuSrTohll6bjMB",
            "15hmuKqZRCrgIxnRlnm7NqSsHDOcN47d-",
            "17Xq-8J9zVrfKJpYUm7LAfSFi4LCVywvf",
            "1M1vwKxn2RaXP9UH4u7KDAKWzsXHrsVmq",
            "1Wt_t-lg2SV8Hik8Xd1gtI9Wimt_DOzO4",
            "1aQtJ2d9wuG2QH2VxqFweofGkIf9BpofM",
            "18DIrA9S_oXshrfrl_KbnL7qBstZObcc6",
            "1gLMrPmbf4O_WcXXd7zywbcoi50sRLEwo",
            "1tfsY--s5ssq-mqUP5leoKsBGNjD1aZBm",
            "1uHdh1dVTUBMTUs9W_sCuH03q03tcB5aK",
            "11q5AeqkuTRcPlcHC1SWczFmsh3PAC37n",
            "1jCiaigmFB4qH1T7-8UH2dh0QczSRcpZL",
            "10QN5WdpFMyMt0dLpbHDMqLrgQ7obdjzw",
            "1YWPcG-X6TT1yeeKUWPc5HzJ6Ad8BK43t",
            "1-3auzxliZ5QgS7lofiqqp2KqyZeUjxjO",
            "1eKAUmH7_QpIn4Wo3snG-I8P_cMPj-mIg",
            "1ARZa3_OxLLCRBelks0tSZtOuqwZhX6vF",
            "1r-7CU6wp8flF2OhTa2g-rfq3S-BBn0RM"
        )

        /** Second source: the same file, un-gated, one piece. */
        const val HF_URL =
            "https://huggingface.co/AfiOne/gemma3-1b-it-int4.task/resolve/main/gemma3-1b-it-int4.task"

        fun driveUrl(id: String): String =
            "https://drive.usercontent.google.com/download?id=$id&export=download"

        fun partSize(index: Int): Long =
            if (index == DRIVE_PARTS.lastIndex) TOTAL_BYTES - PART_BYTES * index else PART_BYTES
    }

    val file: File get() = File(context.filesDir, FILE_NAME)

    fun isReady(): Boolean = file.exists() && file.length() >= MIN_VALID_BYTES

    fun sizeMb(): Int = if (file.exists()) (file.length() / (1024 * 1024)).toInt() else 0

    fun delete(): Boolean = file.delete()

    /** The digest of a file, read in 1 MB pieces so a 555 MB model never sits in the heap. */
    fun sha256Of(file: java.io.File): String {
        val md = java.security.MessageDigest.getInstance("SHA-256")
        file.inputStream().use { input ->
            val buf = ByteArray(1 shl 20)
            while (true) {
                val n = input.read(buf)
                if (n <= 0) break
                md.update(buf, 0, n)
            }
        }
        val out = StringBuilder(64)
        for (b in md.digest()) out.append(String.format("%02x", b))
        return out.toString()
    }

    @Volatile
    private var lastPct = -1

    /**
     * Downloads with resume: bytes already on disk are kept and the rest is asked for.
     * [onProgress] gets (percent, bytesSoFar); percent is -1 when the size is unknown.
     */
    fun download(onProgress: (Int, Long) -> Unit): Result<Unit> {
        lastPct = -1
        val dest = file
        // Leftovers longer than the real file are junk, not a head start.
        if (dest.exists() && dest.length() > TOTAL_BYTES) dest.delete()

        val drive = downloadFromDrive(dest, onProgress)
        if (drive.isSuccess) {
            val check = finish(dest, onProgress)
            if (check.isSuccess) return check
        }

        val hf = downloadFromHuggingFace(dest, onProgress)
        if (hf.isSuccess) {
            val check = finish(dest, onProgress)
            if (check.isSuccess) return check
            return Result.failure(Exception("الملف نزل بس مش سليم. امسحه وجرّب تاني."))
        }

        val driveWhy = drive.exceptionOrNull()?.message ?: "فشل"
        val hfWhy = hf.exceptionOrNull()?.message ?: "فشل"
        return Result.failure(
            Exception("النزيل فشل من الاتنين. من درايف: $driveWhy — ومن هجنج فيس: $hfWhy")
        )
    }

    /** The 22 pieces, in order, appended to the same file. Each piece resumes where it stopped. */
    private fun downloadFromDrive(dest: File, onProgress: (Int, Long) -> Unit): Result<Unit> {
        var offset = 0L
        for (index in DRIVE_PARTS.indices) {
            val id = DRIVE_PARTS[index]
            val size = partSize(index)
            val end = offset + size
            var attempt = 0
            var lastError = "مش عارف"
            while (attempt < 3 && dest.length() < end) {
                attempt++
                val have = dest.length() - offset
                try {
                    fetch(driveUrl(id), dest, offset + have, end - 1, onProgress)
                    if (dest.length() < end) lastError = "نزل ناقص"
                } catch (e: Exception) {
                    lastError = e.message ?: "مشكلة في النت"
                }
                if (dest.length() < end && attempt < 3) {
                    try {
                        Thread.sleep(1500L * attempt)
                    } catch (ignored: InterruptedException) {
                        return Result.failure(Exception("النزيل اتوقف"))
                    }
                }
            }
            if (dest.length() != end) {
                return Result.failure(
                    Exception("الجزء ${index + 1} من ${DRIVE_PARTS.size}: $lastError")
                )
            }
            offset = end
        }
        return Result.success(Unit)
    }

    /** Second source: one big file, resumed from whatever is already on disk. */
    private fun downloadFromHuggingFace(dest: File, onProgress: (Int, Long) -> Unit): Result<Unit> {
        var attempt = 0
        var lastError = "مش عارف"
        while (attempt < 3) {
            attempt++
            val have = dest.length()
            if (have >= TOTAL_BYTES) return Result.success(Unit)
            try {
                fetch(HF_URL, dest, have, TOTAL_BYTES - 1, onProgress)
                if (dest.length() >= TOTAL_BYTES) return Result.success(Unit)
                lastError = "نزل ناقص"
            } catch (e: Exception) {
                lastError = e.message ?: "مشكلة في النت"
                if (dest.length() > TOTAL_BYTES) dest.delete()
            }
            if (attempt < 3) {
                try {
                    Thread.sleep(2000L * attempt)
                } catch (ignored: InterruptedException) {
                    return Result.failure(Exception("النزيل اتوقف"))
                }
            }
        }
        return Result.failure(Exception("هجنج فيس: $lastError"))
    }

    /** The file must be exactly the real model, and look like the archive it is. */
    private fun finish(dest: File, onProgress: (Int, Long) -> Unit): Result<Unit> {
        if (!dest.exists()) return Result.failure(Exception("الملف مش موجود"))
        if (dest.length() != TOTAL_BYTES) {
            return Result.failure(Exception("حجم الملف ${dest.length()} مش $TOTAL_BYTES"))
        }
        // The archive sits behind a 4-byte header; its zip magic starts at offset 4.
        val head = ByteArray(6)
        try {
            dest.inputStream().use { it.read(head) }
        } catch (e: Exception) {
            return Result.failure(Exception("مش عارف أقرا الملف"))
        }
        if (head[4] != 'P'.code.toByte() || head[5] != 'K'.code.toByte()) {
            dest.delete()
            return Result.failure(Exception("الملف اللي نزل مش ملف موديل"))
        }
        // The size can be right and the bytes still wrong: hash it, and throw it away if it lies.
        val digest = try {
            sha256Of(dest)
        } catch (e: Exception) {
            return Result.failure(Exception("مش عارف أتأكد من الملف"))
        }
        if (!digest.equals(SHA256, ignoreCase = true)) {
            dest.delete()
            return Result.failure(Exception("الملف نزل مش مطابق للأصل. امسحه ونزّله تاني."))
        }
        lastPct = 100
        onProgress(100, dest.length())
        return Result.success(Unit)
    }

    /**
     * One request, appended to [dest], asking only for bytes [from]..[to].
     * Redirects are followed by hand because Drive answers with a 303 to another host.
     */
    private fun fetch(
        urlStr: String,
        dest: File,
        from: Long,
        to: Long,
        onProgress: (Int, Long) -> Unit
    ) {
        var current = urlStr
        var hops = 0
        var conn: HttpURLConnection
        while (true) {
            val c = URL(current).openConnection() as HttpURLConnection
            c.connectTimeout = 20000
            c.readTimeout = 60000
            c.instanceFollowRedirects = false
            c.setRequestProperty("Range", "bytes=$from-$to")
            c.setRequestProperty("User-Agent", "AMR-Ai-Android")
            val code = c.responseCode
            if (code == 301 || code == 302 || code == 303 || code == 307 || code == 308) {
                val loc = c.getHeaderField("Location")
                c.disconnect()
                if (loc.isNullOrEmpty()) throw Exception("السيرفر لف على مكان مش معروف")
                hops++
                if (hops > 6) throw Exception("السيرفر لف كتير")
                current = if (loc.startsWith("http")) loc else URL(URL(current), loc).toString()
                continue
            }
            conn = c
            break
        }

        try {
            val code = conn.responseCode
            if (code !in 200..299) throw Exception("السيرفر رجّع $code")
            val type = conn.contentType ?: ""
            if (type.contains("text/html")) throw Exception("السيرفر رجّع صفحة بدل الملف")
            val skip = if (code == HttpURLConnection.HTTP_OK) from else 0L
            val expected =
                if (code == HttpURLConnection.HTTP_PARTIAL) (to - from + 1) else conn.contentLengthLong

            val input: InputStream = conn.inputStream
            var got = 0L
            FileOutputStream(dest, true).use { out ->
                val buf = ByteArray(64 * 1024)
                var skipped = 0L
                while (true) {
                    val n = input.read(buf)
                    if (n <= 0) break
                    var start = 0
                    if (skipped < skip) {
                        val need = minOf(skip - skipped, n.toLong()).toInt()
                        skipped += need
                        start = need
                    }
                    if (start < n) {
                        out.write(buf, start, n - start)
                        got += (n - start)
                        report(dest.length(), onProgress)
                    }
                }
                out.flush()
            }
            input.close()
            if (expected > 0 && got < expected) throw Exception("النزيل اتقطع")
        } finally {
            conn.disconnect()
        }
    }

    private fun report(soFar: Long, onProgress: (Int, Long) -> Unit) {
        val pct = ((soFar * 100) / TOTAL_BYTES).toInt()
        if (pct != lastPct) {
            lastPct = pct
            onProgress(pct, soFar)
        }
    }
}
