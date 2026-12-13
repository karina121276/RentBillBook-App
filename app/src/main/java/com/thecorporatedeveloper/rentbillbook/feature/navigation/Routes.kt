package com.thecorporatedeveloper.rentbillbook.feature.navigation

/**
 * All 42 approved RentBillBook screen routes.
 */
object Routes {
    // A. Authentication (Screens 01-04) - managed by root Auth/PIN gate + settings change PIN
    const val SPLASH = "splash"
    const val GOOGLE_SIGN_IN = "google_sign_in"
    const val CREATE_PIN = "create_pin"
    const val VERIFY_PIN = "verify_pin"

    // B. Home & Property Management (Screens 05-08)
    const val HOME = "home"                                     // 05
    const val PROPERTIES = "properties"                         // 06
    const val PROPERTY_DETAILS = "property_details/{propertyId}" // 07
    const val ADD_EDIT_PROPERTY = "add_edit_property?propertyId={propertyId}" // 08

    // C. Units, Rooms & Tenants (Screens 09-12)
    const val WIDGET_SELECT_PROPERTY = "__select_property__"
    const val ROOMS = "rooms"                                   // V2 Rooms tab root
    const val UNIT_LIST = "unit_list/{propertyId}"              // 09
    const val UNIT_DETAILS = "unit_details/{unitId}"            // 09b
    const val ADD_EDIT_UNIT = "add_edit_unit/{propertyId}?unitId={unitId}" // 10
    const val BULK_CREATE_UNITS = "bulk_create_units?propertyId={propertyId}" // V2 Bulk room creation
    const val TENANT_LIST = "tenant_list?propertyId={propertyId}" // 11
    const val TENANT_DETAILS = "tenant_details/{tenantId}"      // 12

    // D. Tenant & Tenancy Management (Screens 13-16)
    const val ADD_EDIT_TENANT = "add_edit_tenant?tenantId={tenantId}&propertyId={propertyId}" // 13
    const val BULK_ADD_TENANTS = "bulk_add_tenants" // V1.0.3 Bulk add tenants
    const val TENANT_DOCUMENTS = "tenant_documents/{tenantId}"  // 14
    const val ADD_EDIT_TENANCY = "add_edit_tenancy?tenantId={tenantId}&unitId={unitId}&propertyId={propertyId}&tenancyId={tenancyId}&focusUnitChange={focusUnitChange}" // 15
    const val CORRECT_TENANCY = "correct_tenancy/{tenancyId}"   // V2 Correct / Remove Tenancy
    const val MOVE_OUT = "move_out/{tenancyId}"                 // 16

    // E. Electricity Management (Screens 17-20)
    const val ELECTRICITY_READINGS = "electricity_readings?propertyId={propertyId}" // 17
    const val RECORD_READING = "record_reading?propertyId={propertyId}&unitId={unitId}" // 18
    const val READING_DETAILS = "reading_details/{readingId}"   // 19
    const val ELECTRICITY_RATE = "electricity_rate?propertyId={propertyId}&unitId={unitId}" // 20

    // F. Bill Management (Screens 21-24)
    const val BILL_LIST = "bill_list?propertyId={propertyId}&tenantId={tenantId}" // 21
    const val RECORD_READING_AND_BILL = "record_reading_and_bill?propertyId={propertyId}&unitId={unitId}&tenancyId={tenancyId}" // V2 Unified reading + bill
    const val GENERATE_INDIVIDUAL_BILL = "generate_individual_bill?propertyId={propertyId}&tenancyId={tenancyId}&yearMonth={yearMonth}" // 22
    const val GENERATE_BULK_BILLS = "generate_bulk_bills?propertyId={propertyId}" // 23
    const val BILL_DETAILS = "bill_details/{billId}"            // 24

    // G. Bills & Payments (Screens 25-28)
    const val BILL_PDF_PREVIEW = "bill_pdf_preview/{billId}"    // 25
    const val PAYMENT_HISTORY = "payment_history?propertyId={propertyId}&tenantId={tenantId}" // 26
    const val RECORD_PAYMENT = "record_payment?billId={billId}&tenantId={tenantId}&fromSharedOcr={fromSharedOcr}" // 27
    const val PAYMENT_DETAILS = "payment_details/{paymentId}"   // 28

