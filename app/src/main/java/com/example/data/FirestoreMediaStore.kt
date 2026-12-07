package com.example.data

import android.content.ContentResolver
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.Base64
import com.example.model.PdfValidation
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Source
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.io.OutputStream
import java.util.UUID
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

data class CloudMediaMeta(
    val mediaId: String,
    val fileName: String,
    val mimeType: String,
    val totalBytes: Long,
    val chunkCount: Int
)

object FirestoreMediaStore {
    const val SCHEME_PREFIX = "firestore-media://"
    const val COL_MEDIA_FILES = "mediaFiles"
    const val SUBCOL_CHUNKS = "chunks"
    const val CHUNK_RAW_BYTES = 450 * 1024 // ~600 KB Base64 per Firestore document (< 1 MiB doc limit)
    const val CHUNKS_PER_BATCH = 8 // ~4.8 MiB per WriteBatch (< 10 MiB batch limit)

    fun isCloudMediaUrl(url: String?): Boolean =
        url?.trim()?.startsWith(SCHEME_PREFIX) == true

    fun extractMediaId(url: String?): String? {
        val trimmed = url?.trim().orEmpty()
        if (!trimmed.startsWith(SCHEME_PREFIX)) return null
        val id = trimmed.removePrefix(SCHEME_PREFIX).trim()
        return id.takeIf { it.isNotEmpty() }
    }

    fun buildMediaUrl(mediaId: String): String = "$SCHEME_PREFIX$mediaId"

    suspend fun uploadImageBytes(
        db: FirebaseFirestore,
        folder: String,
        className: String,
        fileName: String,
        mimeType: String,
        rawBytes: ByteArray,
        authorUid: String,
        onProgress: (Float) -> Unit = {}
    ): String = withContext(Dispatchers.IO) {
        val (optimizedBytes, finalMimeType) = compressImageIfHelpful(rawBytes, mimeType)
        optimizedBytes.inputStream().use { stream ->
            uploadStream(
                db = db,
                folder = folder,
                className = className,
                fileName = fileName,
                mimeType = finalMimeType,
                maxBytes = 5L * 1024L * 1024L,
                authorUid = authorUid,
                inputStream = stream,
                onProgress = onProgress
            )
        }
    }

    suspend fun uploadPdfFromUri(
        db: FirebaseFirestore,
        contentResolver: ContentResolver,
        folder: String,
        className: String,
        fileName: String,
        pdfUri: Uri,
        authorUid: String,
        onProgress: (Float) -> Unit = {}
    ): String = withContext(Dispatchers.IO) {
        contentResolver.openInputStream(pdfUri)?.use { stream ->
            uploadStream(
                db = db,
                folder = folder,
                className = className,
                fileName = fileName,
                mimeType = "application/pdf",
                maxBytes = PdfValidation.MAX_PDF_BYTES,
                authorUid = authorUid,
                inputStream = stream,
                onProgress = onProgress
            )
        } ?: throw IllegalStateException("Unable to read selected PDF file.")
    }

