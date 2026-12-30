export const ACCOUNT_TYPES = [
  {
    key: "LEARNER",
    label: "Learner",
    description:
      "Student, graduate or working professional who wants to learn.",
  },
  {
    key: "TRAINER",
    label: "Individual Trainer",
    description:
      "Trainer or industry practitioner who wants to teach and publish.",
  },
  {
    key: "PARTNER",
    label: "Training Partner Organisations",
    description:
      "Company, institution or agency that wants to hire or collaborate.",
  },
  {
    key: "ACADEMIA",
    label: "Academia",
    description:
      "College, university or institute partnering with GEOSPATIALS.",
  },
];

/**
 * AccountSelection renders the four account-type choices and reports the
 * selected V2 AccountType enum value to the parent.
 *
 * @param {{ onSelect: (accountType: string) => void }} props
 * @returns {JSX.Element}
 */
export function AccountSelection({ onSelect }) {
  return (
    <div className="reg-roles">
      {ACCOUNT_TYPES.map((account, index) => (
        <button
          key={account.key}
          className="reg-role"
          data-choose={account.key}
          aria-label={`Register as ${account.label}`}
          type="button"
          onClick={() => onSelect(account.key)}
        >
          <span className="reg-role-badge" aria-hidden="true">
            {String(index + 1).padStart(2, "0")}
          </span>
          <span className="reg-role-copy">
            <strong>{account.label}</strong>
            <small>{account.description}</small>
          </span>
          <span className="reg-role-arrow" aria-hidden="true">
            →
          </span>
        </button>
      ))}
    </div>
  );
}

export default AccountSelection;
