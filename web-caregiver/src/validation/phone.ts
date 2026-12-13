// Phone number of the caregiver, which the senior's phone calls (SOS). The same rules as
// normalize_phone_number of the backend: with the country code, valid for that country.
import { parsePhoneNumberFromString } from 'libphonenumber-js/max';
import { i18n } from '../i18n';

// Room for a 15-digit number with spaces, e.g. "+48 600 000 000", or with 00 instead of +
export const PHONE_INPUT_MAX_LENGTH = 20;

const ALLOWED_CHARS = /^[\d\s\-.()+]+$/;
const INTERNATIONAL = /^\+\d{6,15}$/;

// Digits with a leading +: separators dropped, 00 turned into +
const compactPhoneNumber = (value: string): string => {
  const compact = value.trim().replace(/[\s\-.()]/g, '');
  return compact.startsWith('00') ? `+${compact.slice(2)}` : compact;
};

// The number in E.164 (+48600100200), or an error message in the current language
export const parsePhoneNumber = (value: string): { number: string } | { error: string } => {
  const text = value.trim();
  if (!ALLOWED_CHARS.test(text)) return { error: i18n.t('validation:phoneNumber.chars') };
  const compact = compactPhoneNumber(text);
  if (!INTERNATIONAL.test(compact)) return { error: i18n.t('validation:phoneNumber.countryCode') };
  const parsed = parsePhoneNumberFromString(compact);
  if (!parsed || !parsed.isValid()) return { error: i18n.t('validation:phoneNumber.invalid') };
  return { number: parsed.number };
};

export const validatePhoneNumber = (value: string): string | undefined => {
  const result = parsePhoneNumber(value);
  return 'error' in result ? result.error : undefined;
};

// Only for a number that passed validatePhoneNumber
export const normalizePhoneNumber = (value: string): string => {
  const result = parsePhoneNumber(value);
  return 'number' in result ? result.number : compactPhoneNumber(value);
};
