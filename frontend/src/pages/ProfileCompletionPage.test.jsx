import { fireEvent, render, screen, waitFor } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";
import ProfileCompletionPage from "./ProfileCompletionPage.jsx";
import { resetCsrfCache } from "../services/profileService.js";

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

function apiResponse(data, message = "Ok") {
  return {
    success: true,
    message,
    data,
    timestamp: "2027-01-02T00:00:00Z",
  };
}

const CSRF_BODY = {
  headerName: "X-CSRF-TOKEN",
  parameterName: "_csrf",
  token: "csrf-profile-token",
};

function baseProfile(overrides = {}) {
  return {
    userId: "user-1",
    fullName: "Test Person",
    email: "person@example.com",
    mobileNumber: "+919876543210",
    accountType: "LEARNER",
    profileCompleted: false,
    completedAt: null,
    createdAt: null,
    updatedAt: null,
    consentToContact: false,
    notifyOnLaunch: true,
    mapVisible: false,
    technologies: [],
    location: null,
    currentStatus: null,
    institution: null,
    fieldOfStudy: null,
    experienceLevel: null,
    learningMode: null,
    learningGoal: null,
    designation: null,
    organisation: null,
    yearsOfExperience: null,
    linkedinUrl: null,
    portfolioUrl: null,
    bio: null,
    teachingFormats: [],
    organisationName: null,
    organisationType: null,
    website: null,
    sectors: [],
    opportunityTypes: [],
    hiringNeeds: null,
    institutionName: null,
    institutionType: null,
    officialWebsite: null,
    representativeDesignation: null,
    collaborationInterests: [],
    description: null,
    ...overrides,
  };
}

function savedLearnerProfile(overrides = {}) {
  return baseProfile({
    profileCompleted: true,
    consentToContact: true,
    notifyOnLaunch: true,
    technologies: ["GIS"],
    currentStatus: "WORKING_PROFESSIONAL",
    institution: "Test College",
    experienceLevel: "ADVANCED",
    learningMode: "ONLINE",
    learningGoal: "UPSKILL",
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
    ...overrides,
  });
}

async function fillLearnerForm(user) {
  await user.selectOptions(
    screen.getByLabelText(/^Current status/i),
    "WORKING_PROFESSIONAL",
  );
  await user.type(
    screen.getByLabelText(/College, university or organisation/i),
    "Test College",
  );
  await user.selectOptions(
    screen.getByLabelText(/^Geospatial experience/i),
    "ADVANCED",
  );
  await user.click(
    screen.getByRole("button", { name: "GIS and spatial analysis" }),
  );
  await user.selectOptions(
    screen.getByLabelText(/^How you want to learn/i),
    "ONLINE",
  );
  await user.selectOptions(screen.getByLabelText(/^Main goal/i), "UPSKILL");
  await user.type(screen.getByLabelText(/^State/i), "Maharashtra");
  await user.type(screen.getByLabelText(/^City/i), "Pune");
  await user.click(screen.getByLabelText(/I agree to be contacted/i));
}

async function renderLoadedProfile(profile = baseProfile()) {
  fetch.mockResolvedValueOnce(jsonResponse(apiResponse(profile)));
  render(<ProfileCompletionPage />);
  await screen.findByRole("heading", { name: "Your Learner profile" });
}

