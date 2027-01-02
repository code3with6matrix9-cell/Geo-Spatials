/**
 * Geo-Spatials V2 Registration API client.
 *
 * Keeps API calls separate from UI components.
 * Uses the VITE_API_BASE_URL environment variable for the backend origin.
 * Never stores passwords or OTPs in localStorage/sessionStorage.
 *
 * Verified V2 contracts:
 * - POST /api/v2/registrations                 -> 202 Accepted, ApiResponse with data: null
 * - POST /api/v2/email-verification/verify     -> 200 OK, ApiResponse<VerificationResponse>
 * - POST /api/v2/email-verification/resend     -> 200 OK, generic ApiResponse<VerificationResponse>
 */

const API_BASE_URL = (
  import.meta.env.VITE_API_BASE_URL || "http://localhost:8080"
).replace(/\/$/, "");

const API_ROOT = `${API_BASE_URL}/api/v2`;

const NETWORK_ERROR_MESSAGE =
  "Could not reach the server. Check your connection and try again.";

const RESEND_GENERIC_MESSAGE =
  "If an account with this email requires verification, a new verification code will be sent.";

function statusToCode(status) {
  if (status === null || status === undefined) return "network";
  if (status === 429) return "rate-limited";
  if (status === 400) return "invalid-request";
  if (status === 404) return "not-found";
  if (status === 409) return "conflict";
  if (status === 503) return "service-unavailable";
  return "request-failed";
}

/**
 * Performs a JSON POST/GET against the V2 API and normalises failures into
 * an Error carrying `status`, `code`, and optional `fieldErrors`.
 */
async function request(path, init = {}) {
  const url = `${API_ROOT}${path}`;
  const headers = {
    Accept: "application/json",
    "Content-Type": "application/json",
    ...init.headers,
  };

  let response;
  try {
    response = await fetch(url, { ...init, headers, credentials: "include" });
  } catch (cause) {
    const error = new Error(NETWORK_ERROR_MESSAGE);
    error.status = null;
    error.code = "network";
    error.cause = cause;
    throw error;
  }

  let body = null;
  try {
    body = await response.json();
  } catch {
    body = null;
  }

  if (!response.ok) {
    const message =
      (body && typeof body.message === "string" && body.message) ||
      `Request failed (HTTP ${response.status}).`;
    const error = new Error(message);
    error.status = response.status;
    error.code = statusToCode(response.status);
    if (body && body.data && typeof body.data === "object") {
      error.fieldErrors = body.data;
    }
    throw error;
  }

  return { status: response.status, body };
}

/**
 * Register a new user with the V2 backend.
 *
 * Request DTO (RegistrationRequest):
 *   { fullName, email, password, mobileNumber, accountType }
 *
 * Backend returns HTTP 202 Accepted with data: null. There is no userId or
 * user details in the response; email delivery is handled asynchronously by
 * the backend outbox.
 *
 * @param {Object} payload
 * @returns {Promise<{ok: boolean, status: number, data: any, message: string}>}
 */
export async function registerUser(payload) {
  const { status, body } = await request("/registrations", {
    method: "POST",
    body: JSON.stringify(payload),
  });

  return {
    ok: true,
    status,
    data: body && "data" in body ? body.data : null,
    message: body?.message || "Registration accepted",
  };
}

/**
 * Verify an OTP code against the V2 backend.
 *
 * Request DTO (EmailVerificationRequest):
 *   { email, otp }
 *
 * @param {Object} payload
 * @returns {Promise<{ok: boolean, status: number, data: any, message: string}>}
 */
export async function verifyOtp(payload) {
  const { status, body } = await request("/email-verification/verify", {
    method: "POST",
    body: JSON.stringify(payload),
  });

  return {
    ok: true,
    status,
    data: body && "data" in body ? body.data : null,
    message: body?.message || "Email verified successfully",
  };
}

/**
 * Resend a verification OTP to the given email.
 *
 * Request DTO (ResendVerificationRequest):
 *   { email }
 *
 * The backend returns the same generic response for every address so this
 * call must never claim the account exists or that an email was delivered.
 *
 * @param {Object} payload
 * @returns {Promise<{ok: boolean, status: number, data: any, message: string}>}
 */
export async function resendOtp(payload) {
  const { status, body } = await request("/email-verification/resend", {
    method: "POST",
    body: JSON.stringify(payload),
  });

  return {
    ok: true,
    status,
    data: body && "data" in body ? body.data : null,
    message: body?.message || RESEND_GENERIC_MESSAGE,
  };
}

/**
 * Wraps a service call so UI components receive a uniform result instead of
 * an exception:
 *   success -> { ok: true, status, data, message }
 *   failure -> { ok: false, status, code, error, fieldErrors? }
 *
 * @param {Promise<Object>} promise
 * @returns {Promise<Object>}
 */
export async function withNetworkError(promise) {
  try {
    const result = await promise;
    return { ...result, ok: true };
  } catch (error) {
    return {
      ok: false,
      status: error?.status ?? null,
      code: error?.code || "request-failed",
      error: error?.message || NETWORK_ERROR_MESSAGE,
      ...(error?.fieldErrors ? { fieldErrors: error.fieldErrors } : {}),
    };
  }
}
