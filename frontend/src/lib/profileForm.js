/**
 * Form mapping, validation and full-replacement payload building for the V2
 * profile-completion endpoint (`PUT /api/v2/profile/me`).
 *
 * Validation mirrors the backend ProfileValidator and ProfileUpdateRequest
 * constraints so obvious issues are caught before calling the API; server-side
 * validation errors are still displayed when returned.
 */

const HTTP_URL = /^https?:\/\/\S+$/;

const TEXT_LIMITS = {
  institution: 150,
  fieldOfStudy: 150,
  designation: 120,
  organisation: 150,
  linkedinUrl: 300,
  portfolioUrl: 300,
  bio: 600,
  organisationName: 150,
  website: 300,
  hiringNeeds: 600,
  institutionName: 150,
  officialWebsite: 300,
  description: 600,
};

const URL_FIELDS = new Set(["linkedinUrl", "portfolioUrl", "website", "officialWebsite"]);

function cleanText(value) {
  if (value === null || value === undefined) return null;
  const trimmed = String(value).trim();
  return trimmed === "" ? null : trimmed;
}

function asArray(value) {
  if (Array.isArray(value)) return value.filter((item) => item !== null && item !== undefined);
  if (value && typeof value === "object" && typeof value[Symbol.iterator] === "function") {
    return Array.from(value).filter((item) => item !== null && item !== undefined);
  }
  return [];
}

function finiteNumberOrNull(value) {
  if (value === null || value === undefined || value === "") return null;
  const number = typeof value === "number" ? value : Number(value);
  return Number.isFinite(number) ? number : null;
}

export const EMPTY_LOCATION = {
  country: "India",
  state: "",
  city: "",
  latitude: null,
  longitude: null,
  accuracyMetres: null,
  capturedAt: null,
  source: "MANUAL",
};

const EMPTY_FORM = {
  consentToContact: false,
  notifyOnLaunch: true,
  mapVisible: false,
  technologies: [],
  currentStatus: "",
  institution: "",
  fieldOfStudy: "",
  experienceLevel: "",
  learningMode: "",
  learningGoal: "",
  description: "",
  designation: "",
  organisation: "",
  yearsOfExperience: "",
  linkedinUrl: "",
  portfolioUrl: "",
  bio: "",
  teachingFormats: [],
  organisationName: "",
  organisationType: "",
  website: "",
  sectors: [],
  opportunityTypes: [],
  hiringNeeds: "",
  institutionName: "",
  institutionType: "",
  officialWebsite: "",
  representativeDesignation: "",
  collaborationInterests: [],
  location: { ...EMPTY_LOCATION },
};

/** Returns a fresh, account-appropriate empty form state. */
export function createEmptyProfileForm() {
  return {
    ...EMPTY_FORM,
    technologies: [],
    teachingFormats: [],
    sectors: [],
    opportunityTypes: [],
    collaborationInterests: [],
    location: { ...EMPTY_LOCATION },
  };
}

/**
 * Converts a GET/PUT ProfileResponse into editable form state, preserving all
 * saved values (including optional text, collections and captured location).
 */
