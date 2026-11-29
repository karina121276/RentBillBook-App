import * as admin from "firebase-admin";
import { onCall, HttpsError, CallableRequest } from "firebase-functions/v2/https";

admin.initializeApp();

const DATABASE_ID =
  process.env.FIRESTORE_DATABASE_ID ||
  "ai-studio-android-rentbill-58cfe820-0f55-4544-941b-11354e825508";

const db = admin.firestore();
db.settings({ databaseId: DATABASE_ID });

function requireUid(req: CallableRequest): string {
  if (!req.auth?.uid) {
    throw new HttpsError("unauthenticated", "Authentication required.");
  }
  return req.auth.uid;
}

function landlordRoot(uid: string) {
  return db.collection("landlords").doc(uid);
}

async function nextSequence(
  tx: admin.firestore.Transaction,
  uid: string,
  prefix: "RBB" | "RBR"
): Promise<string> {
  const year = new Date().getUTCFullYear();
  const counterRef = landlordRoot(uid).collection("counters").doc(`${prefix}_${year}`);
  const snap = await tx.get(counterRef);
  const nextVal = ((snap.data()?.seq as number) || 0) + 1;
  tx.set(counterRef, { seq: nextVal, updatedAt: admin.firestore.FieldValue.serverTimestamp() }, { merge: true });
  return `${prefix}-${year}-${String(nextVal).padStart(4, "0")}`;
}

async function writeAudit(
  tx: admin.firestore.Transaction,
  uid: string,
  entityType: string,
  entityId: string,
  actionType: string,
  previousValues: Record<string, unknown> | null,
  newValues: Record<string, unknown>,
  deviceId = "cloud_function"
) {
  const ref = landlordRoot(uid).collection("auditLogs").doc();
  tx.set(ref, {
    auditId: ref.id,
    landlordId: uid,
    entityType,
    entityId,
    actionType,
    previousValues: previousValues ? JSON.stringify(previousValues) : null,
    newValues: JSON.stringify(newValues),
    performedBy: uid,
    deviceId,
    createdAt: admin.firestore.FieldValue.serverTimestamp(),
  });
}

// 1. registerDevice
export const registerDevice = onCall(async (req) => {
  const uid = requireUid(req);
  const { deviceId, deviceName, platform = "ANDROID" } = req.data || {};
  if (!deviceId || !deviceName) throw new HttpsError("invalid-argument", "deviceId and deviceName required.");
  const ref = landlordRoot(uid).collection("devices").doc(deviceId);
  await ref.set(
    {
      deviceId,
      landlordId: uid,
      deviceName,
      platform,
      status: "ACTIVE",
      lastActiveAt: admin.firestore.FieldValue.serverTimestamp(),
      lastSuccessfulSyncAt: admin.firestore.FieldValue.serverTimestamp(),
      registeredAt: admin.firestore.FieldValue.serverTimestamp(),
    },
    { merge: true }
  );
  return { ok: true, deviceId };
});

// 2. revokeDevice
export const revokeDevice = onCall(async (req) => {
  const uid = requireUid(req);
  const { deviceId } = req.data || {};
  if (!deviceId) throw new HttpsError("invalid-argument", "deviceId required.");
  await landlordRoot(uid).collection("devices").doc(deviceId).update({
    status: "REVOKED",
    lastActiveAt: admin.firestore.FieldValue.serverTimestamp(),
  });
  return { ok: true, deviceId, status: "REVOKED" };
});

// 3. createProperty
export const createProperty = onCall(async (req) => {
  const uid = requireUid(req);
  const data = req.data || {};
  if (!data.propertyName || !data.address || !(data.totalUnits > 0)) {
    throw new HttpsError("invalid-argument", "Invalid property fields.");
  }
  const ref = landlordRoot(uid).collection("properties").doc(data.propertyId || undefined);
  await ref.set({
    propertyId: ref.id,
    landlordId: uid,
    propertyName: String(data.propertyName).trim(),
    address: String(data.address).trim(),
    propertyType: String(data.propertyType || "Residential"),
    totalUnits: Number(data.totalUnits),
    floorCount: data.floorCount ?? null,
    notes: data.notes ?? null,
    isActive: true,
    createdAt: admin.firestore.FieldValue.serverTimestamp(),
    updatedAt: admin.firestore.FieldValue.serverTimestamp(),
  });
  return { propertyId: ref.id };
});

