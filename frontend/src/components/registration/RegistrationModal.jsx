import { useCallback, useEffect, useRef, useState } from "react";
import { useOptionalRoute } from "../../lib/router.jsx";
import {
  registerUser,
  resendOtp,
  withNetworkError,
} from "../../services/registrationService";
import { refreshCsrfToken } from "../../services/profileService";
import AccountSelection from "./AccountSelection";
import InitialRegistrationForm from "./InitialRegistrationForm";
import { OTPVerification } from "./OTPVerification";

/**
 * RegistrationModal – V2-backed registration flow.
 *
 * Flow:
 *   1. Account type selection (Learner / Trainer / Partner / Academia)
 *   2. Initial form: Full Name, Email, Password, Mobile Number
 *   3. POST /api/v2/registrations -> HTTP 202 Accepted (data may be null)
 *   4. OTP verification -> POST /api/v2/email-verification/verify
 *   5. Authenticated session established; refresh CSRF and continue to
 *      /profile/complete for profile completion.
 *
 * Account types map exactly to the V2 AccountType enum:
 *   LEARNER, TRAINER, PARTNER, ACADEMIA
 */

const ACCOUNT_LABELS = {
  LEARNER: "Learner",
  TRAINER: "Individual Trainer",
  PARTNER: "Training Partner Organisations",
  ACADEMIA: "Academia",
};

function accountTypeFromText(value) {
  const normalized = (value || "").trim().toLowerCase();
  if (!normalized) return null;
  if (normalized.includes("learner")) return "LEARNER";
  if (normalized.includes("expert") || normalized.includes("trainer")) {
    return "TRAINER";
  }
  if (normalized.includes("partner")) return "PARTNER";
  if (
    normalized.includes("organisation") ||
    normalized.includes("organization") ||
    normalized.includes("academia")
  ) {
    return "ACADEMIA";
  }
  return null;
}

function accountTypeForTrigger(trigger) {
  return (
    accountTypeFromText(trigger.getAttribute("data-role")) ||
    accountTypeFromText(trigger.textContent) ||
    null
  );
}

function describeRegistrationError(result) {
  if (result.code === "rate-limited") {
    return "Too many registration attempts. Please try again later.";
  }
  if (result.code === "network") {
    return "Could not reach the server. Check your connection and try again.";
  }
  if (result.code === "service-unavailable") {
    return (
      result.error ||
      "Email delivery is temporarily unavailable. Please try again later."
    );
  }
  if (result.code === "invalid-request" && result.fieldErrors) {
    const firstError = Object.values(result.fieldErrors).find(Boolean);
    if (firstError) return firstError;
  }
  return result.error || "Could not register. Try again in a moment.";
}

