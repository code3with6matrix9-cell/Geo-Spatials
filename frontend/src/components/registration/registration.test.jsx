import { act, render, screen, waitFor } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";
import AccountSelection, { ACCOUNT_TYPES } from "./AccountSelection";
import RegistrationModal from "./RegistrationModal";

const API_BASE_URL = (import.meta.env.VITE_API_BASE_URL || "http://localhost:8080").replace(/\/$/, "");
const API = `${API_BASE_URL}/api/v2`;

function jsonResponse(body, { status = 200 } = {}) {
  return {
    ok: status >= 200 && status < 300,
    status,
    json: async () => body,
  };
}

const ACCEPTED_BODY = {
  success: true,
  message: "If this email can be registered, a verification code will be sent.",
  data: null,
  timestamp: "2026-01-01T00:00:00",
};

const VERIFIED_BODY = {
  success: true,
  message: "Email verified successfully",
  data: { email: "person@example.com", emailVerified: true },
  timestamp: "2026-01-01T00:00:00",
};

const RESEND_GENERIC_MESSAGE =
  "If an account with this email requires verification, a new verification code will be sent.";

const CSRF_BODY = {
  headerName: "X-CSRF-TOKEN",
  parameterName: "_csrf",
  token: "csrf-token-after-verify",
};

function renderWithTrigger({ role, label = "Open registration" } = {}) {
  render(
    <>
      <button
        type="button"
        data-open-register
        data-role={role}
        aria-label={label}
      >
        {label}
      </button>
      <RegistrationModal />
    </>,
  );
}

async function openRegistration(user, role = "Learner", label) {
  renderWithTrigger({ role, label });
  await user.click(screen.getByRole("button", { name: label || "Open registration" }));
}

async function fillForm(user, overrides = {}) {
  const values = {
    fullName: "Test Person",
    email: "person@example.com",
    password: "test-password-123",
    mobileNumber: "+919876543210",
    ...overrides,
  };

  toBeVisibleForm();
  await user.type(screen.getByLabelText(/Full Name/i), values.fullName);
  await user.type(screen.getByLabelText(/Email Address/i), values.email);
  await user.type(screen.getByLabelText(/^Password/i), values.password);
  await user.type(screen.getByLabelText(/Mobile Number/i), values.mobileNumber);
}

function toBeVisibleForm() {
  expect(screen.getByLabelText(/Full Name/i)).toBeInTheDocument();
}

async function advanceToOtp(user) {
  fetch.mockResolvedValueOnce(jsonResponse(ACCEPTED_BODY, { status: 202 }));
  await openRegistration(user, "Learner");
  await fillForm(user);
  await user.click(screen.getByRole("button", { name: "Continue" }));
  await screen.findByRole("group", {
    name: /Six-digit verification code/i,
  });
}

async function enterOtp(user, otp = "123456") {
  const inputs = screen.getAllByLabelText(/OTP digit/i);
  expect(inputs).toHaveLength(6);
  for (let index = 0; index < otp.length; index += 1) {
    await user.type(inputs[index], otp[index]);
  }
}