// 4. createUnit
export const createUnit = onCall(async (req) => {
  const uid = requireUid(req);
  const data = req.data || {};
  if (!data.propertyId || !data.unitName || !(data.monthlyRentPaise > 0)) {
    throw new HttpsError("invalid-argument", "Invalid unit fields.");
  }
  const ref = landlordRoot(uid).collection("units").doc(data.unitId || undefined);
  await ref.set({
    unitId: ref.id,
    landlordId: uid,
    propertyId: data.propertyId,
    unitName: String(data.unitName).trim(),
    unitType: data.unitType || "ROOM",
    floor: data.floor ?? null,
    monthlyRentPaise: Number(data.monthlyRentPaise),
    electricityRatePaise: Number(data.electricityRatePaise || 0),
    meterApplicable: data.meterApplicable !== false,
    meterNumber: data.meterNumber ?? null,
    occupancyStatus: "VACANT",
    notes: data.notes ?? null,
    createdAt: admin.firestore.FieldValue.serverTimestamp(),
    updatedAt: admin.firestore.FieldValue.serverTimestamp(),
  });
  return { unitId: ref.id };
});

// 5. createTenant
export const createTenant = onCall(async (req) => {
  const uid = requireUid(req);
  const data = req.data || {};
  if (!data.fullName || !data.mobileNumber) {
    throw new HttpsError("invalid-argument", "fullName and mobileNumber required.");
  }
  const ref = landlordRoot(uid).collection("tenants").doc(data.tenantId || undefined);
  await ref.set({
    tenantId: ref.id,
    landlordId: uid,
    fullName: String(data.fullName).trim(),
    mobileNumber: String(data.mobileNumber).trim(),
    tenantType: data.tenantType || "INDIVIDUAL",
    memberCount: Number(data.memberCount || 1),
    notes: data.notes ?? null,
    createdAt: admin.firestore.FieldValue.serverTimestamp(),
    updatedAt: admin.firestore.FieldValue.serverTimestamp(),
  });
  return { tenantId: ref.id };
});

// 6. createTenancy (transactional: enforces 1 active tenancy per unit + optional deposit)
export const createTenancy = onCall(async (req) => {
  const uid = requireUid(req);
  const data = req.data || {};
  return db.runTransaction(async (tx) => {
    const unitRef = landlordRoot(uid).collection("units").doc(data.unitId);
    const unitSnap = await tx.get(unitRef);
    if (!unitSnap.exists) throw new HttpsError("not-found", "Unit not found.");
    if (unitSnap.data()?.occupancyStatus === "OCCUPIED") {
      throw new HttpsError("failed-precondition", "Unit already has an active tenant.");
    }
    const tenancyRef = landlordRoot(uid).collection("tenancies").doc(data.tenancyId || undefined);
    tx.set(tenancyRef, {
      tenancyId: tenancyRef.id,
      landlordId: uid,
      propertyId: data.propertyId,
      unitId: data.unitId,
      tenantId: data.tenantId,
      moveInDate: data.moveInDate,
      monthlyRentPaise: Number(data.monthlyRentPaise),
      electricityRatePaise: Number(data.electricityRatePaise || 0),
      initialMeterReading: Number(data.initialMeterReading || 0),
      depositAmountPaise: Number(data.depositAmountPaise || 0),
      depositReceivedDate: data.depositReceivedDate ?? null,
      tenancyStatus: "ACTIVE",
      notes: data.notes ?? null,
      createdAt: admin.firestore.FieldValue.serverTimestamp(),
      updatedAt: admin.firestore.FieldValue.serverTimestamp(),
    });
    tx.update(unitRef, {
      occupancyStatus: "OCCUPIED",
      updatedAt: admin.firestore.FieldValue.serverTimestamp(),
    });
    if (Number(data.depositAmountPaise || 0) > 0) {
      const depRef = landlordRoot(uid).collection("deposits").doc();
      tx.set(depRef, {
        depositId: depRef.id,
        landlordId: uid,
        tenancyId: tenancyRef.id,
        tenantId: data.tenantId,
        unitId: data.unitId,
        depositAmountPaise: Number(data.depositAmountPaise),
        receivedDate: data.depositReceivedDate || data.moveInDate,
        refundAmountPaise: 0,
        status: "ACTIVE",
        createdAt: admin.firestore.FieldValue.serverTimestamp(),
        updatedAt: admin.firestore.FieldValue.serverTimestamp(),
      });
    }
    return { tenancyId: tenancyRef.id };
  });
});

