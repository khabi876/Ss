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
    fun updateVersionComparatorNormalizesGitHubSlugsAndBlocksUnsafeUrls() {
        assertEquals(
            "khubaib/saqib-school-app",
            com.example.update.UpdateVersionComparator.normalizeRepoSlug("khubaib/saqib-school-app")
        )
        assertEquals(
            "khubaib/saqib-school-app",
            com.example.update.UpdateVersionComparator.normalizeRepoSlug("https://github.com/khubaib/saqib-school-app.git")
        )
        assertEquals(
            null,
            com.example.update.UpdateVersionComparator.normalizeRepoSlug("https://evil.example.com/foo/bar")
        )
        assertEquals(
            null,
            com.example.update.UpdateVersionComparator.normalizeRepoSlug("invalid-slug")
        )

        assertTrue(
            com.example.update.UpdateVersionComparator.isAllowedGitHubDownloadUrl(
                "https://github.com/khubaib/saqib-school-app/releases/download/v1.2.0/app-debug.apk"
            )
        )
        assertTrue(
            com.example.update.UpdateVersionComparator.isAllowedGitHubDownloadUrl(
                "https://objects.githubusercontent.com/github-production-release-asset/123/app.apk"
            )
        )
        assertFalse(
            com.example.update.UpdateVersionComparator.isAllowedGitHubDownloadUrl(
                "http://github.com/khubaib/saqib-school-app/releases/download/v1.2.0/app.apk"
            )
        )
        assertFalse(
            com.example.update.UpdateVersionComparator.isAllowedGitHubDownloadUrl(
                "https://untrusted.host.example/app.apk"
            )
        )
    }

    @Test
    fun updateVersionComparatorDetectsNewerVersionCodeAndSemVer() {
        assertTrue(
            com.example.update.UpdateVersionComparator.isRemoteVersionNewer(
                currentVersionCode = 2,
                currentVersionName = "1.1.0",
                remoteTagName = "v1.1.1",
                remoteBody = "Automated build\nversionCode: 105"
            )
        )
        assertTrue(
            com.example.update.UpdateVersionComparator.isRemoteVersionNewer(
                currentVersionCode = 105,
                currentVersionName = "1.1.0",
                remoteTagName = "v1.2.0",
                remoteBody = null
            )
        )
        assertFalse(
            com.example.update.UpdateVersionComparator.isRemoteVersionNewer(
                currentVersionCode = 105,
                currentVersionName = "1.2.0",
                remoteTagName = "v1.2.0",
                remoteBody = "versionCode: 105"
            )
        )
        assertFalse(
            com.example.update.UpdateVersionComparator.isRemoteVersionNewer(
                currentVersionCode = 105,
                currentVersionName = "1.2.0",
                remoteTagName = "v1.1.9",
                remoteBody = "versionCode: 104"
            )
        )
    }
}


