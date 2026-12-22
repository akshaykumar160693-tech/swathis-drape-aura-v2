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

  let body: { phone?: unknown; password?: unknown };
  try { body = await request.json(); } catch { return json(400, { error: "Invalid login details." }); }
  const phone = normalizePhone(body.phone);
  const password = typeof body.password === "string" ? body.password : "";
  if (!phone || !password || password.length > 256) return json(401, { error: "Invalid mobile number or password." });

  let attempt;
  try { attempt = await consumeAttempt(projectUrl, serviceKey, phone, request); }
  catch { return json(503, { error: "Membership service is temporarily unavailable." }); }
  if (!attempt.allowed) return json(429, { error: "Too many login attempts. Please try again later." }, { "Retry-After": String(attempt.retryAfter) });

  try {
    const profiles = await getProfile(projectUrl, serviceKey, { phone: `eq.${phone}` });
    if (profiles.length !== 1 || !profiles[0].member_since) {
      return json(401, { error: "Invalid mobile number or password." });
    }
    const authUser = await userById(projectUrl, serviceKey, profiles[0].user_id);
    if (authUser.user_metadata?.account_type !== "customer_member" || !authUser.email) {
      return json(401, { error: "Invalid mobile number or password." });
    }
    const expectedEmail = `m_${await sha256(phone)}@${EMAIL_DOMAIN}`;
    if (authUser.email.toLowerCase() !== expectedEmail.toLowerCase()) {
      return json(401, { error: "Invalid mobile number or password." });
    }
    const session = await authenticatePassword(projectUrl, publishableKey, expectedEmail, password);
    if (!session?.access_token || !session?.refresh_token || session.user?.id !== profiles[0].user_id) {
      return json(401, { error: "Invalid mobile number or password." });
    }
    await resetAttempts(projectUrl, serviceKey, attempt.subjectHash, attempt.ipHash);
    return json(200, {
      access_token: session.access_token,
      refresh_token: session.refresh_token,
      expires_in: session.expires_in,
      token_type: session.token_type ?? "bearer",
      user_id: profiles[0].user_id,
    });
  } catch (error) {
    console.error("Customer member login failed.", error);
    return json(503, { error: "Unable to sign in right now. Please try again." });
  }
});
