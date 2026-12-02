const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const LANDLORD_A = "landlord_a_uid_001";
const LANDLORD_B = "landlord_b_uid_002";

const [emulatorHost, emulatorPortStr] = (
  process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085"
).split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

function pastDate(offsetMs = 5000) {
  return new Date(Date.now() - offsetMs);
}

before(async () => {
  const rules = fs.readFileSync("./firestore.rules", "utf8");
  testEnv = await initializeTestEnvironment({
    projectId: PROJECT_ID,
    firestore: {
      rules,
      host: emulatorHost,
      port: emulatorPort,
    },
  });
});

after(async () => {
  if (testEnv) {
    await testEnv.cleanup();
  }
});

beforeEach(async () => {
  if (testEnv) {
    await testEnv.clearFirestore();
  }
});

test("Unauthenticated users cannot read or write any RentBillBook collection", async () => {
  const unauth = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauth.collection("landlords").doc(LANDLORD_A).get());
  await assertFails(
    unauth.collection("landlords").doc(LANDLORD_A).collection("properties").get()
  );
  await assertFails(
    unauth
      .collection("landlords")
      .doc(LANDLORD_A)
      .collection("bills")
      .doc("bill_1")
      .get()
  );
  await assertFails(
    unauth.collection("landlords").doc(LANDLORD_A).set({
      landlordId: LANDLORD_A,
      fullName: "Attacker",
      email: "a@b.com",
      preferredLanguage: "en",
      accountStatus: "ACTIVE",
      createdAt: pastDate(),
      updatedAt: pastDate(),
    })
  );
});

