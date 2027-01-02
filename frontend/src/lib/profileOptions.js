/**
 * Profile field options for the V2 profile-completion page.
 *
 * The enum values and labels intentionally mirror the legacy registration
 * definitions in `public/legacy/registration.js`, which remain the source of
 * truth for account-specific fields and selectable options.
 */

export const ACCOUNT_TYPE_LABELS = {
  LEARNER: "Learner",
  TRAINER: "Individual Trainer",
  PARTNER: "Training Partner Organisations",
  ACADEMIA: "Academia",
};

export const CURRENT_STATUS_OPTIONS = [
  { value: "UNDERGRADUATE", label: "Undergraduate student" },
  { value: "POSTGRADUATE", label: "Postgraduate student" },
  { value: "RESEARCH_SCHOLAR", label: "Research scholar" },
  { value: "FACULTY", label: "Faculty member" },
  { value: "WORKING_PROFESSIONAL", label: "Working professional" },
  { value: "OTHER", label: "Other" },
];

export const EXPERIENCE_LEVEL_OPTIONS = [
  { value: "BEGINNER", label: "Beginner" },
  { value: "INTERMEDIATE", label: "Intermediate" },
  { value: "ADVANCED", label: "Advanced" },
];

export const LEARNING_MODE_OPTIONS = [
  { value: "ONLINE", label: "Online" },
  { value: "OFFLINE", label: "Offline" },
  { value: "HYBRID", label: "Hybrid" },
];

export const LEARNING_GOAL_OPTIONS = [
  { value: "START_CAREER", label: "Start my geospatial career" },
  { value: "UPSKILL", label: "Upskill in my current job" },
  { value: "CHANGE_FIELD", label: "Move into geospatial from another field" },
  { value: "ACADEMIC_RESEARCH", label: "Academic or research work" },
];

export const TECHNOLOGY_OPTIONS = [
  { value: "GIS", label: "GIS and spatial analysis" },
  { value: "REMOTE_SENSING", label: "Remote sensing" },
  { value: "DRONE_UAV", label: "Drone / UAV mapping" },
  { value: "PHOTOGRAMMETRY", label: "Photogrammetry" },
  { value: "LIDAR", label: "LiDAR and point clouds" },
  { value: "SURVEYING_GNSS", label: "Surveying and GNSS" },
  { value: "GEOAI", label: "GeoAI and machine learning" },
  { value: "WEB_GIS", label: "Web GIS and spatial databases" },
  { value: "DIGITAL_TWINS", label: "Digital twins" },
];

export const TEACHING_FORMAT_OPTIONS = [
  { value: "COURSE", label: "Courses" },
  { value: "BOOTCAMP", label: "Bootcamps" },
  { value: "WORKSHOP", label: "Workshops" },
  { value: "WEBINAR", label: "Webinars" },
  { value: "LIVE_PROJECT", label: "Live projects" },
];

export const ORGANISATION_TYPE_OPTIONS = [
  { value: "COMPANY", label: "Company" },
  { value: "STARTUP", label: "Startup" },
  { value: "GOVERNMENT", label: "Government body" },
  { value: "ACADEMIC_INSTITUTION", label: "College or university" },
  { value: "NGO", label: "NGO or non-profit" },
  { value: "OTHER", label: "Other" },
];

export const SECTOR_OPTIONS = [
  { value: "URBAN_PLANNING", label: "Urban planning" },
  { value: "AGRICULTURE", label: "Agriculture" },
  { value: "POWER_UTILITIES", label: "Power and utilities" },
  { value: "WATER_DRAINAGE", label: "Water supply and drainage" },
  { value: "LAND_RECORDS", label: "Land and property records" },
  { value: "INFRASTRUCTURE", label: "Infrastructure" },
  { value: "FORESTRY_WILDLIFE", label: "Forestry and wildlife" },
  { value: "ENVIRONMENT", label: "Environment" },
  { value: "DISASTER_MANAGEMENT", label: "Disaster management" },
  { value: "SMART_CITIES", label: "Smart cities" },
];

export const OPPORTUNITY_TYPE_OPTIONS = [
  { value: "JOB", label: "Jobs" },
  { value: "INTERNSHIP", label: "Internships" },
  { value: "LIVE_PROJECT", label: "Live projects" },
  { value: "CHALLENGE", label: "Challenges" },
  { value: "CO_CREATE_TRAINING", label: "Co-created training" },
];

export const INSTITUTION_TYPE_OPTIONS = [
  { value: "COLLEGE", label: "College" },
  { value: "UNIVERSITY", label: "University" },
  { value: "DEEMED_UNIVERSITY", label: "Deemed-to-be University" },
  { value: "POLYTECHNIC", label: "Polytechnic / Diploma Institute" },
  { value: "RESEARCH_INSTITUTE", label: "Research Institute" },
  { value: "TRAINING_INSTITUTE", label: "Training / Skill Development Institute" },
  { value: "OTHER", label: "Other" },
];

