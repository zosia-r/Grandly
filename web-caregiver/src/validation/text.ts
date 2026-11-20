// Text validation shared by the forms. Returns a message in the current language, or undefined when the value is valid.
import { i18n } from '../i18n';

export const PERSON_NAME_MIN_LENGTH = 2;
export const PERSON_NAME_MAX_LENGTH = 100;
export const ENTRY_TITLE_MIN_LENGTH = 2;
// Limits of ReminderCreate on the backend
export const ENTRY_TITLE_MAX_LENGTH = 255;
export const ENTRY_DESCRIPTION_MAX_LENGTH = 2000;
// Room for a 15-digit number with spaces, e.g. "+48 600 000 000"
export const PHONE_INPUT_MAX_LENGTH = 20;

// Control characters (except the newline, when allowed) and invisible format characters (zero-width, bidi)
const CONTROL_CHARS = /[\p{Cc}\p{Cf}]/gu;
const CONTROL_CHARS_KEEP_NEWLINE = /[^\S\n]|(?!\n)[\p{Cc}\p{Cf}]/gu;

// NFC, no invisible characters, trimmed, inner whitespace collapsed to single spaces
export const sanitizeText = (value: string): string =>
  value.normalize('NFC').replace(CONTROL_CHARS, (c) => (/\s/.test(c) ? ' ' : '')).replace(/\s+/g, ' ').trim();

// As sanitizeText, but keeps line breaks (at most one empty line in a row)
export const sanitizeMultilineText = (value: string): string =>
  value
    .normalize('NFC')
    .replace(/\r\n?/g, '\n')
    .replace(CONTROL_CHARS_KEEP_NEWLINE, (c) => (/\s/.test(c) ? ' ' : ''))
    .split('\n')
    .map((line) => line.replace(/ +/g, ' ').trim())
    .join('\n')
    .replace(/\n{3,}/g, '\n\n')
    .trim();

// Letters only; a single space, hyphen or apostrophe allowed only between letters
const PERSON_NAME_PATTERN = /^\p{L}+(?:[ '’-]\p{L}+)*$/u;

export type PersonNameField = 'firstName' | 'lastName';

// Separate messages per field, as Polish inflects the field name differently in each sentence
export const validatePersonName = (value: string, field: PersonNameField): string | undefined => {
  const name = sanitizeText(value);
  if (!name) return i18n.t(`validation:${field}.required`);
  if (!PERSON_NAME_PATTERN.test(name)) return i18n.t(`validation:${field}.pattern`);
  if (name.length < PERSON_NAME_MIN_LENGTH) return i18n.t(`validation:${field}.tooShort`, { count: PERSON_NAME_MIN_LENGTH });
  if (name.length > PERSON_NAME_MAX_LENGTH) return i18n.t(`validation:${field}.tooLong`, { count: PERSON_NAME_MAX_LENGTH });
  return undefined;
};

const ENTRY_ALLOWED_CHARS = /^[\p{L}\p{N} .,:;!?()\-–'"„”/+%]*$/u;
const ENTRY_ALLOWED_CHARS_MULTILINE = /^[\p{L}\p{N} \n.,:;!?()\-–'"„”/+%]*$/u;

export const validateEntryTitle = (value: string): string | undefined => {
  const title = sanitizeText(value);
  if (!title) return i18n.t('validation:entryTitle.required');
  if (!ENTRY_ALLOWED_CHARS.test(title)) return i18n.t('validation:entryTitle.pattern');
  if (title.length < ENTRY_TITLE_MIN_LENGTH) return i18n.t('validation:entryTitle.tooShort', { count: ENTRY_TITLE_MIN_LENGTH });
  if (title.length > ENTRY_TITLE_MAX_LENGTH) return i18n.t('validation:entryTitle.tooLong', { count: ENTRY_TITLE_MAX_LENGTH });
  return undefined;
};

export const validateEntryDescription = (value: string): string | undefined => {
  const description = sanitizeMultilineText(value);
  if (!ENTRY_ALLOWED_CHARS_MULTILINE.test(description)) return i18n.t('validation:entryDescription.pattern');
  if (description.length > ENTRY_DESCRIPTION_MAX_LENGTH) return i18n.t('validation:entryDescription.tooLong', { count: ENTRY_DESCRIPTION_MAX_LENGTH });
  return undefined;
};
