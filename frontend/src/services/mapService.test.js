import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";
import {
  MapServiceError,
  getCommunityAggregates,
  getFilterOptions,
} from "./mapService.js";
const API_BASE_URL = (import.meta.env.VITE_API_BASE_URL || "http://localhost:8080").replace(/\/$/, "");
const AGGREGATES_URL = `${API_BASE_URL}/api/v1/map/aggregates`;
const FILTER_OPTIONS_URL = `${API_BASE_URL}/api/v1/map/filter-options`;

function jsonResponse(payload, { ok = true, status = 200 } = {}) {
  return {
    ok,
    status,
    json: async () => payload,
  };
}

describe("mapService", () => {
  beforeEach(() => {
    globalThis.fetch = vi.fn();
  });

  afterEach(() => {
    vi.restoreAllMocks();
  });

  it("requests the unfiltered aggregates endpoint by default", async () => {
    const payload = { level: "COUNTRY", groups: [] };
    fetch.mockResolvedValue(jsonResponse(payload));

    const result = await getCommunityAggregates();

    expect(fetch).toHaveBeenCalledWith(AGGREGATES_URL, {
      signal: undefined,
      headers: { Accept: "application/json" },
    });
    expect(result).toEqual(payload);
  });

  it("serialises every supported aggregate filter", async () => {
    fetch.mockResolvedValue(jsonResponse({ groups: [] }));

    await getCommunityAggregates({
      country: "IN",
      state: "UP",
      role: "LEARNER",
      level: "STATE",
    });

    const [url] = fetch.mock.calls[0];
    expect(url).toBe(
      `${AGGREGATES_URL}?country=IN&state=UP&role=LEARNER&level=STATE`,
    );
  });

  it("only sends the country filter to the filter-options endpoint", async () => {
    fetch.mockResolvedValue(jsonResponse({ countries: [], states: [] }));

    await getFilterOptions({ country: "IN" });

    const [url] = fetch.mock.calls[0];
    expect(url).toBe(`${FILTER_OPTIONS_URL}?country=IN`);
  });

  it("maps HTTP 429 to a rate-limit error without retrying", async () => {
    fetch.mockResolvedValue(jsonResponse({}, { ok: false, status: 429 }));

    await expect(getCommunityAggregates()).rejects.toMatchObject({
      name: "MapServiceError",
      status: 429,
      code: "rate-limited",
    });
  });

  it("maps network failures to a friendly service error", async () => {
    fetch.mockRejectedValue(new TypeError("Failed to fetch"));

    await expect(getCommunityAggregates()).rejects.toMatchObject({
      name: "MapServiceError",
      code: "network",
      status: null,
    });
  });

  it("rethrows aborts unchanged so callers can ignore stale requests", async () => {
    const abortError = new Error("aborted");
    abortError.name = "AbortError";
    fetch.mockRejectedValue(abortError);

    await expect(getCommunityAggregates()).rejects.toBe(abortError);
  });

  it("uses the server message for other error responses", async () => {
    fetch.mockResolvedValue(
      jsonResponse({ message: "Map service warming up" }, { ok: false, status: 503 }),
    );

    await expect(getCommunityAggregates()).rejects.toMatchObject({
      name: "MapServiceError",
      status: 503,
      code: "request-failed",
      message: "Map service warming up",
    });
  });

  it("marks 404 responses as not-found", async () => {
    fetch.mockResolvedValue(jsonResponse({}, { ok: false, status: 404 }));

    await expect(getCommunityAggregates()).rejects.toMatchObject({
      code: "not-found",
      status: 404,
    });
  });

  it("exposes the shared error type", () => {
    expect(new MapServiceError("x")).toBeInstanceOf(Error);
  });
});
