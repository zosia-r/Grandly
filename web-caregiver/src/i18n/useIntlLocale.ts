import { useTranslation } from 'react-i18next';
import { getIntlLocale } from './format';

// Intl locale of the current language; re-renders the component when the language changes
export const useIntlLocale = (): string => {
  const { i18n } = useTranslation();
  return getIntlLocale(i18n.resolvedLanguage);
};
