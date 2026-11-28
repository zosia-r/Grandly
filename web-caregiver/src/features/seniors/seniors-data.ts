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
  // Mock: the backend has no photos yet, set only through a local edit (data URL)
  photo_url?: string | null;
}

// Mirrors SeniorCreate and SeniorUpdate on the backend (caregiver_id and timezone are filled in there)
export interface SeniorFormData {
  first_name: string;
  last_name: string;
  sex: SeniorSex;
  wake_up_alert_time: string | null;
}

export const SENIOR_NAME_MAX_LENGTH = PERSON_NAME_MAX_LENGTH;
export const SENIOR_PHOTO_MAX_BYTES = 2 * 1024 * 1024;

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

// SVG is left out on purpose: it can carry scripts
export const SENIOR_PHOTO_TYPES = ['image/jpeg', 'image/png', 'image/webp'] as const;

// The type of a file comes from its name, so the first bytes are checked too
const hasImageSignature = (bytes: Uint8Array, type: string): boolean => {
  const starts = (sig: number[], offset = 0) => sig.every((b, i) => bytes[offset + i] === b);
  if (type === 'image/jpeg') return starts([0xff, 0xd8, 0xff]);
  if (type === 'image/png') return starts([0x89, 0x50, 0x4e, 0x47, 0x0d, 0x0a, 0x1a, 0x0a]);
  if (type === 'image/webp') return starts([0x52, 0x49, 0x46, 0x46]) && starts([0x57, 0x45, 0x42, 0x50], 8);
  return false;
};

const SAFE_PHOTO_URL = /^(data:image\/(png|jpeg|webp);base64,[A-Za-z0-9+/]+=*|https:\/\/\S+)$/;
export const isSafePhotoUrl = (url: string): boolean => SAFE_PHOTO_URL.test(url);

// Rejects with a message to show under the photo picker
export const readPhotoAsDataUrl = async (file: File): Promise<string> => {
  if (!(SENIOR_PHOTO_TYPES as readonly string[]).includes(file.type)) {
    throw new Error(i18n.t('validation:photo.type'));
  }
  if (file.size > SENIOR_PHOTO_MAX_BYTES) throw new Error(i18n.t('validation:photo.tooLarge', { size: SENIOR_PHOTO_MAX_BYTES / (1024 * 1024) }));
  const header = new Uint8Array(await file.slice(0, 12).arrayBuffer());
  if (!hasImageSignature(header, file.type)) throw new Error(i18n.t('validation:photo.invalid'));

  const dataUrl = await new Promise<string>((resolve, reject) => {
    const reader = new FileReader();
    reader.onload = () => resolve(reader.result as string);
    reader.onerror = () => reject(new Error(i18n.t('validation:photo.readError')));
    reader.readAsDataURL(file);
  });
  if (!isSafePhotoUrl(dataUrl)) throw new Error(i18n.t('validation:photo.invalid'));
  return dataUrl;
};

export const getSeniorFullName = (senior: Senior): string =>
  `${senior.first_name} ${senior.last_name}`;
