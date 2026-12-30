import { useRef, useState } from "react";
import {
  verifyOtp,
  withNetworkError,
} from "../../services/registrationService";

/**
 * OTP Verification for the V2 backend.
 *
 * Flow:
 *   - Six individual digit inputs (numeric only, supports paste/backspace)
 *   - Verify OTP -> POST /api/v2/email-verification/verify
 *   - Resend OTP -> delegated to parent onResend (POST .../resend)
 *   - Displays backend/generic messages and never exposes account existence
 */

function describeVerifyError(result) {
  if (result.code === "network") {
    return "Could not reach the server. Check your connection and try again.";
  }
  if (result.code === "rate-limited") {
    return (
      result.error ||
      "Too many verification requests. Please try again later."
    );
  }
  if (result.code === "invalid-request") {
    // Backend maps incorrect, expired, and max-attempt tokens to the same 400.
    return "The verification code is incorrect or has expired, or the maximum number of attempts was reached. Please check the code or request a new one.";
  }
  if (result.code === "service-unavailable") {
    return (
      result.error ||
      "Email delivery is temporarily unavailable. Please try again later."
    );
  }
  return result.error || "Could not verify the code. Please try again.";
}

export function OTPVerification({ email, onVerifySuccess, onResend, onBack }) {
  const [digits, setDigits] = useState(["", "", "", "", "", ""]);
  const [verifying, setVerifying] = useState(false);
  const [resending, setResending] = useState(false);
  const [error, setError] = useState("");
  const [notice, setNotice] = useState("");
  const [success, setSuccess] = useState("");
  const inputsRef = useRef([]);
  const busyRef = useRef(false);

  const otp = digits.join("");

  const clearFeedback = () => {
    setError("");
    setNotice("");
    setSuccess("");
  };

  const applyDigits = (index, rawValue) => {
    const raw = String(rawValue || "").replace(/\D/g, "");
    clearFeedback();

    if (!raw) {
      setDigits((previous) => {
        const next = [...previous];
        next[index] = "";
        return next;
      });
      return;
    }

    setDigits((previous) => {
      const next = [...previous];
      for (
        let offset = 0;
        offset < raw.length && index + offset < next.length;
        offset += 1
      ) {
        next[index + offset] = raw[offset];
      }
      return next;
    });

    const nextIndex = Math.min(index + raw.length, 5);
    inputsRef.current[nextIndex]?.focus();
  };

  const handleKeyDown = (index, event) => {
    if (event.key === "Backspace" && !digits[index] && index > 0) {
      event.preventDefault();
      setDigits((previous) => {
        const next = [...previous];
        next[index - 1] = "";
        return next;
      });
      inputsRef.current[index - 1]?.focus();
      clearFeedback();
      return;
    }
    if (event.key === "ArrowLeft" && index > 0) {
      event.preventDefault();
      inputsRef.current[index - 1]?.focus();
    } else if (event.key === "ArrowRight" && index < 5) {
      event.preventDefault();
      inputsRef.current[index + 1]?.focus();
    }
  };

  const handlePaste = (index, event) => {
    const pasted = event.clipboardData?.getData("text") || "";
    const numeric = pasted.replace(/\D/g, "");
    if (!numeric) return;
    event.preventDefault();
    applyDigits(index, numeric);
  };

  const handleVerify = async (event) => {
    event?.preventDefault?.();
    if (busyRef.current) return;

    if (otp.length !== 6) {
      setNotice("");
      setSuccess("");
      setError("Please enter the six-digit verification code.");
      return;
    }

    busyRef.current = true;
    setVerifying(true);
    clearFeedback();

    const result = await withNetworkError(verifyOtp({ email, otp }));

    setVerifying(false);
    busyRef.current = false;

    if (!result.ok) {
      setError(describeVerifyError(result));
      return;
    }

    setSuccess("Email verified successfully.");
    setDigits(["", "", "", "", "", ""]);
    if (onVerifySuccess) {
      onVerifySuccess(result.data);
    }
  };

  const handleResend = async () => {
    if (busyRef.current) return;
    busyRef.current = true;
    setResending(true);
    clearFeedback();

    const result = onResend
      ? await onResend(email)
      : {
          ok: false,
          code: "request-failed",
          error: "Could not resend the verification code. Please try again.",
        };

    setResending(false);
    busyRef.current = false;

    if (!result || !result.ok) {
      if (result?.code === "network") {
        setError(
          "Could not reach the server. Check your connection and try again.",
        );
      } else if (result?.code === "rate-limited") {
        setError(
          result.error ||
            "Too many verification requests. Please try again later.",
        );
      } else {
        setError(
          result?.error ||
            "Could not resend the verification code. Please try again.",
        );
      }
      return;
    }

    setNotice(
      result.message ||
        "If an account with this email requires verification, a new verification code will be sent.",
    );
  };

  return (
    <form
      className="otp-verification-screen"
      noValidate
      onSubmit={handleVerify}
    >
      <p className="otp-instruction">
        Enter the six-digit verification code sent to{" "}
        <strong>{email}</strong>.
      </p>

      <div
        className="otp-inputs"
        role="group"
        aria-label="Six-digit verification code"
      >
        {digits.map((digit, index) => (
          <input
            key={index}
            ref={(element) => {
              inputsRef.current[index] = element;
            }}
            className="otp-digit"
            type="text"
            inputMode="numeric"
            autoComplete={index === 0 ? "one-time-code" : "off"}
            pattern="[0-9]*"
            maxLength={1}
            value={digit}
            onChange={(event) => applyDigits(index, event.target.value)}
            onKeyDown={(event) => handleKeyDown(index, event)}
            onPaste={(event) => handlePaste(index, event)}
            aria-label={`OTP digit ${index + 1}`}
            autoFocus={index === 0}
          />
        ))}
      </div>

      <div className="otp-feedback" aria-live="polite">
        {error && (
          <div className="reg-banner" role="alert">
            {error}
          </div>
        )}
        {notice && (
          <div className="reg-notice" role="status">
            {notice}
          </div>
        )}
        {success && (
          <div className="reg-notice" role="status">
            {success}
          </div>
        )}
      </div>

      <div className="reg-actions">
        <button
          className="btn o sm reg-back"
          type="button"
          onClick={onBack}
          disabled={verifying || resending}
        >
          ← Back
        </button>
        <button
          className="btn o sm"
          type="button"
          onClick={handleResend}
          disabled={resending || verifying}
        >
          {resending ? "Resending…" : "Resend OTP"}
        </button>
        <button
          className="btn sm"
          type="submit"
          disabled={verifying || resending}
        >
          {verifying ? "Verifying…" : "Verify OTP"}
        </button>
      </div>
    </form>
  );
}

export default OTPVerification;
