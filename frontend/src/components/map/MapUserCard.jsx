import {
  ACCOUNT_TYPE_LABELS,
  TECHNOLOGY_OPTIONS,
  optionLabel,
} from "../../lib/profileOptions.js";
import { markerStyleForAccountType } from "./markerVisuals.js";

export default function MapUserCard({ user, onClose }) {
  if (!user) return null;

  const style = markerStyleForAccountType(user.accountType);
  const accountLabel =
    ACCOUNT_TYPE_LABELS[user.accountType] || user.accountType || "Community member";
  const locationParts = [user.city, user.state, user.country].filter(
    (part) => typeof part === "string" && part.trim() !== "",
  );
  const technologies = Array.isArray(user.technologies)
    ? user.technologies
    : [];

  return (
    <aside
      className="map-user-card"
      aria-labelledby="map-user-card-heading"
    >
      <button
        type="button"
        className="map-user-card-close"
        onClick={onClose}
        aria-label="Close profile card"
      >
        ×
      </button>

      <span
        className={`map-user-type map-user-type--${user.accountType?.toLowerCase() || "unknown"}`}
      >
        <span
          className="map-user-type-dot"
          style={{ backgroundColor: style.color }}
          aria-hidden="true"
        >
          {style.letter}
        </span>
        {accountLabel}
      </span>

      <h2 id="map-user-card-heading">
        {user.displayName || "Community member"}
      </h2>

      {user.designation && (
        <p className="map-user-designation">{user.designation}</p>
      )}
      {user.organisationName && (
        <p className="map-user-organisation">{user.organisationName}</p>
      )}

      {locationParts.length > 0 && (
        <p className="map-user-location">
          <span>Approximate location</span>
          {locationParts.join(", ")}
        </p>
      )}

      {user.description && (
        <p className="map-user-description">{user.description}</p>
      )}

      {technologies.length > 0 && (
        <ul className="map-tech-list" aria-label="Technologies">
          {technologies.map((technology) => (
            <li key={technology}>
              {optionLabel(TECHNOLOGY_OPTIONS, technology) || technology}
            </li>
          ))}
        </ul>
      )}

      <p className="map-user-privacy">
        Public profile only. Locations are shown at state or country level and
        never as exact coordinates.
      </p>
    </aside>
  );
}
