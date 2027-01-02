/**
 * Public V2 discovery map API client.
 *
 * Only the privacy-safe public map endpoints are requested:
 * - GET /api/v2/map/users
 * - GET /api/v2/map/filters
 * - GET /api/v2/map/users/{publicId}
 *
 * No authentication, CSRF token, private profile data, or exact location is
 * ever sent or requested by this client.
 */

const API_BASE_URL = (
  import.meta.env.VITE_API_BASE_URL || "http://localhost:8080"
).replace(/\/$/, "");
const API_ROOT = `${API_BASE_URL}/api/v2/map`;

const NETWORK_ERROR_MESSAGE =
  "Could not reach the community map service. Check your connection and try again.";

export class MapServiceError extends Error {
  constructor(message, { status = null, code = "map-request-failed" } = {}) {
    super(message);
    this.name = "MapServiceError";
    this.status = status;
    this.code = code;
  }
}

function statusToCode(status) {
  if (status === null || status === undefined) return "network";
  if (status === 400 || status === 422) return "invalid-request";
  if (status === 404) return "not-found";
  if (status === 429) return "rate-limited";
  if (status >= 500) return "server-error";
  return "map-request-failed";
}

function defaultMessageForStatus(status) {
  if (status === 429) {
    return "Too many map requests. Please wait a moment and try again.";
  }
  if (status >= 500) {
    return "The community map service is temporarily unavailable. Please try again later.";
  }
  return `Could not load map data (HTTP ${status}).`;
}

async function readJson(response) {
  try {
    return await response.json();
  } catch {
    return null;
  }
}

async function request(path, { signal } = {}) {
  let response;
  try {
    response = await fetch(`${API_ROOT}${path}`, {
      method: "GET",
      signal,
      headers: { Accept: "application/json" },
    });
  } catch (cause) {
    if (cause?.name === "AbortError") {
      throw cause;
    }
    throw new MapServiceError(NETWORK_ERROR_MESSAGE, {
      status: null,
      code: "network",
    });
  }

  const body = await readJson(response);
  if (!response.ok) {
    const message =
      (body && typeof body.message === "string" && body.message) ||
      defaultMessageForStatus(response.status);
    throw new MapServiceError(message, {
      status: response.status,
      code: statusToCode(response.status),
    });
  }

  return body && typeof body === "object" && "data" in body ? body.data : body;
}

/**
 * GET /api/v2/map/users with optional combined filters and bounded pagination.
 */
export async function getMapUsers(
  {
    accountType = "",
    country = "",
    state = "",
    city = "",
    technology = "",
    search = "",
    page = 0,
    size = 20,
  } = {},
  { signal } = {},
) {
  const params = new URLSearchParams();
  const appendText = (key, value) => {
    if (typeof value === "string" && value.trim() !== "") {
      params.set(key, value.trim());
    }
  };

  appendText("accountType", accountType);
  appendText("country", country);
  appendText("state", state);
  appendText("city", city);
  appendText("technology", technology);
  appendText("search", search);
  if (Number.isInteger(page) && page >= 0) {
    params.set("page", String(page));
  }
  if (Number.isInteger(size) && size > 0) {
    params.set("size", String(size));
  }

  const query = params.toString();
  const data = await request(`/users${query ? `?${query}` : ""}`, { signal });
  return {
    users: Array.isArray(data?.users) ? data.users : [],
    page: Number.isInteger(data?.page) ? data.page : Number(page) || 0,
    size: Number.isInteger(data?.size) ? data.size : Number(size) || 20,
    totalElements:
      Number.isFinite(data?.totalElements) ? data.totalElements : 0,
    totalPages: Number.isInteger(data?.totalPages) ? data.totalPages : 0,
    hasMore: Boolean(data?.hasMore),
  };
}

/** GET /api/v2/map/filters */
export async function getMapFilters({ signal } = {}) {
  const data = await request("/filters", { signal });
  return {
    accountTypes: Array.isArray(data?.accountTypes) ? data.accountTypes : [],
    countries: Array.isArray(data?.countries) ? data.countries : [],
    states: Array.isArray(data?.states) ? data.states : [],
    cities: Array.isArray(data?.cities) ? data.cities : [],
    technologies: Array.isArray(data?.technologies) ? data.technologies : [],
  };
}

/** GET /api/v2/map/users/{publicId} */
export async function getMapUser(publicId, { signal } = {}) {
  if (typeof publicId !== "string" || publicId.trim() === "") {
    throw new MapServiceError("A map user identifier is required.", {
      status: 400,
      code: "invalid-argument",
    });
  }
  return request(`/users/${encodeURIComponent(publicId.trim())}`, { signal });
}

// Backwards-compatible names are intentionally not exported: the old /api/v1
// aggregate map contract is no longer used by the application.
