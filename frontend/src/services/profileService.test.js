import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";
import {
  getCsrfToken,
  getMyProfile,
  refreshCsrfToken,
  resetCsrfCache,
  updateMyProfile,
  withNetworkError,
} from "./profileService.js";

const API_BASE_URL = (
  import.meta.env.VITE_API_BASE_URL || "http://localhost:8080"
).replace(/\/$/, "");
const API = `${API_BASE_URL}/api/v2`;

function jsonResponse(body, { ok = true, status = 200 } = {}) {
  return {
    ok,
    status,
    json: async () => body,
  };
}

const CSRF_BODY = {
  headerName: "X-CSRF-TOKEN",
  parameterName: "_csrf",
  token: "csrf-token-1",
};

const PROFILE = {
  userId: "user-1",
  accountType: "LEARNER",
  profileCompleted: true,
  consentToContact: true,
  technologies: ["GIS"],
  location: {
    country: "India",
    state: "Maharashtra",
    city: "Pune",
    latitude: null,
    longitude: null,
    accuracyMetres: null,
    capturedAt: null,
    source: "MANUAL",
  },
};

describe("profileService V2 contracts", () => {
  beforeEach(() => {
    resetCsrfCache();
    vi.stubGlobal("fetch", vi.fn());
  });

  afterEach(() => {
    vi.unstubAllGlobals();
    resetCsrfCache();
  });

  it("GETs the raw CSRF response with credentials and uses the backend-returned header name on PUT", async () => {
    fetch
      .mockResolvedValueOnce(
        jsonResponse({
          headerName: "X-CUSTOM-CSRF",
          parameterName: "_csrf",
          token: "token-abc",
        }),
      )
      .mockResolvedValueOnce(
        jsonResponse({
          success: true,
          message: "Profile saved successfully",
          data: PROFILE,
        }),
      );

    const payload = {
      consentToContact: true,
      notifyOnLaunch: true,
      technologies: ["GIS"],
      currentStatus: "WORKING_PROFESSIONAL",
      location: {
        country: "India",
        state: "",
        city: "Pune",
        latitude: null,
        longitude: null,
        accuracyMetres: null,
        capturedAt: null,
        source: "MANUAL",
      },
    };

    const result = await updateMyProfile(payload);

    expect(fetch).toHaveBeenCalledTimes(2);
    const [csrfUrl, csrfInit] = fetch.mock.calls[0];
    expect(csrfUrl).toBe(`${API}/auth/csrf`);
    expect(csrfInit.method).toBe("GET");
    expect(csrfInit.credentials).toBe("include");

    const [putUrl, putInit] = fetch.mock.calls[1];
    expect(putUrl).toBe(`${API}/profile/me`);
    expect(putInit.method).toBe("PUT");
    expect(putInit.credentials).toBe("include");
    expect(putInit.headers).toMatchObject({
      Accept: "application/json",
      "Content-Type": "application/json",
      "X-CUSTOM-CSRF": "token-abc",
    });
    expect(JSON.parse(putInit.body)).toEqual(payload);
    expect(result).toMatchObject({
      status: 200,
      data: PROFILE,
      message: "Profile saved successfully",
    });
  });

  it("reuses the module-memory CSRF token and refreshes it when forced", async () => {
    fetch
      .mockResolvedValueOnce(jsonResponse(CSRF_BODY))
      .mockResolvedValueOnce(
        jsonResponse({ ...CSRF_BODY, token: "csrf-token-rotated" }),
      );

    const first = await getCsrfToken();
    const cached = await getCsrfToken();
    expect(first.token).toBe("csrf-token-1");
    expect(cached.token).toBe("csrf-token-1");
    expect(fetch).toHaveBeenCalledTimes(1);

    const refreshed = await refreshCsrfToken();
    expect(refreshed.token).toBe("csrf-token-rotated");
    expect(fetch).toHaveBeenCalledTimes(2);
  });

  it("loads the authenticated profile with credentials and unwraps ApiResponse", async () => {
    fetch.mockResolvedValueOnce(
      jsonResponse({
        success: true,
        message: "Profile retrieved successfully",
        data: PROFILE,
      }),
    );

    const result = await getMyProfile();

    const [url, init] = fetch.mock.calls[0];
    expect(url).toBe(`${API}/profile/me`);
    expect(init.method).toBe("GET");
    expect(init.credentials).toBe("include");
    expect(result).toMatchObject({
      status: 200,
      data: PROFILE,
      message: "Profile retrieved successfully",
    });
  });

  it("maps 401 to unauthenticated and surfaces 400 validation field errors", async () => {
    fetch.mockResolvedValueOnce(
      jsonResponse(
        { success: false, message: "Authentication is required.", data: null },
        { ok: false, status: 401 },
      ),
    );
    const unauthenticated = await withNetworkError(getMyProfile());
    expect(unauthenticated).toMatchObject({
      ok: false,
      status: 401,
      code: "unauthenticated",
    });

    fetch.mockResolvedValueOnce(
      jsonResponse(
        {
          success: false,
          message: "Validation failed",
          data: { "location.city": "City is required" },
        },
        { ok: false, status: 400 },
      ),
    );
    const invalid = await withNetworkError(
      updateMyProfile({ consentToContact: true }),
    );
    expect(invalid).toMatchObject({
      ok: false,
      status: 400,
      code: "invalid-request",
      fieldErrors: { "location.city": "City is required" },
    });
  });

  it("clears the cached CSRF token after a 403 so a retry bootstraps a new token", async () => {
    fetch
      .mockResolvedValueOnce(jsonResponse(CSRF_BODY))
      .mockResolvedValueOnce(
        jsonResponse(
          {
            success: false,
            message: "You are not authorized to access this resource.",
            data: null,
          },
          { ok: false, status: 403 },
        ),
      )
      .mockResolvedValueOnce(
        jsonResponse({ ...CSRF_BODY, token: "csrf-token-new" }),
      )
      .mockResolvedValueOnce(jsonResponse({ success: true, data: PROFILE }));

    const firstAttempt = await withNetworkError(
      updateMyProfile({ consentToContact: true }),
    );
    expect(firstAttempt).toMatchObject({
      ok: false,
      status: 403,
      code: "forbidden",
    });

    const secondAttempt = await updateMyProfile({ consentToContact: true });
    expect(secondAttempt.status).toBe(200);
    expect(fetch).toHaveBeenCalledTimes(4);
    expect(fetch.mock.calls[2][0]).toBe(`${API}/auth/csrf`);
    expect(fetch.mock.calls[3][1].headers["X-CSRF-TOKEN"]).toBe("csrf-token-new");
  });

  it.each([
    [409, "conflict", "Conflict"],
    [429, "rate-limited", "Too many requests"],
    [500, "server-error", "Server error"],
    [503, "service-unavailable", "Service unavailable"],
  ])("maps HTTP %i to code %s", async (status, code, message) => {
    fetch.mockResolvedValueOnce(
      jsonResponse(
        { success: false, message, data: null },
        { ok: false, status },
      ),
    );

    const result = await withNetworkError(getMyProfile());
    expect(result).toMatchObject({
      ok: false,
      status,
      code,
    });
  });

  it("maps fetch rejections to a network error without throwing", async () => {
    fetch.mockRejectedValue(new TypeError("Failed to fetch"));
    const result = await withNetworkError(getMyProfile());
    expect(result).toMatchObject({
      ok: false,
      status: null,
      code: "network",
      error: "Could not reach the server. Check your connection and try again.",
    });
  });
});
