import { useEffect, useRef } from "react";
import { useApiIsLoaded, useMap } from "@vis.gl/react-google-maps";
import { MarkerClusterer } from "@googlemaps/markerclusterer";
import {
  buildClusterIcon,
  buildUserMarkerIcon,
  markerStyleForAccountType,
  toGoogleMapsIcon,
} from "./markerVisuals.js";

function toFiniteCoordinate(value) {
  if (value === null || value === undefined || value === "") return Number.NaN;
  const coordinate = Number(value);
  return Number.isFinite(coordinate) ? coordinate : Number.NaN;
}

function hasValidPublicCoordinates(user) {
  const latitude = toFiniteCoordinate(user?.approximateLatitude);
  const longitude = toFiniteCoordinate(user?.approximateLongitude);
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
 * Renders privacy-safe public user markers and clusters them using Google's
 * official MarkerClusterer. Public coordinates are used exactly as returned by
 * the V2 API; no browser geolocation or private coordinates are involved here.
 */
export default function UserMarkerCluster({
  users = [],
  selectedPublicId = "",
  onSelectUser,
}) {
  const map = useMap();
  const apiLoaded = useApiIsLoaded();
  const onSelectRef = useRef(onSelectUser);
  const selectedPublicIdRef = useRef(selectedPublicId);
  const entriesRef = useRef(new Map());
  const clustererRef = useRef(null);

  useEffect(() => {
    onSelectRef.current = onSelectUser;
  }, [onSelectUser]);

  useEffect(() => {
    if (!map || !apiLoaded) return undefined;

    const mapsApi = globalThis.google?.maps;
    const Marker = mapsApi?.Marker;
    if (!Marker) return undefined;

    const entries = new Map();
    const markers = [];

    for (const user of Array.isArray(users) ? users : []) {
      if (!user?.publicId || !hasValidPublicCoordinates(user)) continue;

      const style = markerStyleForAccountType(user.accountType);
      const selected = user.publicId === selectedPublicIdRef.current;
      const marker = new Marker({
        position: {
          lat: Number(user.approximateLatitude),
          lng: Number(user.approximateLongitude),
        },
        title: `${user.displayName || "Community member"} — ${style.label}`,
        icon: toGoogleMapsIcon(
          buildUserMarkerIcon(user.accountType, { selected }),
          mapsApi,
        ),
        zIndex: selected ? 1000 : 1,
      });

      const listener = marker.addListener?.("click", () => {
        onSelectRef.current?.(user);
      });
      entries.set(user.publicId, { marker, user, listener });
      markers.push(marker);
    }

    entriesRef.current = entries;

    if (markers.length === 0) {
      clustererRef.current?.clearMarkers?.();
      clustererRef.current?.setMap?.(null);
      clustererRef.current = null;
      return () => {
        if (entriesRef.current === entries) {
          entriesRef.current = new Map();
        }
      };
    }

    const renderer = {
      render: (cluster) =>
        new Marker({
          position: cluster.position,
          icon: toGoogleMapsIcon(
            buildClusterIcon(cluster.count),
            mapsApi,
          ),
          title: `${cluster.count} community profiles in this area`,
          zIndex: 1000 + cluster.count,
        }),
    };

    const clusterer = new MarkerClusterer({ map, markers, renderer });
    clustererRef.current = clusterer;

    return () => {
      for (const entry of entries.values()) {
        entry.listener?.remove?.();
        entry.marker.setMap?.(null);
      }
      clusterer.clearMarkers?.();
      clusterer.setMap?.(null);
      if (clustererRef.current === clusterer) {
        clustererRef.current = null;
      }
      if (entriesRef.current === entries) {
        entriesRef.current = new Map();
      }
    };
  }, [map, apiLoaded, users]);

  useEffect(() => {
    selectedPublicIdRef.current = selectedPublicId;
    for (const [publicId, entry] of entriesRef.current.entries()) {
      const selected = publicId === selectedPublicId;
      entry.marker.setIcon?.(
        toGoogleMapsIcon(
          buildUserMarkerIcon(entry.user.accountType, { selected }),
          globalThis.google?.maps,
        ),
      );
      entry.marker.setZIndex?.(selected ? 1000 : 1);
    }
  }, [selectedPublicId]);

  return null;
}
