package com.thecorporatedeveloper.rentbillbook.ads

import com.thecorporatedeveloper.rentbillbook.BuildConfig

/**
 * Centralized advertising configuration for Adsterra SmartLink and InMobi Kotlin SDK.
 * Do not duplicate IDs across screens and do not attach any user, landlord, tenant, or financial data.
 */
object AdsterraConfig {
    const val SMARTLINK_URL =
        "https://asiafilm.org/4/dd73d5b964e2e0fb0dd60361637c697f"
}

object AdsterraPlacementIds {
    const val HOME_OFFERS = "home_offers"
    const val PROPERTIES_OFFERS = "properties_offers"
    const val TENANTS_OFFERS = "tenants_offers"
    const val BILLS_OFFERS = "bills_offers"
    const val PAYMENTS_OFFERS = "payments_offers"
    const val REPORTS_OFFERS = "reports_offers"
    const val NOTIFICATIONS_OFFERS = "notifications_offers"
    const val BILL_DETAILS_OFFERS = "bill_details_offers"
    const val ROOM_DETAILS_OFFERS = "room_details_offers"
    const val TENANT_DETAILS_OFFERS = "tenant_details_offers"

    val ALL_PLACEMENTS: Set<String> = setOf(
        HOME_OFFERS,
        PROPERTIES_OFFERS,
        TENANTS_OFFERS,
        BILLS_OFFERS,
        PAYMENTS_OFFERS,
        REPORTS_OFFERS,
        NOTIFICATIONS_OFFERS,
        BILL_DETAILS_OFFERS,
        ROOM_DETAILS_OFFERS,
        TENANT_DETAILS_OFFERS
    )
}

object InMobiAdConfig {
    const val ACCOUNT_ID =
        "042ab30503f64259b1d72f21dacb7079"

    const val BANNER_PLACEMENT_ID = 10000902401L

    const val NATIVE_PLACEMENT_ID = 10000902404L

    const val BANNER_WIDTH_DP = 320
    const val BANNER_HEIGHT_DP = 50
    const val BANNER_REFRESH_INTERVAL_SEC = 60

    /**
     * Clearly distinguishes development/test builds from production builds.
     * InMobi test devices & placement verification are configured in the InMobi Publisher Dashboard.
     */
    val isTestMode: Boolean
        get() = BuildConfig.DEBUG
}
