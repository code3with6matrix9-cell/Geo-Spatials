/**
 * Public Hybrid Community Map API client.
 *
 * Only aggregate, privacy-safe data is requested. The client never sends or
 * receives member identifiers or individual coordinates.
 */

const API_BASE_URL = (
  import.meta.env.VITE_API_BASE_URL || "https://api.geospatials.org"
).replace(/\/$/, "");
const API_ROOT = `${API_BASE_URL}/api/v1/map`;

export class MapDataUnavailableError extends Error {
  constructor(message = "The community distribution API is not available yet.") {
    super(message);
    this.name = "MapDataUnavailableError";
  }
}

export class MapServiceError extends Error {
  constructor(message, { status = null, code = "map-request-failed" } = {}) {
    super(message);
    this.name = "MapServiceError";
    this.status = status;
    this.code = code;
  }
}

async function request(path, { signal } = {}) {
  let response;
  try {
    response = await fetch(`${API_ROOT}${path}`, {
      signal,
      headers: { Accept: "application/json" },
    });
  } catch (error) {
    if (error?.name === "AbortError") throw error;
    throw new MapServiceError(
      "Could not reach the community map service. Check that the backend is running.",
      { code: "network" },
    );
  }

  if (response.status === 429) {
    throw new MapServiceError(
      "Too many map requests. Please wait a moment and try again.",
      { status: 429, code: "rate-limited" },
    );
  }

  if (!response.ok) {
    let message = `Map request failed (HTTP ${response.status}).`;
    try {
      const payload = await response.json();
      message = payload?.message || payload?.error || message;
    } catch {
      // Keep the fallback message when the response is not JSON.
    }
    throw new MapServiceError(message, {
      status: response.status,
      code: response.status === 404 ? "not-found" : "request-failed",
    });
  }

  return response.json();
}

export function getCommunityAggregates({ country, state, role, level, signal } = {}) {
  const params = new URLSearchParams();
  if (country) params.set("country", country);
  if (state) params.set("state", state);
  if (role) params.set("role", role);
  if (level) params.set("level", level);
  const query = params.toString();
  return request(`/aggregates${query ? `?${query}` : ""}`, { signal });
}

export function getFilterOptions({ country, signal } = {}) {
  const params = new URLSearchParams();
  if (country) params.set("country", country);
  const query = params.toString();
  return request(`/filter-options${query ? `?${query}` : ""}`, { signal });
}
