import { useRef, useState } from "react";
import {
  APIProvider,
  ControlPosition,
  Map,
  MapControl,
} from "@vis.gl/react-google-maps";
import { getGoogleMapsApiKey } from "../../config/googleMaps.js";
import MapConfigurationError from "./MapConfigurationError.jsx";
import MapControls from "./MapControls.jsx";
import MapFocusController from "./MapFocusController.jsx";
import UserMarkerCluster from "./UserMarkerCluster.jsx";
import {
  DEFAULT_MAP_CENTER,
  DEFAULT_MAP_ZOOM,
} from "./mapConstants.js";

const MAP_INIT_ERROR_MESSAGE =
  "The Google Map could not be loaded. Check the Maps API key restrictions, billing, and network connection, then refresh.";

/**
 * Official Google Maps JavaScript API view via @vis.gl/react-google-maps.
 * The API key comes only from frontend build configuration; when missing we
 * render a clear configuration error instead of crashing.
 */
export default function GoogleMapView({
  users = [],
  selectedUser = null,
  onSelectUser,
  locationFocus = null,
  apiKey = getGoogleMapsApiKey(),
}) {
  const containerRef = useRef(null);
  const [engineStatus, setEngineStatus] = useState("loading");

  if (!apiKey) {
    return <MapConfigurationError />;
  }

  return (
    <div className="map-view-shell" ref={containerRef}>
      <APIProvider
        apiKey={apiKey}
        libraries={["marker"]}
        onLoad={() => setEngineStatus("ready")}
        onError={() => setEngineStatus("error")}
      >
        <Map
          id="public-discovery-map"
          defaultCenter={DEFAULT_MAP_CENTER}
          defaultZoom={DEFAULT_MAP_ZOOM}
          gestureHandling="greedy"
          disableDefaultUI
          zoomControl={false}
          fullscreenControl={false}
          mapTypeControl={false}
          streetViewControl={false}
          clickableIcons={false}
          style={{ width: "100%", height: "100%" }}
        >
          <UserMarkerCluster
            users={users}
            selectedPublicId={selectedUser?.publicId || ""}
            onSelectUser={onSelectUser}
          />
          <MapFocusController
            locationFocus={locationFocus}
            selectedUser={selectedUser}
          />
          <MapControl position={ControlPosition.RIGHT_TOP}>
            <MapControls containerRef={containerRef} />
          </MapControl>
        </Map>
      </APIProvider>

      {engineStatus === "loading" && (
        <div className="map-engine-state" role="status">
          Loading Google Map…
        </div>
      )}
      {engineStatus === "error" && (
        <div
          className="map-engine-state map-engine-state--error"
          role="alert"
        >
          <strong>Google Map unavailable</strong>
          <p>{MAP_INIT_ERROR_MESSAGE}</p>
        </div>
      )}
    </div>
  );
}
