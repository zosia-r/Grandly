import { describe, expect, it } from 'vitest';
import { LANGUAGES, toLanguage } from '../../src/i18n/languages';
import { resources } from '../../src/i18n/resources';
import { i18n } from '../../src/i18n';

const PLURAL_SUFFIX = /_(zero|one|two|few|many|other)$/;

// Flattened keys without plural suffixes, which differ between languages (pl: one/few/many, en: one/other)
const keysOf = (value: unknown, prefix = ''): string[] => {
  if (Array.isArray(value)) return [prefix];
  if (value && typeof value === 'object') {
    return Object.entries(value).flatMap(([key, nested]) => keysOf(nested, prefix ? `${prefix}.${key}` : key));
  }
  return [prefix.replace(PLURAL_SUFFIX, '')];
};

const uniqueKeys = (value: unknown) => [...new Set(keysOf(value))].sort();

describe('locales', () => {
  it.each(LANGUAGES.filter((language) => language !== 'pl'))('%s has the same keys as pl', (language) => {
    for (const namespace of Object.keys(resources.pl) as (keyof typeof resources.pl)[]) {
      expect(uniqueKeys(resources[language][namespace]), namespace).toEqual(uniqueKeys(resources.pl[namespace]));
    }
  });

  it('uses Polish plural forms', () => {
    const t = i18n.getFixedT('pl', 'alerts');
    expect(t('eventCount', { count: 1 })).toBe('1 zdarzenie');
    expect(t('eventCount', { count: 3 })).toBe('3 zdarzenia');
    expect(t('eventCount', { count: 5 })).toBe('5 zdarzeń');
    expect(t('eventCount', { count: 22 })).toBe('22 zdarzenia');
  });

  it('switches validation messages to English', async () => {
    const t = i18n.getFixedT('en', 'validation');
    expect(t('entryTitle.tooShort', { count: 2 })).toBe('The title must have at least 2 characters.');
  });
});

describe('toLanguage', () => {
  it.each([
    ['en', 'en'],
    ['en-US', 'en'],
    ['en_GB', 'en'],
    ['pl-PL', 'pl'],
    ['de-DE', 'pl'],
    [undefined, 'pl'],
  ])('maps %j to %s', (input, expected) => {
    expect(toLanguage(input)).toBe(expected);
  });
});

describe('nested translations', () => {
  it('fills in the allowed characters of a title', () => {
    const message = i18n.getFixedT('en', 'validation')('entryTitle.pattern');
    expect(message).not.toContain('allowedChars');
    expect(message).toContain('letters, digits');
  });
});
