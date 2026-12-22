import "jsr:@supabase/functions-js/edge-runtime.d.ts";

const corsHeaders = {
  "Access-Control-Allow-Origin": "*",
  "Access-Control-Allow-Headers": "authorization, apikey, content-type",
  "Access-Control-Allow-Methods": "POST, OPTIONS",
};
const PHONE_PATTERN = /^\+91[6-9][0-9]{9}$/;
const EMAIL_DOMAIN = "members.swathisdrapeaura.app";

function json(status: number, body: Record<string, unknown>, extra: Record<string, string> = {}) {
  return new Response(JSON.stringify(body), {
    status,
    headers: { ...corsHeaders, ...extra, "Content-Type": "application/json" },
  });
}
async function sha256(value: string): Promise<string> {
  const digest = await crypto.subtle.digest("SHA-256", new TextEncoder().encode(value));
  return Array.from(new Uint8Array(digest), b => b.toString(16).padStart(2, "0")).join("");
}
function normalizePhone(value: unknown): string {
  const raw = typeof value === "string" ? value.trim() : "";
  const digits = raw.replace(/\D/g, "");
  if (/^[6-9][0-9]{9}$/.test(digits)) return "+91" + digits;
  if (/^91[6-9][0-9]{9}$/.test(digits)) return "+" + digits;
  return PHONE_PATTERN.test(raw) ? raw : "";
}
function baseConfig(request: Request) {
  const projectUrl = Deno.env.get("SUPABASE_URL");
  const serviceKey = Deno.env.get("SUPABASE_SERVICE_ROLE_KEY");
  const publishableKey = request.headers.get("apikey");
  return { projectUrl, serviceKey, publishableKey };
}
function serviceHeaders(serviceKey: string) {
  return { apikey: serviceKey, Authorization: `Bearer ${serviceKey}`, "Content-Type": "application/json" };
}
async function consumeAttempt(projectUrl: string, serviceKey: string, phone: string, request: Request) {
  const ip = request.headers.get("cf-connecting-ip") ?? request.headers.get("x-real-ip") ?? "unknown";
  const [subjectHash, ipHash] = await Promise.all([sha256("customer-member:" + phone), sha256(ip)]);
  const response = await fetch(`${projectUrl}/rest/v1/rpc/consume_customer_member_auth_attempt`, {
    method: "POST", headers: serviceHeaders(serviceKey),
    body: JSON.stringify({ p_subject_hash: subjectHash, p_ip_hash: ipHash }),
  });
  if (!response.ok) throw new Error("Rate-limit service unavailable.");
  const result = await response.json();
  return { allowed: Boolean(result?.allowed), retryAfter: Math.max(1, Number(result?.retry_after_seconds) || 900), subjectHash, ipHash };
}
async function resetAttempts(projectUrl: string, serviceKey: string, subjectHash: string, ipHash: string) {
  await fetch(`${projectUrl}/rest/v1/rpc/reset_customer_member_auth_attempt`, {
    method: "POST", headers: serviceHeaders(serviceKey),
    body: JSON.stringify({ p_subject_hash: subjectHash, p_ip_hash: ipHash }),
  });
}
async function getProfile(projectUrl: string, serviceKey: string, query: Record<string, string>) {
  const url = new URL("/rest/v1/app_profiles", projectUrl);
  for (const [key, value] of Object.entries(query)) url.searchParams.set(key, value);
  url.searchParams.set("select", "user_id,phone,full_name,member_since");
  const response = await fetch(url, { headers: serviceHeaders(serviceKey) });
  if (!response.ok) throw new Error("Customer profile lookup failed.");
  return await response.json() as Array<{ user_id: string; phone: string | null; full_name: string; member_since: string | null }>;
}
async function authenticatePassword(projectUrl: string, publishableKey: string, email: string, password: string) {
  const response = await fetch(`${projectUrl}/auth/v1/token?grant_type=password`, {
    method: "POST",
    headers: { apikey: publishableKey, "Content-Type": "application/json" },
    body: JSON.stringify({ email, password }),
  });
  if (!response.ok) return null;
  return await response.json();
}
async function userById(projectUrl: string, serviceKey: string, userId: string) {
  const response = await fetch(`${projectUrl}/auth/v1/admin/users/${encodeURIComponent(userId)}`, {
    headers: serviceHeaders(serviceKey),
  });
  if (!response.ok) throw new Error("Customer Auth lookup failed.");
  const payload = await response.json();
  return payload.user ?? payload;
}
function checkMethod(request: Request) {
  if (request.method === "OPTIONS") return new Response("ok", { headers: corsHeaders });
  if (request.method !== "POST") return json(405, { error: "Method not allowed." });
  return null;
}

