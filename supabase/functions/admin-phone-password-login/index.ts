import "jsr:@supabase/functions-js/edge-runtime.d.ts";

const corsHeaders = {
  "Access-Control-Allow-Origin": "*",
  "Access-Control-Allow-Headers": "authorization, apikey, content-type",
  "Access-Control-Allow-Methods": "POST, OPTIONS",
};
const ADMIN_USER_ID = "8e7c6697-4829-43a6-82fc-388b3aa15a4c";
const PHONE_PATTERN = /^\+91[6-9][0-9]{9}$/;

function json(status: number, body: Record<string, unknown>, extraHeaders: Record<string, string> = {}) {
  return new Response(JSON.stringify(body), {
    status,
    headers: { ...corsHeaders, ...extraHeaders, "Content-Type": "application/json" },
  });
}

async function sha256(value: string): Promise<string> {
  const bytes = new TextEncoder().encode(value);
  const digest = await crypto.subtle.digest("SHA-256", bytes);
  return Array.from(new Uint8Array(digest), byte => byte.toString(16).padStart(2, "0")).join("");
}

Deno.serve(async (request: Request) => {
  if (request.method === "OPTIONS") return new Response("ok", { headers: corsHeaders });
  if (request.method !== "POST") return json(405, { error: "Method not allowed." });

  const projectUrl = Deno.env.get("SUPABASE_URL");
  const serviceRoleKey = Deno.env.get("SUPABASE_SERVICE_ROLE_KEY");
  const publishableKey = request.headers.get("apikey");
  if (!projectUrl || !serviceRoleKey || !publishableKey) {
    console.error("Admin phone login server configuration is missing.");
    return json(500, { error: "Admin login is temporarily unavailable." });
  }

  let body: { phone?: unknown; password?: unknown };
  try { body = await request.json(); } catch { return json(400, { error: "Invalid request." }); }

  const phone = typeof body.phone === "string" ? body.phone.trim() : "";
  const password = typeof body.password === "string" ? body.password : "";
  if (!PHONE_PATTERN.test(phone) || !password.trim() || password.length > 256) {
    return json(401, { error: "Invalid mobile number or password." });
  }

  const serviceHeaders = {
    apikey: serviceRoleKey,
    Authorization: `Bearer ${serviceRoleKey}`,
    "Content-Type": "application/json",
  };

  // Only the one existing allowlisted Admin can have a login alias.
  const mappingUrl = new URL("/rest/v1/media_admins", projectUrl);
  mappingUrl.searchParams.set("user_id", `eq.${ADMIN_USER_ID}`);
  mappingUrl.searchParams.set("login_phone_e164", `eq.${phone}`);
  mappingUrl.searchParams.set("select", "user_id");
  const mappingResponse = await fetch(mappingUrl, { headers: serviceHeaders });
  if (!mappingResponse.ok) {
    console.error("Unable to read the Admin phone alias.");
    return json(500, { error: "Admin login is temporarily unavailable." });
  }
  const mappings = await mappingResponse.json();
  if (!Array.isArray(mappings) || mappings.length !== 1 || mappings[0].user_id !== ADMIN_USER_ID) {
    return json(401, { error: "Invalid mobile number or password." });
  }

  const trustedIp = request.headers.get("cf-connecting-ip") ?? "unknown";
  const ipHash = await sha256(trustedIp);
  const rateLimitResponse = await fetch(`${projectUrl}/rest/v1/rpc/consume_admin_login_rate_limit`, {
    method: "POST",
    headers: serviceHeaders,
    body: JSON.stringify({ p_user_id: ADMIN_USER_ID, p_ip_hash: ipHash }),
  });
  if (!rateLimitResponse.ok) {
    console.error("Admin login rate-limit check failed.");
    return json(500, { error: "Admin login is temporarily unavailable." });
  }
  const rateLimit = await rateLimitResponse.json();
  if (!rateLimit?.allowed) {
    const retryAfter = Math.max(1, Number(rateLimit?.retry_after_seconds) || 900);
    return json(429, { error: "Too many login attempts. Try again later." }, { "Retry-After": String(retryAfter) });
  }

  const userResponse = await fetch(`${projectUrl}/auth/v1/admin/users/${ADMIN_USER_ID}`, {
    headers: serviceHeaders,
  });
  if (!userResponse.ok) {
    console.error("Unable to retrieve the existing Admin Auth identity.");
    return json(500, { error: "Admin login is temporarily unavailable." });
  }
  const userPayload = await userResponse.json();
  const adminUser = userPayload.user ?? userPayload;
  if (adminUser.id !== ADMIN_USER_ID || !adminUser.email || !adminUser.email_confirmed_at) {
    console.error("Existing Admin Auth identity is missing a confirmed email login.");
    return json(500, { error: "Admin login is temporarily unavailable." });
  }

  // Phone Auth stays disabled. Verify the password against the existing email identity
  // and return that same user's ordinary Supabase session.
  const authHeaders: Record<string, string> = {
    apikey: publishableKey,
    "Content-Type": "application/json",
  };
  if (trustedIp !== "unknown") authHeaders["X-Forwarded-For"] = trustedIp;

  const tokenResponse = await fetch(`${projectUrl}/auth/v1/token?grant_type=password`, {
    method: "POST",
    headers: authHeaders,
    body: JSON.stringify({ email: adminUser.email, password }),
  });
  if (!tokenResponse.ok) {
    return json(401, { error: "Invalid mobile number or password." });
  }

  const session = await tokenResponse.json();
  if (
    session.user?.id !== ADMIN_USER_ID ||
    typeof session.access_token !== "string" ||
    typeof session.refresh_token !== "string" ||
    typeof session.expires_in !== "number"
  ) {
    console.error("Email password login returned an unexpected session identity.");
    return json(401, { error: "Invalid mobile number or password." });
  }

  const resetResponse = await fetch(`${projectUrl}/rest/v1/rpc/reset_admin_login_rate_limit`, {
    method: "POST",
    headers: serviceHeaders,
    body: JSON.stringify({ p_user_id: ADMIN_USER_ID, p_ip_hash: ipHash }),
  });
  if (!resetResponse.ok) {
    console.error("Admin login succeeded but its rate-limit counter could not be reset.");
  }

  return json(200, {
    access_token: session.access_token,
    refresh_token: session.refresh_token,
    expires_in: session.expires_in,
    token_type: session.token_type ?? "bearer",
  });
});