describe("ProfileCompletionPage", () => {
  beforeEach(() => {
    resetCsrfCache();
    vi.stubGlobal("fetch", vi.fn());
  });

  afterEach(() => {
    vi.unstubAllGlobals();
    resetCsrfCache();
  });

  it("shows a clear unauthenticated message and a route back to registration on 401", async () => {
    fetch.mockResolvedValueOnce(
      jsonResponse(
        {
          success: false,
          message: "Authentication is required.",
          data: null,
        },
        { ok: false, status: 401 },
      ),
    );

    render(<ProfileCompletionPage />);

    expect(
      await screen.findByRole("heading", { name: /session is not active/i }),
    ).toBeInTheDocument();
    expect(
      screen.getByText(/return to the registration page/i),
    ).toBeInTheDocument();
    const link = screen.getByRole("link", { name: /go to registration/i });
    expect(link).toHaveAttribute("href", "/#register");
    expect(screen.queryByRole("button", { name: /complete profile/i })).not.toBeInTheDocument();
  });

  it("renders learner fields from legacy definitions, excludes DIGITAL_TWINS, and never asks for identity fields again", async () => {
    await renderLoadedProfile();

    expect(
      screen.getByRole("heading", { name: "Your Learner profile" }),
    ).toBeInTheDocument();
    expect(screen.getByLabelText(/^Current status/i)).toBeInTheDocument();
    expect(screen.getByLabelText(/College, university or organisation/i)).toBeInTheDocument();
    expect(screen.getByLabelText(/^Short description$/i)).toBeInTheDocument();
    expect(
      screen.getByRole("button", { name: "GIS and spatial analysis" }),
    ).toBeInTheDocument();
    expect(
      screen.queryByRole("button", { name: "Digital twins" }),
    ).not.toBeInTheDocument();

    expect(screen.queryByLabelText(/Full Name/i)).not.toBeInTheDocument();
    expect(screen.queryByLabelText(/Email Address/i)).not.toBeInTheDocument();
    expect(screen.queryByLabelText(/^Password/i)).not.toBeInTheDocument();
    expect(screen.queryByLabelText(/Mobile Number/i)).not.toBeInTheDocument();
  });

  it("validates required fields client-side and does not call the update endpoint", async () => {
    const user = userEvent.setup();
    await renderLoadedProfile();

    await user.click(screen.getByRole("button", { name: "Complete Profile" }));

    expect(screen.getByRole("alert")).toHaveTextContent(
      "Consent to contact must be accepted",
    );
    expect(fetch).toHaveBeenCalledTimes(1);
    expect(fetch.mock.calls[0][0]).toBe(`${API}/profile/me`);
  });

  it("submits a complete full-replacement learner payload and shows the saved summary only after backend confirmation", async () => {
    const user = userEvent.setup();
    const saved = savedLearnerProfile();
    fetch
      .mockResolvedValueOnce(jsonResponse(apiResponse(baseProfile())))
      .mockResolvedValueOnce(jsonResponse(CSRF_BODY))
      .mockResolvedValueOnce(
        jsonResponse(apiResponse(saved, "Profile saved successfully")),
      );

    render(<ProfileCompletionPage />);
    await screen.findByRole("heading", { name: "Your Learner profile" });
    await fillLearnerForm(user);

    await user.click(screen.getByRole("button", { name: "Complete Profile" }));

    expect(
      await screen.findByRole("heading", { name: "Profile saved successfully" }),
    ).toBeInTheDocument();

    expect(fetch).toHaveBeenCalledTimes(3);
    const [csrfUrl, csrfInit] = fetch.mock.calls[1];
    expect(csrfUrl).toBe(`${API}/auth/csrf`);
    expect(csrfInit.credentials).toBe("include");

    const [putUrl, putInit] = fetch.mock.calls[2];
    expect(putUrl).toBe(`${API}/profile/me`);
    expect(putInit.method).toBe("PUT");
    expect(putInit.credentials).toBe("include");
    expect(putInit.headers["X-CSRF-TOKEN"]).toBe("csrf-profile-token");
    expect(JSON.parse(putInit.body)).toEqual({
      consentToContact: true,
      notifyOnLaunch: true,
      mapVisible: false,
      technologies: ["GIS"],
      currentStatus: "WORKING_PROFESSIONAL",
      institution: "Test College",
      fieldOfStudy: null,
      experienceLevel: "ADVANCED",
      learningMode: "ONLINE",
      learningGoal: "UPSKILL",
      description: null,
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
    });

    // Completion screen shows account type, summary, and location summary.
    expect(screen.getByText("Account type")).toBeInTheDocument();
    expect(screen.getByText("Learner", { selector: "strong" })).toBeInTheDocument();
    expect(screen.getByText("Pune, Maharashtra, India")).toBeInTheDocument();
    expect(screen.getByText("Entered manually")).toBeInTheDocument();

    await user.click(screen.getByRole("button", { name: "Edit Profile" }));
    expect(
      screen.getByRole("heading", { name: "Your Learner profile" }),
    ).toBeInTheDocument();
    expect(screen.getByLabelText(/^City/i)).toHaveValue("Pune");
    expect(screen.getByLabelText(/College, university or organisation/i)).toHaveValue(
      "Test College",
    );
  });

  it("defaults map visibility off, opts in only when selected, and shows the saved map summary", async () => {
    const user = userEvent.setup();
    const saved = savedLearnerProfile({ mapVisible: true });
    fetch
      .mockResolvedValueOnce(jsonResponse(apiResponse(baseProfile())))
      .mockResolvedValueOnce(jsonResponse(CSRF_BODY))
      .mockResolvedValueOnce(jsonResponse(apiResponse(saved)));

    render(<ProfileCompletionPage />);
    await screen.findByRole("heading", { name: "Your Learner profile" });
    const mapCheckbox = screen.getByRole("checkbox", {
      name: /Show my profile on the public community map/i,
    });
    expect(mapCheckbox).not.toBeChecked();
    expect(
      screen.getByText(/Off by default\. When enabled/i),
    ).toBeInTheDocument();

    await fillLearnerForm(user);
    await user.click(mapCheckbox);
    expect(mapCheckbox).toBeChecked();
    // Contact consent remains its own independent required setting.
    expect(
      screen.getByRole("checkbox", { name: /I agree to be contacted/i }),
    ).toBeChecked();

    await user.click(screen.getByRole("button", { name: "Complete Profile" }));
    await screen.findByRole("heading", { name: "Profile saved successfully" });

    const putBody = JSON.parse(fetch.mock.calls[2][1].body);
    expect(putBody.mapVisible).toBe(true);
    expect(putBody.consentToContact).toBe(true);
    expect(screen.getByText("Community map visibility")).toBeInTheDocument();
    expect(
      screen.getByText("Visible (approximate location only)"),
    ).toBeInTheDocument();
  });

  it("loads an already saved profile into editable mode when returning to /profile/complete", async () => {
    const existing = savedLearnerProfile({
      fieldOfStudy: "Geoinformatics",
      description: "Saved description",
    });
    fetch.mockResolvedValueOnce(jsonResponse(apiResponse(existing)));

    render(<ProfileCompletionPage />);

    expect(
      await screen.findByRole("heading", { name: "Your Learner profile" }),
    ).toBeInTheDocument();
    expect(screen.getByLabelText(/College, university or organisation/i)).toHaveValue(
      "Test College",
    );
    expect(screen.getByLabelText(/Field of study or work/i)).toHaveValue(
      "Geoinformatics",
    );
    expect(screen.getByLabelText(/^Short description$/i)).toHaveValue(
      "Saved description",
    );
    expect(screen.getByLabelText(/^City/i)).toHaveValue("Pune");
    expect(screen.getByRole("button", { name: "Save Profile" })).toBeEnabled();
    expect(
      screen.queryByRole("heading", { name: "Profile saved successfully" }),
    ).not.toBeInTheDocument();
    expect(fetch).toHaveBeenCalledTimes(1);
  });

  it("only calls geolocation after clicking Use my current location and submits BROWSER coordinates without showing them on the summary", async () => {
    const user = userEvent.setup();
    const getCurrentPosition = vi.fn((success) => {
      success({ coords: { latitude: 18.5204, longitude: 73.8567, accuracy: 15 } });
    });
    const originalGeolocation = Object.getOwnPropertyDescriptor(
      navigator,
      "geolocation",
    );
    Object.defineProperty(navigator, "geolocation", {
      configurable: true,
      value: { getCurrentPosition },
    });

    try {
      const saved = savedLearnerProfile({
        location: {
          country: "India",
          state: "Maharashtra",
          city: "Pune",
          latitude: 18.5204,
          longitude: 73.8567,
          accuracyMetres: 15,
          capturedAt: "2027-01-02T10:15:30.000Z",
          source: "BROWSER",
        },
      });
      fetch
        .mockResolvedValueOnce(jsonResponse(apiResponse(baseProfile())))
        .mockResolvedValueOnce(jsonResponse(CSRF_BODY))
        .mockResolvedValueOnce(jsonResponse(apiResponse(saved)));

      render(<ProfileCompletionPage />);
      await screen.findByRole("heading", { name: "Your Learner profile" });
      expect(getCurrentPosition).not.toHaveBeenCalled();

      await fillLearnerForm(user);
      expect(getCurrentPosition).not.toHaveBeenCalled();
      expect(
        screen.queryByText(/current location captured/i),
      ).not.toBeInTheDocument();

      await user.click(
        screen.getByRole("button", { name: "Use my current location" }),
      );
      expect(getCurrentPosition).toHaveBeenCalledTimes(1);
      expect(
        await screen.findByText(/current location captured/i),
      ).toBeInTheDocument();

      await user.click(screen.getByRole("button", { name: "Complete Profile" }));
      await screen.findByRole("heading", { name: "Profile saved successfully" });

      const putBody = JSON.parse(fetch.mock.calls[2][1].body);
      expect(putBody.location).toMatchObject({
        country: "India",
        state: "Maharashtra",
        city: "Pune",
        latitude: 18.5204,
        longitude: 73.8567,
        accuracyMetres: 15,
        source: "BROWSER",
      });
      expect(putBody.location.capturedAt).toMatch(
        /^\d{4}-\d{2}-\d{2}T\d{2}:\d{2}:\d{2}\.\d{3}Z$/,
      );

      expect(screen.getByText("Captured from browser")).toBeInTheDocument();
      expect(screen.queryByText(/18\.5204/)).not.toBeInTheDocument();
      expect(screen.queryByText(/73\.8567/)).not.toBeInTheDocument();
    } finally {
      if (originalGeolocation) {
        Object.defineProperty(navigator, "geolocation", originalGeolocation);
      } else {
        delete navigator.geolocation;
      }
    }
  });

  it("continues profile completion with MANUAL location when geolocation permission is denied", async () => {
    const user = userEvent.setup();
    const getCurrentPosition = vi.fn((_success, error) => {
      error({ code: 1, message: "Permission denied" });
    });
    const originalGeolocation = Object.getOwnPropertyDescriptor(
      navigator,
      "geolocation",
    );
    Object.defineProperty(navigator, "geolocation", {
      configurable: true,
      value: { getCurrentPosition },
    });

    try {
      fetch
        .mockResolvedValueOnce(jsonResponse(apiResponse(baseProfile())))
        .mockResolvedValueOnce(jsonResponse(CSRF_BODY))
        .mockResolvedValueOnce(
          jsonResponse(apiResponse(savedLearnerProfile())),
        );

      render(<ProfileCompletionPage />);
      await screen.findByRole("heading", { name: "Your Learner profile" });
      await fillLearnerForm(user);

      await user.click(
        screen.getByRole("button", { name: "Use my current location" }),
      );
      expect(
        await screen.findByText(/location permission was denied/i),
      ).toBeInTheDocument();

      await user.click(screen.getByRole("button", { name: "Complete Profile" }));
      await screen.findByRole("heading", { name: "Profile saved successfully" });

      const putBody = JSON.parse(fetch.mock.calls[2][1].body);
      expect(putBody.location).toMatchObject({
        source: "MANUAL",
        latitude: null,
        longitude: null,
        accuracyMetres: null,
        capturedAt: null,
      });
    } finally {
      if (originalGeolocation) {
        Object.defineProperty(navigator, "geolocation", originalGeolocation);
      } else {
        delete navigator.geolocation;
      }
    }
  });

  it("displays backend 400 field errors without showing success", async () => {
    const user = userEvent.setup();
    fetch
      .mockResolvedValueOnce(jsonResponse(apiResponse(baseProfile())))
      .mockResolvedValueOnce(jsonResponse(CSRF_BODY))
      .mockResolvedValueOnce(
        jsonResponse(
          {
            success: false,
            message: "Validation failed",
            data: {
              institution: "Server says institution is not allowed",
              "location.city": "City is required",
            },
            timestamp: "2027-01-02T00:00:00Z",
          },
          { ok: false, status: 400 },
        ),
      );

    render(<ProfileCompletionPage />);
    await screen.findByRole("heading", { name: "Your Learner profile" });
    await fillLearnerForm(user);
    await user.click(screen.getByRole("button", { name: "Complete Profile" }));

    expect(
      await screen.findByText("Server says institution is not allowed"),
    ).toBeInTheDocument();
    expect(screen.getByText("City is required")).toBeInTheDocument();
    expect(
      screen.queryByRole("heading", { name: "Profile saved successfully" }),
    ).not.toBeInTheDocument();
    expect(
      screen.getByRole("heading", { name: "Your Learner profile" }),
    ).toBeInTheDocument();
  });

  it("shows the unauthenticated state when PUT returns 401", async () => {
    const user = userEvent.setup();
    fetch
      .mockResolvedValueOnce(jsonResponse(apiResponse(baseProfile())))
      .mockResolvedValueOnce(jsonResponse(CSRF_BODY))
      .mockResolvedValueOnce(
        jsonResponse(
          {
            success: false,
            message: "Authentication is required.",
            data: null,
          },
          { ok: false, status: 401 },
        ),
      );

    render(<ProfileCompletionPage />);
    await screen.findByRole("heading", { name: "Your Learner profile" });
    await fillLearnerForm(user);
    await user.click(screen.getByRole("button", { name: "Complete Profile" }));

    expect(
      await screen.findByRole("heading", { name: /session is not active/i }),
    ).toBeInTheDocument();
    expect(screen.getByText(/session has expired/i)).toBeInTheDocument();
    expect(screen.getByRole("link", { name: /go to registration/i })).toHaveAttribute(
      "href",
      "/#register",
    );
  });

  it("handles PUT 403 separately from 401 as a session security failure", async () => {
    const user = userEvent.setup();
    fetch
      .mockResolvedValueOnce(jsonResponse(apiResponse(baseProfile())))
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
      );

    render(<ProfileCompletionPage />);
    await screen.findByRole("heading", { name: "Your Learner profile" });
    await fillLearnerForm(user);
    await user.click(screen.getByRole("button", { name: "Complete Profile" }));

    expect(await screen.findByRole("alert")).toHaveTextContent(
      /session security check failed/i,
    );
    expect(
      screen.queryByRole("heading", { name: /session is not active/i }),
    ).not.toBeInTheDocument();
    expect(
      screen.getByRole("heading", { name: "Your Learner profile" }),
    ).toBeInTheDocument();
  });

  it("handles 409, 429, 500, 503, and network errors without raw stack traces", async () => {
    const user = userEvent.setup();
    fetch
      .mockResolvedValueOnce(jsonResponse(apiResponse(baseProfile())))
      .mockResolvedValueOnce(jsonResponse(CSRF_BODY))
      .mockResolvedValueOnce(
        jsonResponse(
          { success: false, message: "Conflict", data: null },
          { ok: false, status: 409 },
        ),
      )
      .mockResolvedValueOnce(
        jsonResponse(
          { success: false, message: "Too many requests", data: null },
          { ok: false, status: 429 },
        ),
      )
      .mockResolvedValueOnce(
        jsonResponse(
          { success: false, message: "Internal error", data: null },
          { ok: false, status: 500 },
        ),
      )
      .mockResolvedValueOnce(
        jsonResponse(
          { success: false, message: "Service unavailable", data: null },
          { ok: false, status: 503 },
        ),
      )
      .mockRejectedValueOnce(new TypeError("Failed to fetch"));

    render(<ProfileCompletionPage />);
    await screen.findByRole("heading", { name: "Your Learner profile" });
    await fillLearnerForm(user);

    const cases = [
      [/conflicts with an existing update/i],
      [/too many attempts/i],
      [/something went wrong on the server/i],
      [/temporarily unavailable/i],
      [/could not reach the server/i],
    ];

    for (const [pattern] of cases) {
      await user.click(screen.getByRole("button", { name: "Complete Profile" }));
      await waitFor(() =>
        expect(screen.getByRole("alert")).toHaveTextContent(pattern),
      );
      expect(screen.getByRole("alert").textContent).not.toMatch(
        /TypeError|at \w+ \(|stack/i,
      );
    }
  });

  it("prevents duplicate profile submissions while a save is in flight", async () => {
    const user = userEvent.setup();
    let resolvePut;
    fetch
      .mockResolvedValueOnce(jsonResponse(apiResponse(baseProfile())))
      .mockResolvedValueOnce(jsonResponse(CSRF_BODY))
      .mockReturnValueOnce(
        new Promise((resolve) => {
          resolvePut = resolve;
        }),
      );

    render(<ProfileCompletionPage />);
    await screen.findByRole("heading", { name: "Your Learner profile" });
    await fillLearnerForm(user);

    const form = screen.getByRole("button", { name: "Complete Profile" }).closest("form");
    await user.click(screen.getByRole("button", { name: "Complete Profile" }));
    const saving = await screen.findByRole("button", { name: "Saving…" });
    expect(saving).toBeDisabled();
    expect(fetch).toHaveBeenCalledTimes(3);

    fireEvent.submit(form);
    expect(fetch).toHaveBeenCalledTimes(3);

    resolvePut(jsonResponse(apiResponse(savedLearnerProfile())));
    expect(
      await screen.findByRole("heading", { name: "Profile saved successfully" }),
    ).toBeInTheDocument();
  });

  it.each([
    [
      "TRAINER",
      ["Your areas of expertise", "How you want to teach", "Short bio", "LinkedIn profile"],
      ["Institution name", "Current status"],
    ],
    [
      "PARTNER",
      ["Organisation name", "Sectors you work in", "What you plan to offer", "Your designation"],
      ["Institution name", "Current status"],
    ],
    [
      "ACADEMIA",
      [
        "Institution name",
        "Authorised representative designation",
        "Collaboration interests",
      ],
      ["Current status", "Your areas of expertise", "Digital twins"],
    ],
  ])(
    "renders account-specific fields for %s",
    async (accountType, expectedLabels, absentLabels) => {
      fetch.mockResolvedValueOnce(
        jsonResponse(apiResponse(baseProfile({ accountType }))),
      );
      render(<ProfileCompletionPage />);
      await screen.findByRole("heading", {
        name: /^Your .+ profile$/i,
      });

      for (const label of expectedLabels) {
        if (label === "Collaboration interests") {
          expect(
            screen.getByRole("group", { name: "Select all that apply" }),
          ).toBeInTheDocument();
        } else {
          expect(screen.getByText(label)).toBeInTheDocument();
        }
      }
      for (const label of absentLabels) {
        if (label === "Digital twins") {
          expect(
            screen.queryByRole("button", { name: label }),
          ).not.toBeInTheDocument();
        } else {
          expect(screen.queryByText(label)).not.toBeInTheDocument();
        }
      }
    },
  );
});
