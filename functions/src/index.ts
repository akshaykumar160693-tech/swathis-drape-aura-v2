import { initializeApp } from "firebase-admin/app";
import { getFirestore, FieldValue, Timestamp } from "firebase-admin/firestore";
import { onCall, HttpsError } from "firebase-functions/v2/https";

initializeApp();
const db = getFirestore();
const REGION = "asia-south1";
const ADVANCE_RATE = 0.20;

function requireUser(request: { auth?: { uid: string } }) {
  if (!request.auth?.uid) throw new HttpsError("unauthenticated", "Please sign in.");
  return request.auth.uid;
}
function requireAdmin(request: { auth?: { uid: string; token: Record<string, unknown> } }) {
  const uid = requireUser(request);
  if (request.auth?.token.admin !== true) throw new HttpsError("permission-denied", "Admin access required.");
  return uid;
}

export const createBooking = onCall({ region: REGION, enforceAppCheck: true }, async (request) => {
  const uid = requireUser(request);
  const { serviceIds, slotId, appointmentAt, location, notes } = request.data as {
    serviceIds: string[]; slotId: string; appointmentAt: string; location: string; notes?: string;
  };
  if (!Array.isArray(serviceIds) || serviceIds.length === 0 || serviceIds.length > 8 || !slotId || !appointmentAt || !location)
    throw new HttpsError("invalid-argument", "Select services, an available slot, date and location.");

  const bookingRef = db.collection("bookings").doc();
  const slotRef = db.collection("slots").doc(slotId);
  const serviceRefs = serviceIds.map(id => db.collection("services").doc(id));
  return db.runTransaction(async tx => {
    const slotSnap = await tx.get(slotRef);
    if (!slotSnap.exists || slotSnap.get("active") !== true || (slotSnap.get("bookedCount") ?? 0) >= (slotSnap.get("capacity") ?? 1))
      throw new HttpsError("failed-precondition", "This slot is no longer available. Please choose another.");
    const serviceSnaps = await Promise.all(serviceRefs.map(ref => tx.get(ref)));
    if (serviceSnaps.some(s => !s.exists || s.get("active") !== true)) throw new HttpsError("failed-precondition", "A selected service is unavailable.");
    const lineItems = serviceSnaps.map(s => ({ serviceId: s.id, name: s.get("name"), unitPrice: s.get("pricePaise"), quantity: 1 }));
    const totalPaise = lineItems.reduce((sum, item) => sum + Number(item.unitPrice), 0);
    if (!Number.isSafeInteger(totalPaise) || totalPaise <= 0) throw new HttpsError("failed-precondition", "Invalid service total.");
    const advancePaise = Math.ceil(totalPaise * ADVANCE_RATE);
    tx.update(slotRef, { bookedCount: FieldValue.increment(1), updatedAt: FieldValue.serverTimestamp() });
    tx.create(bookingRef, {
      bookingId: bookingRef.id, customerId: uid, lineItems, slotId,
      appointmentAt: Timestamp.fromDate(new Date(appointmentAt)), location, notes: notes ?? "",
      totalPaise, advanceDuePaise: advancePaise, balanceDuePaise: totalPaise - advancePaise,
      bookingStatus: "PAYMENT_PENDING", paymentStatus: "AWAITING_REFERENCE",
      holdExpiresAt: Timestamp.fromMillis(Date.now() + 15 * 60 * 1000),
      createdAt: FieldValue.serverTimestamp(), updatedAt: FieldValue.serverTimestamp()
    });
    return { bookingId: bookingRef.id, totalPaise, advanceDuePaise: advancePaise, balanceDuePaise: totalPaise - advancePaise };
  });
});

export const submitPaymentReference = onCall({ region: REGION, enforceAppCheck: true }, async request => {
  const uid = requireUser(request);
  const { bookingId, utr } = request.data as { bookingId: string; utr: string };
  const cleanUtr = (utr ?? "").trim().replace(/\s+/g, "");
  if (!bookingId || !/^[A-Za-z0-9]{8,22}$/.test(cleanUtr)) throw new HttpsError("invalid-argument", "Enter a valid UPI reference number.");
  const bookingRef = db.collection("bookings").doc(bookingId);
  const paymentRef = db.collection("paymentReferences").doc(cleanUtr.toUpperCase());
  await db.runTransaction(async tx => {
    const [booking, used] = await Promise.all([tx.get(bookingRef), tx.get(paymentRef)]);
    if (!booking.exists || booking.get("customerId") !== uid) throw new HttpsError("not-found", "Booking not found.");
    if (booking.get("bookingStatus") !== "PAYMENT_PENDING") throw new HttpsError("failed-precondition", "This booking is not awaiting payment.");
    if (used.exists) throw new HttpsError("already-exists", "This UPI reference has already been submitted.");
    tx.create(paymentRef, { bookingId, customerId: uid, status: "PENDING_REVIEW", createdAt: FieldValue.serverTimestamp() });
    tx.update(bookingRef, { utr: cleanUtr, paymentStatus: "PENDING_REVIEW", updatedAt: FieldValue.serverTimestamp() });
  });
  return { status: "PENDING_REVIEW" };
});

