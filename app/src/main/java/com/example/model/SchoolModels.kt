package com.example.model

import androidx.annotation.Keep
import androidx.compose.runtime.Immutable
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp
import java.util.Date

object ExpiryPolicy {
    const val DEFAULT_EXPIRY_DAYS = 1
    const val MIN_EXPIRY_DAYS = 1
    const val MAX_EXPIRY_DAYS = 365
    const val MILLIS_PER_DAY = 24L * 60L * 60L * 1000L

    val presetDays: List<Int> = listOf(1, 2, 3, 7, 14, 30)

    fun clampExpiryDays(days: Int): Int = days.coerceIn(MIN_EXPIRY_DAYS, MAX_EXPIRY_DAYS)

    fun computeExpiresAt(
        expiryDays: Int = DEFAULT_EXPIRY_DAYS,
        nowMillis: Long = System.currentTimeMillis()
    ): Timestamp {
        val safeDays = clampExpiryDays(expiryDays)
        return Timestamp(Date(nowMillis + safeDays * MILLIS_PER_DAY))
    }

    fun isExpired(
        expiresAt: Timestamp?,
        createdAt: Timestamp? = null,
        expiryDays: Int? = null,
        nowMillis: Long = System.currentTimeMillis()
    ): Boolean {
        if (expiresAt != null) {
            return expiresAt.toDate().time <= nowMillis
        }
        if (createdAt != null && expiryDays != null && expiryDays > 0) {
            return (createdAt.toDate().time + expiryDays * MILLIS_PER_DAY) <= nowMillis
        }
        return false
    }

    fun formatRemainingLabel(
        expiresAt: Timestamp?,
        expiryDays: Int = DEFAULT_EXPIRY_DAYS,
        nowMillis: Long = System.currentTimeMillis()
    ): String {
        val safeDays = clampExpiryDays(expiryDays)
        if (expiresAt == null) {
            return if (safeDays == 1) "24h auto-delete" else "${safeDays}d auto-delete"
        }
        val remainingMillis = (expiresAt.toDate().time - nowMillis).coerceAtLeast(0L)
        if (remainingMillis == 0L) return "Expiring now"
        val totalMinutes = remainingMillis / 60_000L
        val totalHours = remainingMillis / 3_600_000L
        return when {
            totalHours < 1L -> "Clears in ${totalMinutes.coerceAtLeast(1L)}m"
            totalHours < 48L -> "Clears in ${totalHours}h"
            else -> {
                val days = ((remainingMillis + MILLIS_PER_DAY - 1L) / MILLIS_PER_DAY)
                "Clears in ${days}d"
            }
        }
    }
}

object SchoolClasses {
    const val ALL_CLASSES = "All Classes"

    val classes: List<String> = listOf(
        "Play",
        "Nursery",
        "Prep",
        "One",
        "Two",
        "Three",
        "Four",
        "Five",
        "Six",
        "Seven",
        "Pre-Ninth",
        "Ninth",
        "Tenth"
    )

    val announcementTargets: List<String> = listOf(ALL_CLASSES) + classes
}

enum class DiaryType {
    TEXT,
    IMAGE,
    PDF;

    companion object {
        fun fromRaw(raw: String?): DiaryType =
            entries.firstOrNull { it.name == raw } ?: TEXT
    }
}

object PdfValidation {
    const val MAX_PDF_BYTES: Long = 20L * 1024L * 1024L
    private val PDF_MAGIC = byteArrayOf(0x25, 0x50, 0x44, 0x46, 0x2D) // %PDF-

    fun hasPdfHeader(bytes: ByteArray): Boolean {
        if (bytes.size < PDF_MAGIC.size) return false
        for (i in PDF_MAGIC.indices) {
            if (bytes[i] != PDF_MAGIC[i]) return false
        }
        return true
    }

    fun isValidPdfBytes(bytes: ByteArray): Boolean =
        bytes.size.toLong() <= MAX_PDF_BYTES && hasPdfHeader(bytes)

    fun sanitizePdfFileName(rawName: String?, fallback: String = "document.pdf"): String {
        val cleaned = rawName
            ?.trim()
            ?.replace(Regex("[^a-zA-Z0-9._\\- ]"), "_")
            ?.takeIf { it.isNotEmpty() }
            ?: fallback
        val withExt = if (cleaned.lowercase().endsWith(".pdf")) cleaned else "$cleaned.pdf"
        return withExt.take(180)
    }
}

