/**
 * V2 Profile API client.
 *
 * Contracts verified against the backend:
 * - GET /api/v2/auth/csrf    -> raw CsrfTokenResponse { headerName, parameterName, token }
 * - GET /api/v2/profile/me   -> ApiResponse<ProfileResponse>
 * - PUT /api/v2/profile/me   -> ApiResponse<ProfileResponse>
 *
 * The session cookie is HttpOnly and managed by the browser; the CSRF token is
 * kept only in module memory (never localStorage/sessionStorage). Every request
 * includes credentials so the browser sends the V2 session cookie.
 */

const API_BASE_URL = (
  import.meta.env.VITE_API_BASE_URL || "http://localhost:8080"
).replace(/\/$/, "");

const API_ROOT = `${API_BASE_URL}/api/v2`;

const NETWORK_ERROR_MESSAGE =
  "Could not reach the server. Check your connection and try again.";

/** Module-memory CSRF token: { headerName, parameterName, token } */
let csrfToken = null;

/** Test helper: clears the in-memory CSRF cache. */
export function resetCsrfCache() {
  csrfToken = null;
}

export function getCachedCsrfToken() {
  return csrfToken;
}

function statusToCode(status) {
  if (status === null || status === undefined) return "network";
  if (status === 400 || status === 422) return "invalid-request";
  if (status === 401) return "unauthenticated";
  if (status === 403) return "forbidden";
  if (status === 404) return "not-found";
  if (status === 409) return "conflict";
  if (status === 429) return "rate-limited";
  if (status === 503) return "service-unavailable";
  if (status >= 500) return "server-error";
  return "request-failed";
}

async function readJson(response) {
  try {
    return await response.json();
  } catch {
    return null;
  }
}

async function fetchJson(path, init = {}) {
  const url = `${API_ROOT}${path}`;
  const headers = {
    Accept: "application/json",
    ...init.headers,
  };

  let response;
  try {
    response = await fetch(url, {
      ...init,
      headers,
      credentials: "include",
    });
  } catch (cause) {
    const error = new Error(NETWORK_ERROR_MESSAGE);
    error.status = null;
    error.code = "network";
    error.cause = cause;
    throw error;
  }

  const body = await readJson(response);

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
 * Fetches and caches the CSRF token. Pass `{ force: true }` (or call
 * refreshCsrfToken) after the session rotates on OTP verification.
 */
export async function getCsrfToken({ force = false } = {}) {
  if (!force && csrfToken && csrfToken.headerName && csrfToken.token) {
    return csrfToken;
  }

  const { body } = await fetchJson("/auth/csrf", { method: "GET" });
  const headerName =
    body && typeof body.headerName === "string" ? body.headerName : "";
  const token = body && typeof body.token === "string" ? body.token : "";
  const parameterName =
    body && typeof body.parameterName === "string" ? body.parameterName : "";

  if (!headerName || !token) {
    const error = new Error("Could not establish a secure session. Please try again.");
    error.status = null;
    error.code = "invalid-response";
    throw error;
  }

  csrfToken = { headerName, parameterName, token };
  return csrfToken;
}

export async function refreshCsrfToken() {
  return getCsrfToken({ force: true });
}

/** GET /api/v2/profile/me */
export async function getMyProfile() {
  const { status, body } = await fetchJson("/profile/me", { method: "GET" });
  return {
    status,
    data: body && "data" in body ? body.data : null,
    message: body?.message || "Profile retrieved successfully",
  };
}

/**
 * PUT /api/v2/profile/me with the backend-returned CSRF header.
 * Uses the full-replacement payload supplied by the caller.
 */
export async function updateMyProfile(payload) {
  const csrf = await getCsrfToken();
  let result;
  try {
    result = await fetchJson("/profile/me", {
      method: "PUT",
      headers: {
        "Content-Type": "application/json",
        [csrf.headerName]: csrf.token,
      },
      body: JSON.stringify(payload),
    });
  } catch (error) {
    if (error?.status === 403 || error?.status === 401) {
      // Drop a possibly stale CSRF token so a later retry bootstraps a fresh one.
      csrfToken = null;
    }
    throw error;
  }

  const { status, body } = result;
  return {
    status,
    data: body && "data" in body ? body.data : null,
    message: body?.message || "Profile saved successfully",
  };
}

/**
 * Wraps a service call so UI components receive a uniform result:
 *   success -> { ok: true, status, data, message }
 *   failure -> { ok: false, status, code, error, fieldErrors? }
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
