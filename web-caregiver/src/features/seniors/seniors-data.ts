
export interface Senior {
  id: string;
  first_name: string;
  last_name: string;
  // IANA name, e.g. "Europe/Warsaw"; reminder times are local to this zone
  timezone: string;
  wake_up_alert_time: string | null; // "HH:MM", local time of the senior
}

// Mirrors SeniorCreate on the backend (caregiver_id and timezone are filled in there)
export interface SeniorFormData {
  first_name: string;
  last_name: string;
  wake_up_alert_time: string | null;
}

export const SENIOR_NAME_MAX_LENGTH = 100;

export const getSeniorFullName = (senior: Senior): string =>
  `${senior.first_name} ${senior.last_name}`;

export const getSeniorInitials = (senior: Senior): string =>
  `${senior.first_name[0] ?? ''}${senior.last_name[0] ?? ''}`.toUpperCase();