// 7. completeMoveOut
export const completeMoveOut = onCall(async (req) => {
  const uid = requireUid(req);
  const { tenancyId, moveOutDate, refundAmountPaise = 0, refundDate } = req.data || {};
  return db.runTransaction(async (tx) => {
    const tcyRef = landlordRoot(uid).collection("tenancies").doc(tenancyId);
    const tcySnap = await tx.get(tcyRef);
    if (!tcySnap.exists || tcySnap.data()?.tenancyStatus !== "ACTIVE") {
      throw new HttpsError("failed-precondition", "Tenancy is not active.");
    }
    const tcy = tcySnap.data()!;
    tx.update(tcyRef, {
      tenancyStatus: "MOVED_OUT",
      moveOutDate,
      updatedAt: admin.firestore.FieldValue.serverTimestamp(),
    });
    tx.update(landlordRoot(uid).collection("units").doc(tcy.unitId), {
      occupancyStatus: "VACANT",
      updatedAt: admin.firestore.FieldValue.serverTimestamp(),
    });
    const depQuery = await landlordRoot(uid).collection("deposits").where("tenancyId", "==", tenancyId).limit(1).get();
    if (!depQuery.empty && refundAmountPaise > 0) {
      const depDoc = depQuery.docs[0];
      const orig = Number(depDoc.data().depositAmountPaise || 0);
      const status = refundAmountPaise >= orig ? "REFUNDED" : "PARTIALLY_REFUNDED";
      tx.update(depDoc.ref, {
        refundAmountPaise: Number(refundAmountPaise),
        refundDate: refundDate || moveOutDate,
        status,
        updatedAt: admin.firestore.FieldValue.serverTimestamp(),
      });
    }
    await writeAudit(tx, uid, "TENANCY", tenancyId, "MOVE_OUT", { tenancyStatus: "ACTIVE" }, { tenancyStatus: "MOVED_OUT", moveOutDate });
    return { ok: true };
  });
});

