import { describe, expect, it } from "vitest";
import {
  buildLocationPayload,
  buildProfilePayload,
  createEmptyProfileForm,
  formFromProfile,
  validateProfileForm,
} from "./profileForm.js";
import {
  ACCOUNT_SUMMARY_FIELDS,
  ACCOUNT_TYPE_LABELS,
  CURRENT_STATUS_OPTIONS,
  REPRESENTATIVE_DESIGNATION_OPTIONS,
  technologyOptionsForAccount,
} from "./profileOptions.js";

function learnerForm(overrides = {}) {
  return {
    ...createEmptyProfileForm(),
    consentToContact: true,
    currentStatus: "WORKING_PROFESSIONAL",
    institution: "Test College",
    fieldOfStudy: "Geoinformatics",
    experienceLevel: "ADVANCED",
    learningMode: "ONLINE",
    learningGoal: "UPSKILL",
    technologies: ["GIS"],
    description: "Learning spatial analysis",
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
  };
}

describe("profile options and definitions", () => {
  it("uses legacy enum values/labels and excludes DIGITAL_TWINS for learners only", () => {
    expect(ACCOUNT_TYPE_LABELS).toEqual({
      LEARNER: "Learner",
      TRAINER: "Individual Trainer",
      PARTNER: "Training Partner Organisations",
      ACADEMIA: "Academia",
    });
    expect(CURRENT_STATUS_OPTIONS).toContainEqual({
      value: "WORKING_PROFESSIONAL",
      label: "Working professional",
    });
    expect(REPRESENTATIVE_DESIGNATION_OPTIONS).toContainEqual({
      value: "PLACEMENT_TRAINING_OFFICER",
      label: "Placement / Training Officer",
    });
    expect(technologyOptionsForAccount("LEARNER").map((o) => o.value)).not.toContain(
      "DIGITAL_TWINS",
    );
    expect(technologyOptionsForAccount("TRAINER").map((o) => o.value)).toContain(
      "DIGITAL_TWINS",
    );
    expect(ACCOUNT_SUMMARY_FIELDS.ACADEMIA.map((f) => f.key)).not.toContain(
      "technologies",
    );
  });
});

describe("profile validation", () => {
  it("validates learner required fields and consent", () => {
    const empty = createEmptyProfileForm();
    empty.location = { ...empty.location, country: "", state: "", city: "" };
    const errors = validateProfileForm("LEARNER", empty);
    expect(errors).toMatchObject({
      consentToContact: "Consent to contact must be accepted",
      currentStatus: "Choose your current status",
      institution: "Enter your college, university or organisation",
      experienceLevel: "Choose your experience level",
      learningMode: "Choose how you want to learn",
      learningGoal: "Choose your main goal",
      technologies: "Choose at least one technology",
      "location.country": "Country is required",
      "location.city": "City is required",
    });
  });

  it("validates trainer, partner, and academia required fields", () => {
    const trainerErrors = validateProfileForm("TRAINER", {
      ...createEmptyProfileForm(),
      consentToContact: true,
    });
    expect(trainerErrors).toMatchObject({
      technologies: "Choose at least one area of expertise",
      teachingFormats: "Choose at least one way you want to teach",
    });

    const partnerErrors = validateProfileForm("PARTNER", {
      ...createEmptyProfileForm(),
      consentToContact: true,
    });
    expect(partnerErrors).toMatchObject({
      organisationName: "Enter your organisation name",
      organisationType: "Choose your organisation type",
      technologies: "Choose at least one technology",
      sectors: "Choose at least one sector",
      opportunityTypes: "Choose at least one opportunity type",
    });

    const academiaErrors = validateProfileForm("ACADEMIA", {
      ...createEmptyProfileForm(),
      consentToContact: true,
    });
    expect(academiaErrors).toMatchObject({
      institutionName: "Enter the institution name",
      institutionType: "Choose the institution type",
      representativeDesignation: "Choose the representative's designation",
      collaborationInterests: "Choose at least one collaboration interest",
      "location.state": "State is required for Academia",
    });
  });

  it("validates coordinate ranges, pairing, accuracy and URLs", () => {
    const form = learnerForm({
      linkedinUrl: "linkedin.com/in/test",
      yearsOfExperience: "61",
      location: {
        country: "India",
        state: "",
        city: "Pune",
        latitude: 95,
        longitude: null,
        accuracyMetres: -1,
        capturedAt: "not-a-date",
        source: "BROWSER",
      },
    });
    const errors = validateProfileForm("TRAINER", form);
    expect(errors["location.latitude"]).toBe(
      "Latitude and longitude must both be provided or both be omitted",
    );
    expect(errors["location.longitude"]).toBe(
      "Latitude and longitude must both be provided or both be omitted",
    );
    expect(errors["location.accuracyMetres"]).toBe(
      "Accuracy must be a finite non-negative number",
    );
    expect(errors["location.capturedAt"]).toBe(
      "Captured time must be a valid date-time",
    );
    expect(errors.linkedinUrl).toBe(
      "Enter a full link starting with http:// or https://",
    );

    const outOfRange = validateProfileForm(
      "TRAINER",
      learnerForm({
        location: {
          country: "India",
          state: "",
          city: "Pune",
          latitude: 100,
          longitude: 200,
          accuracyMetres: 10,
          capturedAt: "2027-01-02T10:15:30.000Z",
          source: "BROWSER",
        },
      }),
    );
    expect(outOfRange["location.latitude"]).toBe(
      "Latitude must be between -90 and 90",
    );
    expect(outOfRange["location.longitude"]).toBe(
      "Longitude must be between -180 and 180",
    );
  });
});

