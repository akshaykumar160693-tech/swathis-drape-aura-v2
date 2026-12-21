import { initializeApp } from 'firebase-admin/app';
import { getFirestore, FieldValue, Timestamp } from 'firebase-admin/firestore';
import { onCall, HttpsError } from 'firebase-functions/v2/https';
import { setGlobalOptions } from 'firebase-functions/v2';
import { getAuth, type UserRecord } from 'firebase-admin/auth';
import { scryptSync, timingSafeEqual } from 'node:crypto';
import { defineSecret, defineString } from 'firebase-functions/params';

initializeApp();
const db = getFirestore();
setGlobalOptions({ region: 'asia-south1', maxInstances: 10 });
const ADMIN_PASSWORD_HASH = defineSecret('ADMIN_PASSWORD_HASH');
const ADMIN_PHONE_NUMBER = defineString('ADMIN_PHONE_NUMBER', { default: '+919790924803' });

const normalizeIndianPhone = (value: unknown): string => {
  let digits = String(value ?? '').replace(/\D/g, '');
  if (digits.length === 12 && digits.startsWith('91')) digits = digits.slice(2);
  return digits;
};
const requireRole = (request: any, role: string) => {
  if (!request.auth || request.auth.token.role !== role) throw new HttpsError('permission-denied', `${role} access required`);
};

export const validateAdminPhone = onCall(async request => {
  const phone = normalizeIndianPhone(request.data?.phoneNumber);
  const allowedPhone = normalizeIndianPhone(ADMIN_PHONE_NUMBER.value());
  if (!phone || phone.length !== 10 || phone !== allowedPhone) {
    throw new HttpsError('permission-denied', 'This mobile number is not authorised for admin access');
  }
  return { valid: true };
});

/**
 * Called after Firebase Phone Authentication succeeds. The server checks the
 * verified Firebase phone_number claim before granting the owner-admin role.
 * Password-issued admin tokens already carry the server-created admin claim.
 */
export const ensureAdminAccess = onCall(async request => {
  if (!request.auth) throw new HttpsError('unauthenticated', 'Sign-in is required');
  if (request.auth.token.role === 'admin') return { role: 'admin' };

  const verifiedPhone = normalizeIndianPhone(request.auth.token.phone_number);
  const allowedPhone = normalizeIndianPhone(ADMIN_PHONE_NUMBER.value());
  if (!verifiedPhone || verifiedPhone !== allowedPhone) {
    throw new HttpsError('permission-denied', 'This mobile number is not authorised for admin access');
  }

  const auth = getAuth();
  const user = await auth.getUser(request.auth!.uid);
  await auth.setCustomUserClaims(user.uid, { ...(user.customClaims ?? {}), role: 'admin' });
  return { role: 'admin' };
});

/**
 * Password fallback. Only the configured owner number can receive a token.
 * The password is a salted scrypt hash held in Firebase Secret Manager; it is
 * never stored in Firestore or included in the Android application.
 */
export const adminPasswordLogin = onCall(
  { secrets: [ADMIN_PASSWORD_HASH] },
  async request => {
    const phone = normalizeIndianPhone(request.data?.phoneNumber);
    const allowedPhone = normalizeIndianPhone(ADMIN_PHONE_NUMBER.value());
    const password = typeof request.data?.password === 'string' ? request.data.password : '';

    if (!phone || phone.length !== 10 || phone !== allowedPhone || !password || password.length > 256) {
      throw new HttpsError('permission-denied', 'Invalid admin mobile number or password');
    }

    // Limit online password guessing: at most five password attempts per
    // configured admin phone in a rolling 15-minute window.
    const attemptRef = db.collection('adminAuthAttempts').doc(phone);
    const now = Date.now();
    let rateLimited = false;
    await db.runTransaction(async tx => {
      const attemptSnapshot = await tx.get(attemptRef);
      const attemptData = attemptSnapshot.data();
      const windowIsActive =
        typeof attemptData?.windowStartedAt === 'number' &&
        now - attemptData.windowStartedAt < 15 * 60 * 1000;
      const attempts = windowIsActive ? Number(attemptData?.attempts ?? 0) : 0;
      if (attempts >= 5) {
        rateLimited = true;
        return;
      }
      tx.set(attemptRef, {
        windowStartedAt: windowIsActive ? attemptData!.windowStartedAt : now,
        attempts: attempts + 1,
        updatedAt: FieldValue.serverTimestamp()
      });
    });
    if (rateLimited) {
      throw new HttpsError('resource-exhausted', 'Too many password attempts. Try again in 15 minutes.');
    }

    const [salt, expectedHex, extra] = ADMIN_PASSWORD_HASH.value().split(':');
    if (!salt || !expectedHex || extra !== undefined || !/^[a-f0-9]{128}$/i.test(expectedHex)) {
      throw new HttpsError('internal', 'Admin password secret is not configured correctly');
    }

    const expected = Buffer.from(expectedHex, 'hex');
    const actual = scryptSync(password, salt, 64);
    if (expected.length !== actual.length || !timingSafeEqual(expected, actual)) {
      throw new HttpsError('permission-denied', 'Invalid admin mobile number or password');
    }

    await attemptRef.delete();

    const auth = getAuth();
    const e164Phone = '+91' + phone;
    let user: UserRecord;
    try {
      user = await auth.getUserByPhoneNumber(e164Phone);
    } catch (error: any) {
      if (error?.code !== 'auth/user-not-found') throw error;
      user = await auth.createUser({ phoneNumber: e164Phone, disabled: false });
    }

    await auth.setCustomUserClaims(user.uid, { ...(user.customClaims ?? {}), role: 'admin' });
    const customToken = await auth.createCustomToken(user.uid, { role: 'admin' });
    return { customToken };
  }
);
const audit = async (actor: string, action: string, bookingId: string, detail: Record<string, unknown> = {}) =>
  db.collection('audit').add({ actorUid: actor, action, bookingId, detail, createdAt: FieldValue.serverTimestamp() });

