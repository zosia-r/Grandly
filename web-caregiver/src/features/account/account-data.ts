import type { Caregiver, CaregiverFormData } from '../../api/caregivers';
import { validatePersonNames } from '../seniors/seniors-data';
import { i18n } from '../../i18n';

export const CAREGIVER_NAME_MAX_LENGTH = 100;

export type CaregiverFieldErrors = Partial<Record<'first_name' | 'last_name' | 'phone_number', string>>;

export const normalizePhoneNumber = (value: string): string => value.replace(/[\s\-.()]/g, '');
const PHONE_NUMBER_PATTERN = /^\+?\d{7,15}$/;

export const validateCaregiverForm = (data: CaregiverFormData): CaregiverFieldErrors => {
  const errors: CaregiverFieldErrors = validatePersonNames(data);
  if (data.phone_number && !PHONE_NUMBER_PATTERN.test(normalizePhoneNumber(data.phone_number))) {
    errors.phone_number = i18n.t('validation:phoneNumber');
  }
  return errors;
};

export const getCaregiverDisplayName = (caregiver: Caregiver | null): string => {
  if (!caregiver) return i18n.t('caregiver');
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