describe("full-replacement profile payloads", () => {
  it("builds a complete learner payload with description (never bio) and manual location nulls", () => {
    const form = learnerForm({
      description: "  Spatial learner  ",
      technologies: ["GIS", "REMOTE_SENSING"],
    });
    const payload = buildProfilePayload("LEARNER", form);

    expect(payload).toEqual({
      consentToContact: true,
      notifyOnLaunch: true,
      mapVisible: false,
      technologies: ["GIS", "REMOTE_SENSING"],
      currentStatus: "WORKING_PROFESSIONAL",
      institution: "Test College",
      fieldOfStudy: "Geoinformatics",
      experienceLevel: "ADVANCED",
      learningMode: "ONLINE",
      learningGoal: "UPSKILL",
      description: "Spatial learner",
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
    expect(payload).not.toHaveProperty("bio");
    expect(payload).not.toHaveProperty("userId");
    expect(payload).not.toHaveProperty("email");
    expect(payload).not.toHaveProperty("accountType");
  });

  it("builds browser location with coordinates and capturedAt, and falls back to MANUAL without them", () => {
    expect(
      buildLocationPayload({
        country: "India",
        state: "MH",
        city: "Pune",
        latitude: 18.52,
        longitude: 73.85,
        accuracyMetres: 12,
        capturedAt: "2027-01-02T10:15:30.000Z",
        source: "BROWSER",
      }),
    ).toEqual({
      country: "India",
      state: "MH",
      city: "Pune",
      latitude: 18.52,
      longitude: 73.85,
      accuracyMetres: 12,
      capturedAt: "2027-01-02T10:15:30.000Z",
      source: "BROWSER",
    });

    expect(
      buildLocationPayload({
        country: "India",
        state: "MH",
        city: "Pune",
        latitude: null,
        longitude: null,
        accuracyMetres: 12,
        capturedAt: "2027-01-02T10:15:30.000Z",
        source: "BROWSER",
      }),
    ).toMatchObject({
      latitude: null,
      longitude: null,
      accuracyMetres: null,
      capturedAt: null,
      source: "MANUAL",
    });
  });

  it("builds account-appropriate payloads including optional fields and empty collections", () => {
    const trainer = buildProfilePayload("TRAINER", {
      ...createEmptyProfileForm(),
      consentToContact: true,
      technologies: ["GIS"],
      teachingFormats: ["COURSE"],
      designation: "Trainer",
      organisation: "",
      yearsOfExperience: "5",
      linkedinUrl: "",
      portfolioUrl: "",
      bio: "",
    });
    expect(trainer).toEqual({
      consentToContact: true,
      notifyOnLaunch: true,
      mapVisible: false,
      technologies: ["GIS"],
      teachingFormats: ["COURSE"],
      designation: "Trainer",
      organisation: null,
      yearsOfExperience: 5,
      linkedinUrl: null,
      portfolioUrl: null,
      bio: null,
      location: expect.objectContaining({ source: "MANUAL" }),
    });

    const partner = buildProfilePayload("PARTNER", {
      ...createEmptyProfileForm(),
      consentToContact: true,
      organisationName: "Org",
      organisationType: "COMPANY",
      technologies: [],
      sectors: ["ENVIRONMENT"],
      opportunityTypes: ["JOB"],
      designation: "",
      website: "",
      hiringNeeds: "",
    });
    expect(partner).toEqual({
      consentToContact: true,
      notifyOnLaunch: true,
      mapVisible: false,
      technologies: [],
      organisationName: "Org",
      organisationType: "COMPANY",
      designation: null,
      website: null,
      sectors: ["ENVIRONMENT"],
      opportunityTypes: ["JOB"],
      hiringNeeds: null,
      location: expect.objectContaining({ source: "MANUAL" }),
    });

    const academia = buildProfilePayload("ACADEMIA", {
      ...createEmptyProfileForm(),
      consentToContact: true,
      institutionName: "Institute",
      institutionType: "UNIVERSITY",
      officialWebsite: "",
      representativeDesignation: "DEAN_HOD",
      collaborationInterests: ["WORKSHOPS_WEBINARS"],
      description: "",
    });
    expect(academia).toEqual({
      consentToContact: true,
      notifyOnLaunch: true,
      mapVisible: false,
      institutionName: "Institute",
      institutionType: "UNIVERSITY",
      officialWebsite: null,
      representativeDesignation: "DEAN_HOD",
      collaborationInterests: ["WORKSHOPS_WEBINARS"],
      description: null,
      location: expect.objectContaining({ source: "MANUAL" }),
    });
    expect(academia).not.toHaveProperty("technologies");
    expect(academia).not.toHaveProperty("designation");
  });

  it("opts in to the public map only when mapVisible is true and keeps it independent of other flags", () => {
    const form = {
      ...learnerForm({ mapVisible: true }),
      notifyOnLaunch: false,
    };
    const payload = buildProfilePayload("LEARNER", form);
    expect(payload).toMatchObject({
      consentToContact: true,
      notifyOnLaunch: false,
      mapVisible: true,
    });

    const defaultForm = createEmptyProfileForm();
    expect(defaultForm.mapVisible).toBe(false);
    expect(defaultForm.consentToContact).toBe(false);
    expect(defaultForm.notifyOnLaunch).toBe(true);
  });

  it("hydrates editable form state from a saved profile without losing optional data", () => {
    const form = formFromProfile({
      accountType: "TRAINER",
      consentToContact: true,
      notifyOnLaunch: false,
      mapVisible: true,
      technologies: ["GIS", "LIDAR"],
      teachingFormats: ["WORKSHOP"],
      designation: "Senior Trainer",
      organisation: "Acme",
      yearsOfExperience: 12,
      linkedinUrl: "https://linkedin.com/in/test",
      portfolioUrl: "https://example.com",
      bio: "Bio text",
      location: {
        country: "India",
        state: "Maharashtra",
        city: "Pune",
        latitude: 18.52,
        longitude: 73.85,
        accuracyMetres: 10,
        capturedAt: "2027-01-02T10:15:30.000Z",
        source: "BROWSER",
      },
    });

    expect(form).toMatchObject({
      consentToContact: true,
      notifyOnLaunch: false,
      mapVisible: true,
      technologies: ["GIS", "LIDAR"],
      teachingFormats: ["WORKSHOP"],
      designation: "Senior Trainer",
      organisation: "Acme",
      yearsOfExperience: "12",
      bio: "Bio text",
      location: {
        country: "India",
        state: "Maharashtra",
        city: "Pune",
        latitude: 18.52,
        longitude: 73.85,
        accuracyMetres: 10,
        capturedAt: "2027-01-02T10:15:30.000Z",
        source: "BROWSER",
      },
    });
  });
});
