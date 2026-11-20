import { i18n } from '.';
import { SUPPORTED_LANGUAGES, toLanguage } from './languages';

// The only place that maps the panel's language to an Intl locale for displayed dates
export const getIntlLocale = (language: string | undefined = i18n.resolvedLanguage): string =>
  SUPPORTED_LANGUAGES[toLanguage(language)].intlLocale;

export const formatDate = (date: Date, options: Intl.DateTimeFormatOptions): string =>
  date.toLocaleDateString(getIntlLocale(), options);

export const formatTime = (date: Date, options: Intl.DateTimeFormatOptions): string =>
  date.toLocaleTimeString(getIntlLocale(), options);
