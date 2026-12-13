// Validation of the email-and-password sign-in forms. Returns a message in the current language, or undefined when the value is valid.
import { i18n } from '../i18n';

export const PASSWORD_MIN_LENGTH = 8;
// Firebase rejects longer passwords anyway
export const PASSWORD_MAX_LENGTH = 4096;
export const EMAIL_MAX_LENGTH = 254;

// RFC 5321 limit of the part before @
export const EMAIL_LOCAL_MAX_LENGTH = 64;

// Before @: the characters RFC 5322 allows without quotes, in dot-separated parts, so no dot at the
// start or end and no two in a row ("te..st@", ".test@"); no <, >, quotes or spaces
const EMAIL_LOCAL_PART = /^[A-Za-z0-9!#$%&'*+/=?^_`{|}~-]+(?:\.[A-Za-z0-9!#$%&'*+/=?^_`{|}~-]+)*$/;
// After @: at least two labels of letters, digits and inner hyphens ("-example.com" is not one),
// a top-level domain of letters, no dot at the end ("example.com.")
const EMAIL_DOMAIN_LABEL = /^[\p{L}\p{N}](?:[\p{L}\p{N}-]{0,61}[\p{L}\p{N}])?$/u;
const EMAIL_TOP_LEVEL_DOMAIN = /^(?:\p{L}{2,63}|xn--[a-z0-9-]{1,59})$/iu;

const isValidEmail = (email: string): boolean => {
  const at = email.lastIndexOf('@');
  if (at <= 0 || email.indexOf('@') !== at) return false;
  const local = email.slice(0, at);
  const labels = email.slice(at + 1).split('.');
  return (
    local.length <= EMAIL_LOCAL_MAX_LENGTH &&
    EMAIL_LOCAL_PART.test(local) &&
    labels.length >= 2 &&
    labels.every((label) => EMAIL_DOMAIN_LABEL.test(label)) &&
    EMAIL_TOP_LEVEL_DOMAIN.test(labels.at(-1)!)
  );
};

export const validateEmail = (value: string): string | undefined => {
  const email = value.trim();
  if (!email) return i18n.t('validation:email.required');
  if (email.length > EMAIL_MAX_LENGTH || !isValidEmail(email)) return i18n.t('validation:email.invalid');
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