export function formFromProfile(profile) {
  const base = createEmptyProfileForm();
  if (!profile || typeof profile !== "object") return base;

  const savedLocation = profile.location || null;
  const latitude = finiteNumberOrNull(savedLocation?.latitude);
  const longitude = finiteNumberOrNull(savedLocation?.longitude);
  const hasBrowserLocation =
    savedLocation?.source === "BROWSER" &&
    latitude !== null &&
    longitude !== null;

  const location = {
    country: savedLocation
      ? savedLocation.country ?? ""
      : EMPTY_LOCATION.country,
    state: savedLocation?.state ?? "",
    city: savedLocation?.city ?? "",
    latitude: hasBrowserLocation ? latitude : null,
    longitude: hasBrowserLocation ? longitude : null,
    accuracyMetres: hasBrowserLocation
      ? finiteNumberOrNull(savedLocation?.accuracyMetres)
      : null,
    capturedAt: hasBrowserLocation ? savedLocation?.capturedAt ?? null : null,
    source: hasBrowserLocation ? "BROWSER" : "MANUAL",
  };

  return {
    ...base,
    consentToContact: profile.consentToContact === true,
    notifyOnLaunch:
      profile.notifyOnLaunch === null || profile.notifyOnLaunch === undefined
        ? true
        : Boolean(profile.notifyOnLaunch),
    mapVisible: profile.mapVisible === true,
    technologies: asArray(profile.technologies),
    currentStatus: profile.currentStatus ?? "",
    institution: profile.institution ?? "",
    fieldOfStudy: profile.fieldOfStudy ?? "",
    experienceLevel: profile.experienceLevel ?? "",
    learningMode: profile.learningMode ?? "",
    learningGoal: profile.learningGoal ?? "",
    description: profile.description ?? "",
    designation: profile.designation ?? "",
    organisation: profile.organisation ?? "",
    yearsOfExperience:
      profile.yearsOfExperience === null || profile.yearsOfExperience === undefined
        ? ""
        : String(profile.yearsOfExperience),
    linkedinUrl: profile.linkedinUrl ?? "",
    portfolioUrl: profile.portfolioUrl ?? "",
    bio: profile.bio ?? "",
    teachingFormats: asArray(profile.teachingFormats),
    organisationName: profile.organisationName ?? "",
    organisationType: profile.organisationType ?? "",
    website: profile.website ?? "",
    sectors: asArray(profile.sectors),
    opportunityTypes: asArray(profile.opportunityTypes),
    hiringNeeds: profile.hiringNeeds ?? "",
    institutionName: profile.institutionName ?? "",
    institutionType: profile.institutionType ?? "",
    officialWebsite: profile.officialWebsite ?? "",
    representativeDesignation: profile.representativeDesignation ?? "",
    collaborationInterests: asArray(profile.collaborationInterests),
    location,
  };
}

/** Builds the location section of the PUT request. */
export function buildLocationPayload(location = {}) {
  const hasBrowserCoordinates =
    location.source === "BROWSER" &&
    finiteNumberOrNull(location.latitude) !== null &&
    finiteNumberOrNull(location.longitude) !== null;

  if (!hasBrowserCoordinates) {
    return {
      country: cleanText(location.country),
      state: cleanText(location.state),
      city: cleanText(location.city),
      latitude: null,
      longitude: null,
      accuracyMetres: null,
      capturedAt: null,
      source: "MANUAL",
    };
  }

  const accuracy = finiteNumberOrNull(location.accuracyMetres);
  return {
    country: cleanText(location.country),
    state: cleanText(location.state),
    city: cleanText(location.city),
    latitude: finiteNumberOrNull(location.latitude),
    longitude: finiteNumberOrNull(location.longitude),
    accuracyMetres:
      accuracy !== null && accuracy >= 0 ? accuracy : null,
    capturedAt: cleanText(location.capturedAt),
    source: "BROWSER",
  };
}

function parseYears(value) {
  if (value === null || value === undefined || value === "") return null;
  const number = Number(value);
  return Number.isFinite(number) ? number : null;
}

/**
 * Builds a complete account-appropriate full-replacement payload.
 *
 * Only fields valid for the account type are included. Optional fields are
 * sent explicitly (null when empty) and collections are always arrays, so
 * clearing a field or deselecting all options actually clears it on the
 * server. Identity fields (userId, email, accountType) are never sent.
 */
