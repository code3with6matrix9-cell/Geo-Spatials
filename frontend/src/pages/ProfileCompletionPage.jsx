import { useEffect, useRef, useState } from "react";
import CommonProfileFields from "../components/profile/CommonProfileFields.jsx";
import LocationCapture from "../components/profile/LocationCapture.jsx";
import ProfileCompletionStatus from "../components/profile/ProfileCompletionStatus.jsx";
import ProfileFields from "../components/profile/ProfileFields.jsx";
import { ACCOUNT_TYPE_LABELS } from "../lib/profileOptions.js";
import {
  buildProfilePayload,
  firstErrorMessage,
  formFromProfile,
  validateProfileForm,
} from "../lib/profileForm.js";
import {
  getMyProfile,
  updateMyProfile,
  withNetworkError,
} from "../services/profileService.js";

const PAGE_TITLE = "GEOSPATIALS | Complete Profile";

const DEFAULT_AUTH_MESSAGE =
  "You need an active email-verified session to complete your profile. Please return to the registration page and verify your email.";

function describeLoadError(result) {
  if (result.code === "network") {
    return "Could not reach the server. Check your connection and try again.";
  }
  if (result.code === "forbidden") {
    return "You are not authorized to view this profile.";
  }
  if (result.code === "service-unavailable") {
    return "The profile service is temporarily unavailable. Please try again later.";
  }
  if (result.code === "server-error") {
    return "Something went wrong while loading your profile. Please try again later.";
  }
  if (result.code === "rate-limited") {
    return "Too many requests. Please wait a moment and try again.";
  }
  return "Could not load your profile. Please try again.";
}

function describeSaveError(result) {
  if (result.code === "forbidden") {
    return "Your session security check failed. Please refresh the page and try again.";
  }
  if (result.code === "conflict") {
    return "Your profile could not be saved because it conflicts with an existing update. Please reload and try again.";
  }
  if (result.code === "rate-limited") {
    return "Too many attempts. Please wait a moment and try again.";
  }
  if (result.code === "service-unavailable") {
    return "The profile service is temporarily unavailable. Please try again later.";
  }
  if (result.code === "server-error") {
    return "Something went wrong on the server while saving your profile. Please try again later.";
  }
  if (result.code === "network") {
    return "Could not reach the server. Check your connection and try again.";
  }
  if (result.code === "invalid-request") {
    const first = firstErrorMessage(result.fieldErrors);
    return first || "Please check the highlighted fields and try again.";
  }
  return "Could not save your profile. Please try again.";
}