// 7b. updateTenancy (edit details, safe unit reassignment, or move-out date correction)
export const updateTenancy = onCall(async (req) => {
  const uid = requireUid(req);
  const d = req.data || {};
  if (!d.tenancyId) throw new HttpsError("invalid-argument", "tenancyId is required.");
  return db.runTransaction(async (tx) => {
    const tcyRef = landlordRoot(uid).collection("tenancies").doc(d.tenancyId);
    const tcySnap = await tx.get(tcyRef);
    if (!tcySnap.exists) throw new HttpsError("not-found", "Tenancy not found.");
    const existing = tcySnap.data()!;
    const nowTs = admin.firestore.FieldValue.serverTimestamp();

    if (existing.tenancyStatus === "MOVED_OUT") {
      if (!d.moveOutDate) throw new HttpsError("invalid-argument", "moveOutDate required.");
      tx.update(tcyRef, {
        moveOutDate: d.moveOutDate,
        notes: d.notes ?? existing.notes ?? null,
        updatedAt: nowTs,
      });
      await writeAudit(tx, uid, "TENANCY", d.tenancyId, "UPDATE_MOVEOUT_DATE", { moveOutDate: existing.moveOutDate }, { moveOutDate: d.moveOutDate });
      return { ok: true, tenancyId: d.tenancyId };
    }

    const newUnitId = d.unitId || existing.unitId;
    const newPropertyId = d.propertyId || existing.propertyId;
    if (newUnitId !== existing.unitId) {
      const targetUnitRef = landlordRoot(uid).collection("units").doc(newUnitId);
      const targetUnitSnap = await tx.get(targetUnitRef);
      if (!targetUnitSnap.exists) throw new HttpsError("not-found", "Target unit not found.");
      if (targetUnitSnap.data()?.occupancyStatus === "OCCUPIED") {
        throw new HttpsError("failed-precondition", "Target unit already has an active tenancy.");
      }
      tx.update(landlordRoot(uid).collection("units").doc(existing.unitId), { occupancyStatus: "VACANT", updatedAt: nowTs });
      tx.update(targetUnitRef, { occupancyStatus: "OCCUPIED", updatedAt: nowTs });
    }
    tx.update(tcyRef, {
      propertyId: newPropertyId,
      unitId: newUnitId,
      moveInDate: d.moveInDate || existing.moveInDate,
      monthlyRentPaise: d.monthlyRentPaise !== undefined ? Number(d.monthlyRentPaise) : existing.monthlyRentPaise,
      electricityRatePaise: d.electricityRatePaise !== undefined ? Number(d.electricityRatePaise) : existing.electricityRatePaise,
      initialMeterReading: d.initialMeterReading !== undefined ? Number(d.initialMeterReading) : existing.initialMeterReading,
      depositAmountPaise: d.depositAmountPaise !== undefined ? Number(d.depositAmountPaise) : existing.depositAmountPaise,
      depositReceivedDate: d.depositReceivedDate ?? existing.depositReceivedDate ?? null,
      notes: d.notes !== undefined ? d.notes : (existing.notes ?? null),
      updatedAt: nowTs,
    });
    await writeAudit(tx, uid, "TENANCY", d.tenancyId, "UPDATE", { unitId: existing.unitId, moveInDate: existing.moveInDate }, { unitId: newUnitId, moveInDate: d.moveInDate || existing.moveInDate });
    return { ok: true, tenancyId: d.tenancyId };
  });
});

// 7c. deleteTenancySafely (blocks deletion if bills, meter readings, or deposits exist)
export const deleteTenancySafely = onCall(async (req) => {
  const uid = requireUid(req);
  const { tenancyId } = req.data || {};
  if (!tenancyId) throw new HttpsError("invalid-argument", "tenancyId is required.");
  const [billsSnap, readingsSnap, depsSnap] = await Promise.all([
    landlordRoot(uid).collection("bills").where("tenancyId", "==", tenancyId).limit(1).get(),
    landlordRoot(uid).collection("meterReadings").where("tenancyId", "==", tenancyId).limit(1).get(),
    landlordRoot(uid).collection("deposits").where("tenancyId", "==", tenancyId).limit(1).get(),
  ]);
  if (!billsSnap.empty || !readingsSnap.empty || !depsSnap.empty) {
    throw new HttpsError("failed-precondition", "Cannot permanently delete tenancy with linked bills, meter readings, or deposits. Use Move-out / Close instead.");
  }
  return db.runTransaction(async (tx) => {
    const tcyRef = landlordRoot(uid).collection("tenancies").doc(tenancyId);
    const tcySnap = await tx.get(tcyRef);
    if (!tcySnap.exists) throw new HttpsError("not-found", "Tenancy not found.");
    const tcy = tcySnap.data()!;
    tx.delete(tcyRef);
    if (tcy.tenancyStatus === "ACTIVE" && tcy.unitId) {
      tx.update(landlordRoot(uid).collection("units").doc(tcy.unitId), {
        occupancyStatus: "VACANT",
        updatedAt: admin.firestore.FieldValue.serverTimestamp(),
      });
    }
    await writeAudit(tx, uid, "TENANCY", tenancyId, "DELETE", { unitId: tcy.unitId, tenantId: tcy.tenantId }, { deleted: true });
    return { ok: true };
  });
});

