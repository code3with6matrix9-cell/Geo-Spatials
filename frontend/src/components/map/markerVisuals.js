import { ACCOUNT_TYPE_LABELS } from "../../lib/profileOptions.js";

/**
 * Distinct, accessible marker styles for every V2 account type. Shape and a
 * letter label accompany color so account types are not distinguished by color
 * alone.
 */
export const ACCOUNT_TYPE_MARKER_STYLES = Object.freeze({
  LEARNER: Object.freeze({
    shape: "circle",
    color: "#0b6bcb",
    letter: "L",
    label: ACCOUNT_TYPE_LABELS.LEARNER,
  }),
  TRAINER: Object.freeze({
    shape: "pin",
    color: "#157f3d",
    letter: "T",
    label: ACCOUNT_TYPE_LABELS.TRAINER,
  }),
  PARTNER: Object.freeze({
    shape: "square",
    color: "#b45309",
    letter: "P",
    label: ACCOUNT_TYPE_LABELS.PARTNER,
  }),
  ACADEMIA: Object.freeze({
    shape: "diamond",
    color: "#6d28d9",
    letter: "A",
    label: ACCOUNT_TYPE_LABELS.ACADEMIA,
  }),
});

const FALLBACK_STYLE = ACCOUNT_TYPE_MARKER_STYLES.LEARNER;

export function markerStyleForAccountType(accountType) {
  const key = String(accountType || "").toUpperCase();
  return ACCOUNT_TYPE_MARKER_STYLES[key] || FALLBACK_STYLE;
}

function toDataUri(svg) {
  return `data:image/svg+xml;charset=UTF-8,${encodeURIComponent(
    svg.replace(/\s+/g, " ").trim(),
  )}`;
}

function shapeMarkup(style) {
  switch (style.shape) {
    case "pin":
      return `<path d="M20 3C12.8 3 7 8.8 7 16c0 9.7 11.9 19.7 12.4 20.1a1 1 0 0 0 1.2 0C21.1 35.7 33 25.7 33 16 33 8.8 27.2 3 20 3z" fill="${style.color}" stroke="#ffffff" stroke-width="3" stroke-linejoin="round"/>`;
    case "square":
      return `<rect x="6" y="6" width="28" height="28" rx="5" fill="${style.color}" stroke="#ffffff" stroke-width="3"/>`;
    case "diamond":
      return `<polygon points="20,3 37,20 20,37 3,20" fill="${style.color}" stroke="#ffffff" stroke-width="3" stroke-linejoin="round"/>`;
    case "circle":
    default:
      return `<circle cx="20" cy="20" r="15" fill="${style.color}" stroke="#ffffff" stroke-width="3"/>`;
  }
}

/**
 * Returns a self-contained SVG data URI plus dimensions/anchor metadata. The
 * component converts it to google.maps.Icon once the Maps API is loaded.
 */
export function buildUserMarkerIcon(accountType, { selected = false } = {}) {
  const style = markerStyleForAccountType(accountType);
  const ring = selected
    ? `<circle cx="20" cy="20" r="19" fill="none" stroke="${style.color}" stroke-opacity="0.35" stroke-width="3"/>`
    : "";
  const labelY = style.shape === "pin" ? "19" : "20";
  const svg = `
    <svg xmlns="http://www.w3.org/2000/svg" width="40" height="40" viewBox="0 0 40 40" role="img" aria-label="${style.label} marker">
      ${ring}
      ${shapeMarkup(style)}
      <text x="20" y="${labelY}" text-anchor="middle" dominant-baseline="central" font-family="Inter, Arial, sans-serif" font-size="17" font-weight="700" fill="#ffffff">${style.letter}</text>
    </svg>
  `;
  return {
    url: toDataUri(svg),
    width: 40,
    height: 40,
    anchorX: 20,
    anchorY: style.shape === "pin" ? 36 : 20,
    accountType: String(accountType || "").toUpperCase(),
    selected: Boolean(selected),
  };
}

export function buildClusterIcon(count) {
  const safeCount = Math.max(1, Number(count) || 1);
  const label = safeCount > 999 ? "999+" : String(safeCount);
  const radius = safeCount >= 100 ? 21 : 19;
  const svg = `
    <svg xmlns="http://www.w3.org/2000/svg" width="48" height="48" viewBox="0 0 48 48" role="img" aria-label="${safeCount} profiles in this area">
      <circle cx="24" cy="24" r="${radius + 3}" fill="#087f9a" fill-opacity="0.18"/>
      <circle cx="24" cy="24" r="${radius}" fill="#086f88" stroke="#ffffff" stroke-width="3"/>
      <text x="24" y="25" text-anchor="middle" dominant-baseline="central" font-family="Inter, Arial, sans-serif" font-size="${label.length > 3 ? "11" : "14"}" font-weight="700" fill="#ffffff">${label}</text>
    </svg>
  `;
  return {
    url: toDataUri(svg),
    width: 48,
    height: 48,
    anchorX: 24,
    anchorY: 24,
    count: safeCount,
  };
}

export function toGoogleMapsIcon(visual, mapsApi = globalThis.google?.maps) {
  if (!visual) return undefined;
  if (!mapsApi?.Size) {
    return { url: visual.url };
  }
  const icon = {
    url: visual.url,
    scaledSize: new mapsApi.Size(visual.width, visual.height),
  };
  if (visual.anchorX !== undefined && visual.anchorY !== undefined && mapsApi.Point) {
    icon.anchor = new mapsApi.Point(visual.anchorX, visual.anchorY);
  }
  return icon;
}
