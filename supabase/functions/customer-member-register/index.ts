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

Deno.serve(async (request: Request) => {
  const methodResponse = checkMethod(request);
  if (methodResponse) return methodResponse;
  const { projectUrl, serviceKey, publishableKey } = baseConfig(request);
  if (!projectUrl || !serviceKey || !publishableKey) return json(500, { error: "Membership service is temporarily unavailable." });

  const bearer = request.headers.get("authorization") ?? "";
  const token = bearer.match(/^Bearer\s+(.+)$/i)?.[1] ?? "";
  if (!token) return json(401, { error: "Your guest session has expired. Please reopen the app and try again." });

  const currentUserResponse = await fetch(`${projectUrl}/auth/v1/user`, {
    headers: { apikey: publishableKey, Authorization: `Bearer ${token}` },
  });
  if (!currentUserResponse.ok) return json(401, { error: "Your guest session has expired. Please try again." });
  const currentUser = await currentUserResponse.json();
  if (!currentUser?.id || currentUser.is_anonymous !== true) {
    return json(409, { error: "This session is already registered. Please sign in with your member account." });
  }

  let body: { phone?: unknown; password?: unknown; fullName?: unknown; ageYears?: unknown; sex?: unknown; heightCm?: unknown };
  try { body = await request.json(); } catch { return json(400, { error: "Invalid registration details." }); }
  const phone = normalizePhone(body.phone);
  const password = typeof body.password === "string" ? body.password : "";
  const fullName = typeof body.fullName === "string" ? body.fullName.trim() : "";
  if (fullName.length < 3 || fullName.length > 60) {
    return json(400, { error: "Enter your name using at least 3 characters (maximum 60)." });
  }
  const age = body.ageYears === "" || body.ageYears == null ? null : Number(body.ageYears);
  const height = body.heightCm === "" || body.heightCm == null ? null : Number(body.heightCm);
  const sex = typeof body.sex === "string" && body.sex.trim() ? body.sex.trim() : null;
  if (!phone || password.length < 8 || password.length > 72) {
    return json(400, { error: "Enter a valid mobile number and a password of at least 8 characters." });
  }
  if (age !== null && (!Number.isInteger(age) || age < 1 || age > 120)) return json(400, { error: "Age must be between 1 and 120, or left blank." });
  if (height !== null && (!Number.isFinite(height) || height < 50 || height > 250)) return json(400, { error: "Height must be between 50 and 250 cm, or left blank." });
  if (sex !== null && !["Male", "Female", "Other", "Prefer not to say"].includes(sex)) return json(400, { error: "Select a valid option for sex." });

  let attempt;
  try { attempt = await consumeAttempt(projectUrl, serviceKey, phone, request); }
  catch { return json(503, { error: "Membership service is temporarily unavailable." }); }
  if (!attempt.allowed) return json(429, { error: "Too many attempts. Please try again later." }, { "Retry-After": String(attempt.retryAfter) });

  try {
    const existing = await getProfile(projectUrl, serviceKey, { phone: `eq.${phone}` });
    const otherMember = existing.find(row => row.user_id !== currentUser.id && row.member_since);
    if (otherMember) {
      return json(409, { error: "This mobile number is already registered. Choose Already a Member to sign in." });
    }
    if (existing.some(row => row.user_id !== currentUser.id)) {
      return json(409, { error: "This number is linked to an earlier guest record. Please contact support to verify it before recovering those bookings." });
    }

    // Link a login identity to the current anonymous Auth user: keep the same UUID
    // so every existing guest booking and payment remains owned by this account.
    const email = `m_${await sha256(phone)}@${EMAIL_DOMAIN}`;
    const updateResponse = await fetch(`${projectUrl}/auth/v1/admin/users/${encodeURIComponent(currentUser.id)}`, {
      method: "PUT",
      headers: serviceHeaders(serviceKey),
      body: JSON.stringify({
        email,
        email_confirm: true,
        password,
        user_metadata: { ...(currentUser.user_metadata ?? {}), account_type: "customer_member", login_phone: phone, full_name: fullName },
      }),
    });
    if (!updateResponse.ok) {
      const detail = await updateResponse.text();
      console.error("Member identity could not be linked.", updateResponse.status, detail.slice(0, 300));
      return json(500, { error: "Unable to create the membership account. Please try again." });
    }

    const profilePayload = {
      user_id: currentUser.id,
      phone,
      full_name: fullName,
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
      console.error("Member profile save failed.", profileResponse.status, (await profileResponse.text()).slice(0, 300));
      return json(500, { error: "Your account was created, but your profile could not be saved. Please sign in and complete your profile." });
    }

    const session = await authenticatePassword(projectUrl, publishableKey, email, password);
    if (!session?.access_token || !session?.refresh_token || session.user?.id !== currentUser.id) {
      return json(500, { error: "Your account was created. Please sign in using your mobile number and password." });
    }

    // Verify Auth has actually converted the anonymous identity into a permanent one.
    // The new password-grant token is fresh, so it must no longer carry is_anonymous=true.
    const verifiedUserResponse = await fetch(`${projectUrl}/auth/v1/user`, {
      headers: {
        apikey: publishableKey,
        Authorization: `Bearer ${session.access_token}`,
      },
    });
    if (!verifiedUserResponse.ok) {
      console.error("Unable to verify the newly registered member identity.");
      return json(500, { error: "Unable to verify your membership. Please contact support before retrying." });
    }
    const verifiedUser = await verifiedUserResponse.json();
    if (verifiedUser.id !== currentUser.id || verifiedUser.is_anonymous !== false) {
      console.error("Customer registration did not produce a permanent Auth identity.");
      return json(500, { error: "Your membership could not be made permanent. Please contact support before retrying." });
    }

    await resetAttempts(projectUrl, serviceKey, attempt.subjectHash, attempt.ipHash);
    return json(200, {
      access_token: session.access_token,
      refresh_token: session.refresh_token,
      expires_in: session.expires_in,
      token_type: session.token_type ?? "bearer",
      user_id: currentUser.id,
    });
  } catch (error) {
    console.error("Customer member registration failed.", error);
    return json(500, { error: "Unable to complete registration right now." });
  }
});