// 8. setElectricityRate (future-only effective-dated rate)
export const setElectricityRate = onCall(async (req) => {
  const uid = requireUid(req);
  const { propertyId, unitId = null, amountPaise, effectiveFrom } = req.data || {};
  if (!propertyId || amountPaise < 0 || !effectiveFrom) {
    throw new HttpsError("invalid-argument", "Invalid rate arguments.");
  }
  const ref = landlordRoot(uid).collection("rateHistory").doc();
  await ref.set({
    rateId: ref.id,
    landlordId: uid,
    propertyId,
    unitId,
    rateType: unitId ? "UNIT_SPECIFIC" : "PROPERTY_DEFAULT",
    amountPaise: Number(amountPaise),
    effectiveFrom,
    createdAt: admin.firestore.FieldValue.serverTimestamp(),
  });
  return { rateId: ref.id };
});

// 9. recordMeterReading
export const recordMeterReading = onCall(async (req) => {
  const uid = requireUid(req);
  const d = req.data || {};
  if (!d.allowMeterReset && Number(d.currentReading) < Number(d.previousReading)) {
    throw new HttpsError("failed-precondition", "Current reading cannot be less than previous reading.");
  }
  const consumed = Number(d.currentReading) >= Number(d.previousReading)
    ? Number(d.currentReading) - Number(d.previousReading)
    : Number(d.currentReading);
  const electricityAmountPaise = consumed * Number(d.ratePaise || 0);
  const ref = landlordRoot(uid).collection("meterReadings").doc(d.readingId || undefined);
  await ref.set({
    readingId: ref.id,
    landlordId: uid,
    propertyId: d.propertyId,
    unitId: d.unitId,
    tenancyId: d.tenancyId,
    previousReading: Number(d.previousReading),
    currentReading: Number(d.currentReading),
    unitsConsumed: consumed,
    ratePaise: Number(d.ratePaise || 0),
    electricityAmountPaise,
    readingDate: d.readingDate,
    correctionStatus: d.allowMeterReset ? "METER_RESET" : "NORMAL",
    createdAt: admin.firestore.FieldValue.serverTimestamp(),
  });
  return { readingId: ref.id, unitsConsumed: consumed, electricityAmountPaise };
});

// 10. generateIndividualBill (duplicate-safe, server bill numbering)
export const generateIndividualBill = onCall(async (req) => {
  const uid = requireUid(req);
  const d = req.data || {};
  return db.runTransaction(async (tx) => {
    const dupCheck = await landlordRoot(uid)
      .collection("bills")
      .where("tenancyId", "==", d.tenancyId)
      .where("billingPeriodStart", "==", d.billingPeriodStart)
      .where("billingPeriodEnd", "==", d.billingPeriodEnd)
      .limit(1)
      .get();
    if (!dupCheck.empty) {
      throw new HttpsError("already-exists", "A bill already exists for this billing period.");
    }
    const billNumber = await nextSequence(tx, uid, "RBB");
    const billRef = landlordRoot(uid).collection("bills").doc(d.billId || undefined);
    const totalCurrent = Number(d.rentAmountPaise) + Number(d.electricityAmountPaise || 0);
    const totalPayable = totalCurrent + Number(d.previousOutstandingPaise || 0);
    tx.set(billRef, {
      billId: billRef.id,
      landlordId: uid,
      billNumber,
      propertyId: d.propertyId,
      unitId: d.unitId,
      tenantId: d.tenantId,
      tenancyId: d.tenancyId,
      billingPeriodStart: d.billingPeriodStart,
      billingPeriodEnd: d.billingPeriodEnd,
      billDate: d.billDate,
      rentAmountPaise: Number(d.rentAmountPaise),
      electricityAmountPaise: Number(d.electricityAmountPaise || 0),
      previousOutstandingPaise: Number(d.previousOutstandingPaise || 0),
      totalCurrentChargesPaise: totalCurrent,
      totalPayablePaise: totalPayable,
      totalPaidPaise: 0,
      remainingAmountPaise: totalPayable,
      status: "NOT_PAID",
      correctionVersion: 1,
      createdAt: admin.firestore.FieldValue.serverTimestamp(),
      updatedAt: admin.firestore.FieldValue.serverTimestamp(),
    });
    return { billId: billRef.id, billNumber };
  });
});