async function createAuthUser(
  projectUrl: string,
  serviceKey: string,
  email: string,
  password: string,
  phone: string,
) {
  const response = await fetch(`${projectUrl}/auth/v1/admin/users`, {
    method: "POST",
    headers: serviceHeaders(serviceKey),
    body: JSON.stringify({
      email,
      email_confirm: true,
      password,
      user_metadata: { account_type: "customer_member", login_phone: phone },
    }),
  });
  const payload = await response.json().catch(() => ({}));
  if (!response.ok) {
    console.error("Customer Auth user creation failed.", response.status);
    throw new Error(response.status === 422
      ? "This mobile number is already registered. Choose Already a Member to sign in."
      : "Unable to create the membership account. Please try again.");
  }
  const userId = payload?.id ?? payload?.user?.id;
  if (typeof userId !== "string" || !userId) {
    throw new Error("The membership service did not return a customer ID.");
  }
  return userId;
}

async function updateGuestAuthUser(
  projectUrl: string,
  serviceKey: string,
  userId: string,
  email: string,
  password: string,
  currentUser: Record<string, unknown>,
  phone: string,
) {
  const response = await fetch(`${projectUrl}/auth/v1/admin/users/${encodeURIComponent(userId)}`, {
    method: "PUT",
    headers: serviceHeaders(serviceKey),
    body: JSON.stringify({
      email,
      email_confirm: true,
      password,
      user_metadata: {
        ...(currentUser.user_metadata as Record<string, unknown> ?? {}),
        account_type: "customer_member",
        login_phone: phone,
      },
    }),
  });
  if (!response.ok) {
    console.error("Member identity could not be linked.", response.status);
    throw new Error("Unable to create the membership account. Please try again.");
  }
}

async function deleteAuthUser(projectUrl: string, serviceKey: string, userId: string) {
  const response = await fetch(`${projectUrl}/auth/v1/admin/users/${encodeURIComponent(userId)}`, {
    method: "DELETE",
    headers: serviceHeaders(serviceKey),
  });
  if (!response.ok) console.error("Unlinked customer Auth user cleanup failed.", response.status);
}

