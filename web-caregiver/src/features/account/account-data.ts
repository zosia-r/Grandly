import type { Caregiver, CaregiverFormData } from '../../api/caregivers';
import { validateSeniorForm } from '../seniors/seniors-data';

export const CAREGIVER_NAME_MAX_LENGTH = 100;

export type CaregiverFieldErrors = Partial<Record<'first_name' | 'last_name' | 'phone_number', string>>;

// Mirrors the backend: spaces, dashes, dots and brackets are dropped, then 7–15 digits with an optional leading +
export const normalizePhoneNumber = (value: string): string => value.replace(/[\s\-.()]/g, '');
const PHONE_NUMBER_PATTERN = /^\+?\d{7,15}$/;

export const validateCaregiverForm = (data: CaregiverFormData): CaregiverFieldErrors => {
  const errors: CaregiverFieldErrors = validateSeniorForm(data);
  if (data.phone_number && !PHONE_NUMBER_PATTERN.test(normalizePhoneNumber(data.phone_number))) {
    errors.phone_number = 'Podaj poprawny numer telefonu (7–15 cyfr).';
  }
  return errors;
};

// Names may be empty when the Google account has no display name, so the email is the fallback
export const getCaregiverDisplayName = (caregiver: Caregiver | null): string => {
  if (!caregiver) return 'Opiekun';
  const fullName = [caregiver.first_name, caregiver.last_name].filter(Boolean).join(' ');
  return fullName || caregiver.email;
};

export const getCaregiverInitials = (caregiver: Caregiver | null): string => {
  if (!caregiver) return 'OP';
  const initials = [caregiver.first_name, caregiver.last_name]
    .filter(Boolean)
    .map((name) => name[0])
    .join('');
  return (initials || caregiver.email[0]).toUpperCase();
};
