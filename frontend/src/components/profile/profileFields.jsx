import AcademiaProfileFields from "./AcademiaProfileFields.jsx";
import LearnerProfileFields from "./LearnerProfileFields.jsx";
import PartnerProfileFields from "./PartnerProfileFields.jsx";
import TrainerProfileFields from "./TrainerProfileFields.jsx";

/** Renders the account-specific profile field groups for the account type. */
export default function ProfileFields({ accountType, form, errors, onChange }) {
  if (accountType === "LEARNER") {
    return (
      <LearnerProfileFields form={form} errors={errors} onChange={onChange} />
    );
  }
  if (accountType === "TRAINER") {
    return (
      <TrainerProfileFields form={form} errors={errors} onChange={onChange} />
    );
  }
  if (accountType === "PARTNER") {
    return (
      <PartnerProfileFields form={form} errors={errors} onChange={onChange} />
    );
  }
  if (accountType === "ACADEMIA") {
    return (
      <AcademiaProfileFields form={form} errors={errors} onChange={onChange} />
    );
  }
  return null;
}
