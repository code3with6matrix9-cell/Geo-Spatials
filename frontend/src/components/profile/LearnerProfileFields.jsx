import {
  CURRENT_STATUS_OPTIONS,
  EXPERIENCE_LEVEL_OPTIONS,
  LEARNING_GOAL_OPTIONS,
  LEARNING_MODE_OPTIONS,
  technologyOptionsForAccount,
} from "../../lib/profileOptions.js";
import {
  ChipGroup,
  SelectField,
  TextAreaField,
  TextField,
} from "./ProfileFormFields.jsx";

export default function LearnerProfileFields({ form, errors, onChange }) {
  return (
    <>
      <section className="reg-group" aria-labelledby="profile-learner-background">
        <h3 id="profile-learner-background">Your background</h3>
        <div className="reg-grid">
          <SelectField
            id="profile-currentStatus"
            name="currentStatus"
            label="Current status"
            value={form.currentStatus}
            onChange={(value) => onChange("currentStatus", value)}
            options={CURRENT_STATUS_OPTIONS}
            error={errors.currentStatus}
            required
          />
          <SelectField
            id="profile-experienceLevel"
            name="experienceLevel"
            label="Geospatial experience"
            value={form.experienceLevel}
            onChange={(value) => onChange("experienceLevel", value)}
            options={EXPERIENCE_LEVEL_OPTIONS}
            error={errors.experienceLevel}
            required
          />
          <TextField
            id="profile-institution"
            name="institution"
            label="College, university or organisation"
            value={form.institution}
            onChange={(value) => onChange("institution", value)}
            error={errors.institution}
            maxLength={150}
            required
            fullWidth
          />
          <TextField
            id="profile-fieldOfStudy"
            name="fieldOfStudy"
            label="Field of study or work"
            value={form.fieldOfStudy}
            onChange={(value) => onChange("fieldOfStudy", value)}
            error={errors.fieldOfStudy}
            maxLength={150}
            fullWidth
          />
        </div>
      </section>

      <section className="reg-group" aria-labelledby="profile-learner-learning">
        <h3 id="profile-learner-learning">What you want to learn</h3>
        <div className="reg-grid">
          <ChipGroup
            id="profile-technologies"
            name="technologies"
            label="Technologies you want to learn"
            options={technologyOptionsForAccount("LEARNER")}
            value={form.technologies}
            onChange={(value) => onChange("technologies", value)}
            error={errors.technologies}
            required
          />
          <SelectField
            id="profile-learningMode"
            name="learningMode"
            label="How you want to learn"
            value={form.learningMode}
            onChange={(value) => onChange("learningMode", value)}
            options={LEARNING_MODE_OPTIONS}
            error={errors.learningMode}
            required
          />
          <SelectField
            id="profile-learningGoal"
            name="learningGoal"
            label="Main goal"
            value={form.learningGoal}
            onChange={(value) => onChange("learningGoal", value)}
            options={LEARNING_GOAL_OPTIONS}
            error={errors.learningGoal}
            required
          />
          <TextAreaField
            id="profile-description"
            name="description"
            label="Short description"
            value={form.description}
            onChange={(value) => onChange("description", value)}
            error={errors.description}
            maxLength={600}
            placeholder="Tell us a little about your learning goals (optional)"
          />
        </div>
      </section>
    </>
  );
}
