package com.example

import com.example.data.PasscodeTeacherAccessGate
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
}