test("Landlord A can create & update own profile; Landlord B is completely isolated", async () => {
  const aDb = testEnv.authenticatedContext(LANDLORD_A).firestore();
  const bDb = testEnv.authenticatedContext(LANDLORD_B).firestore();
  const ts = pastDate(10000);

  await assertSucceeds(
    aDb.collection("landlords").doc(LANDLORD_A).set({
      landlordId: LANDLORD_A,
      fullName: "Mangesh Hanumant",
      email: "mangesh@example.com",
      phone: "+91 9876543210",
      preferredLanguage: "en",
      accountStatus: "ACTIVE",
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Landlord B cannot read or update Landlord A's profile
  await assertFails(bDb.collection("landlords").doc(LANDLORD_A).get());
  await assertFails(
    bDb.collection("landlords").doc(LANDLORD_A).update({
      fullName: "Hijacked",
      updatedAt: pastDate(1000),
    })
  );

  // Landlord A cannot list all landlords
  await assertFails(aDb.collection("landlords").get());

  // Valid partial update by Landlord A
  await assertSucceeds(
    aDb.collection("landlords").doc(LANDLORD_A).update({
      preferredLanguage: "mr",
      updatedAt: pastDate(1000),
    })
  );

  // Reject ghost field / shadow update
  await assertFails(
    aDb.collection("landlords").doc(LANDLORD_A).update({
      isAdmin: true,
      updatedAt: pastDate(1000),
    })
  );

  // Reject future timestamp
  await assertFails(
    aDb.collection("landlords").doc(LANDLORD_A).update({
      fullName: "Future Test",
      updatedAt: new Date(Date.now() + 60000),
    })
  );
});

test("Property, Unit, Tenant, Tenancy CRUD and cross-landlord denial", async () => {
  const aDb = testEnv.authenticatedContext(LANDLORD_A).firestore();
  const bDb = testEnv.authenticatedContext(LANDLORD_B).firestore();
  const rootA = aDb.collection("landlords").doc(LANDLORD_A);
  const rootAFromB = bDb.collection("landlords").doc(LANDLORD_A);
  const ts = pastDate(10000);

  // Property
  await assertSucceeds(
    rootA.collection("properties").doc("prop_1").set({
      landlordId: LANDLORD_A,
      propertyName: "Shree Apartment",
      address: "Nagpur, Maharashtra",
      propertyType: "Residential Building",
      totalUnits: 10,
      floorCount: 3,
      active: true,
      createdAt: ts,
      updatedAt: ts,
    })
  );
  await assertSucceeds(rootA.collection("properties").get());
  await assertFails(rootAFromB.collection("properties").get());
  await assertFails(rootAFromB.collection("properties").doc("prop_1").get());

  // Reject invalid ID poisoning
  await assertFails(
    rootA.collection("properties").doc("bad id!@#").set({
      landlordId: LANDLORD_A,
      propertyName: "Bad",
      address: "Addr",
      propertyType: "Building",
      totalUnits: 1,
      active: true,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Unit
  await assertSucceeds(
    rootA.collection("units").doc("unit_101").set({
      landlordId: LANDLORD_A,
      propertyId: "prop_1",
      unitName: "Room 101",
      unitType: "ROOM",
      floor: "1st Floor",
      monthlyRentPaise: 400000,
      electricityRatePaise: 1200,
      meterApplicable: true,
      meterNumber: "MB123456",
      occupancyStatus: "VACANT",
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Tenant
  await assertSucceeds(
    rootA.collection("tenants").doc("tenant_1").set({
      landlordId: LANDLORD_A,
      fullName: "Mangesh Hanumant",
      mobileNumber: "+91 9823045123",
      tenantType: "INDIVIDUAL",
      memberCount: 1,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Tenancy
  await assertSucceeds(
    rootA.collection("tenancies").doc("tenancy_1").set({
      landlordId: LANDLORD_A,
      propertyId: "prop_1",
      unitId: "unit_101",
      tenantId: "tenant_1",
      moveInDate: "2025-11-01",
      monthlyRentPaise: 400000,
      electricityRatePaise: 1200,
      initialMeterReading: 1200,
      depositAmountPaise: 1000000,
      depositReceivedDate: "2025-11-01",
      tenancyStatus: "ACTIVE",
      notes: "Initial lease",
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Active tenancy supports editing details & safe unit reassignment by owner
  await assertSucceeds(
    rootA.collection("tenancies").doc("tenancy_1").update({
      unitId: "unit_102",
      moveInDate: "2025-11-02",
      notes: "Reassigned unit",
      updatedAt: pastDate(2000),
    })
  );

  // Move out transitions to MOVED_OUT state
  await assertSucceeds(
    rootA.collection("tenancies").doc("tenancy_1").update({
      tenancyStatus: "MOVED_OUT",
      moveOutDate: "2026-11-30",
      updatedAt: pastDate(1000),
    })
  );
  // Move-out date & notes correction on past tenancy is permitted
  await assertSucceeds(
    rootA.collection("tenancies").doc("tenancy_1").update({
      moveOutDate: "2026-12-01",
      notes: "Corrected move-out date",
      updatedAt: pastDate(700),
    })
  );
  // Altering financial terms after MOVED_OUT is rejected (terminal financial lock)
  await assertFails(
    rootA.collection("tenancies").doc("tenancy_1").update({
      monthlyRentPaise: 500000,
      updatedAt: pastDate(500),
    })
  );
  // Cross-landlord delete is denied; owner safe-delete of unlinked tenancy succeeds
  await assertFails(rootAFromB.collection("tenancies").doc("tenancy_1").delete());
  await assertSucceeds(rootA.collection("tenancies").doc("tenancy_1").delete());
});

test("MeterReading, Bill, Payment, Allocation, Receipt & AuditLog financial integrity", async () => {
  const aDb = testEnv.authenticatedContext(LANDLORD_A).firestore();
  const rootA = aDb.collection("landlords").doc(LANDLORD_A);
  const ts = pastDate(10000);

  // Reject meter reading with current < previous when NORMAL
  await assertFails(
    rootA.collection("meterReadings").doc("read_bad").set({
      landlordId: LANDLORD_A,
      propertyId: "prop_1",
      unitId: "unit_101",
      tenancyId: "tenancy_1",
      previousReading: 1200,
      currentReading: 1100,
      unitsConsumed: 0,
      ratePaise: 1200,
      electricityAmountPaise: 0,
      readingDate: "2026-11-01",
      correctionStatus: "NORMAL",
      createdAt: ts,
    })
  );

  // Reject meter reading with mismatched electricityAmountPaise
  await assertFails(
    rootA.collection("meterReadings").doc("read_tampered").set({
      landlordId: LANDLORD_A,
      propertyId: "prop_1",
      unitId: "unit_101",
      tenancyId: "tenancy_1",
      previousReading: 1200,
      currentReading: 1240,
      unitsConsumed: 40,
      ratePaise: 1200,
      electricityAmountPaise: 99999,
      readingDate: "2026-11-01",
      correctionStatus: "NORMAL",
      createdAt: ts,
    })
  );

  // Valid meter reading: 40 units * 1200 paise = 48000 paise (Rs 480)
  await assertSucceeds(
    rootA.collection("meterReadings").doc("read_1").set({
      landlordId: LANDLORD_A,
      propertyId: "prop_1",
      unitId: "unit_101",
      tenancyId: "tenancy_1",
      previousReading: 1200,
      currentReading: 1240,
      unitsConsumed: 40,
      ratePaise: 1200,
      electricityAmountPaise: 48000,
      readingDate: "2026-11-01",
      correctionStatus: "NORMAL",
      createdAt: ts,
    })
  );

  // Valid Bill: Rs 4000 rent + Rs 480 elec = Rs 4480 (448000 paise)
  await assertSucceeds(
    rootA.collection("bills").doc("bill_1").set({
      landlordId: LANDLORD_A,
      billNumber: "RBB-2026-0001",
      propertyId: "prop_1",
      unitId: "unit_101",
      tenantId: "tenant_1",
      tenancyId: "tenancy_1",
      billingPeriodStart: "2026-11-01",
      billingPeriodEnd: "2026-11-30",
      billDate: "2026-11-01",
      rentAmountPaise: 400000,
      electricityAmountPaise: 48000,
      previousOutstandingPaise: 0,
      totalCurrentChargesPaise: 448000,
      totalPayablePaise: 448000,
      totalPaidPaise: 0,
      remainingAmountPaise: 448000,
      status: "NOT_PAID",
      correctionVersion: 1,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Reject tampered bill total
  await assertFails(
    rootA.collection("bills").doc("bill_bad").set({
      landlordId: LANDLORD_A,
      billNumber: "RBB-2026-0002",
      propertyId: "prop_1",
      unitId: "unit_101",
      tenantId: "tenant_1",
      tenancyId: "tenancy_1",
      billingPeriodStart: "2026-12-01",
      billingPeriodEnd: "2026-12-31",
      billDate: "2026-12-01",
      rentAmountPaise: 400000,
      electricityAmountPaise: 48000,
      previousOutstandingPaise: 0,
      totalCurrentChargesPaise: 448000,
      totalPayablePaise: 100000, // Tampered!
      totalPaidPaise: 0,
      remainingAmountPaise: 100000,
      status: "NOT_PAID",
      correctionVersion: 1,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Apply partial payment of Rs 4400 (440000 paise) -> remaining 8000 paise
  await assertSucceeds(
    rootA.collection("bills").doc("bill_1").update({
      totalPaidPaise: 440000,
      remainingAmountPaise: 8000,
      status: "PARTIALLY_PAID",
      updatedAt: pastDate(2000),
    })
  );

  // Reject silent modification of rent once payment exists
  await assertFails(
    rootA.collection("bills").doc("bill_1").update({
      rentAmountPaise: 300000,
      totalCurrentChargesPaise: 348000,
      totalPayablePaise: 348000,
      remainingAmountPaise: 0,
      correctionVersion: 2,
      updatedAt: pastDate(1000),
    })
  );

  // Reject bill deletion
  await assertFails(rootA.collection("bills").doc("bill_1").delete());

  // Payment creation & immutability
  await assertSucceeds(
    rootA.collection("payments").doc("pay_1").set({
      landlordId: LANDLORD_A,
      paymentNumber: "PAY-2026-0001",
      tenantId: "tenant_1",
      unitId: "unit_101",
      billId: "bill_1",
      amountPaise: 440000,
      paymentMethod: "UPI",
      paymentDate: "2026-11-05",
      recordedAt: "2026-11-05T11:24:00Z",
      transactionReference: "UPI432198765432",
      syncStatus: "SYNCED",
      paymentStatus: "ACCEPTED",
      idempotencyKey: "idem_pay_0001",
      createdAt: ts,
      updatedAt: ts,
    })
  );
  // Cannot alter payment amount or delete payment
  await assertFails(
    rootA.collection("payments").doc("pay_1").update({
      amountPaise: 100000,
      updatedAt: pastDate(1000),
    })
  );
  await assertFails(rootA.collection("payments").doc("pay_1").delete());

  // PaymentAllocation is append-only
  await assertSucceeds(
    rootA.collection("paymentAllocations").doc("alloc_1").set({
      landlordId: LANDLORD_A,
      paymentId: "pay_1",
      originalBillId: "bill_1",
      allocatedAmountPaise: 440000,
      createdAt: ts,
    })
  );
  await assertFails(
    rootA.collection("paymentAllocations").doc("alloc_1").delete()
  );

  // Receipt, Deposit, Document, Notification, AuditLog, Device
  await assertSucceeds(
    rootA.collection("receipts").doc("rcp_1").set({
      landlordId: LANDLORD_A,
      receiptNumber: "RBR-2026-0001",
      paymentId: "pay_1",
      tenantId: "tenant_1",
      billId: "bill_1",
      amountPaise: 440000,
      receiptDate: "2026-11-05",
      status: "ISSUED",
      createdAt: ts,
      updatedAt: ts,
    })
  );
  await assertSucceeds(
    rootA.collection("deposits").doc("dep_1").set({
      landlordId: LANDLORD_A,
      tenancyId: "tenancy_1",
      tenantId: "tenant_1",
      unitId: "unit_101",
      depositAmountPaise: 1000000,
      receivedDate: "2025-11-01",
      refundAmountPaise: 0,
      status: "ACTIVE",
      createdAt: ts,
      updatedAt: ts,
    })
  );
  await assertSucceeds(
    rootA.collection("documents").doc("doc_1").set({
      landlordId: LANDLORD_A,
      tenantId: "tenant_1",
      documentType: "ID_PROOF",
      fileName: "aadhaar.pdf",
      storagePath: `landlords/${LANDLORD_A}/tenant-documents/aadhaar.pdf`,
      mimeType: "application/pdf",
      fileSize: 204800,
      uploadStatus: "UPLOADED",
      createdAt: ts,
    })
  );
  await assertSucceeds(
    rootA.collection("notifications").doc("notif_1").set({
      landlordId: LANDLORD_A,
      title: "Payment Received",
      message: "Rs 4,400 received from Mangesh Hanumant",
      notificationType: "PAYMENT_RECEIVED",
      relatedEntityId: "pay_1",
      read: false,
      createdAt: ts,
    })
  );
  await assertSucceeds(
    rootA.collection("auditLogs").doc("audit_1").set({
      landlordId: LANDLORD_A,
      entityType: "PAYMENT",
      entityId: "pay_1",
      actionType: "CREATE",
      newValues: "{\"amountPaise\":440000}",
      performedBy: LANDLORD_A,
      deviceId: "dev_android_1",
      createdAt: ts,
    })
  );
  await assertFails(rootA.collection("auditLogs").doc("audit_1").delete());
  await assertSucceeds(
    rootA.collection("devices").doc("dev_android_1").set({
      landlordId: LANDLORD_A,
      deviceName: "Pixel 9",
      platform: "ANDROID",
      status: "ACTIVE",
      createdAt: ts,
      updatedAt: ts,
    })
  );
});

test("TenancyReminder sync rules, slot limits, reminder notifications, and cross-landlord isolation", async () => {
  const aDb = testEnv.authenticatedContext(LANDLORD_A).firestore();
  const bDb = testEnv.authenticatedContext(LANDLORD_B).firestore();
  const rootA = aDb.collection("landlords").doc(LANDLORD_A);
  const rootAFromB = bDb.collection("landlords").doc(LANDLORD_A);
  const ts = pastDate(10000);

  // Create valid reminder cycle state
  await assertSucceeds(
    rootA.collection("tenancyReminders").doc("rem_tenancy_1_2026_09").set({
      landlordId: LANDLORD_A,
      tenancyId: "tenancy_1",
      propertyId: "prop_1",
      unitId: "unit_101",
      tenantId: "tenant_1",
      cycleKey: "2026-09",
      billingPeriodStart: "2026-08-12",
      billingPeriodEnd: "2026-09-11",
      dueDate: "2026-09-12",
      stage: "READING_PENDING",
      readingCompleted: false,
      billCompleted: false,
      lastNotifiedSlotKey: "2026-09-12_11",
      lastNotifiedDate: "2026-09-12",
      dailySentCount: 1,
      lastNotifiedDeviceId: "dev_android_1",
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Cross-landlord read/write denied
  await assertFails(rootAFromB.collection("tenancyReminders").get());
  await assertFails(rootAFromB.collection("tenancyReminders").doc("rem_tenancy_1_2026_09").get());
  await assertFails(
    rootAFromB.collection("tenancyReminders").doc("rem_tenancy_1_2026_09").update({
      stage: "CANCELLED",
      updatedAt: pastDate(1000),
    })
  );

  // Valid transition to BILL_PENDING after reading recorded
  await assertSucceeds(
    rootA.collection("tenancyReminders").doc("rem_tenancy_1_2026_09").update({
      stage: "BILL_PENDING",
      readingCompleted: true,
      readingId: "read_1",
      lastNotifiedSlotKey: "2026-09-12_17",
      dailySentCount: 2,
      updatedAt: pastDate(2000),
    })
  );

  // Reject dailySentCount > 2
  await assertFails(
    rootA.collection("tenancyReminders").doc("rem_tenancy_1_2026_09").update({
      dailySentCount: 3,
      updatedAt: pastDate(1500),
    })
  );

  // Valid transition to COMPLETED after bill generated
  await assertSucceeds(
    rootA.collection("tenancyReminders").doc("rem_tenancy_1_2026_09").update({
      stage: "COMPLETED",
      billCompleted: true,
      billId: "bill_1",
      updatedAt: pastDate(1000),
    })
  );

  // Valid READING_REMINDER & BILL_REMINDER notifications
  await assertSucceeds(
    rootA.collection("notifications").doc("notif_rem_1").set({
      landlordId: LANDLORD_A,
      title: "Electricity Reading Reminder — Room 101",
      message: "Please record September reading for Room 101.",
      notificationType: "READING_REMINDER",
      relatedEntityId: "rem_tenancy_1_2026_09",
      read: false,
      createdAt: ts,
    })
  );
  await assertSucceeds(
    rootA.collection("notifications").doc("notif_rem_2").set({
      landlordId: LANDLORD_A,
      title: "Bill Ready to Generate",
      message: "Electricity reading recorded for Room 101. Please generate the Aug-Sep bill.",
      notificationType: "BILL_REMINDER",
      relatedEntityId: "rem_tenancy_1_2026_09",
      relatedEntityType: "REMINDER",
      propertyId: "prop_1",
      tenancyId: "tenancy_1",
      billingPeriod: "2026-08",
      read: false,
      resolved: false,
      createdAt: ts,
    })
  );
  await assertSucceeds(
    rootA.collection("notifications").doc("notif_due_1").set({
      landlordId: LANDLORD_A,
      title: "Pending Payment Reminder",
      message: "Mangesh (Room 101) has an outstanding balance of ₹2,600.",
      notificationType: "PENDING_PAYMENT_REMINDER",
      relatedEntityId: "bill_1",
      relatedEntityType: "BILL",
      billId: "bill_1",
      read: false,
      resolved: false,
      createdAt: ts,
    })
  );
  await assertSucceeds(
    rootA.collection("notifications").doc("notif_due_1").update({
      read: true,
      resolved: true,
    })
  );
  // Prohibited legacy notification types must be rejected
  await assertFails(
    rootA.collection("notifications").doc("notif_prohibited").set({
      landlordId: LANDLORD_A,
      title: "New Tenant Added",
      message: "Not allowed",
      notificationType: "NEW_TENANT",
      relatedEntityId: "ten_1",
      read: false,
      createdAt: ts,
    })
  );

  // Owner can delete obsolete reminder
  await assertSucceeds(rootA.collection("tenancyReminders").doc("rem_tenancy_1_2026_09").delete());
});

test("BACHELORS/OFFICIALS tenant types, depositStatus PAID/UNPAID, unbilled reading edit/delete, unpaid bill delete, and CLEARING data wipe", async () => {
  const aDb = testEnv.authenticatedContext(LANDLORD_A).firestore();
  const bDb = testEnv.authenticatedContext(LANDLORD_B).firestore();
  const rootA = aDb.collection("landlords").doc(LANDLORD_A);
  const rootAFromB = bDb.collection("landlords").doc(LANDLORD_A);
  const ts = pastDate(10000);

  // Landlord profile needed for CLEARING check later
  await assertSucceeds(
    rootA.set({
      landlordId: LANDLORD_A,
      fullName: "Mangesh Hanumant",
      email: "mangesh@example.com",
      preferredLanguage: "en",
      accountStatus: "ACTIVE",
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // 1. New TenantType values: BACHELORS and OFFICIALS
  await assertSucceeds(
    rootA.collection("tenants").doc("tenant_bach").set({
      landlordId: LANDLORD_A,
      fullName: "Rohan & Friends",
      mobileNumber: "9876543210",
      tenantType: "BACHELORS",
      memberCount: 3,
      createdAt: ts,
      updatedAt: ts,
    })
  );
  await assertSucceeds(
    rootA.collection("tenants").doc("tenant_off").set({
      landlordId: LANDLORD_A,
      fullName: "Deshmukh Sir",
      mobileNumber: "9876543211",
      tenantType: "OFFICIALS",
      memberCount: 1,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // 2. Tenancy with UNPAID vs PAID depositStatus
  await assertSucceeds(
    rootA.collection("tenancies").doc("tenancy_unpaid_dep").set({
      landlordId: LANDLORD_A,
      propertyId: "prop_1",
      unitId: "unit_101",
      tenantId: "tenant_bach",
      moveInDate: "2026-07-15",
      monthlyRentPaise: 600000,
      electricityRatePaise: 1200,
      initialMeterReading: 1000,
      depositAmountPaise: 0,
      depositStatus: "UNPAID",
      tenancyStatus: "ACTIVE",
      createdAt: ts,
      updatedAt: ts,
    })
  );
  await assertSucceeds(
    rootA.collection("tenancies").doc("tenancy_unpaid_dep").update({
      depositAmountPaise: 1000000,
      depositReceivedDate: "2026-07-15",
      depositStatus: "PAID",
      updatedAt: pastDate(4000),
    })
  );
  await assertFails(
    rootA.collection("tenancies").doc("tenancy_unpaid_dep").update({
      depositStatus: "UNKNOWN_STATE",
      updatedAt: pastDate(3000),
    })
  );

  // 3. Unbilled MeterReading can be edited & deleted; billed reading cannot
  await assertSucceeds(
    rootA.collection("meterReadings").doc("read_unbilled").set({
      landlordId: LANDLORD_A,
      propertyId: "prop_1",
      unitId: "unit_101",
      tenancyId: "tenancy_unpaid_dep",
      previousReading: 1000,
      currentReading: 1050,
      unitsConsumed: 50,
      ratePaise: 1200,
      electricityAmountPaise: 60000,
      readingDate: "2026-08-15",
      billingPeriodStart: "2026-07-15",
      billingPeriodEnd: "2026-08-14",
      correctionStatus: "NORMAL",
      createdAt: ts,
    })
  );
  await assertSucceeds(
    rootA.collection("meterReadings").doc("read_unbilled").update({
      currentReading: 1060,
      unitsConsumed: 60,
      electricityAmountPaise: 72000,
      correctionStatus: "CORRECTED",
    })
  );
  await assertSucceeds(rootA.collection("meterReadings").doc("read_unbilled").delete());

  // Re-create & link to an unpaid bill
  await assertSucceeds(
    rootA.collection("meterReadings").doc("read_linked").set({
      landlordId: LANDLORD_A,
      propertyId: "prop_1",
      unitId: "unit_101",
      tenancyId: "tenancy_unpaid_dep",
      previousReading: 1000,
      currentReading: 1050,
      unitsConsumed: 50,
      ratePaise: 1200,
      electricityAmountPaise: 60000,
      readingDate: "2026-08-15",
      billingPeriodStart: "2026-07-15",
      billingPeriodEnd: "2026-08-14",
      billId: "bill_unpaid_1",
      correctionStatus: "NORMAL",
      createdAt: ts,
    })
  );
  // Billed reading edit & delete blocked while billId != null
  await assertFails(
    rootA.collection("meterReadings").doc("read_linked").update({
      currentReading: 1070,
      unitsConsumed: 70,
      electricityAmountPaise: 84000,
      correctionStatus: "CORRECTED",
    })
  );
  await assertFails(rootA.collection("meterReadings").doc("read_linked").delete());

  // 4. Unpaid bill can be deleted (and lineItems deleted); paid bill cannot
  await assertSucceeds(
    rootA.collection("bills").doc("bill_unpaid_1").set({
      landlordId: LANDLORD_A,
      billNumber: "RBB-2026-0101",
      propertyId: "prop_1",
      unitId: "unit_101",
      tenantId: "tenant_bach",
      tenancyId: "tenancy_unpaid_dep",
      billingPeriodStart: "2026-07-15",
      billingPeriodEnd: "2026-08-14",
      billDate: "2026-08-15",
      rentAmountPaise: 600000,
      electricityAmountPaise: 60000,
      previousOutstandingPaise: 0,
      totalCurrentChargesPaise: 660000,
      totalPayablePaise: 660000,
      totalPaidPaise: 0,
      remainingAmountPaise: 660000,
      status: "NOT_PAID",
      correctionVersion: 1,
      createdAt: ts,
      updatedAt: ts,
    })
  );
  await assertSucceeds(rootA.collection("bills").doc("bill_unpaid_1").delete());

  // Paid bill + payment + audit log blocked during ACTIVE, allowed during CLEARING
  await assertSucceeds(
    rootA.collection("bills").doc("bill_paid_1").set({
      landlordId: LANDLORD_A,
      billNumber: "RBB-2026-0102",
      propertyId: "prop_1",
      unitId: "unit_101",
      tenantId: "tenant_bach",
      tenancyId: "tenancy_unpaid_dep",
      billingPeriodStart: "2026-08-15",
      billingPeriodEnd: "2026-09-14",
      billDate: "2026-09-15",
      rentAmountPaise: 600000,
      electricityAmountPaise: 0,
      previousOutstandingPaise: 0,
      totalCurrentChargesPaise: 600000,
      totalPayablePaise: 600000,
      totalPaidPaise: 600000,
      remainingAmountPaise: 0,
      status: "PAID",
      correctionVersion: 1,
      createdAt: ts,
      updatedAt: ts,
    })
  );
  await assertSucceeds(
    rootA.collection("payments").doc("pay_clear_1").set({
      landlordId: LANDLORD_A,
      paymentNumber: "PAY-2026-0102",
      tenantId: "tenant_bach",
      unitId: "unit_101",
      billId: "bill_paid_1",
      amountPaise: 600000,
      paymentMethod: "CASH",
      paymentDate: "2026-09-16",
      recordedAt: "2026-09-16T10:00:00Z",
      syncStatus: "SYNCED",
      paymentStatus: "ACCEPTED",
      idempotencyKey: "idem_clear_1",
      createdAt: ts,
      updatedAt: ts,
    })
  );
  await assertFails(rootA.collection("bills").doc("bill_paid_1").delete());
  await assertFails(rootA.collection("payments").doc("pay_clear_1").delete());

  // Transition landlord to CLEARING mode -> owner can wipe protected records; Landlord B still denied
  await assertSucceeds(
    rootA.update({
      accountStatus: "CLEARING",
      updatedAt: pastDate(2000),
    })
  );
  await assertFails(rootAFromB.collection("bills").doc("bill_paid_1").delete());
  await assertFails(rootAFromB.collection("payments").doc("pay_clear_1").delete());
  await assertSucceeds(rootA.collection("bills").doc("bill_paid_1").delete());
  await assertSucceeds(rootA.collection("payments").doc("pay_clear_1").delete());
  await assertSucceeds(rootA.collection("meterReadings").doc("read_linked").delete());

  // Restore ACTIVE status
  await assertSucceeds(
    rootA.update({
      accountStatus: "ACTIVE",
      updatedAt: pastDate(1000),
    })
  );
});


