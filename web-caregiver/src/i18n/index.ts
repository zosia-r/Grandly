import i18n from 'i18next';
import LanguageDetector from 'i18next-browser-languagedetector';
import { initReactI18next } from 'react-i18next';
import { DEFAULT_LANGUAGE, LANGUAGES, LANGUAGE_STORAGE_KEY, toLanguage } from './languages';
import { DEFAULT_NAMESPACE, resources } from './resources';
import { shareLanguageWithServiceWorker } from './service-worker-language';

const syncDocumentLanguage = (language: string) => {
  // The language actually shown, e.g. 'en' for a browser in 'en-US'
  const current = toLanguage(i18n.resolvedLanguage ?? language);
  if (typeof document !== 'undefined') document.documentElement.lang = current;
  void shareLanguageWithServiceWorker(current);
};

i18n.on('languageChanged', syncDocumentLanguage);

// Both languages are bundled, so initialization is synchronous and t() works right after import
void i18n
  .use(LanguageDetector)
  .use(initReactI18next)
  .init({
    resources,
    supportedLngs: LANGUAGES,
    fallbackLng: DEFAULT_LANGUAGE,
    load: 'languageOnly',
    nonExplicitSupportedLngs: true,
    defaultNS: DEFAULT_NAMESPACE,
    initAsync: false,
    // React escapes the output itself
    interpolation: { escapeValue: false },
    detection: {
      order: ['localStorage', 'navigator'],
      lookupLocalStorage: LANGUAGE_STORAGE_KEY,
      caches: ['localStorage'],
    },
  });

export { i18n };