Deno.serve(async (request: Request) => {
  const methodResponse = checkMethod(request);
  if (methodResponse) return methodResponse;

  const { projectUrl, serviceKey, publishableKey } = baseConfig(request);
  if (!projectUrl || !serviceKey || !publishableKey) {
    return json(500, { error: "Membership service is temporarily unavailable." });
  }

  let body: { phone?: unknown; password?: unknown; ageYears?: unknown; sex?: unknown; heightCm?: unknown };
  try { body = await request.json(); } catch { return json(400, { error: "Invalid registration details." }); }

  const phone = normalizePhone(body.phone);
  const password = typeof body.password === "string" ? body.password : "";
  const age = body.ageYears === "" || body.ageYears == null ? null : Number(body.ageYears);
  const height = body.heightCm === "" || body.heightCm == null ? null : Number(body.heightCm);
  const sex = typeof body.sex === "string" && body.sex.trim() ? body.sex.trim() : null;

  if (!phone || password.length < 8 || password.length > 72) {
    return json(400, { error: "Enter a valid mobile number and a password of at least 8 characters." });
  }
  if (age !== null && (!Number.isInteger(age) || age < 1 || age > 120)) {
    return json(400, { error: "Age must be between 1 and 120, or left blank." });
  }
  if (height !== null && (!Number.isFinite(height) || height < 50 || height > 250)) {
    return json(400, { error: "Height must be between 50 and 250 cm, or left blank." });
  }
  if (sex !== null && !["Male", "Female", "Other", "Prefer not to say"].includes(sex)) {
    return json(400, { error: "Select a valid option for sex." });
  }

  // The Auth gateway's JWT check is disabled for this one endpoint because a
  // first-time customer may have no session when anonymous sign-ins are off.
  // Any supplied bearer token is still validated against GoTrue below.
  const bearer = request.headers.get("authorization") ?? "";
  const token = bearer.match(/^Bearer\\s+(.+)$/i)?.[1] ?? "";
  let currentUser: Record<string, unknown> | null = null;
  if (token) {
    const currentUserResponse = await fetch(`${projectUrl}/auth/v1/user`, {
      headers: { apikey: publishableKey, Authorization: `Bearer ${token}` },
    });
    if (!currentUserResponse.ok) {
      return json(401, { error: "Your guest session could not be verified. Please restart registration." });
    }
    currentUser = await currentUserResponse.json();
    if (!currentUser?.id || currentUser.is_anonymous !== true) {
      return json(409, { error: "This session is already registered. Please sign in with your member account." });
    }
  }

  let attempt;
  try { attempt = await consumeAttempt(projectUrl, serviceKey, phone, request); }
  catch { return json(503, { error: "Membership service is temporarily unavailable." }); }
  if (!attempt.allowed) {
    return json(429, { error: "Too many attempts. Please try again later." }, { "Retry-After": String(attempt.retryAfter) });
  }

  let newAuthUserId: string | null = null;
  let profileSaved = false;
  try {
    const existing = await getProfile(projectUrl, serviceKey, { phone: `eq.${phone}` });
    if (existing.some(row => row.member_since)) {
      return json(409, { error: "This mobile number is already registered. Choose Already a Member to sign in." });
    }
    if (existing.some(row => row.user_id !== (typeof currentUser?.id === "string" ? currentUser.id : null))) {
      return json(409, {
        error: "This mobile number is associated with an earlier guest profile. We cannot safely attach its bookings without verifying ownership. Please contact support.",
      });
    }

    const email = `m_${await sha256(phone)}@${EMAIL_DOMAIN}`;
    let userId: string;
    if (currentUser) {
      userId = currentUser.id as string;
      await updateGuestAuthUser(projectUrl, serviceKey, userId, email, password, currentUser, phone);
    } else {
      userId = await createAuthUser(projectUrl, serviceKey, email, password, phone);
      newAuthUserId = userId;
    }

    const profilePayload = {
      user_id: userId,
      phone,
      age_years: age,
      sex,
      height_cm: height,
      member_since: new Date().toISOString(),
    };
    const profileResponse = await fetch(`${projectUrl}/rest/v1/app_profiles?on_conflict=user_id`, {
      method: "POST",
      headers: { ...serviceHeaders(serviceKey), Prefer: "resolution=merge-duplicates,return=minimal" },
      body: JSON.stringify(profilePayload),
    });
    if (!profileResponse.ok) {
      const detail = await profileResponse.text();
      console.error("Member profile save failed.", profileResponse.status, detail.slice(0, 300));
      if (newAuthUserId) await deleteAuthUser(projectUrl, serviceKey, newAuthUserId);
      return json(profileResponse.status === 409 ? 409 : 500, {
        error: profileResponse.status === 409
          ? "This mobile number is already linked to another account."
          : "Your account could not be saved. Please try again.",
      });
    }
    profileSaved = true;

    const session = await authenticatePassword(projectUrl, publishableKey, email, password);
    if (!session?.access_token || !session?.refresh_token || session.user?.id !== userId) {
      return json(500, { error: "Your membership was created, but automatic sign-in failed. Please use Already a Member to sign in." });
    }

    const verifiedUserResponse = await fetch(`${projectUrl}/auth/v1/user`, {
      headers: { apikey: publishableKey, Authorization: `Bearer ${session.access_token}` },
    });
    if (!verifiedUserResponse.ok) {
      console.error("Unable to verify the newly registered member identity.");
      return json(500, { error: "Your membership was created, but the session could not be verified. Please sign in." });
    }
    const verifiedUser = await verifiedUserResponse.json();
    if (verifiedUser.id !== userId || verifiedUser.is_anonymous !== false) {
      console.error("Customer registration did not produce a permanent Auth identity.");
      return json(500, { error: "Your membership was created, but the session could not be verified. Please sign in." });
    }

    await resetAttempts(projectUrl, serviceKey, attempt.subjectHash, attempt.ipHash);
    return json(200, {
      access_token: session.access_token,
      refresh_token: session.refresh_token,
      expires_in: session.expires_in,
      token_type: session.token_type ?? "bearer",
      user_id: userId,
    });
  } catch (error) {
    if (newAuthUserId && !profileSaved) {
      await deleteAuthUser(projectUrl, serviceKey, newAuthUserId);
    }
    console.error("Customer member registration failed.", error);
    return json(500, {
      error: error instanceof Error ? error.message : "Unable to complete registration right now.",
    });
  }
});
