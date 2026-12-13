// Languages of the panel; the label is the language's own name, so it is not translated
export const SUPPORTED_LANGUAGES = {
  pl: { label: 'Polski', intlLocale: 'pl-PL' },
  en: { label: 'English', intlLocale: 'en-GB' },
} as const;

export type Language = keyof typeof SUPPORTED_LANGUAGES;

export const DEFAULT_LANGUAGE: Language = 'pl';

export const LANGUAGES = Object.keys(SUPPORTED_LANGUAGES) as Language[];

export const LANGUAGE_STORAGE_KEY = 'grandly.language';

export const isLanguage = (value: string | undefined): value is Language =>
  value !== undefined && value in SUPPORTED_LANGUAGES;

// 'en-US' (what the browser reports) is 'en': without this an English panel was marked lang="pl"
export const toLanguage = (value: string | undefined): Language => {
  const base = value?.toLowerCase().split(/[-_]/)[0];
  return isLanguage(base) ? base : DEFAULT_LANGUAGE;
};
