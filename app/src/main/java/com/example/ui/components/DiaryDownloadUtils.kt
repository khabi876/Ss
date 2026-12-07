package com.example.ui.components

import android.Manifest
import android.content.ContentValues
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.media.MediaScannerConnection
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.core.content.ContextCompat
import com.example.data.FirestoreMediaStore
import com.example.data.SchoolFirestoreProvider
import com.example.model.DiaryEntry
import com.example.model.DiaryType
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

object DiaryDownloadUtils {
    private const val PREFS_NAME = "saqib_diary_gallery_prefs"
    private const val KEY_SAVED_ENTRIES = "auto_saved_diary_keys"
    private const val GALLERY_ALBUM_FOLDER = "Saqib School Diary"

    fun hasGalleryWriteAccess(context: Context): Boolean {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) return true
        return ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.WRITE_EXTERNAL_STORAGE
        ) == PackageManager.PERMISSION_GRANTED
    }

    fun suggestedDiaryImageFileName(entry: DiaryEntry, extension: String = "png"): String {
        val cleanExt = extension.lowercase().trimStart('.').ifBlank { "png" }
        val base = "Diary_${entry.className}_${entry.title}_${entry.date}"
            .trim()
            .replace(Regex("[^a-zA-Z0-9._\\- ]"), "_")
            .replace(Regex("_+"), "_")
            .trim('_')
            .ifBlank { "Saqib_School_Diary" }
        val maxBaseLen = (175 - cleanExt.length).coerceAtLeast(16)
        return "${base.take(maxBaseLen)}.$cleanExt"
    }

    internal fun buildAutoSaveKey(entry: DiaryEntry): String {
        val mediaHash = entry.imageUrl.orEmpty().hashCode()
        val updatedSec = entry.updatedAt?.seconds ?: 0L
        return "${entry.id}|${entry.date}|$updatedSec|$mediaHash"
    }

    fun isAlreadyAutoSaved(context: Context, entry: DiaryEntry): Boolean {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val saved = prefs.getStringSet(KEY_SAVED_ENTRIES, emptySet()).orEmpty()
        return buildAutoSaveKey(entry) in saved
    }

    fun markAutoSaved(context: Context, entry: DiaryEntry) {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val current = prefs.getStringSet(KEY_SAVED_ENTRIES, emptySet()).orEmpty().toMutableList()
        val key = buildAutoSaveKey(entry)
        if (key !in current) {
            current.add(key)
            val trimmed = if (current.size > 200) current.takeLast(200) else current
            prefs.edit().putStringSet(KEY_SAVED_ENTRIES, trimmed.toSet()).apply()
        }
    }

    suspend fun autoSaveNewDiariesToGallery(
        context: Context,
        entries: List<DiaryEntry>
    ): Int = withContext(Dispatchers.IO) {
        val appContext = context.applicationContext
        if (!hasGalleryWriteAccess(appContext)) return@withContext 0

        var savedCount = 0
        for (entry in entries) {
            val type = DiaryType.fromRaw(entry.diaryType)
            if (type == DiaryType.PDF && entry.imageUrl.isNullOrBlank()) continue
            if (isAlreadyAutoSaved(appContext, entry)) continue

            val res = saveDiaryToGallery(appContext, entry)
            if (res.isSuccess) {
                markAutoSaved(appContext, entry)
                savedCount += 1
            }
        }
        savedCount
    }

    suspend fun saveDiaryToGallery(
        context: Context,
        entry: DiaryEntry
    ): Result<String> = withContext(Dispatchers.IO) {
        val appContext = context.applicationContext
        if (!hasGalleryWriteAccess(appContext)) {
            return@withContext Result.failure(
                SecurityException("Storage permission is required to save diary to Gallery.")
            )
        }

        try {
            val imageUrl = entry.imageUrl?.trim()?.takeIf { it.isNotEmpty() }
            val (bytes, mimeType, ext) = if (imageUrl != null) {
                fetchRemoteImageBytes(appContext, imageUrl)
            } else {
                Triple(renderDiaryCardToPngBytes(entry), "image/png", "png")
            }

            val fileName = suggestedDiaryImageFileName(entry, ext)
            writeImageToGallery(appContext, bytes, mimeType, fileName)
            markAutoSaved(appContext, entry)
            Result.success(fileName)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    private suspend fun fetchRemoteImageBytes(
        appContext: Context,
        imageUrl: String
    ): Triple<ByteArray, String, String> {
        if (FirestoreMediaStore.isCloudMediaUrl(imageUrl)) {
            val mediaId = FirestoreMediaStore.extractMediaId(imageUrl)
                ?: throw IllegalArgumentException("Invalid cloud diary image link.")
            val db = SchoolFirestoreProvider.getDatabase(appContext)
            val (bytes, meta) = FirestoreMediaStore.fetchMediaBytes(db, mediaId)
            val cleanMime = normalizeImageMime(meta.mimeType)
            return Triple(bytes, cleanMime, extensionForMime(cleanMime))
        }

        val conn = (URL(imageUrl).openConnection() as HttpURLConnection).apply {
            connectTimeout = 10_000
            readTimeout = 15_000
            instanceFollowRedirects = true
        }
        try {
            val status = conn.responseCode
            if (status !in 200..299) {
                throw IllegalStateException("Failed to download diary image (HTTP $status).")
            }
            val bytes = conn.inputStream.use { it.readBytes() }
            if (bytes.isEmpty()) {
                throw IllegalStateException("Downloaded diary image is empty.")
            }
            val cleanMime = normalizeImageMime(conn.contentType)
            return Triple(bytes, cleanMime, extensionForMime(cleanMime))
        } finally {
            conn.disconnect()
        }
    }

    private fun normalizeImageMime(raw: String?): String {
        val lower = raw?.substringBefore(';')?.trim()?.lowercase().orEmpty()
        return when {
            lower == "image/png" -> "image/png"
            lower == "image/webp" -> "image/webp"
            else -> "image/jpeg"
        }
    }

    private fun extensionForMime(mime: String): String = when (mime) {
        "image/png" -> "png"
        "image/webp" -> "webp"
        else -> "jpg"
    }

    private fun writeImageToGallery(
        appContext: Context,
        bytes: ByteArray,
        mimeType: String,
        fileName: String
    ) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val resolver = appContext.contentResolver
            val values = ContentValues().apply {
                put(MediaStore.Images.Media.DISPLAY_NAME, fileName)
                put(MediaStore.Images.Media.MIME_TYPE, mimeType)
                put(
                    MediaStore.Images.Media.RELATIVE_PATH,
                    "${Environment.DIRECTORY_PICTURES}/$GALLERY_ALBUM_FOLDER"
                )
                put(MediaStore.Images.Media.IS_PENDING, 1)
            }
            val targetUri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
                ?: throw IllegalStateException("Unable to access Gallery storage.")
            try {
                resolver.openOutputStream(targetUri)?.use { out ->
                    out.write(bytes)
                    out.flush()
                } ?: throw IllegalStateException("Unable to write diary image to Gallery.")

                values.clear()
                values.put(MediaStore.Images.Media.IS_PENDING, 0)
                resolver.update(targetUri, values, null, null)
            } catch (e: Exception) {
                runCatching { resolver.delete(targetUri, null, null) }
                throw e
            }
        } else {
            @Suppress("DEPRECATION")
            val picturesRoot = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_PICTURES)
            val albumDir = File(picturesRoot, GALLERY_ALBUM_FOLDER).apply { mkdirs() }
            val uniqueName = if (File(albumDir, fileName).exists()) {
                val stem = fileName.substringBeforeLast('.')
                val ext = fileName.substringAfterLast('.', "jpg")
                "${stem}_${System.currentTimeMillis()}.$ext"
            } else {
                fileName
            }
            val destFile = File(albumDir, uniqueName)
            FileOutputStream(destFile).use { out ->
                out.write(bytes)
                out.flush()
            }
            MediaScannerConnection.scanFile(
                appContext,
                arrayOf(destFile.absolutePath),
                arrayOf(mimeType),
                null
            )
        }
    }

    internal fun renderDiaryCardToPngBytes(entry: DiaryEntry): ByteArray {
        val width = 1080
        val sidePad = 64f
        val maxTextWidth = width - (sidePad * 2f)

        val titlePaint = Paint().apply {
            color = android.graphics.Color.parseColor("#0F172A")
            textSize = 40f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            isAntiAlias = true
        }
        val bodyPaint = Paint().apply {
            color = android.graphics.Color.parseColor("#1E293B")
            textSize = 30f
            isAntiAlias = true
        }
        val notesHeaderPaint = Paint().apply {
            color = android.graphics.Color.parseColor("#0F766E")
            textSize = 26f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            isAntiAlias = true
        }
        val notesBodyPaint = Paint().apply {
            color = android.graphics.Color.parseColor("#475569")
            textSize = 26f
            isAntiAlias = true
        }

        fun wrapText(text: String, paint: Paint, widthLimit: Float): List<String> {
            val result = mutableListOf<String>()
            text.split("\n").forEach { paragraph ->
                if (paragraph.isBlank()) {
                    result.add("")
                } else {
                    val words = paragraph.trim().split(Regex("\\s+"))
                    var current = StringBuilder()
                    for (word in words) {
                        val candidate = if (current.isEmpty()) word else "$current $word"
                        if (paint.measureText(candidate) <= widthLimit) {
                            current = StringBuilder(candidate)
                        } else {
                            if (current.isNotEmpty()) result.add(current.toString())
                            current = StringBuilder(word)
                        }
                    }
                    if (current.isNotEmpty()) result.add(current.toString())
                }
            }
            return result
        }

        val titleLines = wrapText(entry.title.ifBlank { "Class Diary" }, titlePaint, maxTextWidth)
        val mainBody = entry.content.trim().ifBlank { "Daily homework diary for Class ${entry.className}." }
        val bodyLines = wrapText(mainBody, bodyPaint, maxTextWidth)
        val notesText = entry.additionalNotes.trim()
        val notesLines = if (notesText.isNotBlank()) {
            wrapText(notesText, notesBodyPaint, maxTextWidth - 48f)
        } else {
            emptyList()
        }

        val headerHeight = 190f
        var estimatedHeight = headerHeight + 56f +
            (titleLines.size * 50f) + 32f +
            (bodyLines.size * 42f) + 32f
        if (notesLines.isNotEmpty()) {
            estimatedHeight += 72f + (notesLines.size * 36f) + 36f
        }
        estimatedHeight += 96f
        val height = estimatedHeight.toInt().coerceIn(720, 3200)

        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        try {
            val canvas = Canvas(bitmap)
            canvas.drawColor(android.graphics.Color.WHITE)

            val headerPaint = Paint().apply { color = android.graphics.Color.parseColor("#0F2447") }
            val schoolPaint = Paint().apply {
                color = android.graphics.Color.WHITE
                textSize = 36f
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                isAntiAlias = true
            }
            val metaPaint = Paint().apply {
                color = android.graphics.Color.parseColor("#DBEAFE")
                textSize = 26f
                isAntiAlias = true
            }
            val dividerPaint = Paint().apply {
                color = android.graphics.Color.parseColor("#CBD5E1")
                strokeWidth = 2f
            }
            val footerPaint = Paint().apply {
                color = android.graphics.Color.parseColor("#64748B")
                textSize = 22f
                isAntiAlias = true
            }

            canvas.drawRect(0f, 0f, width.toFloat(), headerHeight, headerPaint)
            canvas.drawText("SAQIB PUBLIC HIGH SCHOOL", sidePad, 82f, schoolPaint)
            canvas.drawText(
                "Daily Diary  •  Class ${entry.className}  •  ${entry.date}",
                sidePad,
                134f,
                metaPaint
            )

            var y = headerHeight + 64f
            for (line in titleLines) {
                canvas.drawText(line, sidePad, y, titlePaint)
                y += 50f
            }
            y += 6f
            canvas.drawLine(sidePad, y, width - sidePad, y, dividerPaint)
            y += 46f

            for (line in bodyLines) {
                if (y > height - 120f) break
                canvas.drawText(line, sidePad, y, bodyPaint)
                y += 42f
            }

            if (notesLines.isNotEmpty() && y < height - 150f) {
                y += 18f
                val boxTop = y
                val boxHeight = (62f + notesLines.size * 36f + 24f).coerceAtMost((height - 96f) - boxTop)
                if (boxHeight > 70f) {
                    val boxPaint = Paint().apply { color = android.graphics.Color.parseColor("#F1F5F9") }
                    val boxRect = RectF(sidePad, boxTop, width - sidePad, boxTop + boxHeight)
                    canvas.drawRoundRect(boxRect, 20f, 20f, boxPaint)
                    var ny = boxTop + 44f
                    canvas.drawText("Homework / Additional Notes", sidePad + 24f, ny, notesHeaderPaint)
                    ny += 40f
                    for (line in notesLines) {
                        if (ny > boxTop + boxHeight - 16f) break
                        canvas.drawText(line, sidePad + 24f, ny, notesBodyPaint)
                        ny += 36f
                    }
                }
            }

            canvas.drawText("Developed by Khubaib", sidePad, height - 38f, footerPaint)

            val out = ByteArrayOutputStream()
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
            return out.toByteArray()
        } finally {
            bitmap.recycle()
        }
    }
}
