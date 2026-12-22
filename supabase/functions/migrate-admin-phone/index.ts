import "jsr:@supabase/functions-js/edge-runtime.d.ts";

const corsHeaders = {
  "Access-Control-Allow-Origin": "*",
  "Access-Control-Allow-Headers": "authorization, apikey, content-type",
  "Access-Control-Allow-Methods": "POST, OPTIONS",
};
const ADMIN_USER_ID = "8e7c6697-4829-43a6-82fc-388b3aa15a4c";
const PHONE_PATTERN = /^\+91[6-9][0-9]{9}$/;

function json(status: number, body: Record<string, unknown>) {
  return new Response(JSON.stringify(body), {
    status,
    headers: { ...corsHeaders, "Content-Type": "application/json" },
  });
}

Deno.serve(async (request: Request) => {
  if (request.method === "OPTIONS") return new Response("ok", { headers: corsHeaders });
  if (request.method !== "POST") return json(405, { error: "Method not allowed." });

  const projectUrl = Deno.env.get("SUPABASE_URL");
  const serviceRoleKey = Deno.env.get("SUPABASE_SERVICE_ROLE_KEY");
  if (!projectUrl || !serviceRoleKey) {
    console.error("Admin alias migration server configuration is missing.");
    return json(500, { error: "Admin account setup is temporarily unavailable." });
  }

  const bearer = request.headers.get("Authorization") ?? "";
  const accessToken = bearer.startsWith("Bearer ") ? bearer.slice(7).trim() : "";
  if (!accessToken) return json(401, { error: "Sign in with the existing Admin email and password first." });

  let body: { phone?: unknown };
  try { body = await request.json(); } catch { return json(400, { error: "Invalid request." }); }
  const phone = typeof body.phone === "string" ? body.phone.trim() : "";
  if (!PHONE_PATTERN.test(phone)) return json(400, { error: "Enter a valid Indian mobile number." });

  const serviceHeaders = {
    apikey: serviceRoleKey,
    Authorization: `Bearer ${serviceRoleKey}`,
    "Content-Type": "application/json",
  };

  // Confirm the current token belongs to the one existing owner Auth identity.
  const callerResponse = await fetch(`${projectUrl}/auth/v1/user`, {
    headers: { apikey: serviceRoleKey, Authorization: `Bearer ${accessToken}` },
  });
  if (!callerResponse.ok) return json(401, { error: "The existing Admin email/password could not be verified." });
  const caller = await callerResponse.json();
  if (caller.id !== ADMIN_USER_ID || !caller.email_confirmed_at) {
    return json(403, { error: "Only the existing confirmed Admin account can complete this setup." });
  }

  const rowsUrl = new URL("/rest/v1/media_admins", projectUrl);
  rowsUrl.searchParams.set("user_id", `eq.${ADMIN_USER_ID}`);
  rowsUrl.searchParams.set("select", "user_id,login_phone_e164");
  const rowResponse = await fetch(rowsUrl, { headers: serviceHeaders });
  if (!rowResponse.ok) {
    console.error("Unable to verify Admin membership for phone alias migration.");
    return json(500, { error: "Unable to verify Admin permissions." });
  }
  const rows = await rowResponse.json();
  if (!Array.isArray(rows) || rows.length !== 1) {
    return json(403, { error: "The existing account is not present exactly once in the Admin allowlist." });
  }

  const existingPhone = rows[0].login_phone_e164;
  if (existingPhone === phone) {
    return json(200, { success: true, alreadyConfigured: true, message: "Mobile login is already configured." });
  }
  if (existingPhone) {
    return json(409, { error: "A different mobile number is already linked to this Admin account. No changes were made." });
  }

  // The phone is a private login alias on media_admins. Do not modify auth.users.phone
  // or enable Supabase Phone Auth; email/password remains the actual Auth provider.
  const updateUrl = new URL("/rest/v1/media_admins", projectUrl);
  updateUrl.searchParams.set("user_id", `eq.${ADMIN_USER_ID}`);
  updateUrl.searchParams.set("login_phone_e164", "is.null");
  const updateResponse = await fetch(updateUrl, {
    method: "PATCH",
    headers: { ...serviceHeaders, Prefer: "return=representation" },
    body: JSON.stringify({ login_phone_e164: phone }),
  });
  if (!updateResponse.ok) {
    const details = await updateResponse.text();
    console.error("Admin phone alias update failed:", details.slice(0, 300));
    return json(409, { error: "This mobile number is already linked to another account or could not be saved." });
  }

  const updatedRows = await updateResponse.json();
  if (!Array.isArray(updatedRows) || updatedRows.length !== 1 || updatedRows[0].login_phone_e164 !== phone) {
    return json(409, { error: "The Admin mobile number was not saved. Refresh and try again." });
  }

  console.info("The existing Admin account received a private phone login alias.");
  return json(200, {
    success: true,
    alreadyConfigured: false,
    message: "Mobile login is configured. Use this number with the existing Admin password.",
  });
});
