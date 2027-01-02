export default function MapConfigurationError() {
  return (
    <section
      className="map-config-error"
      role="alert"
      aria-labelledby="map-config-error-heading"
    >
      <span className="map-state-icon" aria-hidden="true">
        !
      </span>
      <h2 id="map-config-error-heading">Google Maps is not configured</h2>
      <p>
        The interactive community map needs a public Google Maps JavaScript API
        key before it can load.
      </p>
      <p className="map-config-error-detail">
        Set <code>VITE_GOOGLE_MAPS_API_KEY</code> for the frontend build and
        rebuild the app. The key is used only in the browser and is never sent
        to the backend.
      </p>
    </section>
  );
}