// 11. generateBulkBills
export const generateBulkBills = onCall(async (req) => {
  const uid = requireUid(req);
  const { items = [] } = req.data || {};
  const created: string[] = [];
  const skipped: string[] = [];
  for (const item of items) {
    const dup = await landlordRoot(uid)
      .collection("bills")
      .where("tenancyId", "==", item.tenancyId)
      .where("billingPeriodStart", "==", item.billingPeriodStart)
      .limit(1)
      .get();
    if (!dup.empty) {
      skipped.push(item.unitId);
      continue;
    }
    await db.runTransaction(async (tx) => {
      const billNumber = await nextSequence(tx, uid, "RBB");
      const ref = landlordRoot(uid).collection("bills").doc();
      const totalCurrent = Number(item.rentAmountPaise) + Number(item.electricityAmountPaise || 0);
      const totalPayable = totalCurrent + Number(item.previousOutstandingPaise || 0);
      tx.set(ref, {
        ...item,
        billId: ref.id,
        landlordId: uid,
        billNumber,
        totalCurrentChargesPaise: totalCurrent,
        totalPayablePaise: totalPayable,
        totalPaidPaise: 0,
        remainingAmountPaise: totalPayable,
        status: "NOT_PAID",
        correctionVersion: 1,
        createdAt: admin.firestore.FieldValue.serverTimestamp(),
        updatedAt: admin.firestore.FieldValue.serverTimestamp(),
      });
      created.push(ref.id);
    });
  }
  return { created, skipped };
});

// 12. correctUnpaidBill
export const correctUnpaidBill = onCall(async (req) => {
  const uid = requireUid(req);
  const { billId, rentAmountPaise, electricityAmountPaise, reason } = req.data || {};
  return db.runTransaction(async (tx) => {
    const ref = landlordRoot(uid).collection("bills").doc(billId);
    const snap = await tx.get(ref);
    if (!snap.exists) throw new HttpsError("not-found", "Bill not found.");
    const bill = snap.data()!;
    if (Number(bill.totalPaidPaise || 0) > 0) {
      throw new HttpsError("failed-precondition", "Cannot edit a bill that already has payments.");
    }
    const newCurrent = Number(rentAmountPaise) + Number(electricityAmountPaise);
    const newTotal = newCurrent + Number(bill.previousOutstandingPaise || 0);
    tx.update(ref, {
      rentAmountPaise: Number(rentAmountPaise),
      electricityAmountPaise: Number(electricityAmountPaise),
      totalCurrentChargesPaise: newCurrent,
      totalPayablePaise: newTotal,
      remainingAmountPaise: newTotal,
      correctionVersion: Number(bill.correctionVersion || 1) + 1,
      updatedAt: admin.firestore.FieldValue.serverTimestamp(),
    });
    await writeAudit(tx, uid, "BILL", billId, "CORRECTED", bill, { rentAmountPaise, electricityAmountPaise, reason });
    return { ok: true };
  });
});

