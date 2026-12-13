import { PERSON_NAME_MAX_LENGTH, sanitizeText, validatePersonName } from '../../validation/text';
import { i18n } from '../../i18n';

export const SENIOR_SEXES = ['FEMALE', 'MALE'] as const;
export type SeniorSex = (typeof SENIOR_SEXES)[number];

export interface Senior {
  id: string;
  first_name: string;
  last_name: string;
  sex: SeniorSex; // required: the voice exercise model needs it
  // IANA name, e.g. "Europe/Warsaw"; reminder times are local to this zone
  timezone: string;
  wake_up_alert_time: string | null; // "HH:MM", local time of the senior
  // null = no photo
  photo_updated_at: string | null;
}

// Mirrors SeniorCreate and SeniorUpdate on the backend (caregiver_id and timezone are filled in there)
export interface SeniorFormData {
  first_name: string;
  last_name: string;
  sex: SeniorSex;
  wake_up_alert_time: string | null;
}

export const SENIOR_NAME_MAX_LENGTH = PERSON_NAME_MAX_LENGTH;

type PersonNameErrors = Partial<Record<'first_name' | 'last_name', string>>;
export type SeniorFieldErrors = PersonNameErrors & Partial<Record<'sex', string>>;

// Shared with the caregiver's account form
export const validatePersonNames = (data: Pick<SeniorFormData, 'first_name' | 'last_name'>): PersonNameErrors => {
  const errors: PersonNameErrors = {};
  const firstName = validatePersonName(data.first_name, 'firstName');
  const lastName = validatePersonName(data.last_name, 'lastName');
  if (firstName) errors.first_name = firstName;
  if (lastName) errors.last_name = lastName;
  return errors;
};

// In the form of a new senior sex is null until the caregiver picks one; it cannot be saved without it
export const validateSeniorForm = (
  data: Omit<SeniorFormData, 'sex'> & { sex: SeniorSex | null },
): SeniorFieldErrors => {
  const errors: SeniorFieldErrors = validatePersonNames(data);
  if (!data.sex) errors.sex = i18n.t('validation:sex.required');
  return errors;
};

export const sanitizePersonName = sanitizeText;

// Only object URLs created by the app are shown
const SAFE_PHOTO_URL = /^blob:(https?:\/\/[^\s/]+|null)\/[0-9a-f-]+$/i;
export const isSafePhotoUrl = (url: string): boolean => SAFE_PHOTO_URL.test(url);

export const getSeniorFullName = (senior: Senior): string =>
  `${senior.first_name} ${senior.last_name}`;

export const nextSeniorId = (seniors: Senior[], deletedId: string): string | null => {
  const index = seniors.findIndex((senior) => senior.id === deletedId);
  return (seniors[index + 1] ?? seniors[index - 1])?.id ?? null;
};