export function buildProfilePayload(accountType, form) {
  const payload = {
    consentToContact: Boolean(form.consentToContact),
    notifyOnLaunch: Boolean(form.notifyOnLaunch),
    mapVisible: Boolean(form.mapVisible),
    location: buildLocationPayload(form.location),
  };

  switch (accountType) {
    case "LEARNER":
      return {
        ...payload,
        technologies: asArray(form.technologies),
        currentStatus: cleanText(form.currentStatus),
        institution: cleanText(form.institution),
        fieldOfStudy: cleanText(form.fieldOfStudy),
        experienceLevel: cleanText(form.experienceLevel),
        learningMode: cleanText(form.learningMode),
        learningGoal: cleanText(form.learningGoal),
        description: cleanText(form.description),
      };
    case "TRAINER":
      return {
        ...payload,
        technologies: asArray(form.technologies),
        teachingFormats: asArray(form.teachingFormats),
        designation: cleanText(form.designation),
        organisation: cleanText(form.organisation),
        yearsOfExperience: parseYears(form.yearsOfExperience),
        linkedinUrl: cleanText(form.linkedinUrl),
        portfolioUrl: cleanText(form.portfolioUrl),
        bio: cleanText(form.bio),
      };
    case "PARTNER":
      return {
        ...payload,
        technologies: asArray(form.technologies),
        organisationName: cleanText(form.organisationName),
        organisationType: cleanText(form.organisationType),
        designation: cleanText(form.designation),
        website: cleanText(form.website),
        sectors: asArray(form.sectors),
        opportunityTypes: asArray(form.opportunityTypes),
        hiringNeeds: cleanText(form.hiringNeeds),
      };
    case "ACADEMIA":
      return {
        ...payload,
        institutionName: cleanText(form.institutionName),
        institutionType: cleanText(form.institutionType),
        officialWebsite: cleanText(form.officialWebsite),
        representativeDesignation: cleanText(form.representativeDesignation),
        collaborationInterests: asArray(form.collaborationInterests),
        description: cleanText(form.description),
      };
    default:
      return payload;
  }
}

function setError(errors, field, message) {
  if (!errors[field]) errors[field] = message;
}

function validateText(errors, field, value, maxLength) {
  if (value === null || value === undefined) return;
  const text = String(value);
  if (text.length > maxLength) {
    setError(errors, field, `Cannot exceed ${maxLength} characters`);
  }
  if (URL_FIELDS.has(field)) {
    const trimmed = text.trim();
    if (trimmed && !HTTP_URL.test(trimmed)) {
      setError(errors, field, "Enter a full link starting with http:// or https://");
    }
  }
}

function validateLocation(errors, accountType, location = {}) {
  const country = typeof location.country === "string" ? location.country.trim() : "";
  const state = typeof location.state === "string" ? location.state.trim() : "";
  const city = typeof location.city === "string" ? location.city.trim() : "";

  if (!country) {
    setError(errors, "location.country", "Country is required");
  } else if (country.length > 80) {
    setError(errors, "location.country", "Cannot exceed 80 characters");
  }

  if (accountType === "ACADEMIA" && !state) {
    setError(errors, "location.state", "State is required for Academia");
  } else if (state.length > 80) {
    setError(errors, "location.state", "Cannot exceed 80 characters");
  }

  if (!city) {
    setError(errors, "location.city", "City is required");
  } else if (city.length > 80) {
    setError(errors, "location.city", "Cannot exceed 80 characters");
  }

  if (location.source !== "MANUAL" && location.source !== "BROWSER") {
    setError(errors, "location.source", "Location source is required");
  }

  const latitude = finiteNumberOrNull(location.latitude);
  const longitude = finiteNumberOrNull(location.longitude);

  if (location.source === "BROWSER" && latitude === null && longitude === null) {
    const message = "Latitude and longitude are required for browser location";
    setError(errors, "location.latitude", message);
    setError(errors, "location.longitude", message);
  }

  if ((latitude === null) !== (longitude === null)) {
    const message = "Latitude and longitude must both be provided or both be omitted";
    setError(errors, "location.latitude", message);
    setError(errors, "location.longitude", message);
  }

  if (latitude !== null && (latitude < -90 || latitude > 90)) {
    setError(errors, "location.latitude", "Latitude must be between -90 and 90");
  }
  if (longitude !== null && (longitude < -180 || longitude > 180)) {
    setError(errors, "location.longitude", "Longitude must be between -180 and 180");
  }

  if (location.accuracyMetres !== null && location.accuracyMetres !== undefined && location.accuracyMetres !== "") {
    const accuracy = finiteNumberOrNull(location.accuracyMetres);
    if (accuracy === null || accuracy < 0) {
      setError(
        errors,
        "location.accuracyMetres",
        "Accuracy must be a finite non-negative number",
      );
    }
  }

  if (location.capturedAt !== null && location.capturedAt !== undefined && location.capturedAt !== "") {
    if (
      typeof location.capturedAt !== "string" ||
      Number.isNaN(Date.parse(location.capturedAt))
    ) {
      setError(errors, "location.capturedAt", "Captured time must be a valid date-time");
    }
  }
}

