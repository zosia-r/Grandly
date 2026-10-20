// ============================================================
// MOCK DATA
// ============================================================

export interface Senior {
  id: string;
  first_name: string;
  last_name: string;
  wake_up_alert_time: string | null; // "HH:MM", local time of the senior
}

// Mirrors SeniorCreate on the backend (caregiver_id and timezone are filled in there)
export interface SeniorFormData {
  first_name: string;
  last_name: string;
  wake_up_alert_time: string | null;
}

export const SENIOR_NAME_MAX_LENGTH = 100;

export const PAIRING_CODE_TTL_MS = 2 * 60 * 1000;

// MOCK: the backend will issue the code
export const MOCK_PAIRING_CODE = '2137';

export const getSeniorFullName = (senior: Senior): string =>
  `${senior.first_name} ${senior.last_name}`;

export const getSeniorInitials = (senior: Senior): string =>
  `${senior.first_name[0] ?? ''}${senior.last_name[0] ?? ''}`.toUpperCase();
