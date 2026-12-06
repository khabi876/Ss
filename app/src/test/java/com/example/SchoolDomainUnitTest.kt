package com.example

import com.example.data.PasscodeTeacherAccessGate
import com.example.data.requiresTeacherCloudVerification
import com.example.data.toUserFriendlyFirestoreMessage
import com.example.model.DiaryType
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
    fun teacherApiEndpointEnforcesHttps() {
        val defaultUrl = com.example.data.TeacherApiPayloads.DEFAULT_TEACHER_API_URL
        assertEquals(defaultUrl, com.example.data.TeacherApiPayloads.resolveEndpointUrl(""))
        assertEquals(defaultUrl, com.example.data.TeacherApiPayloads.resolveEndpointUrl("http://insecure.example.com/teacherApi"))
        assertEquals(
            "https://us-central1-custom-proj.cloudfunctions.net/teacherApi",
            com.example.data.TeacherApiPayloads.resolveEndpointUrl("  https://us-central1-custom-proj.cloudfunctions.net/teacherApi  ")
        )
    }

    @Test
    fun teacherApiExceptionDoesNotTriggerGoogleSignInPrompt() {
        val apiErr = com.example.data.TeacherApiException(401, "Incorrect passcode. Please try again.")
        assertFalse(apiErr.requiresTeacherCloudVerification())
        assertEquals(
            "Incorrect passcode. Please try again.",
            apiErr.toUserFriendlyFirestoreMessage("Fallback")
        )
    }

    @Test
    fun unlockResponseMapsStatusCodesSafelyWithoutBody() {
        assertTrue(
            com.example.data.TeacherApiPayloads.parseUnlockResponse(401, null)
                is com.example.data.PasscodeUnlockResult.InvalidPasscode
        )
        assertTrue(
            com.example.data.TeacherApiPayloads.parseUnlockResponse(429, null)
                is com.example.data.PasscodeUnlockResult.RateLimited
        )
        assertTrue(
            com.example.data.TeacherApiPayloads.parseUnlockResponse(404, null)
                is com.example.data.PasscodeUnlockResult.ServerNotConfigured
        )
        assertTrue(
            com.example.data.TeacherApiPayloads.parseUnlockResponse(503, null)
                is com.example.data.PasscodeUnlockResult.ServerNotConfigured
        )
    }
}

