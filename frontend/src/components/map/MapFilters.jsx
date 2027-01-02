import { useEffect, useRef, useState } from "react";
import {
  ACCOUNT_TYPE_LABELS,
  TECHNOLOGY_OPTIONS,
  optionLabel,
} from "../../lib/profileOptions.js";

function uniqueNames(items) {
  const seen = new Set();
  const result = [];
  for (const item of items) {
    const name = item?.name;
    if (typeof name !== "string" || name.trim() === "") continue;
    const key = `${item.country || ""}::${item.state || ""}::${name}`;
    if (seen.has(key)) continue;
    seen.add(key);
    result.push(item);
  }
  return result;
}

function withSelectedOption(values, selected) {
  if (!selected || values.includes(selected)) return values;
  return [...values, selected];
}

export default function MapFilters({
  filters,
  values,
  onChange,
  onClear,
  hasActiveFilters,
  filtersLoading = false,
  filtersError = "",
  onRetryFilters,
  mobileOpen = false,
  onCloseMobile,
}) {
  const [searchText, setSearchText] = useState(values.search || "");
  const onChangeRef = useRef(onChange);

  useEffect(() => {
    onChangeRef.current = onChange;
  }, [onChange]);

  useEffect(() => {
    setSearchText(values.search || "");
  }, [values.search]);

  useEffect(() => {
    const next = searchText.trim();
    const current = (values.search || "").trim();
    if (next === current) return undefined;
    const timer = window.setTimeout(() => {
      onChangeRef.current("search", searchText);
    }, 300);
    return () => window.clearTimeout(timer);
  }, [searchText, values.search]);

  const accountTypes = withSelectedOption(
    Array.isArray(filters.accountTypes) ? filters.accountTypes : [],
    values.accountType,
  );
  const countries = withSelectedOption(
    Array.isArray(filters.countries) ? filters.countries : [],
    values.country,
  );
  const stateOptions = uniqueNames(
    (Array.isArray(filters.states) ? filters.states : []).filter(
      (state) => !values.country || state.country === values.country,
    ),
  );
  const stateNames = withSelectedOption(
    stateOptions.map((state) => state.name),
    values.state,
  );
  const cityOptions = uniqueNames(
    (Array.isArray(filters.cities) ? filters.cities : []).filter((city) => {
      if (values.country && city.country !== values.country) return false;
      if (values.state && city.state !== values.state) return false;
      return true;
    }),
  );
  const cityNames = withSelectedOption(
    cityOptions.map((city) => city.name),
    values.city,
  );
  const technologies = withSelectedOption(
    Array.isArray(filters.technologies) ? filters.technologies : [],
    values.technology,
  );

  return (
    <aside
      id="map-filters"
      className={`map-filters${mobileOpen ? " is-open" : ""}`}
      aria-label="Search and filter community profiles"
      aria-busy={filtersLoading ? "true" : undefined}
    >
      <div className="map-filters-head">
        <div>
          <span className="map-eyebrow">DISCOVERY</span>
          <h2>Search &amp; filters</h2>
        </div>
        <button
          type="button"
          className="map-filters-close"
          onClick={onCloseMobile}
          aria-label="Close filters"
        >
          ×
        </button>
      </div>

      {filtersError && (
        <div className="map-filter-error" role="alert">
          <p>{filtersError}</p>
          {onRetryFilters && (
            <button type="button" className="map-link-btn" onClick={onRetryFilters}>
              Retry filter options
            </button>
          )}
        </div>
      )}

      <div className="map-filter-field">
        <label htmlFor="map-search-input">Search profiles</label>
        <input
          id="map-search-input"
          name="search"
          type="search"
          value={searchText}
          maxLength={100}
          placeholder="Name, organisation, or expertise"
          onChange={(event) => setSearchText(event.target.value)}
        />
      </div>

      <div className="map-filter-field">
        <label htmlFor="map-account-type">Account type</label>
        <select
          id="map-account-type"
          name="accountType"
          value={values.accountType}
          onChange={(event) => onChange("accountType", event.target.value)}
        >
          <option value="">All account types</option>
          {accountTypes.map((accountType) => (
            <option key={accountType} value={accountType}>
              {ACCOUNT_TYPE_LABELS[accountType] || accountType}
            </option>
          ))}
        </select>
      </div>

      <div className="map-filter-field">
        <label htmlFor="map-country">Country</label>
        <select
          id="map-country"
          name="country"
          value={values.country}
          onChange={(event) => onChange("country", event.target.value)}
        >
          <option value="">All countries</option>
          {countries.map((country) => (
            <option key={country} value={country}>
              {country}
            </option>
          ))}
        </select>
      </div>

      <div className="map-filter-field">
        <label htmlFor="map-state">State or union territory</label>
        <select
          id="map-state"
          name="state"
          value={values.state}
          onChange={(event) => onChange("state", event.target.value)}
        >
          <option value="">All states</option>
          {stateNames.map((state) => (
            <option key={state} value={state}>
              {state}
            </option>
          ))}
        </select>
      </div>

      <div className="map-filter-field">
        <label htmlFor="map-city">City</label>
        <select
          id="map-city"
          name="city"
          value={values.city}
          onChange={(event) => onChange("city", event.target.value)}
        >
          <option value="">All cities</option>
          {cityNames.map((city) => (
            <option key={city} value={city}>
              {city}
            </option>
          ))}
        </select>
      </div>

      <div className="map-filter-field">
        <label htmlFor="map-technology">Technology</label>
        <select
          id="map-technology"
          name="technology"
          value={values.technology}
          onChange={(event) => onChange("technology", event.target.value)}
        >
          <option value="">All technologies</option>
          {technologies.map((technology) => (
            <option key={technology} value={technology}>
              {optionLabel(TECHNOLOGY_OPTIONS, technology) || technology}
            </option>
          ))}
        </select>
      </div>

      {filtersLoading && !filtersError && (
        <p className="map-filter-loading" role="status">
          Loading filter options…
        </p>
      )}

      <button
        type="button"
        className="map-clear-filters"
        onClick={onClear}
        disabled={!hasActiveFilters}
      >
        Clear all filters
      </button>
    </aside>
  );
}
