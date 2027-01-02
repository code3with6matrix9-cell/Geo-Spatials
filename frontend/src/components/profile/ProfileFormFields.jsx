/** Shared accessible field primitives for the profile completion form. */

export function FieldError({ error, id }) {
  if (!error) return null;
  return (
    <span className="profile-field-error" id={id}>
      {error}
    </span>
  );
}

function RequiredMark({ required }) {
  if (!required) return null;
  return <span className="profile-required"> *</span>;
}

export function TextField({
  id,
  name,
  label,
  value = "",
  onChange,
  error,
  required = false,
  type = "text",
  maxLength,
  min,
  max,
  placeholder,
  hint,
  fullWidth = false,
  inputMode,
}) {
  const errorId = error ? `${id}-error` : undefined;
  return (
    <div className={`reg-field${fullWidth ? " reg-full" : ""}`}>
      <label htmlFor={id}>
        {label}
        <RequiredMark required={required} />
      </label>
      <input
        id={id}
        name={name}
        type={type}
        value={value}
        onChange={(event) => onChange(event.target.value)}
        required={required}
        maxLength={maxLength}
        min={min}
        max={max}
        placeholder={placeholder}
        inputMode={inputMode}
        aria-invalid={error ? "true" : undefined}
        aria-describedby={errorId}
      />
      {hint && <p className="reg-hint profile-hint">{hint}</p>}
      <FieldError error={error} id={errorId} />
    </div>
  );
}

export function SelectField({
  id,
  name,
  label,
  value = "",
  onChange,
  options = [],
  error,
  required = false,
  placeholder = "Select",
  fullWidth = false,
}) {
  const errorId = error ? `${id}-error` : undefined;
  return (
    <div className={`reg-field${fullWidth ? " reg-full" : ""}`}>
      <label htmlFor={id}>
        {label}
        <RequiredMark required={required} />
      </label>
      <select
        id={id}
        name={name}
        value={value}
        onChange={(event) => onChange(event.target.value)}
        required={required}
        aria-invalid={error ? "true" : undefined}
        aria-describedby={errorId}
      >
        <option value="">{placeholder}</option>
        {options.map((option) => (
          <option key={option.value} value={option.value}>
            {option.label}
          </option>
        ))}
      </select>
      <FieldError error={error} id={errorId} />
    </div>
  );
}

export function TextAreaField({
  id,
  name,
  label,
  value = "",
  onChange,
  error,
  required = false,
  maxLength = 600,
  placeholder,
  hint,
  fullWidth = true,
}) {
  const errorId = error ? `${id}-error` : undefined;
  return (
    <div className={`reg-field${fullWidth ? " reg-full" : ""}`}>
      <label htmlFor={id}>
        {label}
        <RequiredMark required={required} />
      </label>
      <textarea
        id={id}
        name={name}
        value={value}
        onChange={(event) => onChange(event.target.value)}
        required={required}
        maxLength={maxLength}
        placeholder={placeholder}
        aria-invalid={error ? "true" : undefined}
        aria-describedby={errorId}
      />
      {hint && <p className="reg-hint profile-hint">{hint}</p>}
      <FieldError error={error} id={errorId} />
    </div>
  );
}

export function ChipGroup({
  id,
  name,
  label,
  options = [],
  value = [],
  onChange,
  error,
  required = false,
  fullWidth = true,
}) {
  const selected = new Set(Array.isArray(value) ? value : []);
  const errorId = error ? `${id}-error` : undefined;

  const toggle = (optionValue) => {
    const next = new Set(selected);
    if (next.has(optionValue)) next.delete(optionValue);
    else next.add(optionValue);
    // Preserve option order for deterministic payloads.
    const ordered = options
      .map((option) => option.value)
      .filter((candidate) => next.has(candidate));
    onChange(ordered);
  };

  return (
    <fieldset
      className={`reg-field profile-fieldset${fullWidth ? " reg-full" : ""}`}
      aria-invalid={error ? "true" : undefined}
      aria-describedby={errorId}
    >
      <legend>
        {label}
        <RequiredMark required={required} />
      </legend>
      <div className="reg-chips" role="group" aria-label={label}>
        {options.map((option) => (
          <button
            key={option.value}
            type="button"
            className="reg-chip"
            data-value={option.value}
            aria-pressed={selected.has(option.value) ? "true" : "false"}
            onClick={() => toggle(option.value)}
          >
            {option.label}
          </button>
        ))}
      </div>
      <FieldError error={error} id={errorId} />
    </fieldset>
  );
}
