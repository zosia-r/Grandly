// Validation of the email-and-password sign-in forms. Returns a message in the current language, or undefined when the value is valid.
import { i18n } from '../i18n';

export const PASSWORD_MIN_LENGTH = 8;
// Firebase rejects longer passwords anyway
export const PASSWORD_MAX_LENGTH = 4096;
export const EMAIL_MAX_LENGTH = 254;

// Deliberately loose: Firebase and the backend do the real check, this only catches typos
const EMAIL_PATTERN = /^[^\s@]+@[^\s@]+\.[^\s@]+$/;

export const validateEmail = (value: string): string | undefined => {
  const email = value.trim();
  if (!email) return i18n.t('validation:email.required');
  if (email.length > EMAIL_MAX_LENGTH || !EMAIL_PATTERN.test(email)) return i18n.t('validation:email.invalid');
  return undefined;
};

// On sign-in only presence is checked: an old password may predate the current rules
export const validatePasswordPresent = (value: string): string | undefined =>
  value ? undefined : i18n.t('validation:password.required');

// A new password: long enough and not only letters or only digits
export const validateNewPassword = (value: string): string | undefined => {
  if (!value) return i18n.t('validation:password.required');
  if (value.length < PASSWORD_MIN_LENGTH) return i18n.t('validation:password.tooShort', { count: PASSWORD_MIN_LENGTH });
  if (value.length > PASSWORD_MAX_LENGTH) return i18n.t('validation:password.tooLong', { count: PASSWORD_MAX_LENGTH });
  if (!/\p{L}/u.test(value) || !/\p{N}/u.test(value)) return i18n.t('validation:password.weak');
  return undefined;
};

export const validatePasswordConfirmation = (password: string, confirmation: string): string | undefined => {
  if (!confirmation) return i18n.t('validation:passwordConfirmation.required');
  if (password !== confirmation) return i18n.t('validation:passwordConfirmation.mismatch');
  return undefined;
};
