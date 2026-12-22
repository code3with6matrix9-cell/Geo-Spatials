import { useCallback, useEffect, useRef, useState } from "react";
import * as maplibregl from "maplibre-gl";
import maplibreWorkerUrl from "maplibre-gl/dist/maplibre-gl-worker.mjs?url";
import "maplibre-gl/dist/maplibre-gl.css";
import SiteNav from "../components/SiteNav.jsx";
import SiteFooter from "../components/SiteFooter.jsx";
import {
  getCommunityAggregates,
  getFilterOptions,
} from "../services/mapService.js";

const PAGE_TITLE = "Community Map | GEOSPATIALS";
const DEFAULT_MAP_STYLE =
  import.meta.env.VITE_MAP_STYLE_URL || "https://tiles.openfreemap.org/styles/liberty";
const SOURCE_ID = "community-aggregates";
const CIRCLE_LAYER = "community-aggregates-circle";
const LABEL_LAYER = "community-aggregates-label";

const CATEGORIES = [
  { value: "", label: "All categories" },
  { value: "LEARNER", label: "Learners" },
  { value: "EXPERT", label: "Experts" },
  { value: "PARTNER", label: "Partners" },
  { value: "ORGANISATION", label: "Organisations" },
];

const BAND_WEIGHT = {
  "5-9": 1,
  "10-24": 2,
  "25-49": 3,
  "50-99": 4,
  "100+": 5,
};

const EMPTY_COLLECTION = { type: "FeatureCollection", features: [] };

maplibregl.setWorkerUrl(maplibreWorkerUrl);

function toFeatureCollection(groups) {
  return {
    type: "FeatureCollection",
    features: (groups || [])
      .filter((group) => Number.isFinite(group.latitude) && Number.isFinite(group.longitude))
      .map((group) => ({
      type: "Feature",
      geometry: {
        type: "Point",
        coordinates: [group.longitude, group.latitude],
      },
      properties: {
        label: group.state?.name || group.country?.name || "",
        country: group.country?.name || "",
        state: group.state?.name || "",
        band: group.countBand || "",
        categories: (group.categories || [])
          .map((category) => `${category.role}: ${category.countBand}`)
          .join(" · "),
        weight: BAND_WEIGHT[group.countBand] || 1,
      },
    })),
  };
}

function popupContent(properties) {
  const wrapper = document.createElement("div");
  wrapper.className = "m-popup";

  const title = document.createElement("strong");
  title.textContent = properties.label;
  wrapper.appendChild(title);

  const band = document.createElement("p");
  band.textContent = `Community: ${properties.band}`;
  wrapper.appendChild(band);

  if (properties.state && properties.country) {
    const location = document.createElement("p");
    location.className = "m-popup-muted";
    location.textContent = `${properties.state}, ${properties.country}`;
    wrapper.appendChild(location);
  }

  if (properties.categories) {
    const categories = document.createElement("p");
    categories.className = "m-popup-muted";
    categories.textContent = properties.categories;
    wrapper.appendChild(categories);
  }

  const note = document.createElement("p");
  note.className = "m-popup-note";
  note.textContent = "Aggregated band. Individual members are never shown.";
  wrapper.appendChild(note);

  return wrapper;
}