    private suspend fun uploadStream(
        db: FirebaseFirestore,
        folder: String,
        className: String,
        fileName: String,
        mimeType: String,
        maxBytes: Long,
        authorUid: String,
        inputStream: InputStream,
        onProgress: (Float) -> Unit
    ): String {
        val mediaId = UUID.randomUUID().toString()
        val mediaDocRef = db.collection(COL_MEDIA_FILES).document(mediaId)
        val chunksCollection = mediaDocRef.collection(SUBCOL_CHUNKS)

        val chunkBuffer = ByteArray(CHUNK_RAW_BYTES)
        var chunkIndex = 0
        var totalBytes = 0L
        var batch = db.batch()
        var pendingInBatch = 0

        onProgress(0.14f)
        try {
            while (true) {
                val readLen = readChunk(inputStream, chunkBuffer)
                if (readLen <= 0) break

                totalBytes += readLen
                if (totalBytes > maxBytes) {
                    val maxMb = (maxBytes / (1024L * 1024L)).coerceAtLeast(1L)
                    throw IllegalArgumentException("File must be smaller than $maxMb MB.")
                }

                val encoded = Base64.encodeToString(chunkBuffer, 0, readLen, Base64.NO_WRAP)
                val chunkDoc = chunksCollection.document(chunkIndex.toString())
                batch.set(
                    chunkDoc,
                    mapOf(
                        "index" to chunkIndex,
                        "data" to encoded,
                        "authorUid" to authorUid
                    )
                )
                chunkIndex += 1
                pendingInBatch += 1

                if (pendingInBatch >= CHUNKS_PER_BATCH) {
                    batch.commit().await()
                    batch = db.batch()
                    pendingInBatch = 0
                    val approxPct = (0.16f + (totalBytes.toFloat() / maxBytes.toFloat()) * 0.72f).coerceIn(0.18f, 0.88f)
                    onProgress(approxPct)
                }
            }

            if (chunkIndex == 0 || totalBytes <= 0L) {
                throw IllegalArgumentException("Selected file is empty.")
            }

            batch.set(
                mediaDocRef,
                mapOf(
                    "fileName" to fileName.take(200),
                    "mimeType" to mimeType.take(100),
                    "totalBytes" to totalBytes,
                    "chunkCount" to chunkIndex,
                    "folder" to folder,
                    "className" to className,
                    "authorUid" to authorUid,
                    "createdAt" to FieldValue.serverTimestamp()
                )
            )
            onProgress(0.92f)
            batch.commit().await()
            onProgress(0.98f)
            return buildMediaUrl(mediaId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            // Best-effort cleanup of partially written chunks if upload failed or aborted
            runCatching { deleteMediaById(db, mediaId) }
            throw e
        }
    }

    suspend fun fetchMetadata(db: FirebaseFirestore, mediaId: String): CloudMediaMeta =
        withContext(Dispatchers.IO) {
            val docRef = db.collection(COL_MEDIA_FILES).document(mediaId)
            var serverFailure: Throwable? = null
            val serverSnap = withTimeoutOrNull(8000L) {
                try {
                    docRef.get(Source.SERVER).await()
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    serverFailure = e
                    null
                }
            }
            val snap = serverSnap ?: runCatching { docRef.get(Source.CACHE).await() }.getOrNull()

            if (snap == null || !snap.exists()) {
                val errMsg = serverFailure?.localizedMessage
                if (serverSnap == null && errMsg != null) {
                    throw IllegalStateException("Unable to load cloud file: $errMsg", serverFailure)
                }
                throw IllegalStateException(
                    if (serverSnap == null) "Connection timed out loading cloud file. Please try again."
                    else "Cloud file is no longer available."
                )
            }
            val fileName = snap.getString("fileName") ?: "document"
            val mimeType = snap.getString("mimeType") ?: "application/octet-stream"
            val totalBytes = snap.getLong("totalBytes") ?: 0L
            val chunkCount = (snap.getLong("chunkCount") ?: 0L).toInt()
            if (chunkCount <= 0) {
                throw IllegalStateException("Cloud file has no readable chunks.")
            }
            CloudMediaMeta(
                mediaId = mediaId,
                fileName = fileName,
                mimeType = mimeType,
                totalBytes = totalBytes,
                chunkCount = chunkCount
            )
        }

    suspend fun fetchMediaBytes(
        db: FirebaseFirestore,
        mediaId: String
    ): Pair<ByteArray, CloudMediaMeta> = withContext(Dispatchers.IO) {
        val meta = fetchMetadata(db, mediaId)
        val out = ByteArrayOutputStream(meta.totalBytes.coerceIn(1024L, 25L * 1024L * 1024L).toInt())
        streamChunksToOutput(db, meta, out)
        out.toByteArray() to meta
    }

    suspend fun writeMediaToStream(
        db: FirebaseFirestore,
        mediaId: String,
        outputStream: OutputStream
    ): CloudMediaMeta = withContext(Dispatchers.IO) {
        val meta = fetchMetadata(db, mediaId)
        streamChunksToOutput(db, meta, outputStream)
        meta
    }

    private suspend fun streamChunksToOutput(
        db: FirebaseFirestore,
        meta: CloudMediaMeta,
        outputStream: OutputStream
    ) {
        val chunksRef = db.collection(COL_MEDIA_FILES)
            .document(meta.mediaId)
            .collection(SUBCOL_CHUNKS)

        var startIdx = 0
        while (startIdx < meta.chunkCount) {
            val endExclusive = minOf(startIdx + CHUNKS_PER_BATCH, meta.chunkCount)
            val query = chunksRef
                .whereGreaterThanOrEqualTo("index", startIdx)
                .whereLessThan("index", endExclusive)
                .orderBy("index")

            val snap = withTimeoutOrNull(15_000L) {
                runCatching { query.get(Source.SERVER).await() }.getOrNull()
            } ?: query.get(Source.CACHE).await()

            val byIndex = snap.documents.associateBy { (it.getLong("index") ?: -1L).toInt() }
            for (idx in startIdx until endExclusive) {
                val doc = byIndex[idx]
                    ?: throw IllegalStateException("Missing file chunk $idx of ${meta.chunkCount}.")
                val encoded = doc.getString("data")
                    ?: throw IllegalStateException("Corrupt file chunk $idx.")
                val decoded = Base64.decode(encoded, Base64.DEFAULT)
                outputStream.write(decoded)
            }
            startIdx = endExclusive
        }
        outputStream.flush()
    }

    suspend fun deleteMediaById(db: FirebaseFirestore, mediaId: String) {
        if (mediaId.isBlank()) return
        val mediaDoc = db.collection(COL_MEDIA_FILES).document(mediaId)
        val chunksSnap = runCatching {
            withTimeoutOrNull(3000L) { mediaDoc.collection(SUBCOL_CHUNKS).get().await() }
        }.getOrNull()

        val refs = chunksSnap?.documents?.map { it.reference }.orEmpty() + listOf(mediaDoc)
        refs.chunked(400).forEach { slice ->
            runCatching {
                val batch = db.batch()
                slice.forEach { batch.delete(it) }
                withTimeoutOrNull(3000L) { batch.commit().await() }
            }
        }
    }

    private fun readChunk(input: InputStream, buffer: ByteArray): Int {
        var offset = 0
        while (offset < buffer.size) {
            val count = input.read(buffer, offset, buffer.size - offset)
            if (count < 0) break
            offset += count
        }
        return offset
    }

    private fun compressImageIfHelpful(
        rawBytes: ByteArray,
        originalMimeType: String
    ): Pair<ByteArray, String> {
        if (rawBytes.size <= 350 * 1024) {
            return rawBytes to originalMimeType
        }
        return runCatching {
            val boundsOpts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeByteArray(rawBytes, 0, rawBytes.size, boundsOpts)
            val width = boundsOpts.outWidth
            val height = boundsOpts.outHeight
            if (width <= 0 || height <= 0) return rawBytes to originalMimeType

            var sampleSize = 1
            val maxDim = 1600
            while ((width / sampleSize) > maxDim || (height / sampleSize) > maxDim) {
                sampleSize *= 2
            }

            val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sampleSize }
            val bitmap = BitmapFactory.decodeByteArray(rawBytes, 0, rawBytes.size, decodeOpts)
                ?: return rawBytes to originalMimeType

            val out = ByteArrayOutputStream()
            bitmap.compress(Bitmap.CompressFormat.JPEG, 82, out)
            bitmap.recycle()
            val compressed = out.toByteArray()
            if (compressed.isNotEmpty() && compressed.size < rawBytes.size) {
                compressed to "image/jpeg"
            } else {
                rawBytes to originalMimeType
            }
        }.getOrElse {
            rawBytes to originalMimeType
        }
    }
}
