package com.example.myrealtimechatapp.auth.validation

/**
 * Result of validating a single authentication form input.
 */
data class ValidationResult(
    val isValid: Boolean,
    val errorMessage: String? = null
) {
    companion object {
        fun valid(): ValidationResult = ValidationResult(isValid = true)
        fun invalid(message: String): ValidationResult =
            ValidationResult(isValid = false, errorMessage = message)
    }
}

/**
 * Input validation and E.164 phone normalization utilities for authentication flows.
 */
object AuthValidator {

    private val EMAIL_REGEX = Regex(
        "^[A-Za-z0-9+_.-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,}$"
    )
    private val E164_PHONE_REGEX = Regex("^\\+[1-9]\\d{7,14}$")
    private val OTP_REGEX = Regex("^\\d{6}$")

    fun validateDisplayName(name: String): ValidationResult {
        val trimmed = name.trim()
        return when {
            trimmed.isEmpty() -> ValidationResult.invalid("Full name is required")
            trimmed.length < 2 -> ValidationResult.invalid("Name must be at least 2 characters")
            trimmed.length > 50 -> ValidationResult.invalid("Name must be 50 characters or less")
            else -> ValidationResult.valid()
        }
    }

    fun validateEmail(email: String): ValidationResult {
        val trimmed = email.trim()
        return when {
            trimmed.isEmpty() -> ValidationResult.invalid("Email address is required")
            !EMAIL_REGEX.matches(trimmed) -> ValidationResult.invalid("Enter a valid email address")
            else -> ValidationResult.valid()
        }
    }

    fun validatePassword(password: String): ValidationResult {
        return when {
            password.isEmpty() -> ValidationResult.invalid("Password is required")
            password.length < 8 -> ValidationResult.invalid("Password must be at least 8 characters")
            !password.any { it.isUpperCase() } ->
                ValidationResult.invalid("Password must contain an uppercase letter")
            !password.any { it.isLowerCase() } ->
                ValidationResult.invalid("Password must contain a lowercase letter")
            !password.any { it.isDigit() } ->
                ValidationResult.invalid("Password must contain a number")
            else -> ValidationResult.valid()
        }
    }

    fun validateLoginPassword(password: String): ValidationResult {
        return if (password.isBlank()) {
            ValidationResult.invalid("Password is required")
        } else {
            ValidationResult.valid()
        }
    }

    fun validateConfirmPassword(password: String, confirmPassword: String): ValidationResult {
        return when {
            confirmPassword.isEmpty() -> ValidationResult.invalid("Please confirm your password")
            password != confirmPassword -> ValidationResult.invalid("Passwords do not match")
            else -> ValidationResult.valid()
        }
    }

    /**
     * Normalizes a country dial code and local phone number into E.164 format (e.g. +251911223344).
     * Strips leading '0' from local numbers when a country code is prepended.
     */
    fun normalizePhoneNumber(countryCode: String, localNumber: String): String {
        val trimmedLocal = localNumber.trim().replace(Regex("[\\s\\-()]"), "")
        if (trimmedLocal.startsWith("+")) {
            return trimmedLocal
        }
        val cleanCode = countryCode.trim().let { if (it.startsWith("+")) it else "+$it" }
            .filterIndexed { index, c -> index == 0 || c.isDigit() }
        val digitsOnly = trimmedLocal.filter { it.isDigit() }
        val withoutLeadingZero = if (digitsOnly.startsWith("0")) digitsOnly.drop(1) else digitsOnly
        return "$cleanCode$withoutLeadingZero"
    }

    fun validatePhoneNumber(e164Phone: String): ValidationResult {
        val trimmed = e164Phone.trim()
        return when {
            trimmed.isEmpty() -> ValidationResult.invalid("Phone number is required")
            !E164_PHONE_REGEX.matches(trimmed) ->
                ValidationResult.invalid("Enter a valid phone number with country code (e.g. +251911223344)")
            else -> ValidationResult.valid()
        }
    }

    fun validateOtpCode(code: String): ValidationResult {
        val trimmed = code.trim()
        return when {
            trimmed.isEmpty() -> ValidationResult.invalid("Enter the 6-digit OTP code")
            !OTP_REGEX.matches(trimmed) -> ValidationResult.invalid("OTP must be 6 digits")
            else -> ValidationResult.valid()
        }
    }
}
