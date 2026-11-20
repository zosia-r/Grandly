import type { Language } from './languages';

// The service worker has no access to i18next or localStorage; it reads the language
// from Cache Storage, which both the page and the worker can use. Keep in sync with public/sw.js
const SETTINGS_CACHE = 'grandly-settings';
const LANGUAGE_ENTRY = '/__language';

export const shareLanguageWithServiceWorker = async (language: Language): Promise<void> => {
  if (!('caches' in globalThis)) return;
  try {
    const cache = await caches.open(SETTINGS_CACHE);
    await cache.put(LANGUAGE_ENTRY, new Response(language));
  } catch (err) {
    console.error('Failed to share the language with the service worker:', err);
  }
};
