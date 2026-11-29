package com.thecorporatedeveloper.rentbillbook

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.thecorporatedeveloper.rentbillbook.core.database.RentBillBookDatabase
import com.thecorporatedeveloper.rentbillbook.core.firebase.FirestoreSyncService
import com.thecorporatedeveloper.rentbillbook.core.security.PinSecurityManager
import com.thecorporatedeveloper.rentbillbook.data.repository.RentBillBookRepository
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class OfflineSyncAndSecurityTest {

    private lateinit var context: Context
    private lateinit var db: RentBillBookDatabase
    private lateinit var securityManager: PinSecurityManager
    private lateinit var repository: RentBillBookRepository

    @Before
    fun setUp() {
        com.thecorporatedeveloper.rentbillbook.core.reminder.MonthlyReminderScheduler.testWorkEnqueueHook = { _, _, _ -> }
        context = ApplicationProvider.getApplicationContext()
        db = Room.inMemoryDatabaseBuilder(context, RentBillBookDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        securityManager = PinSecurityManager(context)
        val syncService = FirestoreSyncService(context, db)
        repository = RentBillBookRepository(context, db, syncService, securityManager)
    }

    @After
    fun tearDown() {
        com.thecorporatedeveloper.rentbillbook.core.reminder.MonthlyReminderScheduler.testWorkEnqueueHook = null
        db.close()
    }

    @Test
    fun `offline end-to-end property unit tenant tenancy reading bill payment enqueues sync and creates provisional receipt`() = runBlocking {
        val uid = "landlord_test_1"
        val prop = repository.saveProperty(uid, null, "Shree Apartment", "Nagpur", "Residential", 10, 3, null, null).getOrThrow()
        val unit = repository.saveUnit(uid, null, prop.propertyId, "Room 101", "ROOM", "1st", 400_000L, 1200L, true, "M101", null).getOrThrow()
        val tenant = repository.saveTenant(uid, null, "Mangesh Hanumant", "+919823045123", "INDIVIDUAL", 1, null, null).getOrThrow()
        val tenancy = repository.createTenancy(
            landlordId = uid,
            propertyId = prop.propertyId,
            unitId = unit.unitId,
            tenantId = tenant.tenantId,
            moveInDate = "2026-10-01",
            monthlyRentPaise = 400_000L,
            electricityRatePaise = 1200L,
            initialMeterReading = 1200L,
            depositAmountPaise = 1_000_000L,
            depositReceivedDate = "2026-10-01"
        ).getOrThrow()

        val reading = repository.recordMeterReading(uid, prop.propertyId, unit.unitId, 1240L, "2026-11-01", null, false).getOrThrow()
        assertEquals(40L, reading.unitsConsumed)
        assertEquals(48_000L, reading.electricityAmountPaise)

        val bill = repository.generateIndividualBill(uid, tenancy.tenancyId, "2026-10").getOrThrow()
        assertEquals(448_000L, bill.totalPayablePaise)
        assertEquals("NOT_PAID", bill.status)

        // Duplicate bill for same period must fail
        val dupBill = repository.generateIndividualBill(uid, tenancy.tenancyId, "2026-10")
        assertTrue(dupBill.isFailure)

        // Offline payment creates PENDING_SYNC payment & PROVISIONAL receipt
        val (payment, receipt) = repository.recordPayment(uid, bill.billId, 448_000L, "UPI", "2026-11-05", "UPI12345", null).getOrThrow()
        assertEquals("PENDING_SYNC", payment.syncStatus)
        assertEquals("PROVISIONAL", receipt.status)

        // SyncQueue has pending operations waiting for connectivity
        val queue = repository.observeSyncQueue(uid).first()
        assertTrue(queue.any { it.entityType == "PAYMENT" && it.syncStatus == "PENDING_SYNC" })

        // Backup & restore JSON round-trip succeeds
        val backupJson = repository.createJsonBackup(uid)
        assertTrue(backupJson.contains("Shree Apartment"))
        val restoreRes = repository.restoreFromJsonBackup(uid, backupJson)
        assertTrue(restoreRes.isSuccess)
    }

    @Test
    fun `PIN manager verifies correct PIN, enforces lockout after 5 bad attempts, and clears on reset`() = runBlocking {
        securityManager.clearPin()
        assertFalse(securityManager.hasPin())

        securityManager.savePin("2580")
        assertTrue(securityManager.hasPin())
        assertEquals(PinSecurityManager.PinVerifyResult.Success, securityManager.verifyPin("2580"))

        val baseNow = 10_000_000L
        repeat(4) { idx ->
            val res = securityManager.verifyPin("0000", nowMs = baseNow + idx)
            assertTrue(res is PinSecurityManager.PinVerifyResult.WrongPin)
        }
        val locked = securityManager.verifyPin("0000", nowMs = baseNow + 5)
        assertTrue(locked is PinSecurityManager.PinVerifyResult.LockedOut)

        // During lockout window, even correct PIN is blocked
        val stillLocked = securityManager.verifyPin("2580", nowMs = baseNow + 1000)
        assertTrue(stillLocked is PinSecurityManager.PinVerifyResult.LockedOut)

        // After lockout window expires, correct PIN succeeds
        val unlocked = securityManager.verifyPin("2580", nowMs = baseNow + PinSecurityManager.LOCKOUT_DURATION_MS + 500)
        assertEquals(PinSecurityManager.PinVerifyResult.Success, unlocked)

        // Device ID is generated and stable
        val devId = securityManager.getOrCreateDeviceId()
        assertNotNull(devId)
        assertEquals(devId, securityManager.getOrCreateDeviceId())
    }

    @Test
    fun `ensureLandlordProfileAndDevice is idempotent across launches and sanitizes blank email`() = runBlocking {
        val uid = "landlord_idempotent_1"

        val profile1 = repository.ensureLandlordProfileAndDevice(uid, "", "").getOrThrow()
        assertEquals("Landlord", profile1.fullName)
        assertTrue(profile1.email.length >= 3)

        val queueAfterFirst = repository.observeSyncQueue(uid).first()
        assertEquals(1, queueAfterFirst.count { it.entityType == "LANDLORD" && it.operationType == "CREATE" })
        assertEquals(1, queueAfterFirst.count { it.entityType == "DEVICE" && it.operationType == "CREATE" })

        // Simulate successful sync updating device lastSuccessfulSyncAt
        val dev = db.landlordDao().getDevices(uid).first()
        db.landlordDao().upsertDevice(dev.copy(lastSuccessfulSyncAt = 123_456_789L))

        // Second app launch must NOT enqueue duplicate CREATE operations or wipe lastSuccessfulSyncAt
        repository.ensureLandlordProfileAndDevice(uid, "Rajesh", "rajesh@example.com").getOrThrow()
        val queueAfterSecond = repository.observeSyncQueue(uid).first()
        assertEquals(1, queueAfterSecond.count { it.entityType == "LANDLORD" && it.operationType == "CREATE" })
        assertEquals(1, queueAfterSecond.count { it.entityType == "DEVICE" && it.operationType == "CREATE" })
        assertEquals(123_456_789L, db.landlordDao().getDevices(uid).first().lastSuccessfulSyncAt)
    }

    @Test
    fun `PIN manager stores configured 4 and 6 digit pinLength and persists permissionsPromptCompleted`() = runBlocking {
        securityManager.clearPin()

        securityManager.savePin("1234")
        val prefs4 = securityManager.preferencesFlow.first()
        assertEquals(4, prefs4.pinLength)
        assertEquals(PinSecurityManager.PinVerifyResult.Success, securityManager.verifyPin("1234"))

        securityManager.savePin("654321")
        val prefs6 = securityManager.preferencesFlow.first()
        assertEquals(6, prefs6.pinLength)
        assertEquals(PinSecurityManager.PinVerifyResult.Success, securityManager.verifyPin("654321"))

        assertFalse(prefs6.permissionsPromptCompleted)
        securityManager.markPermissionsPromptCompleted()
        assertTrue(securityManager.preferencesFlow.first().permissionsPromptCompleted)
    }

    @Test
    fun `tenancy edit, clean unit reassignment, history-preserving reassignment, move-out correction, and safe delete`() = runBlocking {
        val uid = "landlord_tenancy_mgmt_1"
        val prop = repository.saveProperty(uid, null, "Sai Heights", "Pune", "Residential", 5, 2, null, null).getOrThrow()
        val room101 = repository.saveUnit(uid, null, prop.propertyId, "Room 101", "ROOM", "1st", 500_000L, 1200L, true, "M101", null).getOrThrow()
        val room102 = repository.saveUnit(uid, null, prop.propertyId, "Room 102", "ROOM", "1st", 550_000L, 1200L, true, "M102", null).getOrThrow()
        val room103 = repository.saveUnit(uid, null, prop.propertyId, "Room 103", "ROOM", "1st", 600_000L, 1200L, true, "M103", null).getOrThrow()
        val tenantA = repository.saveTenant(uid, null, "Ramesh Patil", "+919876543210", "FAMILY", 3, null, null).getOrThrow()
        val tenantB = repository.saveTenant(uid, null, "Sunita Joshi", "+919876543211", "INDIVIDUAL", 1, null, null).getOrThrow()

        // 1. Create tenancy on Room 102 with notes (no bills yet)
        val tenancyA = repository.createTenancy(
            landlordId = uid,
            propertyId = prop.propertyId,
            unitId = room102.unitId,
            tenantId = tenantA.tenantId,
            moveInDate = "2026-10-01",
            monthlyRentPaise = 550_000L,
            electricityRatePaise = 1200L,
            initialMeterReading = 500L,
            depositAmountPaise = 0L,
            depositReceivedDate = null,
            notes = "Initial assignment"
        ).getOrThrow()
        assertEquals("Initial assignment", tenancyA.notes)
        assertEquals("OCCUPIED", db.propertyUnitDao().getUnit(uid, room102.unitId)?.occupancyStatus)

        // 2. Edit tenancy & reassign cleanly from Room 102 -> Room 101 (no linked bills/readings)
        val updatedA = repository.updateTenancy(
            landlordId = uid,
            tenancyId = tenancyA.tenancyId,
            newPropertyId = prop.propertyId,
            newUnitId = room101.unitId,
            moveInDate = "2026-10-05",
            monthlyRentPaise = 520_000L,
            electricityRatePaise = 1300L,
            initialMeterReading = 510L,
            depositAmountPaise = 0L,
            depositReceivedDate = null,
            notes = "Corrected to Room 101",
            reassignWithHistoryMode = false
        ).getOrThrow()
        assertEquals(room101.unitId, updatedA.unitId)
        assertEquals("2026-10-05", updatedA.moveInDate)
        assertEquals(520_000L, updatedA.monthlyRentPaise)
        assertEquals(1300L, updatedA.electricityRatePaise)
        assertEquals("Corrected to Room 101", updatedA.notes)
        assertEquals("VACANT", db.propertyUnitDao().getUnit(uid, room102.unitId)?.occupancyStatus)
        assertEquals("OCCUPIED", db.propertyUnitDao().getUnit(uid, room101.unitId)?.occupancyStatus)

        // 3. Safe delete succeeds when zero linked records exist -> unit becomes VACANT, tenant preserved
        val cleanDeleteRes = repository.deleteTenancySafely(uid, updatedA.tenancyId)
        assertTrue(cleanDeleteRes.isSuccess)
        assertEquals("VACANT", db.propertyUnitDao().getUnit(uid, room101.unitId)?.occupancyStatus)
        assertNotNull(db.tenantTenancyDao().getTenant(uid, tenantA.tenantId))

        // 4. Create new tenancy on Room 101 with reading & bill, plus occupy Room 103 with tenantB
        val tenancyA2 = repository.createTenancy(
            landlordId = uid,
            propertyId = prop.propertyId,
            unitId = room101.unitId,
            tenantId = tenantA.tenantId,
            moveInDate = "2026-10-01",
            monthlyRentPaise = 500_000L,
            electricityRatePaise = 1200L,
            initialMeterReading = 1000L,
            depositAmountPaise = 500_000L,
            depositReceivedDate = "2026-10-01"
        ).getOrThrow()
        repository.createTenancy(
            landlordId = uid,
            propertyId = prop.propertyId,
            unitId = room103.unitId,
            tenantId = tenantB.tenantId,
            moveInDate = "2026-10-01",
            monthlyRentPaise = 600_000L,
            electricityRatePaise = 1200L,
            initialMeterReading = 200L,
            depositAmountPaise = 0L,
            depositReceivedDate = null
        ).getOrThrow()

        repository.recordMeterReading(uid, prop.propertyId, room101.unitId, 1050L, "2026-11-01", null, false).getOrThrow()
        repository.generateIndividualBill(uid, tenancyA2.tenancyId, "2026-10").getOrThrow()

        // 5. Safe delete must be BLOCKED when bills/readings/deposits exist
        val blockedDelete = repository.deleteTenancySafely(uid, tenancyA2.tenancyId)
        assertTrue(blockedDelete.isFailure)

        // 6. Double occupancy prevention: cannot reassign tenantA to occupied Room 103
        val occupiedAttempt = repository.updateTenancy(
            landlordId = uid,
            tenancyId = tenancyA2.tenancyId,
            newPropertyId = prop.propertyId,
            newUnitId = room103.unitId,
            moveInDate = "2026-10-01",
            monthlyRentPaise = 600_000L,
            electricityRatePaise = 1200L,
            initialMeterReading = 1000L,
            depositAmountPaise = 500_000L,
            depositReceivedDate = "2026-10-01",
            notes = null,
            reassignWithHistoryMode = true
        )
        assertTrue(occupiedAttempt.isFailure)

        // 7. Reassigning with existing bills without history mode fails; with history mode succeeds safely
        val directReassignBlocked = repository.updateTenancy(
            landlordId = uid,
            tenancyId = tenancyA2.tenancyId,
            newPropertyId = prop.propertyId,
            newUnitId = room102.unitId,
            moveInDate = "2026-11-02",
            monthlyRentPaise = 550_000L,
            electricityRatePaise = 1200L,
            initialMeterReading = 0L,
            depositAmountPaise = 500_000L,
            depositReceivedDate = "2026-10-01",
            notes = "Reassign",
            reassignWithHistoryMode = false
        )
        assertTrue(directReassignBlocked.isFailure)

        val reassigned = repository.updateTenancy(
            landlordId = uid,
            tenancyId = tenancyA2.tenancyId,
            newPropertyId = prop.propertyId,
            newUnitId = room102.unitId,
            moveInDate = "2026-11-02",
            monthlyRentPaise = 550_000L,
            electricityRatePaise = 1200L,
            initialMeterReading = 0L,
            depositAmountPaise = 500_000L,
            depositReceivedDate = "2026-10-01",
            notes = "Moved from Room 101",
            reassignWithHistoryMode = true
        ).getOrThrow()
        assertEquals(room102.unitId, reassigned.unitId)
        assertEquals("ACTIVE", reassigned.tenancyStatus)
        assertEquals("VACANT", db.propertyUnitDao().getUnit(uid, room101.unitId)?.occupancyStatus)
        assertEquals("OCCUPIED", db.propertyUnitDao().getUnit(uid, room102.unitId)?.occupancyStatus)
        val closedOld = db.tenantTenancyDao().getTenancy(uid, tenancyA2.tenancyId)
        assertEquals("MOVED_OUT", closedOld?.tenancyStatus)

        // 8. Edit Move-out Date on past MOVED_OUT tenancy (invalid before move-in fails; valid succeeds)
        val badMoveOut = repository.updateTenancyMoveOutDate(uid, tenancyA2.tenancyId, "2026-09-15", "Invalid")
        assertTrue(badMoveOut.isFailure)

        val goodMoveOut = repository.updateTenancyMoveOutDate(uid, tenancyA2.tenancyId, "2026-11-01", "Corrected exit date").getOrThrow()
        assertEquals("2026-11-01", goodMoveOut.moveOutDate)
        assertEquals("Corrected exit date", goodMoveOut.notes)
    }
}
