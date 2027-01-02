import { useEffect } from "react";
import { useMap } from "@vis.gl/react-google-maps";
import { LOCATION_FOCUS_ZOOM } from "./mapConstants.js";

function toFiniteCoordinate(value) {
  if (value === null || value === undefined || value === "") return Number.NaN;
  const coordinate = Number(value);
  return Number.isFinite(coordinate) ? coordinate : Number.NaN;
}

function validCoordinates(latitude, longitude) {
  return (
    Number.isFinite(latitude) &&
    Number.isFinite(longitude) &&
    latitude >= -90 &&
    latitude <= 90 &&
    longitude >= -180 &&
    longitude <= 180
  );
}

/**
 * Moves the map only in response to explicit user actions: choosing "Center on
 * my location" or selecting a public marker. It never reads geolocation.
 */
export default function MapFocusController({ locationFocus, selectedUser }) {
  const map = useMap();

  useEffect(() => {
    if (!map || !locationFocus) return;
    const latitude = toFiniteCoordinate(locationFocus.latitude);
    const longitude = toFiniteCoordinate(locationFocus.longitude);
    if (!validCoordinates(latitude, longitude)) return;
    map.panTo?.({ lat: latitude, lng: longitude });
    map.setZoom?.(LOCATION_FOCUS_ZOOM);
  }, [map, locationFocus]);

  useEffect(() => {
    if (!map || !selectedUser) return;
    const latitude = toFiniteCoordinate(selectedUser.approximateLatitude);
    const longitude = toFiniteCoordinate(selectedUser.approximateLongitude);
    if (!validCoordinates(latitude, longitude)) return;
    map.panTo?.({ lat: latitude, lng: longitude });
  }, [map, selectedUser]);

  return null;
}