export const submitBooking = onCall(async (request) => {
  if (!request.auth || request.auth.token.role !== 'customer') throw new HttpsError('unauthenticated', 'Customer sign-in required');
  const d = request.data;
  if (!Array.isArray(d.items) || d.items.length < 1 || d.items.length > 12) throw new HttpsError('invalid-argument', 'Add 1–12 saree service items');
  if (!d.eventDate || !d.slotId || !d.address || !d.policyVersion) throw new HttpsError('invalid-argument', 'Date, slot, address and accepted policy are required');
  const total = d.items.reduce((sum: number, item: any) => sum + Number(item.pricePaise || 0), 0);
  if (total <= 0 || total > 50000000) throw new HttpsError('invalid-argument', 'Invalid booking total');
  const ref = db.collection('bookings').doc();
  await ref.create({ customerUid: request.auth!.uid, items: d.items, eventDate: d.eventDate, slotId: d.slotId,
    location: d.location, address: d.address, instructions: d.instructions || '', referenceImagePaths: d.referenceImagePaths || [],
    totalPaise: total, advanceDuePaise: Math.ceil(total * 0.20), advancePaidPaise: 0, balanceDuePaise: total,
    status: 'REQUESTED', policyVersion: d.policyVersion, createdAt: FieldValue.serverTimestamp(), updatedAt: FieldValue.serverTimestamp() });
  await audit(request.auth!.uid, 'BOOKING_REQUESTED', ref.id);
  return { bookingId: ref.id, status: 'REQUESTED', totalPaise: total, advanceDuePaise: Math.ceil(total * .2) };
});

export const reviewBooking = onCall(async (request) => {
  requireRole(request, 'admin');
  const { bookingId, decision, reason, holdUntil } = request.data;
  if (!['APPROVE', 'REJECT'].includes(decision)) throw new HttpsError('invalid-argument', 'Invalid decision');
  const ref = db.collection('bookings').doc(String(bookingId));
  await db.runTransaction(async tx => {
    const snap = await tx.get(ref); if (!snap.exists) throw new HttpsError('not-found', 'Booking not found');
    if (snap.data()!.status !== 'REQUESTED') throw new HttpsError('failed-precondition', 'Booking is no longer awaiting review');
    tx.update(ref, { status: decision === 'APPROVE' ? 'APPROVED_AWAITING_ADVANCE' : 'REJECTED', adminReason: reason || '',
      slotHoldUntil: decision === 'APPROVE' && holdUntil ? Timestamp.fromDate(new Date(holdUntil)) : null, reviewedBy: request.auth!.uid, reviewedAt: FieldValue.serverTimestamp(), updatedAt: FieldValue.serverTimestamp() });
  });
  await audit(request.auth!.uid, `BOOKING_${decision}`, String(bookingId), { reason: reason || '' });
  return { status: decision === 'APPROVE' ? 'APPROVED_AWAITING_ADVANCE' : 'REJECTED' };
});

export const submitUtr = onCall(async request => {
  if (!request.auth || request.auth.token.role !== 'customer') throw new HttpsError('unauthenticated', 'Customer sign-in required');
  const { bookingId, utr } = request.data; if (typeof utr !== 'string' || utr.trim().length < 8 || utr.length > 40) throw new HttpsError('invalid-argument', 'Enter a valid UTR reference');
  const ref = db.collection('bookings').doc(String(bookingId));
  await db.runTransaction(async tx => { const s = await tx.get(ref); if (!s.exists || s.data()!.customerUid !== request.auth!.uid) throw new HttpsError('not-found', 'Booking not found');
    if (s.data()!.status !== 'APPROVED_AWAITING_ADVANCE') throw new HttpsError('failed-precondition', 'Booking is not awaiting advance');
    tx.update(ref, { utr: utr.trim(), status: 'UTR_SUBMITTED', utrSubmittedAt: FieldValue.serverTimestamp(), updatedAt: FieldValue.serverTimestamp() }); });
  await audit(request.auth!.uid, 'UTR_SUBMITTED', String(bookingId)); return { status: 'UTR_SUBMITTED' };
});