export default function RegistrationModal() {
  const router = useOptionalRoute();
  const navigate = router?.navigate;
  const [open, setOpen] = useState(false);
  const [step, setStep] = useState("select-account");
  const [accountType, setAccountType] = useState(null);
  const [email, setEmail] = useState("");
  const [error, setError] = useState("");
  const [success, setSuccess] = useState("");
  const [submitting, setSubmitting] = useState(false);

  const submittingRef = useRef(false);
  const dialogRef = useRef(null);
  const previousFocusRef = useRef(null);

  const resetFlow = useCallback(() => {
    setStep("select-account");
    setAccountType(null);
    setEmail("");
    setError("");
    setSuccess("");
    setSubmitting(false);
    submittingRef.current = false;
  }, []);

  const openModal = useCallback(
    (requestedAccountType = null) => {
      previousFocusRef.current =
        document.activeElement instanceof HTMLElement
          ? document.activeElement
          : null;
      resetFlow();
      if (requestedAccountType && ACCOUNT_LABELS[requestedAccountType]) {
        setAccountType(requestedAccountType);
        setStep("register");
      }
      setOpen(true);
    },
    [resetFlow],
  );

  const closeModal = useCallback(() => {
    setOpen(false);
    resetFlow();
    const previous = previousFocusRef.current;
    if (previous && typeof previous.focus === "function") {
      previous.focus();
    }
  }, [resetFlow]);

  // Open from any existing [data-open-register] trigger on the site.
  useEffect(() => {
    const handleDocumentClick = (event) => {
      const trigger =
        event.target instanceof Element
          ? event.target.closest("[data-open-register]")
          : null;
      if (!trigger) return;
      event.preventDefault();
      openModal(accountTypeForTrigger(trigger));
    };

    document.addEventListener("click", handleDocumentClick, true);
    return () =>
      document.removeEventListener("click", handleDocumentClick, true);
  }, [openModal]);

  // Escape-to-close, body scroll lock, and initial focus while the dialog is open.
  useEffect(() => {
    if (!open) return undefined;

    const handleKeyDown = (event) => {
      if (event.key === "Escape") {
        event.preventDefault();
        closeModal();
      }
    };

    const previousOverflow = document.body.style.overflow;
    document.body.style.overflow = "hidden";
    document.addEventListener("keydown", handleKeyDown);
    dialogRef.current?.focus();

    return () => {
      document.body.style.overflow = previousOverflow;
      document.removeEventListener("keydown", handleKeyDown);
    };
  }, [open, closeModal]);

  const handleAccountSelect = (key) => {
    if (!ACCOUNT_LABELS[key]) return;
    setAccountType(key);
    setStep("register");
    setEmail("");
    setError("");
    setSuccess("");
  };

  const handleRegisterSubmit = async (payload) => {
    if (submittingRef.current) {
      return {
        ok: false,
        code: "request-failed",
        error: "Registration is already being submitted.",
      };
    }

    submittingRef.current = true;
    setSubmitting(true);
    setError("");
    setSuccess("");

    try {
      const requestPayload = {
        fullName: payload.fullName,
        email: payload.email,
        password: payload.password,
        mobileNumber: payload.mobileNumber,
        accountType: payload.accountType || accountType,
      };

      const result = await withNetworkError(registerUser(requestPayload));

      if (!result.ok) {
        setError(describeRegistrationError(result));
        return result;
      }

      const confirmationMessage = result.message
        ? `${result.message} Please check your email for the six-digit verification code.`
        : "Registration accepted. Please check your email for the six-digit verification code.";

      setEmail(requestPayload.email);
      setSuccess(confirmationMessage);
      setStep("verify");
      return result;
    } finally {
      submittingRef.current = false;
      setSubmitting(false);
    }
  };

  const handleBack = () => {
    setError("");
    setSuccess("");
    if (step === "verify") {
      setStep("register");
    } else if (step === "register") {
      setAccountType(null);
      setStep("select-account");
    }
  };

  const handleVerifySuccess = async () => {
    setError("");
    setSuccess("Email verified successfully.");

    // The backend rotates the session + CSRF token during OTP verification.
    // Capture the new CSRF token before showing the profile page; the profile
    // page can bootstrap a fresh token later if this refresh is interrupted.
    try {
      await refreshCsrfToken();
    } catch {
      // Do not block navigation; the profile page retries CSRF bootstrap.
    }

    if (typeof navigate === "function") {
      closeModal();
      navigate("/profile/complete");
    } else if (typeof window !== "undefined") {
      closeModal();
      window.history.pushState({}, "", "/profile/complete");
      window.dispatchEvent(new PopStateEvent("popstate"));
    }
  };

  const handleResend = useCallback(async (targetEmail) => {
    return withNetworkError(resendOtp({ email: targetEmail }));
  }, []);

  if (!open) {
    return null;
  }

  let title = "Register your interest";
  let subtitle = "Tell us how you would like to use GEOSPATIALS.";
  if (step === "register" && accountType) {
    title = `Register as ${ACCOUNT_LABELS[accountType]}`;
    subtitle = "Enter your details to continue.";
  } else if (step === "verify") {
    title = "Verify your email";
    subtitle = "Enter the six-digit code to verify your email address.";
  }

  return (
    <div
      className="reg-backdrop open"
      id="reg-modal"
      aria-hidden="false"
      onMouseDown={(event) => {
        if (event.target === event.currentTarget) closeModal();
      }}
    >
      <section
        className="reg-modal"
        role="dialog"
        aria-modal="true"
        aria-labelledby="reg-title"
        tabIndex={-1}
        ref={dialogRef}
      >
        <header className="reg-head">
          <div>
            <div
              style={{
                font: "700 10px var(--f)",
                letterSpacing: "0.18em",
                textTransform: "uppercase",
                color: "#d8aa3a",
                marginBottom: "7px",
              }}
            >
              GEOSPATIALS · EARLY ACCESS
            </div>
            <h2 id="reg-title">{title}</h2>
            <p className="reg-sub" id="reg-sub">
              {subtitle}
            </p>
          </div>
          <button
            className="reg-icon"
            type="button"
            onClick={closeModal}
            aria-label="Close registration"
          >
            ✕
          </button>
        </header>

        <div className="reg-body" id="reg-body">
          {error && (
            <div className="reg-banner" role="alert">
              {error}
            </div>
          )}

          {success && (
            <div className="reg-notice" role="status">
              {success}
            </div>
          )}

          {step === "select-account" && (
            <AccountSelection onSelect={handleAccountSelect} />
          )}

          {step === "register" && accountType && (
            <InitialRegistrationForm
              accountType={accountType}
              onSubmit={handleRegisterSubmit}
              onBack={handleBack}
              submitting={submitting}
            />
          )}

          {step === "verify" && (
            <OTPVerification
              email={email}
              onVerifySuccess={handleVerifySuccess}
              onResend={handleResend}
              onBack={handleBack}
            />
          )}
        </div>
      </section>
    </div>
  );
}
