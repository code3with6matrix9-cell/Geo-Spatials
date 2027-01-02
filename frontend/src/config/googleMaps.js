/**
 * Google Maps JavaScript API configuration.
 *
 * The key is a browser-safe public Maps key embedded at build time. It must be
 * restricted in Google Cloud (HTTP referrers + Maps JavaScript API only) and is
 * intentionally never read from or sent to the backend.
 */
export function getGoogleMapsApiKey() {
  const raw = import.meta.env.VITE_GOOGLE_MAPS_API_KEY;
  return typeof raw === "string" ? raw.trim() : "";
}

export function isGoogleMapsConfigured() {
  return getGoogleMapsApiKey().length > 0;
}
