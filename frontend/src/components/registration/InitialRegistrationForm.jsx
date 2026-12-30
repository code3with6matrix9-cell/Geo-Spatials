import { useRef, useState } from "react";

/**
 * Initial registration form for the V2 backend.
 *
 * Contains ONLY the four fields required by the V2 RegistrationRequest DTO:
 *   - Full Name
 *   - Email Address
 *   - Password
 *   - Mobile Number
 *
 * The selected account type (LEARNER / TRAINER / PARTNER / ACADEMIA) is
 * supplied by the parent and included in the registration request.
 */

const EMAIL_PATTERN = /^[^\s@]+@[^\s@]+\.[^\s@]+$/;
const MOBILE_PATTERN = /^\+?[1-9]\d{6,14}$/;

/**
 * Validates the form against the V2 RegistrationRequest constraints.
 * Returns an error message or an empty string when valid.
 */
export function validateRegistrationForm(form) {
  const fullName = (form.fullName || "").trim();
  if (!fullName) return "Full name is required.";
  if (fullName.length > 150) {
    return "Full name cannot exceed 150 characters.";
  }

  const email = (form.email || "").trim();
  if (!email) return "Email is required.";
  if (email.length > 255) return "Email cannot exceed 255 characters.";
  if (!EMAIL_PATTERN.test(email)) {
    return "Please provide a valid email address.";
  }

  const password = form.password || "";
  if (!password) return "Password is required.";
  if (password.length < 8 || password.length > 72) {
    return "Password must contain between 8 and 72 characters.";
  }

  const mobileNumber = (form.mobileNumber || "").trim();
  if (!mobileNumber) return "Mobile number is required.";
  if (!MOBILE_PATTERN.test(mobileNumber)) {
    return "Please provide a valid mobile number.";
  }

  return "";
}

export function InitialRegistrationForm({
  accountType,
  onSubmit,
  onBack,
  submitting: externalSubmitting = false,
}) {
  const [form, setForm] = useState({
    fullName: "",
    email: "",
    password: "",
    mobileNumber: "",
  });
  const [submitting, setSubmitting] = useState(false);
  const [error, setError] = useState("");
  const submittingRef = useRef(false);

  const busy = submitting || externalSubmitting;

  const handleChange = (event) => {
    const { name, value } = event.target;
    setForm((previous) => ({ ...previous, [name]: value }));
    if (error) setError("");
  };

  const handleSubmit = async (event) => {
    event.preventDefault();
    if (submittingRef.current || externalSubmitting) return;

    const validationError = validateRegistrationForm(form);
    if (validationError) {
      setError(validationError);
      return;
    }

    submittingRef.current = true;
    setSubmitting(true);
    setError("");

    try {
      await onSubmit({
        fullName: form.fullName.trim(),
        email: form.email.trim(),
        password: form.password,
        mobileNumber: form.mobileNumber.trim(),
        accountType,
      });
    } catch (err) {
      setError(
        err && err.message
          ? err.message
          : "Could not reach the server. Check your connection and try again.",
      );
    } finally {
      submittingRef.current = false;
      setSubmitting(false);
    }
  };

  return (
    <form id="role-form" noValidate onSubmit={handleSubmit}>
      <div id="reg-form-error" aria-live="polite">
        {error && (
          <div className="reg-banner" role="alert">
            {error}
          </div>
        )}
      </div>

      <section className="reg-group">
        <h3>Your details</h3>
        <div className="reg-grid">
          <div className="reg-field reg-full">
            <label htmlFor="rf-fullName">
              Full Name <span style={{ color: "#0a829b" }}>*</span>
            </label>
            <input
              id="rf-fullName"
              name="fullName"
              type="text"
              value={form.fullName}
              onChange={handleChange}
              required
              maxLength={150}
              autoComplete="name"
              placeholder="Enter your full name"
            />
          </div>

          <div className="reg-field reg-full">
            <label htmlFor="rf-email">
              Email Address <span style={{ color: "#0a829b" }}>*</span>
            </label>
            <input
              id="rf-email"
              name="email"
              type="email"
              value={form.email}
              onChange={handleChange}
              required
              maxLength={255}
              autoComplete="email"
              placeholder="Enter your email"
            />
          </div>

          <div className="reg-field reg-full">
            <label htmlFor="rf-password">
              Password <span style={{ color: "#0a829b" }}>*</span>
            </label>
            <input
              id="rf-password"
              name="password"
              type="password"
              value={form.password}
              onChange={handleChange}
              required
              minLength={8}
              maxLength={72}
              autoComplete="new-password"
              placeholder="Enter a password (8-72 characters)"
            />
          </div>

          <div className="reg-field reg-full">
            <label htmlFor="rf-mobileNumber">
              Mobile Number <span style={{ color: "#0a829b" }}>*</span>
            </label>
            <input
              id="rf-mobileNumber"
              name="mobileNumber"
              type="tel"
              value={form.mobileNumber}
              onChange={handleChange}
              required
              autoComplete="tel"
              placeholder="+919876543210"
            />
          </div>
        </div>
      </section>

      <div className="reg-actions">
        <button
          className="btn o sm reg-back"
          type="button"
          onClick={onBack}
          disabled={busy}
        >
          ← Back
        </button>
        <button className="btn sm" type="submit" disabled={busy}>
          {busy ? "Registering…" : "Continue"}
        </button>
      </div>
    </form>
  );
}

export default InitialRegistrationForm;