// 13. recordPayment (idempotent, transactional, prevents overpayment, issues server receipt)
export const recordPayment = onCall(async (req) => {
  const uid = requireUid(req);
  const d = req.data || {};
  if (!d.idempotencyKey || !d.billId || !(Number(d.amountPaise) > 0)) {
    throw new HttpsError("invalid-argument", "Invalid payment payload.");
  }
  return db.runTransaction(async (tx) => {
    const dup = await landlordRoot(uid)
      .collection("payments")
      .where("idempotencyKey", "==", d.idempotencyKey)
      .limit(1)
      .get();
    if (!dup.empty) {
      return { paymentId: dup.docs[0].id, duplicate: true };
    }
    const billRef = landlordRoot(uid).collection("bills").doc(d.billId);
    const billSnap = await tx.get(billRef);
    if (!billSnap.exists) throw new HttpsError("not-found", "Bill not found.");
    const bill = billSnap.data()!;
    const remaining = Number(bill.remainingAmountPaise || 0);
    const amount = Number(d.amountPaise);
    if (amount > remaining) {
      throw new HttpsError("failed-precondition", "Payment exceeds remaining bill balance.");
    }
    const receiptNumber = await nextSequence(tx, uid, "RBR");
    const payRef = landlordRoot(uid).collection("payments").doc(d.paymentId || undefined);
    const recRef = landlordRoot(uid).collection("receipts").doc();
    const newPaid = Number(bill.totalPaidPaise || 0) + amount;
    const newRem = Number(bill.totalPayablePaise) - newPaid;
    const newStatus = newRem === 0 ? "PAID" : "PARTIALLY_PAID";

    tx.set(payRef, {
      paymentId: payRef.id,
      landlordId: uid,
      paymentNumber: d.paymentNumber || receiptNumber.replace("RBR", "PAY"),
      tenantId: bill.tenantId,
      unitId: bill.unitId,
      billId: d.billId,
      amountPaise: amount,
      paymentMethod: d.paymentMethod,
      paymentDate: d.paymentDate,
      recordedAt: new Date().toISOString(),
      transactionReference: d.transactionReference ?? null,
      notes: d.notes ?? null,
      syncStatus: "SYNCED",
      paymentStatus: "ACCEPTED",
      receiptId: recRef.id,
      idempotencyKey: d.idempotencyKey,
      createdAt: admin.firestore.FieldValue.serverTimestamp(),
    });
    tx.update(billRef, {
      totalPaidPaise: newPaid,
      remainingAmountPaise: newRem,
      status: newStatus,
      updatedAt: admin.firestore.FieldValue.serverTimestamp(),
    });
    tx.set(recRef, {
      receiptId: recRef.id,
      landlordId: uid,
      receiptNumber,
      paymentId: payRef.id,
      tenantId: bill.tenantId,
      billId: d.billId,
      amountPaise: amount,
      receiptDate: d.paymentDate,
      status: "ISSUED",
    });
    return { paymentId: payRef.id, receiptId: recRef.id, receiptNumber };
  });
});

// 14. reversePayment
export const reversePayment = onCall(async (req) => {
  const uid = requireUid(req);
  const { paymentId, reason } = req.data || {};
  return db.runTransaction(async (tx) => {
    const payRef = landlordRoot(uid).collection("payments").doc(paymentId);
    const paySnap = await tx.get(payRef);
    if (!paySnap.exists) throw new HttpsError("not-found", "Payment not found.");
    const pay = paySnap.data()!;
    if (pay.paymentStatus === "REVERSED") {
      throw new HttpsError("failed-precondition", "Payment already reversed.");
    }
    const billRef = landlordRoot(uid).collection("bills").doc(pay.billId);
    const billSnap = await tx.get(billRef);
    if (billSnap.exists) {
      const bill = billSnap.data()!;
      const newPaid = Math.max(0, Number(bill.totalPaidPaise || 0) - Number(pay.amountPaise || 0));
      const newRem = Number(bill.totalPayablePaise) - newPaid;
      tx.update(billRef, {
        totalPaidPaise: newPaid,
        remainingAmountPaise: newRem,
        status: newPaid === 0 ? "NOT_PAID" : "PARTIALLY_PAID",
        updatedAt: admin.firestore.FieldValue.serverTimestamp(),
      });
    }
    tx.update(payRef, { paymentStatus: "REVERSED", syncStatus: "SYNCED" });
    if (pay.receiptId) {
      tx.update(landlordRoot(uid).collection("receipts").doc(pay.receiptId), { status: "VOIDED" });
    }
    await writeAudit(tx, uid, "PAYMENT", paymentId, "REVERSED", pay, { reason });
    return { ok: true };
  });
});