    // H. Receipts, Deposits & Reports (Screens 29-32)
    const val PAYMENT_RECEIPT = "payment_receipt/{paymentId}"   // 29
    const val PAYMENT_PROOF = "payment_proof/{paymentId}"       // 30
    const val DEPOSIT_DETAILS = "deposit_details?tenancyId={tenancyId}&tenantId={tenantId}" // 31
    const val REPORTS = "reports"                               // 32

    // I. Reports & Notifications (Screens 33-36)
    const val MONTHLY_REPORT = "monthly_report"                 // 33
    const val YEARLY_REPORT = "yearly_report"                   // 34
    const val TENANT_UNIT_REPORT = "tenant_unit_report?mode={mode}" // 35
    const val NOTIFICATIONS = "notifications"                   // 36

    // J. Settings & Profile (Screens 37-41)
    const val SETTINGS = "settings"                             // 37
    const val LANDLORD_PROFILE = "landlord_profile"             // 38
    const val PAYMENT_QR_SETTINGS = "payment_qr_settings"       // 38b
    const val SECURITY_PIN_SETTINGS = "security_pin_settings"   // 39
    const val DEVICE_MANAGEMENT = "device_management"           // 40
    const val BACKUP_RESTORE = "backup_restore"                 // 41

    // K. Language, Theme & About (Screens 42-44)
    const val APP_LANGUAGE = "app_language"                     // 42
    const val THEME_APPEARANCE = "theme_appearance"             // 42b
    const val ABOUT = "about_rentbillbook"                      // 43

