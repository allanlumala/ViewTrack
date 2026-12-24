package com.example

import com.example.domain.SecurityPinHelper
import com.example.ui.ReportRangePreset
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SecurityPinHelperTest {

    @Test
    fun pinFormatValidation_acceptsOnlyFourToSixDigits() {
        assertTrue(SecurityPinHelper.isValidPinFormat("1234"))
        assertTrue(SecurityPinHelper.isValidPinFormat("12345"))
        assertTrue(SecurityPinHelper.isValidPinFormat("009988"))

        assertFalse(SecurityPinHelper.isValidPinFormat(""))
        assertFalse(SecurityPinHelper.isValidPinFormat("123"))
        assertFalse(SecurityPinHelper.isValidPinFormat("1234567"))
        assertFalse(SecurityPinHelper.isValidPinFormat("12ab"))
        assertFalse(SecurityPinHelper.isValidPinFormat("12 34"))
    }

    @Test
    fun hashAndVerify_usesUniqueSaltsAndMatchesOnlyCorrectPin() {
        val hashA = SecurityPinHelper.hashPin("4829")
        val hashB = SecurityPinHelper.hashPin("4829")

        assertNotEquals(hashA, hashB)
        assertTrue(hashA.contains(':'))
        assertFalse(hashA.contains("4829"))

        assertTrue(SecurityPinHelper.verifyPin("4829", hashA))
        assertTrue(SecurityPinHelper.verifyPin("4829", hashB))
        assertFalse(SecurityPinHelper.verifyPin("4828", hashA))
        assertFalse(SecurityPinHelper.verifyPin("", hashA))
        assertFalse(SecurityPinHelper.verifyPin("4829", ""))
        assertFalse(SecurityPinHelper.verifyPin("4829", "malformed_hash"))
    }

    @Test
    fun reportRangePresets_produceValidChronologicalWindows() {
        val nowMs = 1_766_300_000_000L
        ReportRangePreset.entries.forEach { preset ->
            val (fromMs, toMs) = preset.toTimeWindow(nowMs)
            assertTrue("Expected from < to for $preset", fromMs < toMs)
        }
        val (todayFrom, todayTo) = ReportRangePreset.TODAY.toTimeWindow(nowMs)
        assertEquals(nowMs, todayTo)
        assertTrue(todayFrom <= nowMs)

        val (yesterdayFrom, yesterdayTo) = ReportRangePreset.YESTERDAY.toTimeWindow(nowMs)
        assertEquals(todayFrom - 1L, yesterdayTo)
        assertEquals(24L * 60L * 60L * 1000L - 1L, yesterdayTo - yesterdayFrom)
    }
}