// 15. generateBillPdfMetadata
export const generateBillPdfMetadata = onCall(async (req) => {
  const uid = requireUid(req);
  const { billId } = req.data || {};
  const snap = await landlordRoot(uid).collection("bills").doc(billId).get();
  if (!snap.exists) throw new HttpsError("not-found", "Bill not found.");
  return { bill: snap.data(), generatedAt: new Date().toISOString() };
});

// 16. generateReceiptPdfMetadata
export const generateReceiptPdfMetadata = onCall(async (req) => {
  const uid = requireUid(req);
  const { receiptId } = req.data || {};
  const snap = await landlordRoot(uid).collection("receipts").doc(receiptId).get();
  if (!snap.exists) throw new HttpsError("not-found", "Receipt not found.");
  return { receipt: snap.data(), generatedAt: new Date().toISOString() };
});

// 17. recordDepositRefund
export const recordDepositRefund = onCall(async (req) => {
  const uid = requireUid(req);
  const { depositId, refundAmountPaise, refundDate } = req.data || {};
  return db.runTransaction(async (tx) => {
    const ref = landlordRoot(uid).collection("deposits").doc(depositId);
    const snap = await tx.get(ref);
    if (!snap.exists) throw new HttpsError("not-found", "Deposit not found.");
    const dep = snap.data()!;
    if (Number(refundAmountPaise) > Number(dep.depositAmountPaise)) {
      throw new HttpsError("failed-precondition", "Refund cannot exceed deposit amount.");
    }
    const status = Number(refundAmountPaise) >= Number(dep.depositAmountPaise) ? "REFUNDED" : "PARTIALLY_REFUNDED";
    tx.update(ref, {
      refundAmountPaise: Number(refundAmountPaise),
      refundDate,
      status,
      updatedAt: admin.firestore.FieldValue.serverTimestamp(),
    });
    return { ok: true, status };
  });
});

// 18. exportBackup
export const exportBackup = onCall(async (req) => {
  const uid = requireUid(req);
  const collections = ["properties", "units", "tenants", "tenancies", "deposits", "rateHistory", "meterReadings", "bills", "payments", "receipts"];
  const backup: Record<string, unknown[]> = {};
  for (const col of collections) {
    const snap = await landlordRoot(uid).collection(col).get();
    backup[col] = snap.docs.map((d) => d.data());
  }
  return { version: 1, exportedAt: new Date().toISOString(), landlordId: uid, data: backup };
});

// 19. validateAndRestoreBackup
export const validateAndRestoreBackup = onCall(async (req) => {
  const uid = requireUid(req);
  const { data } = req.data || {};
  if (!data || typeof data !== "object") throw new HttpsError("invalid-argument", "Invalid backup payload.");
  let restoredCount = 0;
  const batch = db.batch();
  for (const col of ["properties", "units", "tenants"]) {
    const rows = Array.isArray(data[col]) ? data[col] : [];
    for (const row of rows) {
      const id = row.propertyId || row.unitId || row.tenantId;
      if (!id) continue;
      batch.set(landlordRoot(uid).collection(col).doc(id), { ...row, landlordId: uid }, { merge: true });
      restoredCount++;
    }
  }
  await batch.commit();
  return { ok: true, restoredCount };
});

// 20. getFinancialReports
export const getFinancialReports = onCall(async (req) => {
  const uid = requireUid(req);
  const { yearMonth } = req.data || {};
  const paymentsSnap = await landlordRoot(uid).collection("payments").get();
  let totalCollectedPaise = 0;
  for (const doc of paymentsSnap.docs) {
    const p = doc.data();
    if (p.paymentStatus !== "REVERSED" && (!yearMonth || String(p.paymentDate || "").startsWith(yearMonth))) {
      totalCollectedPaise += Number(p.amountPaise || 0);
    }
  }
  return { yearMonth: yearMonth || "ALL", totalCollectedPaise };
});