    // Route builders
    fun propertyDetails(propertyId: String) = "property_details/$propertyId"
    fun addEditProperty(propertyId: String? = null) =
        if (propertyId.isNullOrBlank()) "add_edit_property" else "add_edit_property?propertyId=$propertyId"
    fun unitList(propertyId: String) = "unit_list/$propertyId"
    fun unitDetails(unitId: String) = "unit_details/$unitId"
    fun addEditUnit(propertyId: String, unitId: String? = null) =
        if (unitId.isNullOrBlank()) "add_edit_unit/$propertyId" else "add_edit_unit/$propertyId?unitId=$unitId"
    fun bulkCreateUnits(propertyId: String? = null) =
        if (propertyId.isNullOrBlank()) "bulk_create_units" else "bulk_create_units?propertyId=$propertyId"
    fun tenantList(propertyId: String? = null) =
        if (propertyId.isNullOrBlank()) "tenant_list" else "tenant_list?propertyId=$propertyId"
    fun tenantDetails(tenantId: String) = "tenant_details/$tenantId"
    fun addEditTenant(tenantId: String? = null, propertyId: String? = null): String {
        val params = buildList {
            if (!tenantId.isNullOrBlank()) add("tenantId=$tenantId")
            if (!propertyId.isNullOrBlank()) add("propertyId=$propertyId")
        }
        return if (params.isEmpty()) "add_edit_tenant" else "add_edit_tenant?${params.joinToString("&")}"
    }
    fun tenantDocuments(tenantId: String) = "tenant_documents/$tenantId"
    fun addEditTenancy(
        tenantId: String? = null,
        unitId: String? = null,
        propertyId: String? = null,
        tenancyId: String? = null,
        focusUnitChange: Boolean = false
    ): String {
        val params = buildList {
            if (!tenantId.isNullOrBlank()) add("tenantId=$tenantId")
            if (!unitId.isNullOrBlank()) add("unitId=$unitId")
            if (!propertyId.isNullOrBlank()) add("propertyId=$propertyId")
            if (!tenancyId.isNullOrBlank()) add("tenancyId=$tenancyId")
            if (focusUnitChange) add("focusUnitChange=true")
        }
        return if (params.isEmpty()) "add_edit_tenancy" else "add_edit_tenancy?${params.joinToString("&")}"
    }
    fun correctTenancy(tenancyId: String) = "correct_tenancy/$tenancyId"
    fun moveOut(tenancyId: String) = "move_out/$tenancyId"
    fun recordReadingAndBill(
        propertyId: String? = null,
        unitId: String? = null,
        tenancyId: String? = null
    ): String {
        val params = buildList {
            if (!propertyId.isNullOrBlank()) add("propertyId=$propertyId")
            if (!unitId.isNullOrBlank()) add("unitId=$unitId")
            if (!tenancyId.isNullOrBlank()) add("tenancyId=$tenancyId")
        }
        return if (params.isEmpty()) "record_reading_and_bill" else "record_reading_and_bill?${params.joinToString("&")}"
    }
    fun electricityReadings(propertyId: String? = null) =
        if (propertyId.isNullOrBlank()) "electricity_readings" else "electricity_readings?propertyId=$propertyId"
    fun recordReading(propertyId: String? = null, unitId: String? = null): String {
        val params = buildList {
            if (!propertyId.isNullOrBlank()) add("propertyId=$propertyId")
            if (!unitId.isNullOrBlank()) add("unitId=$unitId")
        }
        return if (params.isEmpty()) "record_reading" else "record_reading?${params.joinToString("&")}"
    }
    fun readingDetails(readingId: String) = "reading_details/$readingId"
    fun electricityRate(propertyId: String? = null, unitId: String? = null): String {
        val params = buildList {
            if (!propertyId.isNullOrBlank()) add("propertyId=$propertyId")
            if (!unitId.isNullOrBlank()) add("unitId=$unitId")
        }
        return if (params.isEmpty()) "electricity_rate" else "electricity_rate?${params.joinToString("&")}"
    }
    fun billList(propertyId: String? = null, tenantId: String? = null): String {
        val params = buildList {
            if (!propertyId.isNullOrBlank()) add("propertyId=$propertyId")
            if (!tenantId.isNullOrBlank()) add("tenantId=$tenantId")
        }
        return if (params.isEmpty()) "bill_list" else "bill_list?${params.joinToString("&")}"
    }
    fun generateIndividualBill(
        propertyId: String? = null,
        tenancyId: String? = null,
        yearMonth: String? = null
    ): String {
        val params = buildList {
            if (!propertyId.isNullOrBlank()) add("propertyId=$propertyId")
            if (!tenancyId.isNullOrBlank()) add("tenancyId=$tenancyId")
            if (!yearMonth.isNullOrBlank()) add("yearMonth=$yearMonth")
        }
        return if (params.isEmpty()) "generate_individual_bill" else "generate_individual_bill?${params.joinToString("&")}"
    }
    fun generateBulkBills(propertyId: String? = null) =
        if (propertyId.isNullOrBlank()) "generate_bulk_bills" else "generate_bulk_bills?propertyId=$propertyId"
    fun billDetails(billId: String) = "bill_details/$billId"
    fun billPdfPreview(billId: String) = "bill_pdf_preview/$billId"
    fun paymentHistory(propertyId: String? = null, tenantId: String? = null): String {
        val params = buildList {
            if (!propertyId.isNullOrBlank()) add("propertyId=$propertyId")
            if (!tenantId.isNullOrBlank()) add("tenantId=$tenantId")
        }
        return if (params.isEmpty()) "payment_history" else "payment_history?${params.joinToString("&")}"
    }
    fun recordPayment(
        billId: String? = null,
        tenantId: String? = null,
        fromSharedOcr: Boolean = false
    ): String {
        val params = buildList {
            if (!billId.isNullOrBlank()) add("billId=$billId")
            if (!tenantId.isNullOrBlank()) add("tenantId=$tenantId")
            if (fromSharedOcr) add("fromSharedOcr=true")
        }
        return if (params.isEmpty()) "record_payment" else "record_payment?${params.joinToString("&")}"
    }
    fun paymentDetails(paymentId: String) = "payment_details/$paymentId"
    fun paymentReceipt(paymentId: String) = "payment_receipt/$paymentId"
    fun paymentProof(paymentId: String) = "payment_proof/$paymentId"
    fun depositDetails(tenancyId: String? = null, tenantId: String? = null): String {
        val params = buildList {
            if (!tenancyId.isNullOrBlank()) add("tenancyId=$tenancyId")
            if (!tenantId.isNullOrBlank()) add("tenantId=$tenantId")
        }
        return if (params.isEmpty()) "deposit_details" else "deposit_details?${params.joinToString("&")}"
    }
    fun tenantUnitReport(mode: String = "tenant") = "tenant_unit_report?mode=$mode"
}
