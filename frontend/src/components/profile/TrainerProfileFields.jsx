import {
  TEACHING_FORMAT_OPTIONS,
  technologyOptionsForAccount,
} from "../../lib/profileOptions.js";
import {
  ChipGroup,
  TextAreaField,
  TextField,
} from "./ProfileFormFields.jsx";

export default function TrainerProfileFields({ form, errors, onChange }) {
  return (
    <>
      <section className="reg-group" aria-labelledby="profile-trainer-practice">
        <h3 id="profile-trainer-practice">Your practice</h3>
        <div className="reg-grid">
          <TextField
            id="profile-designation"
            name="designation"
            label="Current designation"
            value={form.designation}
            onChange={(value) => onChange("designation", value)}
            error={errors.designation}
            maxLength={120}
          />
          <TextField
            id="profile-organisation"
            name="organisation"
            label="Organisation"
            value={form.organisation}
            onChange={(value) => onChange("organisation", value)}
            error={errors.organisation}
            maxLength={150}
          />
          <TextField
            id="profile-yearsOfExperience"
            name="yearsOfExperience"
            label="Years of experience"
            type="number"
            min={0}
            max={60}
            inputMode="numeric"
            value={form.yearsOfExperience}
            onChange={(value) => onChange("yearsOfExperience", value)}
            error={errors.yearsOfExperience}
          />
          <TextField
            id="profile-linkedinUrl"
            name="linkedinUrl"
            label="LinkedIn profile"
            type="url"
            value={form.linkedinUrl}
            onChange={(value) => onChange("linkedinUrl", value)}
            error={errors.linkedinUrl}
            maxLength={300}
            placeholder="https://"
          />
          <TextField
            id="profile-portfolioUrl"
            name="portfolioUrl"
            label="Portfolio or website"
            type="url"
            value={form.portfolioUrl}
            onChange={(value) => onChange("portfolioUrl", value)}
            error={errors.portfolioUrl}
            maxLength={300}
            placeholder="https://"
          />
          <TextAreaField
            id="profile-bio"
            name="bio"
            label="Short bio"
            value={form.bio}
            onChange={(value) => onChange("bio", value)}
            error={errors.bio}
            maxLength={600}
          />
        </div>
      </section>

      <section className="reg-group" aria-labelledby="profile-trainer-teaching">
        <h3 id="profile-trainer-teaching">What you can teach</h3>
        <div className="reg-grid">
          <ChipGroup
            id="profile-technologies"
            name="technologies"
            label="Your areas of expertise"
            options={technologyOptionsForAccount("TRAINER")}
            value={form.technologies}
            onChange={(value) => onChange("technologies", value)}
            error={errors.technologies}
            required
          />
          <ChipGroup
            id="profile-teachingFormats"
            name="teachingFormats"
            label="How you want to teach"
            options={TEACHING_FORMAT_OPTIONS}
            value={form.teachingFormats}
            onChange={(value) => onChange("teachingFormats", value)}
            error={errors.teachingFormats}
            required
          />
        </div>
      </section>
    </>
  );
}
