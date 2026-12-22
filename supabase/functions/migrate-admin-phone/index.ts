import "jsr:@supabase/functions-js/edge-runtime.d.ts";

const corsHeaders = {
  "Access-Control-Allow-Origin": "*",
  "Access-Control-Allow-Headers": "authorization, apikey, content-type",
  "Access-Control-Allow-Methods": "POST, OPTIONS",
};

const EXPECTED_ADMIN_USER_ID = "8e7c6697-4829-43a6-82fc-388b3aa15a4c";
const PHONE_PATTERN = /^\+91[6-9][0-9]{9}$/;

function jsonResponse(status: number, body: Record<string, unknown>) {
  return new Response(JSON.stringify(body), {
    status,
    headers: { ...corsHeaders, "Content-Type": "application/json" },
  });
}

Deno.serve(async (request: Request) => {
  if (request.method === "OPTIONS") {
    return new Response("ok", { headers: corsHeaders });
  }
  if (request.method !== "POST") {
    return jsonResponse(405, { error: "Method not allowed." });
  }

  const projectUrl = Deno.env.get("SUPABASE_URL");
  const serviceRoleKey = Deno.env.get("SUPABASE_SERVICE_ROLE_KEY");
  if (!projectUrl || !serviceRoleKey) {
    console.error("Admin phone migration is missing server configuration.");
    return jsonResponse(500, { error: "Admin phone migration is not configured." });
  }

  const authorization = request.headers.get("Authorization") ?? "";
  const accessToken = authorization.startsWith("Bearer ")
    ? authorization.slice("Bearer ".length).trim()
    : "";
  if (!accessToken) {
    return jsonResponse(401, { error: "Sign in with the existing Admin email and password first." });
  }

  let body: { phone?: unknown };
  try {
    body = await request.json();
  } catch {
    return jsonResponse(400, { error: "Invalid request body." });
  }

  const phone = typeof body.phone === "string" ? body.phone.trim() : "";
  if (!PHONE_PATTERN.test(phone)) {
    return jsonResponse(400, { error: "Enter a valid Indian mobile number." });
  }

  // Validate the caller's existing session. The service-role key is used only
  // by this Edge Function and is never returned to or embedded in the Android app.
  const callerResponse = await fetch(`${projectUrl}/auth/v1/user`, {
    headers: {
      apikey: serviceRoleKey,
      Authorization: `Bearer ${accessToken}`,
    },
  });
  if (!callerResponse.ok) {
    return jsonResponse(401, { error: "The existing Admin email/password session could not be verified." });
  }

  const caller = await callerResponse.json();
  if (caller.id !== EXPECTED_ADMIN_USER_ID || !caller.email_confirmed_at) {
    return jsonResponse(403, { error: "This account is not authorised for the one-time Admin phone migration." });
  }

  const membershipResponse = await fetch(
    `${projectUrl}/rest/v1/media_admins?user_id=eq.${EXPECTED_ADMIN_USER_ID}&select=user_id`,
    {
      headers: {
        apikey: serviceRoleKey,
        Authorization: `Bearer ${serviceRoleKey}`,
      },
    },
  );
  if (!membershipResponse.ok) {
    console.error("Unable to verify the Admin allowlist membership.");
    return jsonResponse(500, { error: "Unable to verify Admin permissions." });
  }
  const memberships = await membershipResponse.json();
  if (!Array.isArray(memberships) || memberships.length !== 1) {
    return jsonResponse(403, { error: "The existing account is not present exactly once in the Admin allowlist." });
  }

  const adminHeaders = {
    apikey: serviceRoleKey,
    Authorization: `Bearer ${serviceRoleKey}`,
    "Content-Type": "application/json",
  };
  const currentUserResponse = await fetch(
    `${projectUrl}/auth/v1/admin/users/${EXPECTED_ADMIN_USER_ID}`,
    { headers: adminHeaders },
  );
  if (!currentUserResponse.ok) {
    console.error("Unable to retrieve the existing Admin Auth user.");
    return jsonResponse(500, { error: "Unable to inspect the existing Admin account." });
  }

  const currentUserPayload = await currentUserResponse.json();
  const currentUser = currentUserPayload.user ?? currentUserPayload;
  if (currentUser.id !== EXPECTED_ADMIN_USER_ID) {
    return jsonResponse(500, { error: "The existing Admin identity could not be confirmed." });
  }

  if (currentUser.phone) {
    if (currentUser.phone === phone && currentUser.phone_confirmed_at) {
      return jsonResponse(200, { success: true, alreadyMigrated: true, message: "Phone login is already configured." });
    }
    return jsonResponse(409, { error: "A phone number is already attached to this account. No changes were made." });
  }

  const updateResponse = await fetch(
    `${projectUrl}/auth/v1/admin/users/${EXPECTED_ADMIN_USER_ID}`,
    {
      method: "PUT",
      headers: adminHeaders,
      body: JSON.stringify({ phone, phone_confirm: true }),
    },
  );
  if (!updateResponse.ok) {
    const detail = await updateResponse.text();
    console.error("Admin phone update failed:", detail.slice(0, 500));
    return jsonResponse(409, { error: "Supabase could not attach this phone number. It may already belong to another Auth account." });
  }

  const updatedPayload = await updateResponse.json();
  const updatedUser = updatedPayload.user ?? updatedPayload;
  if (
    updatedUser.id !== EXPECTED_ADMIN_USER_ID ||
    updatedUser.phone !== phone ||
    !updatedUser.phone_confirmed_at
  ) {
    console.error("The Auth Admin update returned an unexpected user state.");
    return jsonResponse(500, { error: "The phone update could not be verified." });
  }

  console.info("One-time Admin phone migration completed for the existing allowlisted user.");
  return jsonResponse(200, {
    success: true,
    alreadyMigrated: false,
    message: "Phone login is configured. Use the same password with the mobile number.",
  });
});