/**
 * Validates the form for an account type. Returns a map of field -> message
 * using the same field names the backend uses in its 400 responses.
 */
export function validateProfileForm(accountType, form) {
  const errors = {};

  if (!form.consentToContact) {
    setError(errors, "consentToContact", "Consent to contact must be accepted");
  }

  for (const [field, maxLength] of Object.entries(TEXT_LIMITS)) {
    validateText(errors, field, form[field], maxLength);
  }

  if (
    form.yearsOfExperience !== null &&
    form.yearsOfExperience !== undefined &&
    form.yearsOfExperience !== ""
  ) {
    const years = Number(form.yearsOfExperience);
    if (!Number.isInteger(years) || years < 0 || years > 60) {
      setError(errors, "yearsOfExperience", "Years of experience must be between 0 and 60");
    }
  }

  validateLocation(errors, accountType, form.location);

  if (accountType === "LEARNER") {
    if (!cleanText(form.currentStatus)) {
      setError(errors, "currentStatus", "Choose your current status");
    }
    if (!cleanText(form.institution)) {
      setError(errors, "institution", "Enter your college, university or organisation");
    }
    if (!cleanText(form.experienceLevel)) {
      setError(errors, "experienceLevel", "Choose your experience level");
    }
    if (!cleanText(form.learningMode)) {
      setError(errors, "learningMode", "Choose how you want to learn");
    }
    if (!cleanText(form.learningGoal)) {
      setError(errors, "learningGoal", "Choose your main goal");
    }
    if (asArray(form.technologies).length === 0) {
      setError(errors, "technologies", "Choose at least one technology");
    }
  } else if (accountType === "TRAINER") {
    if (asArray(form.technologies).length === 0) {
      setError(errors, "technologies", "Choose at least one area of expertise");
    }
    if (asArray(form.teachingFormats).length === 0) {
      setError(errors, "teachingFormats", "Choose at least one way you want to teach");
    }
  } else if (accountType === "PARTNER") {
    if (!cleanText(form.organisationName)) {
      setError(errors, "organisationName", "Enter your organisation name");
    }
    if (!cleanText(form.organisationType)) {
      setError(errors, "organisationType", "Choose your organisation type");
    }
    if (asArray(form.technologies).length === 0) {
      setError(errors, "technologies", "Choose at least one technology");
    }
    if (asArray(form.sectors).length === 0) {
      setError(errors, "sectors", "Choose at least one sector");
    }
    if (asArray(form.opportunityTypes).length === 0) {
      setError(errors, "opportunityTypes", "Choose at least one opportunity type");
    }
  } else if (accountType === "ACADEMIA") {
    if (!cleanText(form.institutionName)) {
      setError(errors, "institutionName", "Enter the institution name");
    }
    if (!cleanText(form.institutionType)) {
      setError(errors, "institutionType", "Choose the institution type");
    }
    if (!cleanText(form.representativeDesignation)) {
      setError(errors, "representativeDesignation", "Choose the representative's designation");
    }
    if (asArray(form.collaborationInterests).length === 0) {
      setError(errors, "collaborationInterests", "Choose at least one collaboration interest");
    }
  } else {
    setError(errors, "accountType", "Account type is required");
  }

  return errors;
}

export function firstErrorMessage(errors) {
  if (!errors) return "";
  const values = Object.values(errors);
  return values.length ? String(values[0]) : "";
}
