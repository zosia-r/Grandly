package pl.zpi.seniorassistant.core.utils

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PhoneUtilsTest {

    @Test
    fun isSamePhoneNumber_nullOrEmptyInputs_returnsFalse() {
        assertFalse(PhoneUtils.isSamePhoneNumber(null, "500100200"))
        assertFalse(PhoneUtils.isSamePhoneNumber("500100200", null))
        assertFalse(PhoneUtils.isSamePhoneNumber(null, null))
        assertFalse(PhoneUtils.isSamePhoneNumber("", ""))
        assertFalse(PhoneUtils.isSamePhoneNumber("   ", "  "))
        assertFalse(PhoneUtils.isSamePhoneNumber("abc", "xyz"))
    }

    @Test
    fun isSamePhoneNumber_identicalNumbers_returnsTrue() {
        assertTrue(PhoneUtils.isSamePhoneNumber("500100200", "500100200"))
        assertTrue(PhoneUtils.isSamePhoneNumber("12345", "12345"))
    }

    @Test
    fun isSamePhoneNumber_differentFormattingAndCountryCode_returnsTrue() {
        assertTrue(PhoneUtils.isSamePhoneNumber("+48 500 100 200", "500100200"))
        assertTrue(PhoneUtils.isSamePhoneNumber("+48 (500) 100-200", "500.100.200"))
        assertTrue(PhoneUtils.isSamePhoneNumber("0048500100200", "500100200"))
    }

    @Test
    fun isSamePhoneNumber_differentNumbers_returnsFalse() {
        assertFalse(PhoneUtils.isSamePhoneNumber("500100200", "600100200"))
        assertFalse(PhoneUtils.isSamePhoneNumber("123456789", "987654321"))
    }

    @Test
    fun isSamePhoneNumber_alphanumericSenders_comparedAsText() {
        assertTrue(PhoneUtils.isSamePhoneNumber("T-Mobile", "T-Mobile"))
        assertTrue(PhoneUtils.isSamePhoneNumber("t-mobile", " T-Mobile "))
        assertTrue(PhoneUtils.isSamePhoneNumber("Play24", "Play24"))
        assertFalse(PhoneUtils.isSamePhoneNumber("T-Mobile", "Orange"))
        assertFalse(PhoneUtils.isSamePhoneNumber("Play24", "500100224"))
    }
}
