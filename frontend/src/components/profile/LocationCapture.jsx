import { useState } from "react";
import { FieldError } from "./ProfileFormFields.jsx";

/**
 * Manual country/state/city location entry plus an optional browser-location
 * capture. Geolocation is requested ONLY when the user clicks the button
 * (never on mount, never watchPosition). A denial or failure never blocks
 * profile completion because manual entry always remains available.
 */
export default function LocationCapture({
  accountType,
  location,
  errors = {},
  onChange,
}) {
  const [geoState, setGeoState] = useState("idle");
  const [geoMessage, setGeoMessage] = useState("");

  const updateLocation = (patch) => {
    onChange({ ...location, ...patch });
  };

  const handleUseCurrentLocation = () => {
    if (
      typeof navigator === "undefined" ||
      !navigator.geolocation ||
      typeof navigator.geolocation.getCurrentPosition !== "function"
    ) {
      setGeoState("unavailable");
      setGeoMessage(
        "Current location is not available in this browser. You can still enter your country, state and city manually.",
      );
      return;
    }

    setGeoState("requesting");
    setGeoMessage("Requesting your current location…");

    navigator.geolocation.getCurrentPosition(
      (position) => {
        const coords = position?.coords || {};
        const latitude = Number(coords.latitude);
        const longitude = Number(coords.longitude);
        const accuracy = Number(coords.accuracy);

        if (
          !Number.isFinite(latitude) ||
          !Number.isFinite(longitude) ||
          latitude < -90 ||
          latitude > 90 ||
          longitude < -180 ||
          longitude > 180
        ) {
          setGeoState("error");
          setGeoMessage(
            "Could not capture a valid location. You can still enter your country, state and city manually.",
          );
          return;
        }

        updateLocation({
          latitude,
          longitude,
          accuracyMetres:
            Number.isFinite(accuracy) && accuracy >= 0 ? accuracy : null,
          capturedAt: new Date().toISOString(),
          source: "BROWSER",
        });
        setGeoState("success");
        setGeoMessage(
          "Current location captured from your browser. You can still edit your country, state and city manually.",
        );
      },
      (error) => {
        setGeoState(error?.code === 1 ? "denied" : "error");
        setGeoMessage(
          error?.code === 1
            ? "Location permission was denied. You can still complete your profile by entering your country, state and city manually."
            : "Could not determine your current location. You can still enter your country, state and city manually.",
        );
      },
      { enableHighAccuracy: false, timeout: 10000, maximumAge: 0 },
    );
  };

  const handleClearLocation = () => {
    updateLocation({
      latitude: null,
      longitude: null,
      accuracyMetres: null,
      capturedAt: null,
      source: "MANUAL",
    });
    setGeoState("idle");
    setGeoMessage("Using manually entered location.");
  };

  const stateRequired = accountType === "ACADEMIA";
  const hasBrowserLocation = location?.source === "BROWSER";
  const locationErrorMessages = Object.entries(errors)
    .filter(
      ([key]) =>
        key.startsWith("location.") &&
        !["location.country", "location.state", "location.city"].includes(key),
    )
    .map(([, message]) => message)
    .filter((message, index, all) => message && all.indexOf(message) === index);

  return (
    <section className="reg-group" aria-labelledby="profile-location-heading">
      <h3 id="profile-location-heading">Where you are based</h3>
      <div className="reg-grid">
        <div className="reg-field">
          <label htmlFor="profile-location-country">
            Country <span className="profile-required">*</span>
          </label>
          <input
            id="profile-location-country"
            name="country"
            type="text"
            value={location.country}
            onChange={(event) => updateLocation({ country: event.target.value })}
            maxLength={80}
            required
            aria-invalid={errors["location.country"] ? "true" : undefined}
          />
          <FieldError error={errors["location.country"]} />
        </div>

        <div className="reg-field">
          <label htmlFor="profile-location-state">
            State {stateRequired && <span className="profile-required">*</span>}
          </label>
          <input
            id="profile-location-state"
            name="state"
            type="text"
            value={location.state}
            onChange={(event) => updateLocation({ state: event.target.value })}
            maxLength={80}
            required={stateRequired}
            aria-invalid={errors["location.state"] ? "true" : undefined}
          />
          <FieldError error={errors["location.state"]} />
        </div>

        <div className="reg-field">
          <label htmlFor="profile-location-city">
            City <span className="profile-required">*</span>
          </label>
          <input
            id="profile-location-city"
            name="city"
            type="text"
            value={location.city}
            onChange={(event) => updateLocation({ city: event.target.value })}
            maxLength={80}
            required
            aria-invalid={errors["location.city"] ? "true" : undefined}
          />
          <FieldError error={errors["location.city"]} />
        </div>
      </div>

      <div className="profile-geo">
        <div className="profile-geo-actions">
          <button
            className="btn o sm"
            type="button"
            onClick={handleUseCurrentLocation}
            disabled={geoState === "requesting"}
          >
            {geoState === "requesting"
              ? "Getting current location…"
              : "Use my current location"}
          </button>
          {hasBrowserLocation && (
            <button
              className="btn o sm"
              type="button"
              onClick={handleClearLocation}
            >
              Remove captured location
            </button>
          )}
        </div>
        <p className="reg-hint profile-hint">
          Optional. Captured coordinates are used only to understand regional
          demand and are never shown publicly. You can always complete your
          profile with manually entered country, state and city.
        </p>
        {geoMessage && (
          <p
            className={`profile-geo-status profile-geo-${geoState}`}
            role="status"
          >
            {geoMessage}
          </p>
        )}
        {locationErrorMessages.length > 0 && (
          <div className="profile-field-error" role="alert">
            {locationErrorMessages.join(" ")}
          </div>
        )}
      </div>
    </section>
  );
}