export default function MapPage() {
  const mapContainerRef = useRef(null);
  const mapRef = useRef(null);
  const resizeObserverRef = useRef(null);
  const initAttemptRef = useRef(false);

  const [mapStatus, setMapStatus] = useState("loading");
  const [mapError, setMapError] = useState("");

  const [dataStatus, setDataStatus] = useState("loading");
  const [dataError, setDataError] = useState("");
  const [aggregates, setAggregates] = useState(null);

  const [filterOptions, setFilterOptions] = useState({ countries: [], states: [] });
  const [selectedCountry, setSelectedCountry] = useState("");
  const [selectedState, setSelectedState] = useState("");
  const [selectedRole, setSelectedRole] = useState("");
  const [retryToken, setRetryToken] = useState(0);

  useEffect(() => {
    document.title = PAGE_TITLE;
  }, []);

  // Map initialization and cleanup.
  useEffect(() => {
    if (!mapContainerRef.current || initAttemptRef.current) return undefined;
    initAttemptRef.current = true;
    let cancelled = false;
    let resizeCleanup = null;

    try {
      const map = new maplibregl.Map({
        container: mapContainerRef.current,
        style: DEFAULT_MAP_STYLE,
        center: [78.9629, 20.5937],
        zoom: 3.5,
        attributionControl: true,
        dragRotate: false,
        touchPitch: false,
        renderWorldCopies: false,
      });

      mapRef.current = map;
      map.addControl(new maplibregl.NavigationControl({ showCompass: true }), "top-right");
      map.addControl(new maplibregl.ScaleControl({ unit: "metric" }), "bottom-left");

      let mapLoaded = false;

      map.once("load", () => {
        if (cancelled) return;
        mapLoaded = true;
        map.addSource(SOURCE_ID, { type: "geojson", data: EMPTY_COLLECTION });
        map.addLayer({
          id: CIRCLE_LAYER,
          type: "circle",
          source: SOURCE_ID,
          paint: {
            "circle-radius": [
              "interpolate", ["linear"], ["get", "weight"],
              1, 10, 2, 14, 3, 18, 4, 22, 5, 26,
            ],
            "circle-color": "#087f9a",
            "circle-opacity": 0.72,
            "circle-stroke-color": "#ffffff",
            "circle-stroke-width": 2,
          },
        });
        map.addLayer({
          id: LABEL_LAYER,
          type: "symbol",
          source: SOURCE_ID,
          layout: {
            "text-field": ["get", "label"],
            "text-size": 11,
            "text-offset": [0, 1.6],
            "text-anchor": "top",
            "text-allow-overlap": false,
          },
          paint: {
            "text-color": "#0f2542",
            "text-halo-color": "#ffffff",
            "text-halo-width": 1.5,
          },
        });

        map.on("click", CIRCLE_LAYER, (event) => {
          const feature = event.features?.[0];
          if (!feature) return;
          new maplibregl.Popup({ closeButton: true, maxWidth: "260px" })
            .setLngLat(event.lngLat)
            .setDOMContent(popupContent(feature.properties))
            .addTo(map);
        });
        map.on("mouseenter", CIRCLE_LAYER, () => {
          map.getCanvas().style.cursor = "pointer";
        });
        map.on("mouseleave", CIRCLE_LAYER, () => {
          map.getCanvas().style.cursor = "";
        });

        requestAnimationFrame(() => {
          if (cancelled) return;
          map.resize();
          setMapStatus("ready");
        });
      });

      // MapLibre also emits "error" for non-fatal resource failures (for example a
      // missing tile). Only a failure before the first successful load should take
      // over the whole map with the error state.
      map.on("error", () => {
        if (cancelled || mapLoaded) return;
        setMapStatus("error");
        setMapError(
          "The map style could not be loaded. Check the map style configuration and connection.",
        );
      });

      let resizeFrame = null;
      const resizeMap = () => {
        if (resizeFrame !== null) cancelAnimationFrame(resizeFrame);
        resizeFrame = requestAnimationFrame(() => {
          resizeFrame = null;
          if (!cancelled) map.resize();
        });
      };

      resizeObserverRef.current = new ResizeObserver(resizeMap);
      resizeObserverRef.current.observe(mapContainerRef.current);
      window.addEventListener("resize", resizeMap);

      resizeCleanup = () => {
        window.removeEventListener("resize", resizeMap);
        if (resizeFrame !== null) cancelAnimationFrame(resizeFrame);
      };
    } catch (error) {
      if (!cancelled) {
        setMapStatus("error");
        setMapError(
          error instanceof Error
            ? `The map could not be initialized: ${error.message}`
            : "The map could not be initialized.",
        );
      }
    }

    return () => {
      cancelled = true;
      resizeCleanup?.();
      resizeObserverRef.current?.disconnect();
      resizeObserverRef.current = null;
      mapRef.current?.remove();
      mapRef.current = null;
      initAttemptRef.current = false;
    };
  }, []);

  // Filter options. Re-fetched when the country changes or the user retries.
  useEffect(() => {
    const controller = new AbortController();
    getFilterOptions({ country: selectedCountry || undefined, signal: controller.signal })
      .then((options) => {
        setFilterOptions({
          countries: options.countries || [],
          states: options.states || [],
        });
        setSelectedState((current) => (
          current && !(options.states || []).some((state) => state.id === current)
            ? ""
            : current
        ));
      })
      .catch((error) => {
        if (error?.name === "AbortError") return;
        // Filter options are non-fatal; aggregates still render with an empty selector.
      });
    return () => controller.abort();
  }, [selectedCountry, retryToken]);

  // Aggregate data. A new request cancels the previous one so rapid filter changes
  // never render a stale response.
  useEffect(() => {
    const controller = new AbortController();
    setDataStatus("loading");
    setDataError("");

    getCommunityAggregates({
      country: selectedCountry || undefined,
      state: selectedState || undefined,
      role: selectedRole || undefined,
      signal: controller.signal,
    })
      .then((response) => {
        setAggregates(response);
        setDataStatus((response.groups || []).length ? "ready" : "empty");
      })
      .catch((error) => {
        if (error?.name === "AbortError") return;
        setDataError(error?.message || "The aggregate distribution service could not be reached.");
        setDataStatus("error");
      });

    return () => controller.abort();
  }, [selectedCountry, selectedState, selectedRole, retryToken]);

  // Push aggregate features into MapLibre.
  useEffect(() => {
    const map = mapRef.current;
    if (!map || mapStatus !== "ready") return;
    const source = map.getSource(SOURCE_ID);
    if (source) {
      source.setData(toFeatureCollection(aggregates?.groups));
    }
  }, [aggregates, mapStatus]);

  const retry = useCallback(() => setRetryToken((value) => value + 1), []);

  const handleCountryChange = (event) => {
    setSelectedCountry(event.target.value);
    setSelectedState("");
  };

  const snapshotLabel = aggregates?.snapshotAt
    ? `Snapshot ${new Date(aggregates.snapshotAt).toLocaleTimeString()}`
    : "";

  return (
    <>
      <div className="aur" aria-hidden="true">
        <i />
        <i />
        <u className="sd a" />
        <u className="sd b" />
        <u className="sd c" />
        <u className="sd d" />
      </div>

      <SiteNav active="map" />

      <main className="mpage">
        <div className="wrap">
          <header className="m-head">
            <div className="eb"><b />GEOSPATIALS</div>
            <h1>Community Map</h1>
            <p>
              Explore aggregated community distribution while respecting member privacy.
              Counts are shown as bands and individual member discovery is not enabled.
            </p>
          </header>

          <section className="m-layout" aria-label="Community map">
            <aside className="m-filters glass" aria-label="Map filters">
              <h2>Filters</h2>

              <fieldset>
                <legend>Category</legend>
                <div className="m-category-list">
                  {CATEGORIES.map((category) => (
                    <label className="m-category" key={category.value || "all"}>
                      <input
                        type="radio"
                        name="map-category"
                        value={category.value}
                        checked={selectedRole === category.value}
                        onChange={() => setSelectedRole(category.value)}
                      />
                      <span>{category.label}</span>
                    </label>
                  ))}
                </div>
              </fieldset>

              <fieldset>
                <legend>Geography</legend>
                <label>
                  Country
                  <select
                    aria-label="Country"
                    value={selectedCountry}
                    onChange={handleCountryChange}
                  >
                    <option value="">All available countries</option>
                    {filterOptions.countries.map((country) => (
                      <option key={country.id} value={country.id}>{country.name}</option>
                    ))}
                  </select>
                </label>
                <label>
                  State / UT
                  <select
                    aria-label="State or union territory"
                    value={selectedState}
                    onChange={(event) => setSelectedState(event.target.value)}
                    disabled={!selectedCountry}
                  >
                    <option value="">
                      {selectedCountry ? "All states and UTs" : "Select a country first"}
                    </option>
                    {filterOptions.states.map((state) => (
                      <option key={state.id} value={state.id}>{state.name}</option>
                    ))}
                  </select>
                </label>
              </fieldset>
            </aside>

            <div className="m-map-column">
              <div className="m-map-frame glass">
                <div
                  ref={mapContainerRef}
                  className="m-map"
                  role="application"
                  aria-label="Interactive community distribution map"
                />

                {mapStatus === "loading" && (
                  <div className="m-overlay" role="status" aria-live="polite">
                    <span className="m-spinner" aria-hidden="true" />
                    <strong>Preparing map</strong>
                  </div>
                )}

                {mapStatus === "ready" && dataStatus === "loading" && (
                  <div className="m-overlay" role="status" aria-live="polite">
                    <span className="m-spinner" aria-hidden="true" />
                    <strong>Loading community distribution</strong>
                  </div>
                )}

                {mapStatus === "ready" && dataStatus === "empty" && (
                  <div className="m-overlay m-state" role="status" aria-live="polite">
                    <span className="m-state-icon" aria-hidden="true">◎</span>
                    <strong>No privacy-safe community data yet</strong>
                    <p>
                      Community distribution appears only after members give explicit
                      aggregate consent and a country or state reaches the minimum cohort.
                    </p>
                  </div>
                )}

                {mapStatus === "ready" && dataStatus === "error" && (
                  <div className="m-overlay m-state m-error" role="alert">
                    <strong>Community data unavailable</strong>
                    <p>{dataError}</p>
                    <button className="btn sm m-retry" type="button" onClick={retry}>
                      Try again
                    </button>
                  </div>
                )}

                {mapStatus === "error" && (
                  <div className="m-overlay m-state m-error" role="alert">
                    <strong>Map unavailable</strong>
                    <p>{mapError}</p>
                  </div>
                )}
              </div>

              <div className="m-legend glass" aria-label="Map legend">
                <h2>Legend</h2>
                <div className="m-legend-items">
                  {CATEGORIES.filter((category) => category.value).map((category) => (
                    <span key={category.value}>
                      <i className={`m-dot m-dot-${category.value.toLowerCase()}`} />
                      {category.label}
                    </span>
                  ))}
                </div>
                <p>
                  Marker size reflects the privacy-safe count band. Individual members
                  and exact locations are never displayed.
                  {snapshotLabel ? ` ${snapshotLabel}.` : ""}
                </p>
              </div>
            </div>
          </section>
        </div>
      </main>

      <SiteFooter />
    </>
  );
}