export const verifyAdvance = onCall(async request => {
  requireRole(request, 'admin'); const { bookingId, verified, amountPaise, paymentMethod } = request.data;
  if (verified !== true || !Number.isInteger(amountPaise) || amountPaise <= 0) throw new HttpsError('invalid-argument', 'Verified amount is required');
  const ref = db.collection('bookings').doc(String(bookingId));
  await db.runTransaction(async tx => { const s = await tx.get(ref); if (!s.exists || s.data()!.status !== 'UTR_SUBMITTED') throw new HttpsError('failed-precondition', 'No UTR awaiting verification');
    const b = s.data()!; if (amountPaise < b.advanceDuePaise) throw new HttpsError('failed-precondition', 'Verified advance is below required amount');
    tx.update(ref, { status: 'ADVANCE_VERIFIED_CONFIRMED', advancePaidPaise: amountPaise, balanceDuePaise: Math.max(0, b.totalPaise - amountPaise), advanceVerifiedBy: request.auth!.uid, advanceVerifiedAt: FieldValue.serverTimestamp(), paymentMethod: paymentMethod || 'UPI', updatedAt: FieldValue.serverTimestamp() });
    const payment = db.collection('payments').doc(); tx.set(payment, { bookingId, customerUid: b.customerUid, amountPaise, type: 'ADVANCE', verifiedBy: request.auth!.uid, createdAt: FieldValue.serverTimestamp() }); });
  await audit(request.auth!.uid, 'ADVANCE_VERIFIED', String(bookingId)); return { status: 'ADVANCE_VERIFIED_CONFIRMED' };
});

export const assignStaff = onCall(async request => {
  requireRole(request, 'admin'); const { bookingId, staffUid } = request.data;
  const staff = await db.collection('users').doc(String(staffUid)).get(); if (!staff.exists || staff.data()?.role !== 'staff' || staff.data()?.active !== true) throw new HttpsError('failed-precondition', 'Active staff account required');
  const ref = db.collection('bookings').doc(String(bookingId)); await db.runTransaction(async tx => { const s=await tx.get(ref); if(!s.exists || s.data()!.status!=='ADVANCE_VERIFIED_CONFIRMED') throw new HttpsError('failed-precondition','Only confirmed bookings can be assigned'); tx.update(ref,{assignedStaffUid:staffUid,status:'ASSIGNED',assignedBy:request.auth!.uid,assignedAt:FieldValue.serverTimestamp()}); });
  await audit(request.auth!.uid,'STAFF_ASSIGNED',String(bookingId),{staffUid}); return {status:'ASSIGNED'};
});



export const recordBalanceSettlement = onCall(async request => {
  requireRole(request,'admin'); const {bookingId,amountPaise,method}=request.data; if(!Number.isInteger(amountPaise)||amountPaise<=0) throw new HttpsError('invalid-argument','Settlement amount required');
  const ref=db.collection('bookings').doc(String(bookingId)); await db.runTransaction(async tx=>{const s=await tx.get(ref); if(!s.exists) throw new HttpsError('not-found','Booking not found'); const b=s.data()!; if(amountPaise < b.balanceDuePaise) throw new HttpsError('failed-precondition','Settlement does not cover outstanding balance'); tx.update(ref,{balancePaidPaise:amountPaise,balanceDuePaise:0,status:'COMPLETED',balanceMethod:method||'UPI_OR_CASH',settledBy:request.auth!.uid,settledAt:FieldValue.serverTimestamp()}); const p=db.collection('payments').doc(); tx.set(p,{bookingId,customerUid:b.customerUid,amountPaise,type:'BALANCE',method,verifiedBy:request.auth!.uid,createdAt:FieldValue.serverTimestamp()});});
  await audit(request.auth!.uid,'BALANCE_SETTLED',String(bookingId)); return {status:'COMPLETED'};
});

export const createExpense = onCall(async request => { requireRole(request,'admin'); const d=request.data; if(!d.title || !Number.isInteger(d.amountPaise) || d.amountPaise<=0 || !d.category) throw new HttpsError('invalid-argument','Expense title, category and amount required'); const ref=await db.collection('expenses').add({...d,createdBy:request.auth!.uid,createdAt:FieldValue.serverTimestamp(),updatedAt:FieldValue.serverTimestamp()}); await audit(request.auth!.uid,'EXPENSE_CREATED',ref.id); return {expenseId:ref.id}; });
