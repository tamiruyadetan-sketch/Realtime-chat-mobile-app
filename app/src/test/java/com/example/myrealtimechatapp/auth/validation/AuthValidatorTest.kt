package com.example.myrealtimechatapp.auth.validation

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AuthValidatorTest {

    @Test
    fun `validateDisplayName rejects blank and short names`() {
        assertFalse(AuthValidator.validateDisplayName("").isValid)
        assertFalse(AuthValidator.validateDisplayName(" ").isValid)
        assertFalse(AuthValidator.validateDisplayName("A").isValid)
        assertTrue(AuthValidator.validateDisplayName("Abebe Bikila").isValid)
    }

    @Test
    fun `validateEmail validates standard formats`() {
        assertFalse(AuthValidator.validateEmail("").isValid)
        assertFalse(AuthValidator.validateEmail("not-an-email").isValid)
        assertFalse(AuthValidator.validateEmail("user@domain").isValid)
        assertTrue(AuthValidator.validateEmail("user.name@habeshachat.com").isValid)
    }

    @Test
    fun `validatePassword enforces complexity rules`() {
        assertFalse(AuthValidator.validatePassword("short1A").isValid)
        assertFalse(AuthValidator.validatePassword("lowercase123").isValid)
        assertFalse(AuthValidator.validatePassword("UPPERCASE123").isValid)
        assertFalse(AuthValidator.validatePassword("NoDigitsHere").isValid)
        assertTrue(AuthValidator.validatePassword("Habesha123").isValid)
    }

    @Test
    fun `validateConfirmPassword matches password exactly`() {
        assertFalse(AuthValidator.validateConfirmPassword("Habesha123", "").isValid)
        assertFalse(AuthValidator.validateConfirmPassword("Habesha123", "Habesha124").isValid)
        assertTrue(AuthValidator.validateConfirmPassword("Habesha123", "Habesha123").isValid)
    }

    @Test
    fun `normalizePhoneNumber formats local Ethiopian and international numbers to E164`() {
        assertEquals("+251911223344", AuthValidator.normalizePhoneNumber("+251", "0911 22 33 44"))
        assertEquals("+251911223344", AuthValidator.normalizePhoneNumber("+251", "911-223-344"))
        assertEquals("+254712345678", AuthValidator.normalizePhoneNumber("+251", "+254712345678"))
    }

    @Test
    fun `validatePhoneNumber validates E164 format`() {
        assertFalse(AuthValidator.validatePhoneNumber("").isValid)
        assertFalse(AuthValidator.validatePhoneNumber("0911223344").isValid)
        assertFalse(AuthValidator.validatePhoneNumber("+25112").isValid)
        assertTrue(AuthValidator.validatePhoneNumber("+251911223344").isValid)
    }

    @Test
    fun `validateOtpCode accepts only 6 digits`() {
        assertFalse(AuthValidator.validateOtpCode("").isValid)
        assertFalse(AuthValidator.validateOtpCode("12345").isValid)
        assertFalse(AuthValidator.validateOtpCode("12345a").isValid)
        assertTrue(AuthValidator.validateOtpCode("482910").isValid)
    }
}