export const reviewPayment = onCall({ region: REGION, enforceAppCheck: true }, async request => {
  const adminUid = requireAdmin(request);
  const { bookingId, approve, reason } = request.data as { bookingId: string; approve: boolean; reason?: string };
  if (!bookingId || typeof approve !== "boolean") throw new HttpsError("invalid-argument", "Booking and decision are required.");
  const bookingRef = db.collection("bookings").doc(bookingId);
  await db.runTransaction(async tx => {
    const snap = await tx.get(bookingRef);
    if (!snap.exists || snap.get("paymentStatus") !== "PENDING_REVIEW") throw new HttpsError("failed-precondition", "Payment is not awaiting review.");
    const slotRef = db.collection("slots").doc(String(snap.get("slotId")));
    if (approve) {
      tx.update(bookingRef, { paymentStatus: "VERIFIED", bookingStatus: "CONFIRMED", verifiedBy: adminUid, verifiedAt: FieldValue.serverTimestamp(), updatedAt: FieldValue.serverTimestamp() });
    } else {
      tx.update(bookingRef, { paymentStatus: "REJECTED", bookingStatus: "PAYMENT_REJECTED", rejectionReason: (reason ?? "Please contact us.").slice(0, 300), reviewedBy: adminUid, reviewedAt: FieldValue.serverTimestamp(), updatedAt: FieldValue.serverTimestamp() });
      tx.update(slotRef, { bookedCount: FieldValue.increment(-1), updatedAt: FieldValue.serverTimestamp() });
    }
    tx.create(db.collection("auditLogs").doc(), { actorUid: adminUid, action: approve ? "PAYMENT_VERIFIED" : "PAYMENT_REJECTED", bookingId, createdAt: FieldValue.serverTimestamp() });
  });
  return { status: approve ? "VERIFIED" : "REJECTED" };
});

export const setBookingStatus = onCall({ region: REGION, enforceAppCheck: true }, async request => {
  const adminUid = requireAdmin(request);
  const { bookingId, status } = request.data as { bookingId: string; status: string };
  const allowed = ["PREPARATION_IN_PROGRESS", "SERVICE_COMPLETED", "CANCELLED"];
  if (!bookingId || !allowed.includes(status)) throw new HttpsError("invalid-argument", "Unsupported booking status.");
  const ref = db.collection("bookings").doc(bookingId);
  await db.runTransaction(async tx => {
    const snap = await tx.get(ref);
    if (!snap.exists || snap.get("bookingStatus") !== "CONFIRMED") throw new HttpsError("failed-precondition", "Only confirmed bookings can be updated from this stage.");
    tx.update(ref, { bookingStatus: status, updatedAt: FieldValue.serverTimestamp(), lastUpdatedBy: adminUid });
    tx.create(db.collection("auditLogs").doc(), { actorUid: adminUid, action: "BOOKING_STATUS_" + status, bookingId, createdAt: FieldValue.serverTimestamp() });
  });
  return { status };
});

// Runs every five minutes. Expired unpaid holds are released transactionally.
import { onSchedule } from "firebase-functions/v2/scheduler";
export const expirePendingBookings = onSchedule({ schedule: "every 5 minutes", region: REGION, timeZone: "Asia/Kolkata" }, async () => {
  const expired = await db.collection("bookings").where("bookingStatus", "==", "PAYMENT_PENDING").where("holdExpiresAt", "<=", Timestamp.now()).limit(100).get();
  for (const doc of expired.docs) {
    await db.runTransaction(async tx => {
      const fresh = await tx.get(doc.ref);
      if (!fresh.exists || fresh.get("bookingStatus") !== "PAYMENT_PENDING" || fresh.get("holdExpiresAt").toMillis() > Date.now()) return;
      const slotRef = db.collection("slots").doc(String(fresh.get("slotId")));
      const slot = await tx.get(slotRef);
      if (slot.exists && Number(slot.get("bookedCount") ?? 0) > 0) tx.update(slotRef, { bookedCount: FieldValue.increment(-1), updatedAt: FieldValue.serverTimestamp() });
      tx.update(doc.ref, { bookingStatus: "EXPIRED", paymentStatus: "EXPIRED", updatedAt: FieldValue.serverTimestamp() });
    });
  }
});