describe("V2 registration flow", () => {
  beforeEach(() => {
    vi.stubGlobal("fetch", vi.fn());
  });

  afterEach(() => {
    vi.unstubAllGlobals();
    window.history.replaceState({}, "", "/");
  });

  it("renders the four required account choices with the exact V2 enum keys", async () => {
    const user = userEvent.setup();
    const onSelect = vi.fn();
    render(<AccountSelection onSelect={onSelect} />);

    expect(ACCOUNT_TYPES.map(({ key, label }) => [label, key])).toEqual([
      ["Learner", "LEARNER"],
      ["Individual Trainer", "TRAINER"],
      ["Training Partner Organisations", "PARTNER"],
      ["Academia", "ACADEMIA"],
    ]);

    for (const { label, key } of ACCOUNT_TYPES) {
      await user.click(
        screen.getByRole("button", { name: `Register as ${label}` }),
      );
      expect(onSelect).toHaveBeenLastCalledWith(key);
    }
    expect(onSelect).toHaveBeenCalledTimes(4);
  });

  it("opens from a data-open-register trigger without a role at account selection and closes again", async () => {
    const user = userEvent.setup();
    renderWithTrigger({ label: "Register your interest" });

    expect(screen.queryByRole("dialog")).not.toBeInTheDocument();
    await user.click(screen.getByRole("button", { name: "Register your interest" }));

    expect(screen.getByRole("dialog")).toBeInTheDocument();
    expect(
      screen.getByRole("heading", { name: "Register your interest" }),
    ).toBeInTheDocument();

    for (const label of [
      "Register as Learner",
      "Register as Individual Trainer",
      "Register as Training Partner Organisations",
      "Register as Academia",
    ]) {
      expect(screen.getByRole("button", { name: label })).toBeInTheDocument();
    }

    await user.click(screen.getByRole("button", { name: "Register as Learner" }));
    expect(
      screen.getByRole("heading", { name: "Register as Learner" }),
    ).toBeInTheDocument();
    // Only the four V2 RegistrationRequest fields are collected at this stage.
    expect(screen.getAllByRole("textbox")).toHaveLength(3);
    expect(screen.getByLabelText(/^Password/i)).toHaveAttribute("type", "password");
    expect(screen.getByLabelText(/Mobile Number/i)).toHaveAttribute("type", "tel");

    await user.click(screen.getByRole("button", { name: "Close registration" }));
    expect(screen.queryByRole("dialog")).not.toBeInTheDocument();
  });

  it.each([
    ["Learner", "LEARNER"],
    ["Trainer / Expert", "TRAINER"],
    ["Industry Partner", "PARTNER"],
    ["Organisation", "ACADEMIA"],
  ])(
    "maps the %s trigger to accountType %s in the registration request",
    async (role, expectedAccountType) => {
      const user = userEvent.setup();
      fetch.mockResolvedValueOnce(jsonResponse(ACCEPTED_BODY, { status: 202 }));

      await openRegistration(user, role);
      await fillForm(user);
      await user.click(screen.getByRole("button", { name: "Continue" }));

      await waitFor(() => expect(fetch).toHaveBeenCalledTimes(1));
      const [url, init] = fetch.mock.calls[0];
      expect(url).toBe(`${API}/registrations`);
      expect(init.method).toBe("POST");
      expect(JSON.parse(init.body)).toEqual({
        fullName: "Test Person",
        email: "person@example.com",
        password: "test-password-123",
        mobileNumber: "+919876543210",
        accountType: expectedAccountType,
      });
    },
  );

  it.each([
    ["Learner", "LEARNER"],
    ["Individual Trainer", "TRAINER"],
    ["Training Partner Organisations", "PARTNER"],
    ["Academia", "ACADEMIA"],
  ])(
    "preserves %s selected from account selection in the registration payload",
    async (label, expectedAccountType) => {
      const user = userEvent.setup();
      fetch.mockResolvedValueOnce(jsonResponse(ACCEPTED_BODY, { status: 202 }));

      await openRegistration(user, null, "Register your interest");
      await user.click(
        screen.getByRole("button", { name: `Register as ${label}` }),
      );
      await fillForm(user);
      await user.click(screen.getByRole("button", { name: "Continue" }));

      await waitFor(() => expect(fetch).toHaveBeenCalledTimes(1));
      const [url, init] = fetch.mock.calls[0];
      expect(url).toBe(`${API}/registrations`);
      expect(JSON.parse(init.body).accountType).toBe(expectedAccountType);
      await screen.findByRole("group", {
        name: /Six-digit verification code/i,
      });
    },
  );

  it("validates the four fields against DTO constraints before calling the backend", async () => {
    const user = userEvent.setup();
    await openRegistration(user, "Learner");

    await user.click(screen.getByRole("button", { name: "Continue" }));
    expect(screen.getByRole("alert")).toHaveTextContent("Full name is required.");
    expect(fetch).not.toHaveBeenCalled();

    await fillForm(user, {
      fullName: "Test Person",
      email: "not-an-email",
      password: "short",
      mobileNumber: "123",
    });

    await user.click(screen.getByRole("button", { name: "Continue" }));
    expect(screen.getByRole("alert")).toHaveTextContent(
      "Please provide a valid email address.",
    );
    expect(fetch).not.toHaveBeenCalled();

    await user.clear(screen.getByLabelText(/Email Address/i));
    await user.type(
      screen.getByLabelText(/Email Address/i),
      "person@example.com",
    );
    await user.click(screen.getByRole("button", { name: "Continue" }));
    expect(screen.getByRole("alert")).toHaveTextContent(
      "Password must contain between 8 and 72 characters.",
    );
    expect(fetch).not.toHaveBeenCalled();

    await user.clear(screen.getByLabelText(/^Password/i));
    await user.type(screen.getByLabelText(/^Password/i), "test-password-123");
    await user.click(screen.getByRole("button", { name: "Continue" }));
    expect(screen.getByRole("alert")).toHaveTextContent(
      "Please provide a valid mobile number.",
    );
    expect(fetch).not.toHaveBeenCalled();
  });

  it("accepts HTTP 202 with data:null, verifies the OTP, refreshes CSRF, and navigates to profile completion", async () => {
    const user = userEvent.setup();
    fetch
      .mockResolvedValueOnce(jsonResponse(ACCEPTED_BODY, { status: 202 }))
      .mockResolvedValueOnce(jsonResponse(VERIFIED_BODY, { status: 200 }))
      .mockResolvedValueOnce(jsonResponse(CSRF_BODY, { status: 200 }));

    await openRegistration(user, "Learner");
    await fillForm(user);
    await user.click(screen.getByRole("button", { name: "Continue" }));

    await screen.findByRole("group", {
      name: /Six-digit verification code/i,
    });
    expect(
      screen.getByText(
        /If this email can be registered, a verification code will be sent\. Please check your email for the six-digit verification code\./,
      ),
    ).toBeInTheDocument();

    await enterOtp(user, "123456");
    await user.click(screen.getByRole("button", { name: "Verify OTP" }));

    await waitFor(() => expect(fetch).toHaveBeenCalledTimes(3));
    const [verifyUrl, verifyInit] = fetch.mock.calls[1];
    expect(verifyUrl).toBe(`${API}/email-verification/verify`);
    expect(verifyInit.method).toBe("POST");
    expect(verifyInit.credentials).toBe("include");
    expect(JSON.parse(verifyInit.body)).toEqual({
      email: "person@example.com",
      otp: "123456",
    });

    const [csrfUrl, csrfInit] = fetch.mock.calls[2];
    expect(csrfUrl).toBe(`${API}/auth/csrf`);
    expect(csrfInit.method).toBe("GET");
    expect(csrfInit.credentials).toBe("include");

    await waitFor(() =>
      expect(window.location.pathname).toBe("/profile/complete"),
    );
    expect(screen.queryByRole("dialog")).not.toBeInTheDocument();
  });

  it("prevents duplicate registration submissions while a request is in flight", async () => {
    const user = userEvent.setup();
    let resolveFetch;
    fetch.mockReturnValueOnce(
      new Promise((resolve) => {
        resolveFetch = resolve;
      }),
    );

    await openRegistration(user, "Learner");
    await fillForm(user);

    const continueButton = screen.getByRole("button", { name: "Continue" });
    await user.click(continueButton);

    const busyButton = await screen.findByRole("button", {
      name: "Registering…",
    });
    expect(busyButton).toBeDisabled();
    expect(fetch).toHaveBeenCalledTimes(1);

    await act(async () => {
      resolveFetch(jsonResponse(ACCEPTED_BODY, { status: 202 }));
    });

    await screen.findByRole("group", {
      name: /Six-digit verification code/i,
    });
    expect(fetch).toHaveBeenCalledTimes(1);
  });

  it("shows backend field errors from a 400 registration validation failure", async () => {
    const user = userEvent.setup();
    fetch.mockResolvedValueOnce(
      jsonResponse(
        {
          success: false,
          message: "Validation failed",
          data: { email: "Please provide a valid email address" },
          timestamp: "2026-01-01T00:00:00",
        },
        { status: 400 },
      ),
    );

    await openRegistration(user, "Learner");
    await fillForm(user);
    await user.click(screen.getByRole("button", { name: "Continue" }));

    expect(await screen.findByRole("alert")).toHaveTextContent(
      "Please provide a valid email address",
    );
    expect(
      screen.getByRole("button", { name: "Continue" }),
    ).toBeInTheDocument();
  });

  it("shows rate-limit and network error messages for registration", async () => {
    const user = userEvent.setup();
    fetch.mockResolvedValueOnce(
      jsonResponse(
        {
          success: false,
          message: "Too many verification requests. Please try again later.",
          data: null,
        },
        { status: 429 },
      ),
    );

    await openRegistration(user, "Learner");
    await fillForm(user);
    await user.click(screen.getByRole("button", { name: "Continue" }));
    expect(await screen.findByRole("alert")).toHaveTextContent(
      "Too many registration attempts. Please try again later.",
    );
  });

  it("shows the backend 503 delivery-unavailable message for registration", async () => {
    const user = userEvent.setup();
    fetch.mockResolvedValueOnce(
      jsonResponse(
        {
          success: false,
          message: "Email delivery is temporarily unavailable. Please try again later.",
          data: null,
        },
        { status: 503 },
      ),
    );

    await openRegistration(user, "Learner");
    await fillForm(user);
    await user.click(screen.getByRole("button", { name: "Continue" }));

    expect(await screen.findByRole("alert")).toHaveTextContent(
      "Email delivery is temporarily unavailable. Please try again later.",
    );
  });

  it("shows a network error when registration cannot reach the backend", async () => {
    const user = userEvent.setup();
    fetch.mockRejectedValueOnce(new TypeError("Failed to fetch"));

    await openRegistration(user, "Learner");
    await fillForm(user);
    await user.click(screen.getByRole("button", { name: "Continue" }));

    expect(await screen.findByRole("alert")).toHaveTextContent(
      "Could not reach the server. Check your connection and try again.",
    );
    expect(fetch).toHaveBeenCalledTimes(1);
  });

  it("requires six OTP digits before calling verify", async () => {
    const user = userEvent.setup();
    await advanceToOtp(user);

    await enterOtp(user, "123");
    await user.click(screen.getByRole("button", { name: "Verify OTP" }));

    expect(screen.getByRole("alert")).toHaveTextContent(
      "Please enter the six-digit verification code.",
    );
    expect(fetch).toHaveBeenCalledTimes(1);
  });

  it("handles incorrect, expired, or max-attempt OTP as the backend's generic 400", async () => {
    const user = userEvent.setup();
    await advanceToOtp(user);
    fetch.mockResolvedValueOnce(
      jsonResponse(
        {
          success: false,
          message: "The request contains invalid data. Please check your input.",
          data: null,
        },
        { status: 400 },
      ),
    );

    await enterOtp(user, "000000");
    await user.click(screen.getByRole("button", { name: "Verify OTP" }));

    expect(await screen.findByRole("alert")).toHaveTextContent(
      "The verification code is incorrect or has expired, or the maximum number of attempts was reached. Please check the code or request a new one.",
    );
    expect(
      screen.getByRole("group", { name: /Six-digit verification code/i }),
    ).toBeInTheDocument();
  });

  it("shows the backend rate-limit message for OTP verification", async () => {
    const user = userEvent.setup();
    await advanceToOtp(user);
    fetch.mockResolvedValueOnce(
      jsonResponse(
        {
          success: false,
          message: "Too many verification requests. Please try again later.",
          data: null,
        },
        { status: 429 },
      ),
    );

    await enterOtp(user, "123456");
    await user.click(screen.getByRole("button", { name: "Verify OTP" }));

    expect(await screen.findByRole("alert")).toHaveTextContent(
      "Too many verification requests. Please try again later.",
    );
  });

  it("shows the backend 503 delivery-unavailable message for OTP verification", async () => {
    const user = userEvent.setup();
    await advanceToOtp(user);
    fetch.mockResolvedValueOnce(
      jsonResponse(
        {
          success: false,
          message: "Email delivery is temporarily unavailable. Please try again later.",
          data: null,
        },
        { status: 503 },
      ),
    );

    await enterOtp(user, "123456");
    await user.click(screen.getByRole("button", { name: "Verify OTP" }));

    expect(await screen.findByRole("alert")).toHaveTextContent(
      "Email delivery is temporarily unavailable. Please try again later.",
    );
  });

  it("shows a network error when OTP verification cannot reach the backend", async () => {
    const user = userEvent.setup();
    await advanceToOtp(user);
    fetch.mockRejectedValueOnce(new TypeError("Failed to fetch"));

    await enterOtp(user, "123456");
    await user.click(screen.getByRole("button", { name: "Verify OTP" }));

    expect(await screen.findByRole("alert")).toHaveTextContent(
      "Could not reach the server. Check your connection and try again.",
    );
  });

  it("resends the OTP through the V2 resend endpoint and keeps the generic notice", async () => {
    const user = userEvent.setup();
    await advanceToOtp(user);
    fetch.mockResolvedValueOnce(
      jsonResponse({
        success: true,
        message: RESEND_GENERIC_MESSAGE,
        data: { email: "person@example.com", emailVerified: false },
      }),
    );

    await user.click(screen.getByRole("button", { name: "Resend OTP" }));

    await waitFor(() => expect(fetch).toHaveBeenCalledTimes(2));
    const [resendUrl, resendInit] = fetch.mock.calls[1];
    expect(resendUrl).toBe(`${API}/email-verification/resend`);
    expect(resendInit.method).toBe("POST");
    expect(JSON.parse(resendInit.body)).toEqual({
      email: "person@example.com",
    });

    const notices = await screen.findAllByRole("status");
    const notice = notices.find((element) =>
      element.textContent.includes(RESEND_GENERIC_MESSAGE),
    );
    expect(notice).toBeTruthy();
    expect(notice.textContent).not.toMatch(/has been sent|account exists/i);
  });

  it("prevents duplicate resend requests while a resend is in flight", async () => {
    const user = userEvent.setup();
    await advanceToOtp(user);
    let resolveFetch;
    fetch.mockReturnValueOnce(
      new Promise((resolve) => {
        resolveFetch = resolve;
      }),
    );

    await user.click(screen.getByRole("button", { name: "Resend OTP" }));
    const busyResend = await screen.findByRole("button", {
      name: "Resending…",
    });
    expect(busyResend).toBeDisabled();
    expect(screen.getByRole("button", { name: "Verify OTP" })).toBeDisabled();
    expect(fetch).toHaveBeenCalledTimes(2);

    await act(async () => {
      resolveFetch(
        jsonResponse({
          success: true,
          message: RESEND_GENERIC_MESSAGE,
          data: { email: "person@example.com", emailVerified: false },
        }),
      );
    });

    await screen.findByText(RESEND_GENERIC_MESSAGE);
    expect(fetch).toHaveBeenCalledTimes(2);
  });

  it("shows resend rate-limit, delivery-unavailable, and network errors without claiming success", async () => {
    const user = userEvent.setup();
    await advanceToOtp(user);
    fetch.mockRejectedValueOnce(new TypeError("Failed to fetch"));

    await user.click(screen.getByRole("button", { name: "Resend OTP" }));
    expect(await screen.findByRole("alert")).toHaveTextContent(
      "Could not reach the server. Check your connection and try again.",
    );

    fetch.mockResolvedValueOnce(
      jsonResponse(
        {
          success: false,
          message: "Too many verification requests. Please try again later.",
          data: null,
        },
        { status: 429 },
      ),
    );
    await user.click(screen.getByRole("button", { name: "Resend OTP" }));
    expect(await screen.findByRole("alert")).toHaveTextContent(
      "Too many verification requests. Please try again later.",
    );

    fetch.mockResolvedValueOnce(
      jsonResponse(
        {
          success: false,
          message: "Email delivery is temporarily unavailable. Please try again later.",
          data: null,
        },
        { status: 503 },
      ),
    );
    await user.click(screen.getByRole("button", { name: "Resend OTP" }));
    expect(await screen.findByRole("alert")).toHaveTextContent(
      "Email delivery is temporarily unavailable. Please try again later.",
    );
  });

  it("uses only V2 registration, verification, resend, and CSRF endpoints during the full flow", async () => {
    const user = userEvent.setup();
    fetch
      .mockResolvedValueOnce(jsonResponse(ACCEPTED_BODY, { status: 202 }))
      .mockResolvedValueOnce(
        jsonResponse({
          success: true,
          message: RESEND_GENERIC_MESSAGE,
          data: { email: "person@example.com", emailVerified: false },
        }),
      )
      .mockResolvedValueOnce(jsonResponse(VERIFIED_BODY, { status: 200 }))
      .mockResolvedValueOnce(jsonResponse(CSRF_BODY, { status: 200 }));

    await advanceToOtp(user);
    await user.click(screen.getByRole("button", { name: "Resend OTP" }));
    await screen.findByText(RESEND_GENERIC_MESSAGE);

    await enterOtp(user, "123456");
    await user.click(screen.getByRole("button", { name: "Verify OTP" }));
    await waitFor(() => expect(fetch).toHaveBeenCalledTimes(4));
    await waitFor(() =>
      expect(window.location.pathname).toBe("/profile/complete"),
    );

    const urls = fetch.mock.calls.map(([url]) => url);
    expect(urls).toEqual([
      `${API}/registrations`,
      `${API}/email-verification/resend`,
      `${API}/email-verification/verify`,
      `${API}/auth/csrf`,
    ]);
    for (const url of urls) {
      expect(url).toMatch(/\/api\/v2\//);
      expect(url).not.toMatch(
        /\/api\/v1\/|\/registrations\/(learners|experts|partners|organisations)/i,
      );
    }
  });

  it("returns to the registration form from OTP verification via the connected Back callback", async () => {
    const user = userEvent.setup();
    await advanceToOtp(user);

    await user.click(screen.getByRole("button", { name: /Back/i }));
    expect(
      screen.getByRole("heading", { name: "Register as Learner" }),
    ).toBeInTheDocument();
    expect(screen.getByLabelText(/Email Address/i)).toBeInTheDocument();
  });
});