enum class WriteOutcome {
    SYNCED,
    QUEUED_OFFLINE
}

@Immutable
sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    @Immutable
    data class Success<T>(val data: T) : UiState<T>
    @Immutable
    data class Error(val message: String) : UiState<Nothing>
}

@Keep
@Immutable
@IgnoreExtraProperties
data class Announcement(
    @DocumentId val id: String = "",
    val title: String = "",
    val message: String = "",
    val targetClass: String = SchoolClasses.ALL_CLASSES,
    val date: String = "",
    val notifyStudents: Boolean = true,
    val authorUid: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@Immutable
@IgnoreExtraProperties
data class AttendanceRecord(
    @DocumentId val id: String = "",
    val className: String = "",
    val date: String = "",
    val absentStudents: List<String> = emptyList(),
    val expiryDays: Int = ExpiryPolicy.DEFAULT_EXPIRY_DAYS,
    val expiresAt: Timestamp? = null,
    val authorUid: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@Immutable
@IgnoreExtraProperties
data class DiaryEntry(
    @DocumentId val id: String = "",
    val className: String = "",
    val title: String = "",
    val diaryType: String = DiaryType.TEXT.name,
    val content: String = "",
    val imageUrl: String? = null,
    val pdfUrl: String? = null,
    val pdfFileName: String? = null,
    val additionalNotes: String = "",
    val date: String = "",
    val expiryDays: Int = ExpiryPolicy.DEFAULT_EXPIRY_DAYS,
    val expiresAt: Timestamp? = null,
    val authorUid: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@Immutable
@IgnoreExtraProperties
data class TestSchedule(
    @DocumentId val id: String = "",
    val className: String = "",
    val subjectName: String = "",
    val testDate: String = "",
    val syllabus: String = "",
    val authorUid: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@Immutable
@IgnoreExtraProperties
data class SyllabusEntry(
    @DocumentId val id: String = "",
    val className: String = "",
    val subjectName: String = "",
    val title: String = "",
    val content: String = "",
    val authorUid: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@Immutable
@IgnoreExtraProperties
data class ResultRecord(
    @DocumentId val id: String = "",
    val className: String = "",
    val subjectName: String = "",
    val examName: String = "",
    val examDate: String = "",
    val studentName: String = "",
    val obtainedMarks: Double = 0.0,
    val maximumMarks: Double = 100.0,
    val percentage: Double = 0.0,
    val published: Boolean = true,
    val authorUid: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@Immutable
@IgnoreExtraProperties
data class ResultPdfEntry(
    @DocumentId val id: String = "",
    val className: String = "",
    val examName: String = "",
    val subjectName: String = "",
    val examDate: String = "",
    val pdfUrl: String = "",
    val pdfFileName: String = "",
    val published: Boolean = true,
    val authorUid: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@Immutable
@IgnoreExtraProperties
data class NoteEntry(
    @DocumentId val id: String = "",
    val className: String = "",
    val subjectName: String = "",
    val title: String = "",
    val content: String = "",
    val pdfUrl: String? = null,
    val pdfFileName: String? = null,
    val date: String = "",
    val authorUid: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Immutable
data class StudentMarkDraft(
    val id: String,
    val studentName: String = "",
    val obtainedMarksText: String = ""
)

enum class SchoolSection(val title: String) {
    ANNOUNCEMENTS("Announcements"),
    ATTENDANCE("Attendance"),
    DIARY("Diary"),
    TEST_SCHEDULES("Test Schedules"),
    SYLLABUS("Syllabus"),
    RESULTS("Results"),
    NOTES("Notes")
}

@Immutable
data class UploadProgressState(
    val label: String,
    val progress: Float
) {
    val percentage: Int
        get() = (progress.coerceIn(0f, 1f) * 100f).toInt()
}

@Immutable
data class StudentNotificationItem(
    val id: String,
    val title: String,
    val message: String,
    val targetClass: String,
    val section: SchoolSection,
    val date: String,
    val timestampMillis: Long,
    val isRead: Boolean = false
)

