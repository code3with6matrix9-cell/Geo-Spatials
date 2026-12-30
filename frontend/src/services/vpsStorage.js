/**
 * Geo-Spatials file storage API.
 * Gallery files are stored on the VPS by Spring Boot; this module never calls Supabase.
 */

const API_BASE_URL = (
  import.meta.env.VITE_API_BASE_URL || "http://localhost:8080"
).replace(/\/$/, "");
const API_ROOT = `${API_BASE_URL}/api/v1`;

export class StorageError extends Error {
  constructor(message, { status = null, code = "storage-error" } = {}) {
    super(message);
    this.name = "StorageError";
    this.status = status;
    this.code = code;
  }
}

async function apiRequest(path, { signal } = {}) {
  let response;
  try {
    response = await fetch(`${API_ROOT}${path}`, { signal, headers: { Accept: "application/json" } });
  } catch (error) {
    if (error?.name === "AbortError") throw error;
    throw new StorageError("Could not reach the Geo-Spatials API. Check that the backend is deployed.", { code: "network" });
  }

  if (!response.ok) {
    let message = `Gallery request failed (HTTP ${response.status}).`;
    try {
      const payload = await response.json();
      message = payload?.message || payload?.error || message;
    } catch {
      // Keep the fallback message when the response is not JSON.
    }
    throw new StorageError(message, {
      status: response.status,
      code: response.status === 404 ? "not-found" : response.status === 403 ? "forbidden" : "request-failed",
    });
  }
  return response.json();
}

export function isConfigured() {
  return Boolean(API_BASE_URL);
}

export function listEventFolders() {
  return apiRequest("/gallery/events");
}

export function getEventBySlug(slug) {
  return apiRequest(`/gallery/events/${encodeURIComponent(slug)}`);
}

export function getEventSummary(eventSlug) {
  return apiRequest(`/gallery/events/${encodeURIComponent(eventSlug)}/summary`);
}

export function getEventMedia(eventSlug) {
  return apiRequest(`/gallery/events/${encodeURIComponent(eventSlug)}/files`);
}

/** Return the direct public image endpoint for a database file ID. */
export async function getMediaCandidates(fileId) {
  if (!fileId) return [];
  return [`${API_ROOT}/gallery/files/${encodeURIComponent(fileId)}`];
}

export function getEmergencyCandidate(fileId) {
  if (!fileId) return Promise.resolve(null);
  return Promise.resolve(`${API_ROOT}/gallery/files/${encodeURIComponent(fileId)}`);
}

export function clearStorageCache() {
  // The backend is the source of truth; no client-side listing cache is maintained.
}
