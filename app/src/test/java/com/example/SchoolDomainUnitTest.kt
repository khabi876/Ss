package com.example

import com.example.data.PasscodeTeacherAccessGate
import com.example.data.requiresTeacherCloudVerification
import com.example.data.toUserFriendlyFirestoreMessage
import com.example.model.DiaryType
import com.example.model.PdfValidation
import com.example.model.SchoolClasses
import com.example.ui.screens.formatMarks
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SchoolDomainUnitTest {

    @Test
    fun schoolClassesMatchExactRequiredList() {
        assertEquals(
            listOf(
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
            ),
            SchoolClasses.classes
        )
    }

    @Test
    fun passcodeAccessGateVerifiesInitialDemoPasscodeWithoutPlaintext() {
        val gate = PasscodeTeacherAccessGate()
        val demoInput = String(charArrayOf('a', 'd', 'm', 'i', 'n', '1', '2', '3'))
        assertTrue(gate.verifyPasscode(demoInput))
        assertFalse(gate.verifyPasscode("wrongpass"))
        assertFalse(gate.verifyPasscode(""))
    }

    @Test
    fun diaryTypeFallbackIsSafe() {
        assertEquals(DiaryType.TEXT, DiaryType.fromRaw("UNKNOWN_TYPE"))
        assertEquals(DiaryType.IMAGE, DiaryType.fromRaw("IMAGE"))
        assertEquals(DiaryType.PDF, DiaryType.fromRaw("PDF"))
    }

    @Test
    fun pdfValidationChecksHeaderAndMaxSize() {
        val validHeader = "%PDF-1.4 sample".toByteArray()
        val invalidHeader = "NOT_A_PDF".toByteArray()
        val tooShort = "%PDF".toByteArray()
        assertEquals(20L * 1024L * 1024L, PdfValidation.MAX_PDF_BYTES)
        assertTrue(PdfValidation.hasPdfHeader(validHeader))
        assertTrue(PdfValidation.isValidPdfBytes(validHeader))
        assertFalse(PdfValidation.isValidPdfBytes(invalidHeader))
        assertFalse(PdfValidation.isValidPdfBytes(tooShort))
    }

    @Test
    fun pdfFileNameSanitizerPreservesExtensionAndStripsUnsafeChars() {
        assertEquals("Physics_Ch1.pdf", PdfValidation.sanitizePdfFileName("Physics/Ch1"))
        assertEquals("Midterm Result.PDF", PdfValidation.sanitizePdfFileName("Midterm Result.PDF"))
        assertEquals("document.pdf", PdfValidation.sanitizePdfFileName("   "))
    }

    @Test
    fun marksFormattingHandlesWholeAndDecimalValues() {
        assertEquals("90", formatMarks(90.0))
        assertEquals("87.5", formatMarks(87.5))
    }

    @Test
    fun uploadProgressComputesClampedPercentage() {
        val mid = com.example.model.UploadProgressState("Uploading...", 0.645f)
        val over = com.example.model.UploadProgressState("Done", 1.25f)
        val neg = com.example.model.UploadProgressState("Start", -0.2f)
        assertEquals(64, mid.percentage)
        assertEquals(100, over.percentage)
        assertEquals(0, neg.percentage)
    }

    @Test
    fun studentNotificationItemRetainsTargetClassAndSection() {
        val item = com.example.model.StudentNotificationItem(
            id = "ann_1",
            title = "Holiday Notice",
            message = "School closed tomorrow",
            targetClass = "Ninth",
            section = com.example.model.SchoolSection.ANNOUNCEMENTS,
            date = "2026-04-01",
            timestampMillis = 123456L
        )
        assertEquals("Ninth", item.targetClass)
        assertEquals(com.example.model.SchoolSection.ANNOUNCEMENTS, item.section)
        assertFalse(item.isRead)
    }

    @Test
    fun teacherCloudAuthExceptionTriggersGoogleVerificationPrompt() {
        val err = com.example.data.TeacherCloudAuthRequiredException()
        assertTrue(err.requiresTeacherCloudVerification())
        assertTrue(err.toUserFriendlyFirestoreMessage("Fallback").contains("Google"))
    }

    @Test
    fun expiryPolicyDefaultsToOneDayAndDetectsExpiration() {
        val now = 1_700_000_000_000L
        assertEquals(1, com.example.model.ExpiryPolicy.DEFAULT_EXPIRY_DAYS)
        assertEquals(1, com.example.model.ExpiryPolicy.clampExpiryDays(0))
        assertEquals(365, com.example.model.ExpiryPolicy.clampExpiryDays(999))

        val expiresAt1Day = com.example.model.ExpiryPolicy.computeExpiresAt(
            expiryDays = com.example.model.ExpiryPolicy.DEFAULT_EXPIRY_DAYS,
            nowMillis = now
        )
        assertFalse(
            com.example.model.ExpiryPolicy.isExpired(
                expiresAt = expiresAt1Day,
                nowMillis = now + 23L * 60L * 60L * 1000L
            )
        )
        assertTrue(
            com.example.model.ExpiryPolicy.isExpired(
                expiresAt = expiresAt1Day,
                nowMillis = now + 24L * 60L * 60L * 1000L
            )
        )
        assertEquals(
            "Clears in 24h",
            com.example.model.ExpiryPolicy.formatRemainingLabel(
                expiresAt = expiresAt1Day,
                expiryDays = 1,
                nowMillis = now
            )
        )
    }

    @Test
    fun noteDownloadUtilsBuildsSafePdfFileName() {
        val note = com.example.model.NoteEntry(
            id = "n1",
            className = "Ninth",
            subjectName = "Physics",
            title = "Laws of Motion / Ch 3",
            content = "Newton's first, second, and third laws.",
            date = "2026-12-07"
        )
        assertEquals(
            "Physics_Laws of Motion _ Ch 3_2026-12-07.pdf",
            com.example.ui.components.NoteDownloadUtils.suggestedNotePdfName(note)
        )
    }

    @Test
    fun firestoreMediaStoreUrlHelpersParseAndBuildSafely() {
        val id = "9f1d2e3a-4b5c-6d7e-8f90-1234567890ab"
        val url = com.example.data.FirestoreMediaStore.buildMediaUrl(id)
        assertEquals("firestore-media://$id", url)
        assertTrue(com.example.data.FirestoreMediaStore.isCloudMediaUrl(url))
        assertEquals(id, com.example.data.FirestoreMediaStore.extractMediaId("  $url  "))
        assertFalse(com.example.data.FirestoreMediaStore.isCloudMediaUrl("https://example.com/a.pdf"))
        assertEquals(null, com.example.data.FirestoreMediaStore.extractMediaId("https://example.com/a.pdf"))
        assertEquals(null, com.example.data.FirestoreMediaStore.extractMediaId("firestore-media://   "))
    }

    @Test
    fun diaryDownloadUtilsBuildsSafeGalleryFileNamesAndAutoSaveKeys() {
        val entry = com.example.model.DiaryEntry(
            id = "diary_1",
            className = "Ninth",
            title = "English / Homework: Essay",
            content = "Write 200 words.",
            imageUrl = "firestore-media://abc123",
            date = "2026-12-07"
        )
        assertEquals(
            "Diary_Ninth_English _ Homework_ Essay_2026-12-07.jpg",
            com.example.ui.components.DiaryDownloadUtils.suggestedDiaryImageFileName(entry, "JPG")
        )
        assertEquals(
            "Diary_Ninth_English _ Homework_ Essay_2026-12-07.png",
            com.example.ui.components.DiaryDownloadUtils.suggestedDiaryImageFileName(entry)
        )
        val key1 = com.example.ui.components.DiaryDownloadUtils.buildAutoSaveKey(entry)
        val key2 = com.example.ui.components.DiaryDownloadUtils.buildAutoSaveKey(
            entry.copy(imageUrl = "firestore-media://xyz789")
        )
        assertFalse(key1 == key2)
    }
}