export const REPRESENTATIVE_DESIGNATION_OPTIONS = [
  { value: "PRINCIPAL_DIRECTOR", label: "Principal / Director" },
  { value: "DEAN_HOD", label: "Dean / Head of Department" },
  { value: "PLACEMENT_TRAINING_OFFICER", label: "Placement / Training Officer" },
  { value: "FACULTY_COORDINATOR", label: "Faculty Coordinator" },
  { value: "AUTHORISED_ADMINISTRATOR", label: "Authorised Administrator" },
  { value: "OTHER", label: "Other" },
];

export const COLLABORATION_INTEREST_OPTIONS = [
  { value: "INDUSTRIAL_TRAINING", label: "Industrial Training" },
  { value: "WORKSHOPS_WEBINARS", label: "Workshops & Webinars" },
  {
    value: "INTERNSHIPS_CAREER_OPPORTUNITIES",
    label: "Internships & Career Opportunities",
  },
  {
    value: "INDUSTRY_ACADEMIA_COLLABORATION",
    label: "Industry-Academia Collaboration",
  },
  {
    value: "GIS_REMOTE_SENSING_LAB",
    label: "GIS / Remote Sensing Lab Setup",
  },
  {
    value: "RESEARCH_PROJECT_COLLABORATION",
    label: "Research & Project Collaboration",
  },
  {
    value: "FACULTY_DEVELOPMENT_UPSKILLING",
    label: "Faculty Development / Upskilling",
  },
  {
    value: "STUDENT_REGISTRATION_RESOURCES",
    label: "Student Registration & Learning Resources",
  },
];

/**
 * Learner users cannot select DIGITAL_TWINS, matching the legacy registration
 * form's account-specific technology list.
 */
export function technologyOptionsForAccount(accountType) {
  if (accountType === "LEARNER") {
    return TECHNOLOGY_OPTIONS.filter((option) => option.value !== "DIGITAL_TWINS");
  }
  return TECHNOLOGY_OPTIONS;
}

export const LOCATION_SOURCE_LABELS = {
  MANUAL: "Entered manually",
  BROWSER: "Captured from browser",
};

export function optionLabel(options, value) {
  if (value === null || value === undefined || value === "") return "";
  const match = (options || []).find((option) => option.value === value);
  return match ? match.label : String(value);
}

export function optionsLabel(options, values) {
  if (!Array.isArray(values) || values.length === 0) return "";
  return values.map((value) => optionLabel(options, value)).join(", ");
}

/**
 * Field metadata used to render the saved-profile summary without repeating
 * account-specific conditionals in the page component.
 */
export const ACCOUNT_SUMMARY_FIELDS = {
  LEARNER: [
    { key: "currentStatus", label: "Current status", options: CURRENT_STATUS_OPTIONS },
    { key: "institution", label: "College, university or organisation" },
    { key: "fieldOfStudy", label: "Field of study or work" },
    { key: "experienceLevel", label: "Geospatial experience", options: EXPERIENCE_LEVEL_OPTIONS },
    { key: "technologies", label: "Technologies you want to learn", options: TECHNOLOGY_OPTIONS, collection: true },
    { key: "learningMode", label: "How you want to learn", options: LEARNING_MODE_OPTIONS },
    { key: "learningGoal", label: "Main goal", options: LEARNING_GOAL_OPTIONS },
    { key: "description", label: "Short description" },
  ],
  TRAINER: [
    { key: "designation", label: "Current designation" },
    { key: "organisation", label: "Organisation" },
    { key: "yearsOfExperience", label: "Years of experience", suffix: " years" },
    { key: "linkedinUrl", label: "LinkedIn profile" },
    { key: "portfolioUrl", label: "Portfolio or website" },
    { key: "bio", label: "Short bio" },
    { key: "technologies", label: "Your areas of expertise", options: TECHNOLOGY_OPTIONS, collection: true },
    { key: "teachingFormats", label: "How you want to teach", options: TEACHING_FORMAT_OPTIONS, collection: true },
  ],
  PARTNER: [
    { key: "organisationName", label: "Organisation name" },
    { key: "organisationType", label: "Organisation type", options: ORGANISATION_TYPE_OPTIONS },
    { key: "designation", label: "Your designation" },
    { key: "website", label: "Website" },
    { key: "technologies", label: "Technologies your team works with", options: TECHNOLOGY_OPTIONS, collection: true },
    { key: "sectors", label: "Sectors you work in", options: SECTOR_OPTIONS, collection: true },
    { key: "opportunityTypes", label: "What you plan to offer", options: OPPORTUNITY_TYPE_OPTIONS, collection: true },
    { key: "hiringNeeds", label: "Skills or roles you need" },
  ],
  ACADEMIA: [
    { key: "institutionName", label: "Institution name" },
    { key: "institutionType", label: "Institution type", options: INSTITUTION_TYPE_OPTIONS },
    { key: "officialWebsite", label: "Official website" },
    {
      key: "representativeDesignation",
      label: "Representative designation",
      options: REPRESENTATIVE_DESIGNATION_OPTIONS,
    },
    {
      key: "collaborationInterests",
      label: "Collaboration interests",
      options: COLLABORATION_INTEREST_OPTIONS,
      collection: true,
    },
    { key: "description", label: "Description" },
  ],
};
