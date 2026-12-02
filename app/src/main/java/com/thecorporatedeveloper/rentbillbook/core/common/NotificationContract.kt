package com.thecorporatedeveloper.rentbillbook.core.common

import com.thecorporatedeveloper.rentbillbook.core.database.BillEntity
import com.thecorporatedeveloper.rentbillbook.core.database.NotificationEntity
import com.thecorporatedeveloper.rentbillbook.core.database.PaymentAllocationEntity
import com.thecorporatedeveloper.rentbillbook.core.database.PaymentEntity
import com.thecorporatedeveloper.rentbillbook.core.database.TenantEntity
import com.thecorporatedeveloper.rentbillbook.core.database.UnitEntity
import com.thecorporatedeveloper.rentbillbook.domain.usecase.BillingEngine

/**
 * Canonical contract for RentBillBook's strictly permitted four notification types,
 * deterministic deduplication keys, category filters, and live balance resolution.
 */
object NotificationTypes {
    const val PAYMENT_RECEIVED = "PAYMENT_RECEIVED"
    const val READING_REMINDER = "READING_REMINDER"
    const val BILL_REMINDER = "BILL_REMINDER"
    const val PENDING_PAYMENT_REMINDER = "PENDING_PAYMENT_REMINDER"

    val ALLOWED_TYPES: Set<String> = setOf(
        PAYMENT_RECEIVED,
        READING_REMINDER,
        BILL_REMINDER,
        PENDING_PAYMENT_REMINDER
    )

    val REMINDER_TYPES: Set<String> = setOf(
        READING_REMINDER,
        BILL_REMINDER,
        PENDING_PAYMENT_REMINDER
    )

    fun isAllowed(type: String?): Boolean = type != null && type in ALLOWED_TYPES

    fun isReminder(type: String?): Boolean = type != null && type in REMINDER_TYPES
}

enum class NotificationCategoryFilter {
    ALL,
    UNREAD,
    REMINDERS,
    PAYMENTS
}

data class NotificationCategoryCounts(
    val all: Int = 0,
    val unread: Int = 0,
    val reminders: Int = 0,
    val payments: Int = 0
)

object NotificationContract {

    fun paymentNotificationId(paymentId: String): String = "ntf_pay_$paymentId"

    fun readingReminderNotificationId(tenancyId: String, cycleKey: String): String =
        "ntf_rdg_${tenancyId}_${cycleKey.replace("-", "_")}"

    fun billReminderNotificationId(tenancyId: String, cycleKey: String): String =
        "ntf_bill_${tenancyId}_${cycleKey.replace("-", "_")}"

    fun pendingPaymentNotificationId(billId: String): String = "ntf_due_$billId"

    /**
     * Filters notifications to strictly the four allowed, active (unresolved) notification types:
     * - Drops any unsupported/historical notification types.
     * - Drops resolved reminders (e.g. reading recorded, bill generated, or bill paid in full).
     * - Drops Payment Received notifications whose linked payment was reversed.
     * - Drops Pending Payment reminders whose linked bill now has zero remaining balance.
     */
    fun filterVisibleNotifications(
        notifications: List<NotificationEntity>,
        bills: List<BillEntity>,
        allocations: List<PaymentAllocationEntity>,
        payments: List<PaymentEntity>
    ): List<NotificationEntity> {
        val billsById = bills.associateBy { it.billId }
        val paymentsById = payments.associateBy { it.paymentId }

        return notifications
            .asSequence()
            .filter { NotificationTypes.isAllowed(it.notificationType) }
            .filter { !it.isResolved }
            .filter { n ->
                when (n.notificationType) {
                    NotificationTypes.PAYMENT_RECEIVED -> {
                        val payId = n.paymentId ?: n.relatedEntityId
                        val payment = payId?.let { paymentsById[it] }
                        payment == null || payment.paymentStatus != "REVERSED"
                    }
                    NotificationTypes.PENDING_PAYMENT_REMINDER -> {
                        val bId = n.billId ?: n.relatedEntityId
                        val bill = bId?.let { billsById[it] }
                        if (bill == null) {
                            // Keep standalone fixture/synced records when bill list isn't loaded,
                            // or hide if bills exist and the referenced bill was deleted.
                            bills.isEmpty() || bId.isNullOrBlank()
                        } else {
                            BillingEngine.computeBillOwnRemainingPaise(bill, allocations) > 0L
                        }
                    }
                    else -> true
                }
            }
            .sortedByDescending { it.createdAt }
            .toList()
    }

    fun filterByCategory(
        visibleNotifications: List<NotificationEntity>,
        category: NotificationCategoryFilter
    ): List<NotificationEntity> {
        return when (category) {
            NotificationCategoryFilter.ALL -> visibleNotifications
            NotificationCategoryFilter.UNREAD -> visibleNotifications.filter { !it.isRead }
            NotificationCategoryFilter.REMINDERS -> visibleNotifications.filter { NotificationTypes.isReminder(it.notificationType) }
            NotificationCategoryFilter.PAYMENTS -> visibleNotifications.filter { it.notificationType == NotificationTypes.PAYMENT_RECEIVED }
        }
    }

    fun computeCounts(visibleNotifications: List<NotificationEntity>): NotificationCategoryCounts {
        var unread = 0
        var reminders = 0
        var payments = 0
        visibleNotifications.forEach { n ->
            if (!n.isRead) unread++
            if (NotificationTypes.isReminder(n.notificationType)) reminders++
            if (n.notificationType == NotificationTypes.PAYMENT_RECEIVED) payments++
        }
        return NotificationCategoryCounts(
            all = visibleNotifications.size,
            unread = unread,
            reminders = reminders,
            payments = payments
        )
    }

    /**
     * Resolves live display copy for a notification.
     * For [NotificationTypes.PENDING_PAYMENT_REMINDER], recalculates the current authoritative
     * outstanding amount from [bills] and [allocations] rather than trusting any stale balance text.
     */
    fun resolveDisplayMessage(
        notification: NotificationEntity,
        bills: List<BillEntity>,
        allocations: List<PaymentAllocationEntity>,
        tenants: List<TenantEntity>,
        units: List<UnitEntity>
    ): String {
        if (notification.notificationType != NotificationTypes.PENDING_PAYMENT_REMINDER) {
            return notification.message
        }
        val billId = notification.billId ?: notification.relatedEntityId ?: return notification.message
        val bill = bills.firstOrNull { it.billId == billId } ?: return notification.message
        val liveRemaining = BillingEngine.computeBillOwnRemainingPaise(bill, allocations)
        if (liveRemaining <= 0L) return notification.message
        val tenantName = tenants.firstOrNull { it.tenantId == (notification.tenantId ?: bill.tenantId) }?.fullName
            ?: "Tenant"
        val unitName = units.firstOrNull { it.unitId == (notification.unitId ?: bill.unitId) }?.unitName
            ?: "Unit"
        return "$tenantName ($unitName) has an outstanding balance of ${MoneyFormatter.formatRupees(liveRemaining)}. Please follow up on the pending payment."
    }
}
