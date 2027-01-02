import { useCallback, useEffect, useRef, useState } from "react";
import GoogleMapView from "../components/map/GoogleMapView.jsx";
import MapFilters from "../components/map/MapFilters.jsx";
import MapLegend from "../components/map/MapLegend.jsx";
import MapUserCard from "../components/map/MapUserCard.jsx";
import { MAP_PAGE_SIZE } from "../components/map/mapConstants.js";
import { getMapFilters, getMapUsers } from "../services/mapService.js";

const PAGE_TITLE = "Community Map | GEOSPATIALS";

const EMPTY_FILTERS = {
  accountType: "",
  country: "",
  state: "",
  city: "",
  technology: "",
  search: "",
};

const EMPTY_FILTER_OPTIONS = {
  accountTypes: [],
  countries: [],
  states: [],
  cities: [],
  technologies: [],
};

const EMPTY_PAGE_META = {
  page: 0,
  size: MAP_PAGE_SIZE,
  totalElements: 0,
  totalPages: 0,
  hasMore: false,
};

function toFiniteCoordinate(value) {
  if (value === null || value === undefined || value === "") return Number.NaN;
  const coordinate = Number(value);
  return Number.isFinite(coordinate) ? coordinate : Number.NaN;
}

export default function MapPage() {
  const [filters, setFilters] = useState(EMPTY_FILTERS);
  const [filterOptions, setFilterOptions] = useState(EMPTY_FILTER_OPTIONS);
  const [filtersStatus, setFiltersStatus] = useState("loading");
  const [filtersError, setFiltersError] = useState("");

  const [users, setUsers] = useState([]);
  const [usersStatus, setUsersStatus] = useState("loading");
  const [usersError, setUsersError] = useState("");
  const [pageMeta, setPageMeta] = useState(EMPTY_PAGE_META);
  const [page, setPage] = useState(0);
  const [refreshToken, setRefreshToken] = useState(0);
  const [filtersRetryToken, setFiltersRetryToken] = useState(0);

  const [selectedPublicId, setSelectedPublicId] = useState("");
  const [mobileFiltersOpen, setMobileFiltersOpen] = useState(false);

  const [locationFocus, setLocationFocus] = useState(null);
  const [locationStatus, setLocationStatus] = useState("");

  const requestSequenceRef = useRef(0);
  const refreshPendingRef = useRef(false);
  const locationTokenRef = useRef(0);

  useEffect(() => {
    document.title = PAGE_TITLE;
  }, []);

  // Load filter options derived from eligible public-map profiles.
  useEffect(() => {
    const controller = new AbortController();
    let active = true;
    setFiltersStatus("loading");
    setFiltersError("");

    getMapFilters({ signal: controller.signal })
      .then((options) => {
        if (!active || controller.signal.aborted) return;
        setFilterOptions({
          ...EMPTY_FILTER_OPTIONS,
          ...(options || {}),
        });
        setFiltersStatus("ready");
      })
      .catch((error) => {
        if (
          !active ||
          controller.signal.aborted ||
          error?.name === "AbortError"
        ) {
          return;
        }
        setFiltersError(
          error?.message || "Could not load filter options. Please try again.",
        );
        setFiltersStatus("error");
      });

    return () => {
      active = false;
      controller.abort();
    };
  }, [refreshToken, filtersRetryToken]);

  // Load the current bounded page of eligible public profiles. Changing
  // filters aborts any in-flight request and ignores stale responses.
  useEffect(() => {
    const controller = new AbortController();
    const sequence = ++requestSequenceRef.current;
    const isCurrent = () =>
      !controller.signal.aborted && sequence === requestSequenceRef.current;

    setUsersStatus("loading");
    setUsersError("");

    getMapUsers(
      {
        ...filters,
        page,
        size: MAP_PAGE_SIZE,
      },
      { signal: controller.signal },
    )
      .then((result) => {
        if (!isCurrent()) return;
        setUsers(Array.isArray(result.users) ? result.users : []);
        setPageMeta({
          page: Number.isInteger(result.page) ? result.page : page,
          size: Number.isInteger(result.size) ? result.size : MAP_PAGE_SIZE,
          totalElements: Number.isFinite(result.totalElements)
            ? result.totalElements
            : 0,
          totalPages: Number.isInteger(result.totalPages)
            ? result.totalPages
            : 0,
          hasMore: Boolean(result.hasMore),
        });
        setUsersStatus("ready");
        refreshPendingRef.current = false;
      })
      .catch((error) => {
        if (
          controller.signal.aborted ||
          sequence !== requestSequenceRef.current ||
          error?.name === "AbortError"
        ) {
          return;
        }
        setUsers([]);
        setUsersError(
          error?.message || "Could not load community profiles. Please try again.",
        );
        setUsersStatus("error");
        refreshPendingRef.current = false;
      });

    return () => {
      controller.abort();
    };
  }, [
    filters.accountType,
    filters.country,
    filters.state,
    filters.city,
    filters.technology,
    filters.search,
    page,
    refreshToken,
  ]);

  // Keep the selected card consistent with the current result page.
  useEffect(() => {
    if (
      selectedPublicId &&
      usersStatus === "ready" &&
      !users.some((user) => user.publicId === selectedPublicId)
    ) {
      setSelectedPublicId("");
    }
  }, [users, usersStatus, selectedPublicId]);

  const selectedUser =
    users.find((user) => user.publicId === selectedPublicId) || null;

  const hasActiveFilters = Boolean(
    filters.accountType ||
      filters.country ||
      filters.state ||
      filters.city ||
      filters.technology ||
      filters.search.trim(),
  );
  const activeFilterCount = [
    filters.accountType,
    filters.country,
    filters.state,
    filters.city,
    filters.technology,
    filters.search.trim(),
  ].filter(Boolean).length;

  const handleFilterChange = useCallback((name, value) => {
    setFilters((previous) => {
      const next = { ...previous, [name]: value };
      if (name === "country") {
        next.state = "";
        next.city = "";
      } else if (name === "state") {
        next.city = "";
      }
      return next;
    });
    setPage(0);
    setSelectedPublicId("");
  }, []);

  const handleClearFilters = useCallback(() => {
    setFilters({ ...EMPTY_FILTERS });
    setPage(0);
    setSelectedPublicId("");
  }, []);

  const handleRefresh = useCallback(() => {
    if (refreshPendingRef.current || usersStatus === "loading") return;
    refreshPendingRef.current = true;
    setRefreshToken((token) => token + 1);
  }, [usersStatus]);

  const handleSelectUser = useCallback((user) => {
    setSelectedPublicId(user?.publicId || "");
  }, []);

  const handleCenterOnMyLocation = () => {
    const geolocation =
      typeof navigator !== "undefined" ? navigator.geolocation : null;
    if (!geolocation || typeof geolocation.getCurrentPosition !== "function") {
      setLocationStatus(
        "Your browser does not support location centering. You can still browse the map.",
      );
      return;
    }

    setLocationStatus("Finding your approximate location…");
    geolocation.getCurrentPosition(
      (position) => {
        const latitude = toFiniteCoordinate(position?.coords?.latitude);
        const longitude = toFiniteCoordinate(position?.coords?.longitude);
        if (
          !Number.isFinite(latitude) ||
          !Number.isFinite(longitude) ||
          latitude < -90 ||
          latitude > 90 ||
          longitude < -180 ||
          longitude > 180
        ) {
          setLocationStatus("Could not read a valid location from this browser.");
          return;
        }
        locationTokenRef.current += 1;
        setLocationFocus({
          latitude,
          longitude,
          token: locationTokenRef.current,
        });
        setLocationStatus(
          "Centered on your location. This position is not saved or shared.",
        );
      },
      (error) => {
        if (error?.code === 1) {
          setLocationStatus(
            "Location permission was denied. You can still browse the map.",
          );
        } else {
          setLocationStatus(
            "Could not determine your location. Please try again.",
          );
        }
      },
      {
        enableHighAccuracy: false,
        timeout: 8000,
        maximumAge: 300000,
      },
    );
  };

  const resultCountText =
    usersStatus === "loading"
      ? "Loading profiles…"
      : usersStatus === "error"
        ? "Profiles unavailable"
        : `${pageMeta.totalElements} ${
            pageMeta.totalElements === 1 ? "profile" : "profiles"
          } found${hasActiveFilters ? " matching your filters" : ""}`;

  const rangeStart =
    pageMeta.totalElements === 0
      ? 0
      : pageMeta.page * pageMeta.size + 1;
  const rangeEnd = Math.min(
    pageMeta.totalElements,
    (pageMeta.page + 1) * pageMeta.size,
  );

  return (
    <main className="mpage">
      <div className="wrap">
        <header className="m-head">
          <div className="eb">
            <b /> GEOSPATIALS COMMUNITY
          </div>
          <h1>Community discovery map</h1>
          <p>
            Explore verified GEOSPATIALS V2 members who chose to appear on the
            public map. Filter by account type, location and technology to find
            learners, trainers, partners and academia.
          </p>
        </header>

        <div className="map-privacy-note">
          <strong>Privacy first.</strong> Profiles appear only after explicit
          opt-in. Map pins use backend-derived state or country approximations
          and never show exact locations, addresses, email addresses or phone
          numbers.
        </div>

        <div className="map-layout">
          <MapFilters
            filters={filterOptions}
            values={filters}
            onChange={handleFilterChange}
            onClear={handleClearFilters}
            hasActiveFilters={hasActiveFilters}
            filtersLoading={filtersStatus === "loading"}
            filtersError={filtersError}
            onRetryFilters={() => setFiltersRetryToken((token) => token + 1)}
            mobileOpen={mobileFiltersOpen}
            onCloseMobile={() => setMobileFiltersOpen(false)}
          />

          {mobileFiltersOpen && (
            <button
              type="button"
              className="map-filters-backdrop"
              aria-label="Close filters"
              onClick={() => setMobileFiltersOpen(false)}
            />
          )}

          <section className="map-column" aria-labelledby="map-results-heading">
            <h2 id="map-results-heading" className="sr-only">
              Community map results
            </h2>

            <div className="map-toolbar">
              <div className="map-toolbar-summary">
                <p
                  className="map-result-count"
                  role="status"
                  aria-live="polite"
                >
                  {resultCountText}
                </p>
                {usersStatus === "ready" && pageMeta.totalElements > 0 && (
                  <span className="map-result-range">
                    Showing {rangeStart}–{rangeEnd} of {pageMeta.totalElements}
                  </span>
                )}
              </div>

              <div className="map-toolbar-actions">
                <button
                  type="button"
                  className="map-filter-toggle"
                  aria-expanded={mobileFiltersOpen}
                  aria-controls="map-filters"
                  onClick={() => setMobileFiltersOpen((open) => !open)}
                >
                  Filters
                  {activeFilterCount > 0 ? ` (${activeFilterCount})` : ""}
                </button>
                <button
                  type="button"
                  className="map-toolbar-btn"
                  onClick={handleCenterOnMyLocation}
                >
                  Center on my location
                </button>
                <button
                  type="button"
                  className="map-toolbar-btn"
                  onClick={handleRefresh}
                  disabled={usersStatus === "loading"}
                >
                  Refresh
                </button>
              </div>
            </div>

            {locationStatus && (
              <p className="map-location-status" role="status">
                {locationStatus}
              </p>
            )}

            <div className="map-panel">
              <div className="map-canvas-wrap">
                <GoogleMapView
                  users={users}
                  selectedUser={selectedUser}
                  onSelectUser={handleSelectUser}
                  locationFocus={locationFocus}
                />

                {usersStatus === "loading" && (
                  <div className="map-data-state" role="status">
                    <span className="map-spinner" aria-hidden="true" />
                    <h2>Loading community profiles…</h2>
                    <p>Finding opted-in members for this view.</p>
                  </div>
                )}

                {usersStatus === "error" && (
                  <div
                    className="map-data-state map-data-state--error"
                    role="alert"
                  >
                    <span className="map-state-icon" aria-hidden="true">
                      !
                    </span>
                    <h2>Community profiles unavailable</h2>
                    <p>{usersError}</p>
                    <button
                      type="button"
                      className="map-state-btn"
                      onClick={handleRefresh}
                    >
                      Try again
                    </button>
                  </div>
                )}

                {usersStatus === "ready" && users.length === 0 && (
                  <div className="map-data-state map-data-state--empty">
                    <span className="map-state-icon" aria-hidden="true">
                      ◎
                    </span>
                    <h2>
                      {hasActiveFilters
                        ? "No profiles match these filters"
                        : "No profiles on the map yet"}
                    </h2>
                    <p>
                      {hasActiveFilters
                        ? "Try clearing a filter or widening your search."
                        : "Verified members appear here only after they explicitly opt in from their profile."}
                    </p>
                    {hasActiveFilters && (
                      <button
                        type="button"
                        className="map-state-btn"
                        onClick={handleClearFilters}
                      >
                        Clear filters
                      </button>
                    )}
                  </div>
                )}

                {selectedUser && (
                  <MapUserCard
                    user={selectedUser}
                    onClose={() => setSelectedPublicId("")}
                  />
                )}

                <MapLegend />
              </div>
            </div>

            {(pageMeta.totalPages > 1 || pageMeta.page > 0) &&
              usersStatus === "ready" && (
                <nav className="map-pagination" aria-label="Map results pages">
                  <button
                    type="button"
                    onClick={() => setPage((current) => Math.max(0, current - 1))}
                    disabled={pageMeta.page <= 0 || usersStatus === "loading"}
                  >
                    Previous
                  </button>
                  <span>
                    Page {Math.min(pageMeta.page + 1, Math.max(1, pageMeta.totalPages))} of{" "}
                    {Math.max(1, pageMeta.totalPages)}
                  </span>
                  <button
                    type="button"
                    onClick={() => setPage((current) => current + 1)}
                    disabled={!pageMeta.hasMore || usersStatus === "loading"}
                  >
                    Next
                  </button>
                </nav>
              )}
          </section>
        </div>
      </div>
    </main>
  );
}
