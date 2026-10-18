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

export const MOCK_SENIORS: Senior[] = [
  { id: 'senior-1', first_name: 'Jan', last_name: 'Kowalski', wake_up_alert_time: '09:00' },
  { id: 'senior-2', first_name: 'Anna', last_name: 'Nowak', wake_up_alert_time: null },
  { id: 'senior-3', first_name: 'Stanisław', last_name: 'Wokulski', wake_up_alert_time: '08:30' },
];

export const getSeniorFullName = (senior: Senior): string =>
  `${senior.first_name} ${senior.last_name}`;

export const getSeniorInitials = (senior: Senior): string =>
  `${senior.first_name[0] ?? ''}${senior.last_name[0] ?? ''}`.toUpperCase();