export default function ProfileCompletionPage() {
  const [status, setStatus] = useState("loading");
  const [accountType, setAccountType] = useState(null);
  const [form, setForm] = useState(() => formFromProfile(null));
  const [profile, setProfile] = useState(null);
  const [errors, setErrors] = useState({});
  const [bannerError, setBannerError] = useState("");
  const [successMessage, setSuccessMessage] = useState("");
  const [authMessage, setAuthMessage] = useState(DEFAULT_AUTH_MESSAGE);
  const [loadError, setLoadError] = useState("");
  const [reloadKey, setReloadKey] = useState(0);
  const [submitting, setSubmitting] = useState(false);
  const submittingRef = useRef(false);

  useEffect(() => {
    document.title = PAGE_TITLE;
  }, []);

  useEffect(() => {
    let cancelled = false;

    async function loadProfile() {
      setStatus("loading");
      setLoadError("");
      setBannerError("");
      setErrors({});

      const result = await withNetworkError(getMyProfile());
      if (cancelled) return;

      if (!result.ok) {
        if (result.status === 401 || result.code === "unauthenticated") {
          setAuthMessage(DEFAULT_AUTH_MESSAGE);
          setStatus("unauthenticated");
          return;
        }
        setLoadError(describeLoadError(result));
        setStatus("error");
        return;
      }

      const loaded = result.data;
      if (
        !loaded ||
        typeof loaded !== "object" ||
        !loaded.accountType ||
        !ACCOUNT_TYPE_LABELS[loaded.accountType]
      ) {
        setLoadError("Could not load a valid profile for this account. Please try again.");
        setStatus("error");
        return;
      }

      setProfile(loaded);
      setAccountType(loaded.accountType);
      setForm(formFromProfile(loaded));
      setStatus("form");
    }

    loadProfile();
    return () => {
      cancelled = true;
    };
  }, [reloadKey]);

  const handleFieldChange = (name, value) => {
    setForm((previous) => ({ ...previous, [name]: value }));
    setErrors((previous) => {
      if (name === "location") {
        const next = { ...previous };
        let changed = false;
        for (const key of Object.keys(next)) {
          if (key.startsWith("location.")) {
            delete next[key];
            changed = true;
          }
        }
        return changed ? next : previous;
      }
      if (!previous[name]) return previous;
      const next = { ...previous };
      delete next[name];
      return next;
    });
  };

  const handleSubmit = async (event) => {
    event?.preventDefault?.();
    if (submittingRef.current || !accountType) return;

    setBannerError("");
    const validationErrors = validateProfileForm(accountType, form);
    if (Object.keys(validationErrors).length > 0) {
      setErrors(validationErrors);
      setBannerError(
        firstErrorMessage(validationErrors) ||
          "Please correct the highlighted fields and try again.",
      );
      return;
    }

    submittingRef.current = true;
    setSubmitting(true);
    setErrors({});

    try {
      const payload = buildProfilePayload(accountType, form);
      const result = await withNetworkError(updateMyProfile(payload));

      if (!result.ok) {
        if (result.status === 401 || result.code === "unauthenticated") {
          setAuthMessage(
            "Your session has expired. Please verify your email again to continue completing your profile.",
          );
          setStatus("unauthenticated");
          return;
        }

        if (
          result.code === "invalid-request" &&
          result.fieldErrors &&
          typeof result.fieldErrors === "object"
        ) {
          setErrors(result.fieldErrors);
          setBannerError("Please correct the highlighted fields and try again.");
          return;
        }

        setBannerError(describeSaveError(result));
        return;
      }

      const saved = result.data;
      if (
        !saved ||
        typeof saved !== "object" ||
        !saved.accountType ||
        !ACCOUNT_TYPE_LABELS[saved.accountType]
      ) {
        setBannerError(
          "The server did not return the saved profile. Please try again.",
        );
        return;
      }

      setProfile(saved);
      setAccountType(saved.accountType);
      setForm(formFromProfile(saved));
      setSuccessMessage(result.message || "Profile saved successfully");
      setStatus("saved");
    } finally {
      submittingRef.current = false;
      setSubmitting(false);
    }
  };

  const handleEdit = () => {
    setBannerError("");
    setErrors({});
    setStatus("form");
  };

  const accountLabel = accountType ? ACCOUNT_TYPE_LABELS[accountType] : "";

  return (
    <main className="gpage profile-page">
      <div className="wrap profile-wrap">
        <header className="g-head profile-head">
          <div className="eb">
            <b /> GEOSPATIALS PROFILE
          </div>
          <h1>Complete your profile</h1>
          <p className="g-sub">
            Tell us about your background and learning or collaboration goals.
            Your name, email, password and mobile number are not collected again
            here.
          </p>
        </header>

        {status === "loading" && (
          <section className="profile-card profile-state" aria-busy="true">
            <p role="status">Loading your profile…</p>
          </section>
        )}

        {status === "unauthenticated" && (
          <section className="profile-card profile-state" role="alert">
            <span className="g-state-icon" aria-hidden="true">
              ◎
            </span>
            <h2>Your session is not active</h2>
            <p>{authMessage}</p>
            <div className="profile-state-actions">
              <a className="btn sm" href="/#register">
                Go to registration
              </a>
            </div>
          </section>
        )}

        {status === "error" && (
          <section className="profile-card profile-state" role="alert">
            <span className="g-state-icon" aria-hidden="true">
              ◎
            </span>
            <h2>Could not load your profile</h2>
            <p>{loadError}</p>
            <div className="profile-state-actions">
              <button
                className="btn sm"
                type="button"
                onClick={() => setReloadKey((key) => key + 1)}
              >
                Try again
              </button>
              <a className="btn o sm" href="/#register">
                Back to registration
              </a>
            </div>
          </section>
        )}

        {status === "form" && accountType && (
          <section className="profile-card" aria-labelledby="profile-form-heading">
            <div className="profile-card-head">
              <div>
                <span className="profile-step">PROFILE COMPLETION</span>
                <h2 id="profile-form-heading">Your {accountLabel} profile</h2>
                <p>
                  Fields marked <span className="profile-required">*</span> are
                  required. You can update these details again at any time.
                </p>
              </div>
              <span className="profile-account-badge">{accountLabel}</span>
            </div>

            {bannerError && (
              <div className="reg-banner" role="alert">
                {bannerError}
              </div>
            )}

            <form className="profile-form" noValidate onSubmit={handleSubmit}>
              <ProfileFields
                accountType={accountType}
                form={form}
                errors={errors}
                onChange={handleFieldChange}
              />

              <LocationCapture
                accountType={accountType}
                location={form.location}
                errors={errors}
                onChange={(location) => handleFieldChange("location", location)}
              />

              <CommonProfileFields
                form={form}
                errors={errors}
                onChange={handleFieldChange}
              />

              <div className="reg-actions profile-actions">
                <button className="btn sm" type="submit" disabled={submitting}>
                  {submitting
                    ? "Saving…"
                    : profile?.profileCompleted
                      ? "Save Profile"
                      : "Complete Profile"}
                </button>
              </div>
            </form>
          </section>
        )}

        {status === "saved" && profile && (
          <ProfileCompletionStatus
            profile={profile}
            message={successMessage}
            onEdit={handleEdit}
          />
        )}
      </div>
    </main>
  );
}
