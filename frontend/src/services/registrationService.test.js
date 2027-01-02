import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";
import {
  registerUser,
  resendOtp,
  verifyOtp,
  withNetworkError,
} from "./registrationService.js";

const API_BASE_URL = (import.meta.env.VITE_API_BASE_URL || "http://localhost:8080").replace(/\/$/, "");
const BASE = `${API_BASE_URL}/api/v2`;

function jsonResponse(body, { ok = true, status = 200 } = {}) {
  return {
    ok,
    status,
    json: async () => body,
  };
}

describe("registrationService V2 contracts", () => {
  beforeEach(() => {
    vi.stubGlobal("fetch", vi.fn());
  });

  afterEach(() => {
    vi.unstubAllGlobals();
  });

  it("POSTs the exact RegistrationRequest to /api/v2/registrations and accepts 202 with null data", async () => {
    fetch.mockResolvedValue(
      jsonResponse(
        {
          success: true,
          message: "If this email can be registered, a verification code will be sent.",
          data: null,
          timestamp: "2026-01-01T00:00:00",
        },
        { status: 202 },
      ),
    );

    const payload = {
      fullName: "Test Person",
      email: "person@example.com",
      password: "test-password-123",
      mobileNumber: "+919876543210",
      accountType: "LEARNER",
    };

    const result = await registerUser(payload);

    expect(fetch).toHaveBeenCalledTimes(1);
    const [url, init] = fetch.mock.calls[0];
    expect(url).toBe(`${BASE}/registrations`);
    expect(init.method).toBe("POST");
    expect(init.credentials).toBe("include");
    expect(init.headers).toMatchObject({
      Accept: "application/json",
      "Content-Type": "application/json",
    });
    expect(JSON.parse(init.body)).toEqual(payload);
    expect(result).toEqual({
      ok: true,
      status: 202,
      data: null,
      message: "If this email can be registered, a verification code will be sent.",
    });
  });

  it("builds every V2 endpoint from the configured VITE_API_BASE_URL", async () => {
    vi.resetModules();
    vi.stubEnv("VITE_API_BASE_URL", "https://api.example.test/");
    try {
      const service = await import("./registrationService.js");
      fetch
        .mockResolvedValueOnce(
          jsonResponse(
            {
              success: true,
              message:
                "If this email can be registered, a verification code will be sent.",
              data: null,
            },
            { status: 202 },
          ),
        )
        .mockResolvedValueOnce(
          jsonResponse({
            success: true,
            message: "Email verified successfully",
            data: { email: "person@example.com", emailVerified: true },
          }),
        )
        .mockResolvedValueOnce(
          jsonResponse({
            success: true,
            message:
              "If an account with this email requires verification, a new verification code will be sent.",
            data: { email: "person@example.com", emailVerified: false },
          }),
        );

      await service.registerUser({
        fullName: "Test Person",
        email: "person@example.com",
        password: "test-password-123",
        mobileNumber: "+919876543210",
        accountType: "PARTNER",
      });
      await service.verifyOtp({
        email: "person@example.com",
        otp: "123456",
      });
      await service.resendOtp({ email: "person@example.com" });

      expect(fetch.mock.calls.map(([url]) => url)).toEqual([
        "https://api.example.test/api/v2/registrations",
        "https://api.example.test/api/v2/email-verification/verify",
        "https://api.example.test/api/v2/email-verification/resend",
      ]);
    } finally {
      vi.unstubAllEnvs();
      vi.resetModules();
    }
  });

  it("surfaces field errors from a 400 validation ApiResponse", async () => {
    fetch.mockResolvedValue(
      jsonResponse(
        {
          success: false,
          message: "Validation failed",
          data: { email: "Please provide a valid email address" },
          timestamp: "2026-01-01T00:00:00",
        },
        { ok: false, status: 400 },
      ),
    );

    const result = await withNetworkError(
      registerUser({
        fullName: "",
        email: "not-an-email",
        password: "short",
        mobileNumber: "bad",
        accountType: "LEARNER",
      }),
    );

    expect(result).toMatchObject({
      ok: false,
      status: 400,
      code: "invalid-request",
      error: "Validation failed",
      fieldErrors: { email: "Please provide a valid email address" },
    });
  });

  it("maps 429 to rate-limited and preserves the backend message", async () => {
    fetch.mockResolvedValue(
      jsonResponse(
        {
          success: false,
          message: "Too many verification requests. Please try again later.",
          data: null,
        },
        { ok: false, status: 429 },
      ),
    );

    const result = await withNetworkError(
      verifyOtp({ email: "person@example.com", otp: "123456" }),
    );

    expect(result).toMatchObject({
      ok: false,
      status: 429,
      code: "rate-limited",
      error: "Too many verification requests. Please try again later.",
    });
  });

  it("maps fetch rejections to a network error without throwing", async () => {
    fetch.mockRejectedValue(new TypeError("Failed to fetch"));

    const result = await withNetworkError(
      registerUser({
        fullName: "Test Person",
        email: "person@example.com",
        password: "test-password-123",
        mobileNumber: "+919876543210",
        accountType: "LEARNER",
      }),
    );

    expect(result).toMatchObject({
      ok: false,
      status: null,
      code: "network",
      error: "Could not reach the server. Check your connection and try again.",
    });
  });

  it("POSTs { email, otp } to /api/v2/email-verification/verify", async () => {
    fetch.mockResolvedValue(
      jsonResponse({
        success: true,
        message: "Email verified successfully",
        data: { email: "person@example.com", emailVerified: true },
      }),
    );

    const result = await verifyOtp({
      email: "person@example.com",
      otp: "123456",
    });

    const [url, init] = fetch.mock.calls[0];
    expect(url).toBe(`${BASE}/email-verification/verify`);
    expect(init.method).toBe("POST");
    expect(JSON.parse(init.body)).toEqual({
      email: "person@example.com",
      otp: "123456",
    });
    expect(result).toMatchObject({
      ok: true,
      status: 200,
      data: { email: "person@example.com", emailVerified: true },
      message: "Email verified successfully",
    });
  });

  it("POSTs { email } to /api/v2/email-verification/resend and keeps generic wording", async () => {
    const genericMessage =
      "If an account with this email requires verification, a new verification code will be sent.";
    fetch.mockResolvedValue(
      jsonResponse({
        success: true,
        message: genericMessage,
        data: { email: "person@example.com", emailVerified: false },
      }),
    );

    const result = await resendOtp({ email: "person@example.com" });

    const [url, init] = fetch.mock.calls[0];
    expect(url).toBe(`${BASE}/email-verification/resend`);
    expect(init.method).toBe("POST");
    expect(JSON.parse(init.body)).toEqual({ email: "person@example.com" });
    expect(result).toMatchObject({
      ok: true,
      status: 200,
      message: genericMessage,
    });
    expect(result.message).not.toContain("has been sent");
  });
});
