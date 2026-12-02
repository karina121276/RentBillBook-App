package com.thecorporatedeveloper.rentbillbook.core.database

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [
        LandlordEntity::class,
        UserDeviceEntity::class,
        PropertyEntity::class,
        UnitEntity::class,
        TenantEntity::class,
        TenancyEntity::class,
        MeterEntity::class,
        RateHistoryEntity::class,
        MeterReadingEntity::class,
        BillEntity::class,
        BillLineItemEntity::class,
        PaymentEntity::class,
        PaymentAllocationEntity::class,
        DepositEntity::class,
        DocumentEntity::class,
        ReceiptEntity::class,
        NotificationEntity::class,
        AuditLogEntity::class,
        SyncQueueEntity::class,
        TenancyReminderEntity::class
    ],
    version = 5,
    exportSchema = false
)
abstract class RentBillBookDatabase : RoomDatabase() {
    abstract fun landlordDao(): LandlordDao
    abstract fun propertyUnitDao(): PropertyUnitDao
    abstract fun tenantTenancyDao(): TenantTenancyDao
    abstract fun electricityDao(): ElectricityDao
    abstract fun billingPaymentDao(): BillingPaymentDao
    abstract fun documentNotificationSyncDao(): DocumentNotificationSyncDao
    abstract fun reminderDao(): ReminderDao

    companion object {
        @Volatile
        private var INSTANCE: RentBillBookDatabase? = null

        val MIGRATION_1_2: Migration = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE tenancies ADD COLUMN notes TEXT")
            }
        }

        val MIGRATION_2_3: Migration = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `tenancy_reminders` (
                        `reminderId` TEXT NOT NULL,
                        `landlordId` TEXT NOT NULL,
                        `tenancyId` TEXT NOT NULL,
                        `propertyId` TEXT NOT NULL,
                        `unitId` TEXT NOT NULL,
                        `tenantId` TEXT NOT NULL,
                        `cycleKey` TEXT NOT NULL,
                        `billingPeriodStart` TEXT NOT NULL,
                        `billingPeriodEnd` TEXT NOT NULL,
                        `dueDate` TEXT NOT NULL,
                        `stage` TEXT NOT NULL,
                        `readingCompleted` INTEGER NOT NULL,
                        `billCompleted` INTEGER NOT NULL,
                        `readingId` TEXT,
                        `billId` TEXT,
                        `lastNotifiedSlotKey` TEXT,
                        `lastNotifiedDate` TEXT,
                        `dailySentCount` INTEGER NOT NULL,
                        `lastNotifiedDeviceId` TEXT,
                        `createdAt` INTEGER NOT NULL,
                        `updatedAt` INTEGER NOT NULL,
                        PRIMARY KEY(`reminderId`)
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_tenancy_reminders_landlordId` ON `tenancy_reminders` (`landlordId`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_tenancy_reminders_tenancyId` ON `tenancy_reminders` (`tenancyId`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_tenancy_reminders_stage` ON `tenancy_reminders` (`stage`)")
            }
        }

        val MIGRATION_3_4: Migration = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE tenancies ADD COLUMN `depositStatus` TEXT NOT NULL DEFAULT 'UNPAID'")
                db.execSQL(
                    "UPDATE tenancies SET `depositStatus` = CASE WHEN `depositAmountPaise` > 0 THEN 'PAID' ELSE 'UNPAID' END"
                )
                db.execSQL("ALTER TABLE meter_readings ADD COLUMN `billingPeriodStart` TEXT")
                db.execSQL("ALTER TABLE meter_readings ADD COLUMN `billingPeriodEnd` TEXT")
            }
        }

        val MIGRATION_4_5: Migration = object : Migration(4, 5) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE notifications ADD COLUMN `relatedEntityType` TEXT")
                db.execSQL("ALTER TABLE notifications ADD COLUMN `propertyId` TEXT")
                db.execSQL("ALTER TABLE notifications ADD COLUMN `unitId` TEXT")
                db.execSQL("ALTER TABLE notifications ADD COLUMN `tenantId` TEXT")
                db.execSQL("ALTER TABLE notifications ADD COLUMN `tenancyId` TEXT")
                db.execSQL("ALTER TABLE notifications ADD COLUMN `billId` TEXT")
                db.execSQL("ALTER TABLE notifications ADD COLUMN `paymentId` TEXT")
                db.execSQL("ALTER TABLE notifications ADD COLUMN `billingPeriod` TEXT")
                db.execSQL("ALTER TABLE notifications ADD COLUMN `isResolved` INTEGER NOT NULL DEFAULT 0")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_notifications_notificationType` ON `notifications` (`notificationType`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_notifications_isRead` ON `notifications` (`isRead`)")
                db.execSQL(
                    "DELETE FROM notifications WHERE notificationType NOT IN ('PAYMENT_RECEIVED', 'READING_REMINDER', 'BILL_REMINDER', 'PENDING_PAYMENT_REMINDER')"
                )
            }
        }

        fun getInstance(context: Context): RentBillBookDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    RentBillBookDatabase::class.java,
                    "rentbillbook.db"
                )
                    .addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4, MIGRATION_4_5)
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}

