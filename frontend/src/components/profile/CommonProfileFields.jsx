import { FieldError } from "./ProfileFormFields.jsx";

export default function CommonProfileFields({ form, errors, onChange }) {
  return (
    <>
      <section className="reg-group" aria-labelledby="profile-common-heading">
        <h3 id="profile-common-heading">Stay in the loop</h3>
        <div className="profile-checks">
          <label className="reg-check">
            <input
              type="checkbox"
              name="notifyOnLaunch"
              checked={Boolean(form.notifyOnLaunch)}
              onChange={(event) => onChange("notifyOnLaunch", event.target.checked)}
            />
            <span>Notify me when GEOSPATIALS launches.</span>
          </label>
          <div className="profile-check-block">
            <label className="reg-check">
              <input
                type="checkbox"
                name="consentToContact"
                checked={Boolean(form.consentToContact)}
                onChange={(event) => onChange("consentToContact", event.target.checked)}
                aria-invalid={errors.consentToContact ? "true" : undefined}
                aria-describedby={
                  errors.consentToContact ? "profile-consent-error" : undefined
                }
                required
              />
              <span>
                I agree to be contacted by Remosens Private Limited about
                GEOSPATIALS launch updates and early access.{" "}
                <b className="reg-required-tag">Required</b>
              </span>
            </label>
            <FieldError
              error={errors.consentToContact}
              id="profile-consent-error"
            />
          </div>
        </div>
      </section>

      <section className="reg-group" aria-labelledby="profile-map-heading">
        <h3 id="profile-map-heading">Community map visibility</h3>
        <div className="profile-check-block">
          <label className="reg-check">
            <input
              type="checkbox"
              name="mapVisible"
              checked={Boolean(form.mapVisible)}
              onChange={(event) => onChange("mapVisible", event.target.checked)}
              aria-describedby="profile-map-visible-help"
            />
            <span>Show my profile on the public community map (optional).</span>
          </label>
          <p id="profile-map-visible-help" className="profile-map-note">
            Off by default. When enabled, the map shows only your name, account
            type, permitted public profile details, and an approximate state or
            country location derived by the server. Your exact coordinates,
            address, email and phone number are never shown. This setting is
            separate from contact consent.
          </p>
        </div>
      </section>
    </>
  );
}
