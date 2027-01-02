import {
  OPPORTUNITY_TYPE_OPTIONS,
  ORGANISATION_TYPE_OPTIONS,
  SECTOR_OPTIONS,
  technologyOptionsForAccount,
} from "../../lib/profileOptions.js";
import {
  ChipGroup,
  SelectField,
  TextAreaField,
  TextField,
} from "./ProfileFormFields.jsx";

export default function PartnerProfileFields({ form, errors, onChange }) {
  return (
    <>
      <section className="reg-group" aria-labelledby="profile-partner-organisation">
        <h3 id="profile-partner-organisation">Your organisation</h3>
        <div className="reg-grid">
          <TextField
            id="profile-organisationName"
            name="organisationName"
            label="Organisation name"
            value={form.organisationName}
            onChange={(value) => onChange("organisationName", value)}
            error={errors.organisationName}
            maxLength={150}
            required
            fullWidth
          />
          <SelectField
            id="profile-organisationType"
            name="organisationType"
            label="Organisation type"
            value={form.organisationType}
            onChange={(value) => onChange("organisationType", value)}
            options={ORGANISATION_TYPE_OPTIONS}
            error={errors.organisationType}
            required
          />
          <TextField
            id="profile-designation"
            name="designation"
            label="Your designation"
            value={form.designation}
            onChange={(value) => onChange("designation", value)}
            error={errors.designation}
            maxLength={120}
          />
          <TextField
            id="profile-website"
            name="website"
            label="Website"
            type="url"
            value={form.website}
            onChange={(value) => onChange("website", value)}
            error={errors.website}
            maxLength={300}
            placeholder="https://"
          />
        </div>
      </section>

      <section className="reg-group" aria-labelledby="profile-partner-looking">
        <h3 id="profile-partner-looking">What you are looking for</h3>
        <div className="reg-grid">
          <ChipGroup
            id="profile-technologies"
            name="technologies"
            label="Technologies your team works with"
            options={technologyOptionsForAccount("PARTNER")}
            value={form.technologies}
            onChange={(value) => onChange("technologies", value)}
            error={errors.technologies}
            required
          />
          <ChipGroup
            id="profile-sectors"
            name="sectors"
            label="Sectors you work in"
            options={SECTOR_OPTIONS}
            value={form.sectors}
            onChange={(value) => onChange("sectors", value)}
            error={errors.sectors}
            required
          />
          <ChipGroup
            id="profile-opportunityTypes"
            name="opportunityTypes"
            label="What you plan to offer"
            options={OPPORTUNITY_TYPE_OPTIONS}
            value={form.opportunityTypes}
            onChange={(value) => onChange("opportunityTypes", value)}
            error={errors.opportunityTypes}
            required
          />
          <TextAreaField
            id="profile-hiringNeeds"
            name="hiringNeeds"
            label="Skills or roles you need"
            value={form.hiringNeeds}
            onChange={(value) => onChange("hiringNeeds", value)}
            error={errors.hiringNeeds}
            maxLength={600}
          />
        </div>
      </section>
    </>
  );
}
