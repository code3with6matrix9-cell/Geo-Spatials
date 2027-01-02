import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";
import {
  MapServiceError,
  getMapFilters,
  getMapUser,
  getMapUsers,
} from "./mapService.js";

const API_BASE_URL = (
  import.meta.env.VITE_API_BASE_URL || "http://localhost:8080"
).replace(/\/$/, "");
const MAP_API = `${API_BASE_URL}/api/v2/map`;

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

  it("requests the bounded default V2 users page and unwraps the API envelope", async () => {
    const page = {
      users: [{ publicId: "public-1", displayName: "Person Example" }],
      page: 0,
      size: 20,
      totalElements: 1,
      totalPages: 1,
      hasMore: false,
    };
    fetch.mockResolvedValue(
      jsonResponse({ success: true, message: "ok", data: page }),
    );

    const result = await getMapUsers();

    expect(fetch).toHaveBeenCalledWith(
      `${MAP_API}/users?page=0&size=20`,
      {
        method: "GET",
        signal: undefined,
        headers: { Accept: "application/json" },
      },
    );
    expect(result).toEqual(page);
    expect(fetch.mock.calls[0][0]).not.toContain("/api/v1/map");
  });

  it("serialises every combined V2 map filter and pagination parameter", async () => {
    fetch.mockResolvedValue(jsonResponse({ data: { users: [] } }));

    await getMapUsers({
      accountType: "TRAINER",
      country: "India",
      state: "Maharashtra",
      city: "Pune",
      technology: "GIS",
      search: "spatial",
      page: 2,
      size: 50,
    });

    const [url] = fetch.mock.calls[0];
    expect(url).toBe(
      `${MAP_API}/users?accountType=TRAINER&country=India&state=Maharashtra&city=Pune&technology=GIS&search=spatial&page=2&size=50`,
    );
  });

  it("omits blank filters and normalises missing pagination fields", async () => {
    fetch.mockResolvedValue(jsonResponse({ data: {} }));

    const result = await getMapUsers({
      accountType: "  ",
      country: "",
      search: "   ",
      page: 1,
      size: 20,
    });

    expect(fetch.mock.calls[0][0]).toBe(
      `${MAP_API}/users?page=1&size=20`,
    );
    expect(result).toEqual({
      users: [],
      page: 1,
      size: 20,
      totalElements: 0,
      totalPages: 0,
      hasMore: false,
    });
  });

  it("loads public filter options from the V2 filters endpoint", async () => {
    const filters = {
      accountTypes: ["LEARNER", "TRAINER"],
      countries: ["India"],
      states: [{ country: "India", name: "Maharashtra" }],
      cities: [{ country: "India", state: "Maharashtra", name: "Pune" }],
      technologies: ["GIS"],
    };
    fetch.mockResolvedValue(jsonResponse({ data: filters }));

    const result = await getMapFilters();

    expect(fetch).toHaveBeenCalledWith(`${MAP_API}/filters`, {
      method: "GET",
      signal: undefined,
      headers: { Accept: "application/json" },
    });
    expect(result).toEqual(filters);
  });

  it("loads one public profile by opaque public id and encodes the path", async () => {
    fetch.mockResolvedValue(
      jsonResponse({ data: { publicId: "abc/123", displayName: "Test" } }),
    );

    const result = await getMapUser("abc/123");

    expect(fetch.mock.calls[0][0]).toBe(`${MAP_API}/users/abc%2F123`);
    expect(result.publicId).toBe("abc/123");
  });

  it("rejects a blank public id before making a request", async () => {
    await expect(getMapUser("  ")).rejects.toMatchObject({
      name: "MapServiceError",
      status: 400,
      code: "invalid-argument",
    });
    expect(fetch).not.toHaveBeenCalled();
  });

  it("maps HTTP 429 to a rate-limit error without retrying", async () => {
    fetch.mockResolvedValue(jsonResponse({}, { ok: false, status: 429 }));

    await expect(getMapUsers()).rejects.toMatchObject({
      name: "MapServiceError",
      status: 429,
      code: "rate-limited",
    });
    expect(fetch).toHaveBeenCalledTimes(1);
  });

  it("maps network failures to a friendly service error", async () => {
    fetch.mockRejectedValue(new TypeError("Failed to fetch"));

    await expect(getMapUsers()).rejects.toMatchObject({
      name: "MapServiceError",
      code: "network",
      status: null,
    });
  });

  it("rethrows aborts unchanged so callers can ignore stale requests", async () => {
    const abortError = new Error("aborted");
    abortError.name = "AbortError";
    fetch.mockRejectedValue(abortError);

    await expect(getMapUsers()).rejects.toBe(abortError);
  });

  it("uses the server message for other error responses", async () => {
    fetch.mockResolvedValue(
      jsonResponse(
        { success: false, message: "Map service warming up" },
        { ok: false, status: 503 },
      ),
    );

    await expect(getMapUsers()).rejects.toMatchObject({
      name: "MapServiceError",
      status: 503,
      code: "server-error",
      message: "Map service warming up",
    });
  });

  it("marks 404 responses as not-found and invalid requests as invalid-request", async () => {
    fetch
      .mockResolvedValueOnce(jsonResponse({}, { ok: false, status: 404 }))
      .mockResolvedValueOnce(jsonResponse({}, { ok: false, status: 400 }));

    await expect(getMapUser("missing")).rejects.toMatchObject({
      code: "not-found",
      status: 404,
    });
    await expect(getMapUsers()).rejects.toMatchObject({
      code: "invalid-request",
      status: 400,
    });
  });

  it("exposes the shared error type", () => {
    expect(new MapServiceError("x")).toBeInstanceOf(Error);
  });
});
