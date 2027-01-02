import {
  COLLABORATION_INTEREST_OPTIONS,
  INSTITUTION_TYPE_OPTIONS,
  REPRESENTATIVE_DESIGNATION_OPTIONS,
} from "../../lib/profileOptions.js";
import {
  ChipGroup,
  SelectField,
  TextAreaField,
  TextField,
} from "./ProfileFormFields.jsx";

export default function AcademiaProfileFields({ form, errors, onChange }) {
  return (
    <>
      <section className="reg-group" aria-labelledby="profile-academia-institution">
        <h3 id="profile-academia-institution">Institution details</h3>
        <div className="reg-grid">
          <TextField
            id="profile-institutionName"
            name="institutionName"
            label="Institution name"
            value={form.institutionName}
            onChange={(value) => onChange("institutionName", value)}
            error={errors.institutionName}
            maxLength={150}
            required
            fullWidth
          />
          <SelectField
            id="profile-institutionType"
            name="institutionType"
            label="Institution type"
            value={form.institutionType}
            onChange={(value) => onChange("institutionType", value)}
            options={INSTITUTION_TYPE_OPTIONS}
            error={errors.institutionType}
            required
          />
          <TextField
            id="profile-officialWebsite"
            name="officialWebsite"
            label="Official website"
            type="url"
            value={form.officialWebsite}
            onChange={(value) => onChange("officialWebsite", value)}
            error={errors.officialWebsite}
            maxLength={300}
            placeholder="https://"
          />
          <SelectField
            id="profile-representativeDesignation"
            name="representativeDesignation"
            label="Authorised representative designation"
            value={form.representativeDesignation}
            onChange={(value) => onChange("representativeDesignation", value)}
            options={REPRESENTATIVE_DESIGNATION_OPTIONS}
            error={errors.representativeDesignation}
            required
          />
        </div>
      </section>

      <section className="reg-group" aria-labelledby="profile-academia-collaboration">
        <h3 id="profile-academia-collaboration">Collaboration interests</h3>
        <div className="reg-grid">
          <ChipGroup
            id="profile-collaborationInterests"
            name="collaborationInterests"
            label="Select all that apply"
            options={COLLABORATION_INTEREST_OPTIONS}
            value={form.collaborationInterests}
            onChange={(value) => onChange("collaborationInterests", value)}
            error={errors.collaborationInterests}
            required
          />
          <TextAreaField
            id="profile-description"
            name="description"
            label="Description"
            value={form.description}
            onChange={(value) => onChange("description", value)}
            error={errors.description}
            maxLength={600}
          />
        </div>
      </section>
    </>
  );
}
