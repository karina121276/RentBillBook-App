package com.thecorporatedeveloper.rentbillbook.domain.usecase

import com.thecorporatedeveloper.rentbillbook.core.database.TenantEntity
import com.thecorporatedeveloper.rentbillbook.domain.model.BulkTenantRowError
import com.thecorporatedeveloper.rentbillbook.domain.model.BulkTenantRowInput
import com.thecorporatedeveloper.rentbillbook.domain.model.BulkTenantValidatedRow

/**
 * Pure validation & deduplication engine for Bulk Add Tenants.
 * Enforces Indian mobile number format (10 digits starting with 6-9, allowing optional +91 / 91 / 0 prefix)
 * and checks duplicates both within the current batch and against existing database tenants.
 */
object BulkTenantValidator {

    /**
     * Normalizes an Indian mobile number input into a 10-digit canonical key if valid, or null if invalid.
     * Supports formats such as:
     * - 9823045123
     * - +91 98230 45123
     * - 91-9823045123
     * - 09823045123
     */
    fun normalizeValidIndianMobile(raw: String): String? {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return null
        // Allow only digits and standard phone punctuation (+, -, spaces, parentheses, dots)
        if (trimmed.any { !it.isDigit() && it !in "+- (). " }) return null
        val digits = trimmed.filter { it.isDigit() }
        val tenDigits = when {
            digits.length == 10 -> digits
            digits.length == 11 && digits.startsWith("0") -> digits.substring(1)
            digits.length == 12 && digits.startsWith("91") -> digits.substring(2)
            else -> return null
        }
        val first = tenDigits.firstOrNull() ?: return null
        return if (first in '6'..'9') tenDigits else null
    }

    /**
     * Extracts canonical comparison key for existing DB records (last 10 digits if >=10 digits).
     */
    fun normalizeExistingPhoneKey(raw: String): String {
        val digits = raw.filter { it.isDigit() }
        return if (digits.length > 10) digits.takeLast(10) else digits
    }

    /**
     * Validates a batch of tenant rows against Indian mobile formatting rules,
     * existing database tenants, and earlier valid rows in the same batch.
     * Completely blank rows (both name and mobile blank) should be filtered by caller before submission
     * or are marked EMPTY_NAME if passed explicitly.
     */
    fun validateBatch(
        rows: List<BulkTenantRowInput>,
        existingTenants: List<TenantEntity>
    ): List<BulkTenantValidatedRow> {
        val existingByKey = existingTenants
            .mapNotNull { t ->
                val key = normalizeExistingPhoneKey(t.mobileNumber)
                if (key.isNotBlank()) key to t.fullName else null
            }
            .toMap()

        val seenInBatch = LinkedHashMap<String, String>() // phoneKey -> first tenant's name

        return rows.map { row ->
            val cleanName = row.fullName.trim()
            val cleanMobile = row.mobileNumber.trim()

            if (cleanName.isEmpty()) {
                return@map BulkTenantValidatedRow(
                    input = row,
                    trimmedName = "",
                    normalizedPhoneKey = "",
                    formattedMobile = cleanMobile,
                    error = BulkTenantRowError.EMPTY_NAME
                )
            }

            if (cleanMobile.isEmpty()) {
                return@map BulkTenantValidatedRow(
                    input = row,
                    trimmedName = cleanName,
                    normalizedPhoneKey = "",
                    formattedMobile = "",
                    error = BulkTenantRowError.EMPTY_MOBILE
                )
            }

            val valid10 = normalizeValidIndianMobile(cleanMobile)
            if (valid10 == null) {
                return@map BulkTenantValidatedRow(
                    input = row,
                    trimmedName = cleanName,
                    normalizedPhoneKey = "",
                    formattedMobile = cleanMobile,
                    error = BulkTenantRowError.INVALID_MOBILE
                )
            }

            val existingMatch = existingByKey[valid10]
            if (existingMatch != null) {
                return@map BulkTenantValidatedRow(
                    input = row,
                    trimmedName = cleanName,
                    normalizedPhoneKey = valid10,
                    formattedMobile = valid10,
                    error = BulkTenantRowError.DUPLICATE_EXISTING,
                    duplicateWithName = existingMatch
                )
            }

            val batchMatch = seenInBatch[valid10]
            if (batchMatch != null) {
                return@map BulkTenantValidatedRow(
                    input = row,
                    trimmedName = cleanName,
                    normalizedPhoneKey = valid10,
                    formattedMobile = valid10,
                    error = BulkTenantRowError.DUPLICATE_IN_BATCH,
                    duplicateWithName = batchMatch
                )
            }

            seenInBatch[valid10] = cleanName
            BulkTenantValidatedRow(
                input = row,
                trimmedName = cleanName,
                normalizedPhoneKey = valid10,
                formattedMobile = valid10,
                error = BulkTenantRowError.NONE
            )
        }
    }
}
