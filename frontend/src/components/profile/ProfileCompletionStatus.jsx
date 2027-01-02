import {
  ACCOUNT_SUMMARY_FIELDS,
  ACCOUNT_TYPE_LABELS,
  LOCATION_SOURCE_LABELS,
  optionLabel,
  optionsLabel,
} from "../../lib/profileOptions.js";

function displayFieldValue(field, profile) {
  const raw = profile?.[field.key];

  if (field.collection) {
    if (!Array.isArray(raw) || raw.length === 0) return "Not provided";
    return optionsLabel(field.options, raw) || raw.join(", ");
  }

  if (raw === null || raw === undefined || raw === "") return "Not provided";
  if (field.options) return optionLabel(field.options, raw);
  if (field.suffix) return `${raw}${field.suffix}`;
  return String(raw);
}

function formatCapturedAt(value) {
  if (!value) return "";
  const date = new Date(value);
  if (Number.isNaN(date.getTime())) return String(value);
  return date.toLocaleString();
}

/**
 * Completion screen shown only after the backend confirms a successful PUT.
 * It intentionally shows only the city/state/country and source, never
 * latitude, longitude or accuracy values.
 */
export default function ProfileCompletionStatus({ profile, message, onEdit }) {
  const accountType = profile?.accountType;
  const accountLabel = ACCOUNT_TYPE_LABELS[accountType] || accountType || "";
  const summaryFields = ACCOUNT_SUMMARY_FIELDS[accountType] || [];
  const location = profile?.location || null;
  const locationText = location
    ? [location.city, location.state, location.country]
        .filter((part) => part !== null && part !== undefined && part !== "")
        .join(", ") || "Not provided"
    : "Not provided";
  const sourceLabel = location?.source
    ? LOCATION_SOURCE_LABELS[location.source] || location.source
    : "Not provided";
  const capturedLabel = formatCapturedAt(location?.capturedAt);
  const locationResolvable = location?.city || location?.state;

  return (
    <section
      className="profile-card profile-success"
      aria-labelledby="profile-saved-heading"
    >
      <div className="profile-success-head">
        <span className="done-check" aria-hidden="true">
          ✓
        </span>
        <div>
          <span className="profile-step">PROFILE COMPLETE</span>
          <h2 id="profile-saved-heading">Profile saved successfully</h2>
          <p role="status">{message || "Your profile has been saved."}</p>
        </div>
      </div>

      <div className="profile-success-meta">
        <span>Account type</span>
        <strong>{accountLabel}</strong>
      </div>

      <section className="profile-summary-section" aria-labelledby="profile-summary-heading">
        <h3 id="profile-summary-heading">Saved profile summary</h3>
        <dl className="profile-summary">
          <div>
            <dt>Notify on launch</dt>
            <dd>{profile?.notifyOnLaunch ? "Yes" : "No"}</dd>
          </div>
          <div>
            <dt>Consent to contact</dt>
            <dd>{profile?.consentToContact ? "Yes" : "No"}</dd>
          </div>
          <div>
            <dt>Community map visibility</dt>
            <dd>
              {profile?.mapVisible
                ? (locationResolvable
                    ? "Visible (approximate location only)"
                    : "Visible – location not yet resolvable for the public map")
                : "Hidden"}
            </dd>
          </div>
          {summaryFields.map((field) => (
            <div key={field.key}>
              <dt>{field.label}</dt>
              <dd>{displayFieldValue(field, profile)}</dd>
            </div>
          ))}
        </dl>
      </section>

      <section className="profile-summary-section" aria-labelledby="profile-location-summary-heading">
        <h3 id="profile-location-summary-heading">Location summary</h3>
        <dl className="profile-summary">
          <div>
            <dt>Location</dt>
            <dd>{locationText}</dd>
          </div>
          <div>
            <dt>Location source</dt>
            <dd>{sourceLabel}</dd>
          </div>
          {capturedLabel && (
            <div>
              <dt>Captured</dt>
              <dd>{capturedLabel}</dd>
            </div>
          )}
        </dl>
      </section>

      <div className="reg-actions profile-actions">
        <button className="btn sm" type="button" onClick={onEdit}>
          Edit Profile
        </button>
      </div>
    </section>
  );
}
